package com.example.smstontfy

import android.util.Base64
import java.net.HttpURLConnection
import java.net.URL

object NtfySender {

    fun send(topicUrl: String, token: String, title: String, body: String): Result<Int> {
        if (topicUrl.isBlank()) {
            return Result.failure(IllegalArgumentException("未配置 ntfy 地址"))
        }

        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(topicUrl.trim()).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 3500
                readTimeout = 3500
                doOutput = true
                setRequestProperty("Content-Type", "text/plain; charset=utf-8")
                setRequestProperty("Title", encodeRfc2047(title))
                setRequestProperty("Tags", "envelope")
                if (token.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer ${token.trim()}")
                }
            }

            conn.outputStream.use { out ->
                out.write(body.toByteArray(Charsets.UTF_8))
                out.flush()
            }

            val code = conn.responseCode
            if (code in 200..299) {
                Result.success(code)
            } else {
                val err = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                Result.failure(RuntimeException("HTTP $code: $err"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    private fun encodeRfc2047(text: String): String {
        val b64 = Base64.encodeToString(text.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        return "=?UTF-8?B?$b64?="
    }
}