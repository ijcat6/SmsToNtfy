package com.example.smstontfy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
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

        // 拼接长短信分片
        val sender = messages[0].displayOriginatingAddress ?: "未知号码"
        val timestamp = messages[0].timestampMillis
        val content = buildString {
            for (msg in messages) {
                append(msg.displayMessageBody ?: "")
            }
        }

        // 兼容不同厂商 ROM 的双卡槽字段
        val extras = intent.extras
        val slotIndex = when {
            extras == null -> -1
            extras.containsKey("android.telephony.extra.SLOT_INDEX") ->
                extras.getInt("android.telephony.extra.SLOT_INDEX", -1)
            extras.containsKey("slot") -> extras.getInt("slot", -1)
            extras.containsKey("simId") -> extras.getInt("simId", -1)
            else -> -1
        }
        val simTag = if (slotIndex >= 0) "[SIM${slotIndex + 1}] " else ""

        val timeStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            .format(Date(timestamp))
        val title = "${simTag}短信: $sender"
        val body = "$content\n\n时间: $timeStr"

        val pendingResult = goAsync()
        Thread {
            try {
                // 首次发送失败时等待 1.5 秒后重试一次（总时长安全低于 10s ANR 阈值）
                var result = NtfySender.send(url, token, title, body)
                if (result.isFailure) {
                    Thread.sleep(1500)
                    result = NtfySender.send(url, token, title, body)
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
}