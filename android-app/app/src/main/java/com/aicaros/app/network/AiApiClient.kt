package com.aicaros.app.network

import android.os.Build
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class AiCommandResult(
    val action: String,
    val target: String?,
    val value: String?,
    val speech: String,
    val mode: String = "gemini",
    val debugError: String? = null
)

class AiApiClient(private val baseUrlProvider: () -> String) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun checkHealth(onResult: (Boolean, String, String) -> Unit) {
        val url = "${baseUrlProvider()}/health"
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                onResult(false, "offline", e.message ?: "Unreachable")
            }

            override fun onResponse(call: Call, response: okhttp3.Response) {
                response.use {
                    if (!it.isSuccessful) {
                        onResult(false, "offline", "HTTP ${it.code}")
                        return
                    }
                    try {
                        val json = JSONObject(it.body?.string() ?: "{}")
                        val mode = json.optString("mode", "ok")
                        val err = if (json.isNull("last_error")) "" else json.optString("last_error")
                        onResult(true, mode, err)
                    } catch (_: Exception) {
                        onResult(true, "ok", "")
                    }
                }
            }
        })
    }

    fun sendCommand(
        text: String,
        speedKmh: Int,
        lat: Double? = null,
        lng: Double? = null,
        sessionId: String = "default",
        onSuccess: (AiCommandResult) -> Unit,
        onError: (String) -> Unit
    ) {
        val ctx = JSONObject().apply {
            put("device", "${Build.MANUFACTURER}_${Build.MODEL}")
            put("session_id", sessionId)
            put("current_speed_kmh", speedKmh)
            if (lat != null && lng != null) {
                put("lat", lat)
                put("lng", lng)
            }
        }
        val payload = JSONObject().apply {
            put("text", text)
            put("context", ctx)
        }

        val body = payload.toString().toRequestBody("application/json".toMediaType())
        val req = Request.Builder()
            .url("${baseUrlProvider()}/v1/command")
            .post(body)
            .build()

        client.newCall(req).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                onError("Backend offline: ${e.message ?: "network error"}")
            }

            override fun onResponse(call: Call, response: okhttp3.Response) {
                response.use {
                    if (!it.isSuccessful) {
                        onError("Server error HTTP ${it.code}")
                        return
                    }
                    try {
                        val json = JSONObject(it.body?.string() ?: "{}")
                        onSuccess(
                            AiCommandResult(
                                action = json.optString("action", "answer"),
                                target = if (json.isNull("target")) null else json.optString("target"),
                                value = if (json.isNull("value")) null else json.optString("value"),
                                speech = json.optString("speech", "Done."),
                                mode = json.optString("mode", "gemini"),
                                debugError = if (json.isNull("debug_error")) null else json.optString("debug_error")
                            )
                        )
                    } catch (e: Exception) {
                        onError("Invalid JSON response")
                    }
                }
            }
        })
    }
}
