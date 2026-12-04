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
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    companion object {
        const val PREFS_NAME = "ntfy_config"
        const val KEY_URL = "topic_url"
        const val KEY_TOKEN = "auth_token"
        const val KEY_SIM1_NAME = "sim1_name"
        const val KEY_SIM2_NAME = "sim2_name"
        const val KEY_SIM1_TAGS = "sim1_tags"
        const val KEY_SIM2_TAGS = "sim2_tags"
        const val KEY_SIM1_PRIORITY = "sim1_priority"
        const val KEY_SIM2_PRIORITY = "sim2_priority"
        const val KEY_TITLE_TEMPLATE = "title_template"

        const val DEFAULT_TITLE_TEMPLATE = "[{sim}] 短信: {sender}"
        const val DEFAULT_SIM1_TAGS = "one,envelope"
        const val DEFAULT_SIM2_TAGS = "two,envelope"
        const val DEFAULT_PRIORITY = "3"
        private const val REQ_SMS = 1001

        fun buildTitle(template: String, simLabel: String, sender: String): String {
            val raw = template.trim().ifEmpty { DEFAULT_TITLE_TEMPLATE }
            return raw
                .replace("{sim}", simLabel)
                .replace("{sender}", sender)
        }
    }

    private val priorityValues = arrayOf("1", "2", "3", "4", "5")
    private val priorityLabels = arrayOf(
        "1 - 最低 (静默无提示)",
        "2 - 低 (静默折叠)",
        "3 - 默认",
        "4 - 高 (响铃震动)",
        "5 - 紧急 (持续强提醒)"
    )

    private lateinit var urlInput: EditText
    private lateinit var tokenInput: EditText
    private lateinit var titleTemplateInput: EditText
    private lateinit var sim1Input: EditText
    private lateinit var sim1TagsInput: EditText
    private lateinit var sim1PrioritySpinner: Spinner
    private lateinit var sim2Input: EditText
    private lateinit var sim2TagsInput: EditText
    private lateinit var sim2PrioritySpinner: Spinner
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        val dp = resources.displayMetrics.density
        val pad = (20 * dp).toInt()
        val labelTopPad = (10 * dp).toInt()

        val scrollView = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        fun addLabel(text: String) {
            layout.addView(TextView(this).apply {
                this.text = text
                setPadding(0, labelTopPad, 0, 0)
            })
        }

        fun createPrioritySpinner(savedValue: String): Spinner {
            val adapter = ArrayAdapter(
                this,
                android.R.layout.simple_spinner_item,
                priorityLabels
            ).apply {
                setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
            return Spinner(this).apply {
                this.adapter = adapter
                val idx = priorityValues.indexOf(savedValue).takeIf { it >= 0 } ?: 2
                setSelection(idx)
            }
        }

        addLabel("ntfy Topic 地址")
        urlInput = EditText(this).apply {
            hint = "如 https://ntfy.sh/my_sms"
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            setText(prefs.getString(KEY_URL, ""))
        }
        layout.addView(urlInput)

        addLabel("Access Token（可选）")
        tokenInput = EditText(this).apply {
            hint = "如 tk_xxx"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.getString(KEY_TOKEN, ""))
        }
        layout.addView(tokenInput)

        addLabel("消息标题模板（支持 {sim} 和 {sender}）")
        titleTemplateInput = EditText(this).apply {
            hint = DEFAULT_TITLE_TEMPLATE
            inputType = InputType.TYPE_CLASS_TEXT
            setText(prefs.getString(KEY_TITLE_TEMPLATE, DEFAULT_TITLE_TEMPLATE))
        }
        layout.addView(titleTemplateInput)

        addLabel("SIM 1 名称（留空默认 SIM1）")
        sim1Input = EditText(this).apply {
            hint = "如 移动 / 主力卡"
            inputType = InputType.TYPE_CLASS_TEXT
            setText(prefs.getString(KEY_SIM1_NAME, ""))
        }
        layout.addView(sim1Input)

        addLabel("SIM 1 Emoji Tags（英文逗号分隔）")
        sim1TagsInput = EditText(this).apply {
            hint = DEFAULT_SIM1_TAGS
            inputType = InputType.TYPE_CLASS_TEXT
            setText(prefs.getString(KEY_SIM1_TAGS, DEFAULT_SIM1_TAGS))
        }
        layout.addView(sim1TagsInput)

        addLabel("SIM 1 通知优先级")
        sim1PrioritySpinner = createPrioritySpinner(
            prefs.getString(KEY_SIM1_PRIORITY, DEFAULT_PRIORITY) ?: DEFAULT_PRIORITY
        )
        layout.addView(sim1PrioritySpinner)

        addLabel("SIM 2 名称（留空默认 SIM2）")
        sim2Input = EditText(this).apply {
            hint = "如 联通 / 副卡"
            inputType = InputType.TYPE_CLASS_TEXT
            setText(prefs.getString(KEY_SIM2_NAME, ""))
        }
        layout.addView(sim2Input)

        addLabel("SIM 2 Emoji Tags（英文逗号分隔）")
        sim2TagsInput = EditText(this).apply {
            hint = DEFAULT_SIM2_TAGS
            inputType = InputType.TYPE_CLASS_TEXT
            setText(prefs.getString(KEY_SIM2_TAGS, DEFAULT_SIM2_TAGS))
        }
        layout.addView(sim2TagsInput)

        addLabel("SIM 2 通知优先级")
        sim2PrioritySpinner = createPrioritySpinner(
            prefs.getString(KEY_SIM2_PRIORITY, DEFAULT_PRIORITY) ?: DEFAULT_PRIORITY
        )
        layout.addView(sim2PrioritySpinner)

        val saveBtn = Button(this).apply {
            text = "保存配置"
            setOnClickListener {
                prefs.edit()
                    .putString(KEY_URL, urlInput.text.toString().trim())
                    .putString(KEY_TOKEN, tokenInput.text.toString().trim())
                    .putString(KEY_TITLE_TEMPLATE, titleTemplateInput.text.toString().trim())
                    .putString(KEY_SIM1_NAME, sim1Input.text.toString().trim())
                    .putString(KEY_SIM1_TAGS, sim1TagsInput.text.toString().trim())
                    .putString(KEY_SIM1_PRIORITY, priorityValues[sim1PrioritySpinner.selectedItemPosition])
                    .putString(KEY_SIM2_NAME, sim2Input.text.toString().trim())
                    .putString(KEY_SIM2_TAGS, sim2TagsInput.text.toString().trim())
                    .putString(KEY_SIM2_PRIORITY, priorityValues[sim2PrioritySpinner.selectedItemPosition])
                    .apply()
                Toast.makeText(this@MainActivity, "配置已保存", Toast.LENGTH_SHORT).show()
            }
        }

        val testRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val weightParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

        val testSim1Btn = Button(this).apply {
            text = "测试 SIM 1"
            layoutParams = weightParams
            setOnClickListener { sendTest(1) }
        }
        val testSim2Btn = Button(this).apply {
            text = "测试 SIM 2"
            layoutParams = weightParams
            setOnClickListener { sendTest(2) }
        }
        testRow.addView(testSim1Btn)
        testRow.addView(testSim2Btn)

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

        layout.addView(saveBtn)
        layout.addView(testRow)
        layout.addView(permBtn)
        layout.addView(batteryBtn)
        layout.addView(statusText)

        scrollView.addView(layout)
        setContentView(scrollView)

        refreshStatus()
    }

    private fun sendTest(simSlot: Int) {
        val url = urlInput.text.toString().trim()
        val token = tokenInput.text.toString().trim()
        val isSim1 = simSlot == 1
        val simLabel = (if (isSim1) sim1Input else sim2Input).text.toString().trim()
            .ifEmpty { if (isSim1) "SIM1" else "SIM2" }
        val tags = (if (isSim1) sim1TagsInput else sim2TagsInput).text.toString().trim()
        val priority = priorityValues[(if (isSim1) sim1PrioritySpinner else sim2PrioritySpinner).selectedItemPosition]
        val sender = if (isSim1) "10086" else "10010"
        val testTitle = buildTitle(titleTemplateInput.text.toString(), simLabel, sender)

        statusText.text = "正在发送 SIM $simSlot 测试..."
        Thread {
            val res = NtfySender.send(
                topicUrl = url,
                token = token,
                title = testTitle,
                body = "SmsToNtfy SIM $simSlot 推送测试正常",
                tags = tags,
                priority = priority
            )
            runOnUiThread {
                statusText.text = res.fold(
                    onSuccess = { "SIM $simSlot 发送成功 (HTTP $it)\n标题: $testTitle\nTags: $tags | 优先级: $priority" },
                    onFailure = { "SIM $simSlot 发送失败: ${it.message}" }
                )
            }
        }.start()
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