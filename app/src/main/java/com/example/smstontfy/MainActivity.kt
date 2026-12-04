package com.example.smstontfy

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    companion object {
        const val PREFS_NAME = "ntfy_config"
        const val KEY_URL = "topic_url"
        const val KEY_TOKEN = "auth_token"
        private const val REQ_SMS = 1001
    }

    private lateinit var urlInput: EditText
    private lateinit var tokenInput: EditText
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        urlInput = EditText(this).apply {
            hint = "ntfy 完整 Topic 地址 (如 https://ntfy.sh/my_sms)"
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            setText(prefs.getString(KEY_URL, ""))
        }

        tokenInput = EditText(this).apply {
            hint = "Access Token (可选，格式 tk_xxx)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.getString(KEY_TOKEN, ""))
        }

        val saveBtn = Button(this).apply {
            text = "保存配置"
            setOnClickListener {
                prefs.edit()
                    .putString(KEY_URL, urlInput.text.toString().trim())
                    .putString(KEY_TOKEN, tokenInput.text.toString().trim())
                    .apply()
                Toast.makeText(this@MainActivity, "配置已保存", Toast.LENGTH_SHORT).show()
            }
        }

        val testBtn = Button(this).apply {
            text = "发送测试推送"
            setOnClickListener {
                val url = urlInput.text.toString().trim()
                val token = tokenInput.text.toString().trim()
                statusText.text = "正在发送测试..."
                Thread {
                    val res = NtfySender.send(url, token, "测试短信转发", "SmsToNtfy 连接正常")
                    runOnUiThread {
                        statusText.text = res.fold(
                            onSuccess = { "发送成功 (HTTP $it)" },
                            onFailure = { "发送失败: ${it.message}" }
                        )
                    }
                }.start()
            }
        }

        val permBtn = Button(this).apply {
            text = "1. 申请短信权限"
            setOnClickListener {
                requestPermissions(arrayOf(Manifest.permission.RECEIVE_SMS), REQ_SMS)
            }
        }

        val batteryBtn = Button(this).apply {
            text = "2. 加入电池优化白名单"
            setOnClickListener { requestBatteryWhitelist() }
        }

        statusText = TextView(this).apply {
            setPadding(0, (16 * dp).toInt(), 0, 0)
        }

        layout.addView(urlInput)
        layout.addView(tokenInput)
        layout.addView(saveBtn)
        layout.addView(testBtn)
        layout.addView(permBtn)
        layout.addView(batteryBtn)
        layout.addView(statusText)
        setContentView(layout)

        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
    }

    @SuppressLint("BatteryLife")
    private fun requestBatteryWhitelist() {
        val pm = getSystemService(PowerManager::class.java)
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        } else {
            Toast.makeText(this, "已在电池优化白名单中", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshStatus() {
        val hasSms = checkSelfPermission(Manifest.permission.RECEIVE_SMS) ==
            PackageManager.PERMISSION_GRANTED
        val pm = getSystemService(PowerManager::class.java)
        val ignoreDoze = pm.isIgnoringBatteryOptimizations(packageName)
        statusText.text = "短信权限: ${if (hasSms) "已授予" else "未授予"}\n" +
            "电池优化白名单: ${if (ignoreDoze) "已开启" else "未开启"}"
    }
}