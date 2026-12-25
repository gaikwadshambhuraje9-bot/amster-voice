package com.amster.voice.network

import android.util.Base64
import com.amster.voice.data.AppSettings
import com.amster.voice.data.AttachedFile
import com.amster.voice.data.ChatMessage
import com.amster.voice.data.MemoryItem
import com.amster.voice.data.MessageRole
import com.amster.voice.data.WebSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class SearchChatResult(
    val ok: Boolean,
    val text: String,
    val sources: List<WebSource> = emptyList(),
    val searchQueries: List<String> = emptyList()
)

/**
 * Gemini REST API client with real-time Google Search grounding so typed
 * queries in the home search bar return up-to-date answers with source links,
 * just like the official Gemini app.
 */
class GeminiSearchClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun ask(
        settings: AppSettings,
        memories: List<MemoryItem>,
        history: List<ChatMessage>,
        prompt: String,
        attachedJpeg: ByteArray? = null,
        attachedFile: AttachedFile? = null
    ): SearchChatResult = withContext(Dispatchers.IO) {
        if (settings.apiKey.isBlank()) {
            return@withContext SearchChatResult(
                ok = false,
                text = "Add your Google AI Studio Gemini API key in Settings first."
            )
        }

        val model = settings.chatModelId.trim().removePrefix("models/").ifEmpty { "gemini-2.5-flash" }
        val encodedKey = URLEncoder.encode(settings.apiKey.trim(), "UTF-8")
        val url =
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$encodedKey"

        val instructionText = buildString {
            appendLine("Your name is ${settings.assistantName}.")
            if (settings.systemPersona.isNotBlank()) {
                appendLine(settings.systemPersona.trim())
            }
            if (settings.webSearchEnabled) {
                appendLine("You have Google Search enabled. Use live web search whenever current events, prices, weather, scores, facts, recommendations, or recent dates are relevant.")
            }
            appendLine("Format answers clearly and concisely with short paragraphs or bullet points.")
            if (memories.isNotEmpty()) {
                appendLine()
                appendLine("Saved memories about the user:")
                memories.take(30).forEach { m -> appendLine("- [${m.category}] ${m.fact}") }
            }
        }.trim()

        val contents = JSONArray()
        history.filter { it.role == MessageRole.USER || it.role == MessageRole.ASSISTANT }
            .takeLast(12)
            .forEach { msg ->
                contents.put(
                    JSONObject()
                        .put("role", if (msg.role == MessageRole.USER) "user" else "model")
                        .put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                )
            }

        val currentParts = JSONArray()
        if (attachedJpeg != null && attachedJpeg.isNotEmpty()) {
            currentParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", Base64.encodeToString(attachedJpeg, Base64.NO_WRAP))
                )
            )
        }
        if (attachedFile != null) {
            if (attachedFile.mimeType == "application/pdf" && attachedFile.rawBytes != null) {
                currentParts.put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", "application/pdf")
                            .put("data", Base64.encodeToString(attachedFile.rawBytes, Base64.NO_WRAP))
                    )
                )
            } else if (!attachedFile.textContent.isNullOrBlank()) {
                currentParts.put(
                    JSONObject().put(
                        "text",
                        "Attached file \"${attachedFile.name}\" (${attachedFile.mimeType}):\n```\n${attachedFile.textContent}\n```"
                    )
                )
            }
        }
        currentParts.put(JSONObject().put("text", prompt))
        contents.put(JSONObject().put("role", "user").put("parts", currentParts))

        val payload = JSONObject()
            .put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", instructionText)))
            )
            .put("contents", contents)

        if (settings.webSearchEnabled) {
            payload.put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
        }

        return@withContext runCatching {
            val req = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()

            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull()
                if (!resp.isSuccessful) {
                    val errMsg = json?.optJSONObject("error")?.optString("message")
                        ?: "HTTP ${resp.code}: ${resp.message}"
                    return@use SearchChatResult(false, "Gemini API error: $errMsg")
                }

                val candidate = json?.optJSONArray("candidates")?.optJSONObject(0)
                    ?: return@use SearchChatResult(false, "No response returned from Gemini.")

                val parts = candidate.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
                val textBuilder = StringBuilder()
                for (i in 0 until parts.length()) {
                    val p = parts.getJSONObject(i)
                    if (!p.optBoolean("thought", false)) {
                        val t = p.optString("text")
                        if (t.isNotEmpty()) textBuilder.append(t)
                    }
                }

                val meta = candidate.optJSONObject("groundingMetadata")
                val sources = mutableListOf<WebSource>()
                val seenUris = mutableSetOf<String>()
                meta?.optJSONArray("groundingChunks")?.let { chunks ->
                    for (i in 0 until chunks.length()) {
                        val web = chunks.getJSONObject(i).optJSONObject("web") ?: continue
                        val uri = web.optString("uri").trim()
                        val title = web.optString("title").trim().ifEmpty { uri }
                        if (uri.isNotEmpty() && seenUris.add(uri)) {
                            sources.add(WebSource(title = title, uri = uri))
                        }
                    }
                }

                val queries = mutableListOf<String>()
                meta?.optJSONArray("webSearchQueries")?.let { qs ->
                    for (i in 0 until qs.length()) {
                        val q = qs.optString(i).trim()
                        if (q.isNotEmpty()) queries.add(q)
                    }
                }

                val answer = textBuilder.toString().trim().ifEmpty { "I didn't get a text answer." }
                SearchChatResult(
                    ok = true,
                    text = answer,
                    sources = sources.take(8),
                    searchQueries = queries.take(4)
                )
            }
        }.getOrElse { err ->
            SearchChatResult(false, "Network error: ${err.message ?: "check internet connection"}")
        }
    }
}
