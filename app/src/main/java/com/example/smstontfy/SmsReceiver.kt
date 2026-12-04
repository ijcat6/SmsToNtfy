package com.example.smstontfy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Telephony
import android.telephony.SubscriptionManager
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SmsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return

        val prefs = context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
        val url = prefs.getString(MainActivity.KEY_URL, "").orEmpty()
        val token = prefs.getString(MainActivity.KEY_TOKEN, "").orEmpty()
        if (url.isBlank()) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val sender = messages[0].displayOriginatingAddress ?: "未知号码"
        val timestamp = messages[0].timestampMillis
        val content = buildString {
            for (msg in messages) {
                append(msg.displayMessageBody ?: "")
            }
        }

        val sim1Name = prefs.getString(MainActivity.KEY_SIM1_NAME, "").orEmpty().trim().ifEmpty { "SIM1" }
        val sim2Name = prefs.getString(MainActivity.KEY_SIM2_NAME, "").orEmpty().trim().ifEmpty { "SIM2" }
        val sim1Tags = prefs.getString(MainActivity.KEY_SIM1_TAGS, MainActivity.DEFAULT_SIM1_TAGS).orEmpty()
        val sim2Tags = prefs.getString(MainActivity.KEY_SIM2_TAGS, MainActivity.DEFAULT_SIM2_TAGS).orEmpty()
        val sim1Priority = prefs.getString(MainActivity.KEY_SIM1_PRIORITY, MainActivity.DEFAULT_PRIORITY).orEmpty()
        val sim2Priority = prefs.getString(MainActivity.KEY_SIM2_PRIORITY, MainActivity.DEFAULT_PRIORITY).orEmpty()
        val template = prefs.getString(MainActivity.KEY_TITLE_TEMPLATE, "").orEmpty()

        val slotIndex = resolveSlotIndex(intent)
        val (simLabel, tags, priority) = when (slotIndex) {
            0 -> Triple(sim1Name, sim1Tags, sim1Priority)
            1 -> Triple(sim2Name, sim2Tags, sim2Priority)
            else -> Triple(
                if (slotIndex > 1) "SIM${slotIndex + 1}" else "未知卡",
                "envelope",
                MainActivity.DEFAULT_PRIORITY
            )
        }

        val timeStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            .format(Date(timestamp))
        val title = MainActivity.buildTitle(template, simLabel, sender)
        val body = "$content\n\n发件人: $sender\n时间: $timeStr"

        val pendingResult = goAsync()
        Thread {
            try {
                var result = NtfySender.send(url, token, title, body, tags, priority)
                if (result.isFailure) {
                    Thread.sleep(1500)
                    result = NtfySender.send(url, token, title, body, tags, priority)
                }
                result.onFailure {
                    Log.e("SmsReceiver", "ntfy 转发失败", it)
                }
            } catch (e: Exception) {
                Log.e("SmsReceiver", "处理异常", e)
            } finally {
                pendingResult.finish()
            }
        }.start()
    }

    private fun resolveSlotIndex(intent: Intent): Int {
        val extras = intent.extras ?: return -1
        val slotKeys = arrayOf(
            "android.telephony.extra.SLOT_INDEX",
            "slot",
            "phone",
            "simId"
        )
        for (key in slotKeys) {
            if (extras.containsKey(key)) {
                val idx = extras.getInt(key, -1)
                if (idx >= 0) return idx
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val subId = extras.getInt(
                "android.telephony.extra.SUBSCRIPTION_INDEX",
                extras.getInt("subscription", -1)
            )
            if (subId >= 0) {
                val idx = SubscriptionManager.getSlotIndex(subId)
                if (idx >= 0) return idx
            }
        }
        return -1
    }
}