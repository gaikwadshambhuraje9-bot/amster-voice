package com.amster.voice.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class PcBridgeResponse(
    val ok: Boolean,
    val message: String,
    val action: String = "",
    val needsConfirm: Boolean = false
)

class PcBridgeClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun healthCheck(baseUrl: String, token: String): PcBridgeResponse =
        withContext(Dispatchers.IO) {
            val cleanUrl = normalizeUrl(baseUrl)
                ?: return@withContext PcBridgeResponse(false, "PC Bridge URL is empty")
            runCatching {
                val req = Request.Builder()
                    .url("$cleanUrl/health")
                    .apply { if (token.isNotBlank()) header("X-Amster-Token", token.trim()) }
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext PcBridgeResponse(
                            false,
                            "HTTP ${resp.code}: ${body.ifBlank { resp.message }}"
                        )
                    }
                    val obj = runCatching { JSONObject(body) }.getOrNull()
                    val name = obj?.optString("app", "Amster PC") ?: "Amster PC"
                    val host = obj?.optString("hostname", "") ?: ""
                    PcBridgeResponse(true, "Online · $name${if (host.isNotBlank()) " ($host)" else ""}")
                }
            }.getOrElse { err ->
                PcBridgeResponse(false, "Unreachable: ${err.message ?: "check Wi-Fi & bridge"}")
            }
        }

    suspend fun executeCommand(
        baseUrl: String,
        token: String,
        command: String
    ): PcBridgeResponse = withContext(Dispatchers.IO) {
        val cleanUrl = normalizeUrl(baseUrl)
            ?: return@withContext PcBridgeResponse(false, "PC Bridge URL is not configured in Settings.")
        runCatching {
            val payload = JSONObject().put("command", command).toString()
            val req = Request.Builder()
                .url("$cleanUrl/command")
                .apply { if (token.isNotBlank()) header("X-Amster-Token", token.trim()) }
                .post(payload.toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val obj = runCatching { JSONObject(body) }.getOrNull()
                if (!resp.isSuccessful && obj == null) {
                    return@withContext PcBridgeResponse(
                        false,
                        "PC Bridge error HTTP ${resp.code}: ${resp.message}"
                    )
                }
                PcBridgeResponse(
                    ok = obj?.optBoolean("ok", resp.isSuccessful) ?: resp.isSuccessful,
                    message = obj?.optString("message", body.ifBlank { "Done" }) ?: "Done",
                    action = obj?.optString("action", "") ?: "",
                    needsConfirm = obj?.optBoolean("needs_confirm", false) ?: false
                )
            }
        }.getOrElse { err ->
            PcBridgeResponse(false, "Could not reach PC Bridge: ${err.message}")
        }
    }

    suspend fun confirmPending(
        baseUrl: String,
        token: String,
        confirmed: Boolean
    ): PcBridgeResponse = withContext(Dispatchers.IO) {
        val cleanUrl = normalizeUrl(baseUrl)
            ?: return@withContext PcBridgeResponse(false, "PC Bridge URL is not configured.")
        runCatching {
            val payload = JSONObject().put("confirmed", confirmed).toString()
            val req = Request.Builder()
                .url("$cleanUrl/confirm")
                .apply { if (token.isNotBlank()) header("X-Amster-Token", token.trim()) }
                .post(payload.toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val obj = runCatching { JSONObject(body) }.getOrNull()
                PcBridgeResponse(
                    ok = obj?.optBoolean("ok", resp.isSuccessful) ?: resp.isSuccessful,
                    message = obj?.optString("message", body.ifBlank { "Done" }) ?: "Done",
                    action = obj?.optString("action", "") ?: ""
                )
            }
        }.getOrElse { err ->
            PcBridgeResponse(false, "PC Bridge error: ${err.message}")
        }
    }

    private fun normalizeUrl(raw: String): String? {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }
}
