package com.amster.voice.network

import android.util.Base64
import com.amster.voice.data.AppSettings
import com.amster.voice.data.ChatMessage
import com.amster.voice.data.MemoryItem
import com.amster.voice.data.MessageRole
import kotlinx.coroutines.CompletableDeferred
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class ToolFunctionCall(
    val id: String,
    val name: String,
    val args: JSONObject
)

interface GeminiLiveListener {
    fun onSetupComplete()
    fun onAudioChunk(pcm24k: ByteArray)
    fun onInputTranscript(text: String)
    fun onOutputTranscript(text: String)
    fun onModelText(text: String)
    fun onInterrupted()
    fun onTurnComplete()
    fun onToolCalls(calls: List<ToolFunctionCall>)
    fun onGoAway(timeLeft: String)
    fun onDisconnected(reason: String, isError: Boolean)
}

/**
 * Bidirectional WebSocket client for Gemini Live API (`v1beta` BidiGenerateContent).
 * Streams 16 kHz PCM16 audio and JPEG vision frames up, receives 24 kHz PCM16 audio,
 * live transcriptions, barge-in interruptions, and tool/function calls back.
 */
class GeminiLiveClient(
    private val listener: GeminiLiveListener
) {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // keep alive for streaming
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private val ready = AtomicBoolean(false)
    private val closedByUser = AtomicBoolean(false)
    private var setupSignal: CompletableDeferred<Boolean>? = null

    val isReady: Boolean get() = ready.get() && webSocket != null

    fun connect(
        settings: AppSettings,
        memories: List<MemoryItem>,
        recentContext: List<ChatMessage> = emptyList()
    ) {
        disconnect()
        closedByUser.set(false)
        ready.set(false)
        setupSignal = CompletableDeferred()

        val encodedKey = URLEncoder.encode(settings.apiKey.trim(), "UTF-8")
        val url =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=$encodedKey"

        val request = Request.Builder()
            .url(url)
            .build()

        webSocket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val setupPayload = buildSetupJson(settings, memories, recentContext)
                webSocket.send(setupPayload.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleServerMessage(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                // Gemini Live sometimes sends JSON payloads inside binary WebSocket frames
                handleServerMessage(bytes.utf8())
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                ready.set(false)
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                ready.set(false)
                setupSignal?.complete(false)
                if (!closedByUser.get()) {
                    val friendly = when {
                        code == 1000 -> "Session ended"
                        reason.isNotBlank() -> "Closed ($code): $reason"
                        else -> "Connection closed ($code)"
                    }
                    listener.onDisconnected(friendly, isError = code != 1000)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                ready.set(false)
                setupSignal?.complete(false)
                if (!closedByUser.get()) {
                    val bodyHint = response?.let { " (HTTP ${it.code})" } ?: ""
                    val msg = (t.message ?: "Network error") + bodyHint
                    listener.onDisconnected(msg, isError = true)
                }
            }
        })
    }

    fun disconnect() {
        closedByUser.set(true)
        ready.set(false)
        setupSignal?.complete(false)
        runCatching { webSocket?.close(1000, "User ended session") }
        webSocket = null
    }

    fun sendPcmAudio(pcm16kChunk: ByteArray, length: Int = pcm16kChunk.size) {
        val ws = webSocket ?: return
        if (!ready.get() || length <= 0) return

        val base64 = Base64.encodeToString(pcm16kChunk, 0, length, Base64.NO_WRAP)
        val payload = JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "mediaChunks",
                JSONArray().put(
                    JSONObject()
                        .put("mimeType", "audio/pcm;rate=16000")
                        .put("data", base64)
                )
            )
        )
        ws.send(payload.toString())
    }

    fun sendImageFrame(jpegBytes: ByteArray) {
        val ws = webSocket ?: return
        if (!ready.get() || jpegBytes.isEmpty()) return

        val base64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val payload = JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "mediaChunks",
                JSONArray().put(
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", base64)
                )
            )
        )
        ws.send(payload.toString())
    }

    fun sendTextTurn(text: String, attachedJpeg: ByteArray? = null) {
        val ws = webSocket ?: return
        if (!ready.get()) return

        val parts = JSONArray()
        if (attachedJpeg != null && attachedJpeg.isNotEmpty()) {
            parts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", Base64.encodeToString(attachedJpeg, Base64.NO_WRAP))
                )
            )
        }
        parts.put(JSONObject().put("text", text))

        val payload = JSONObject().put(
            "clientContent",
            JSONObject()
                .put(
                    "turns",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", parts)
                    )
                )
                .put("turnComplete", true)
        )
        ws.send(payload.toString())
    }

    fun sendToolResponse(responses: List<Pair<String, JSONObject>>) {
        val ws = webSocket ?: return
        if (!ready.get() || responses.isEmpty()) return

        val arr = JSONArray()
        responses.forEach { (id, resultObj) ->
            val fnName = resultObj.optString("_name", "")
            val clean = JSONObject(resultObj.toString()).apply { remove("_name") }
            arr.put(
                JSONObject()
                    .put("id", id)
                    .apply { if (fnName.isNotEmpty()) put("name", fnName) }
                    .put("response", clean)
            )
        }

        val payload = JSONObject().put(
            "toolResponse",
            JSONObject().put("functionResponses", arr)
        )
        ws.send(payload.toString())
    }

    private fun handleServerMessage(rawJson: String) {
        val msg = runCatching { JSONObject(rawJson) }.getOrNull() ?: return

        if (msg.has("setupComplete")) {
            ready.set(true)
            setupSignal?.complete(true)
            listener.onSetupComplete()
            return
        }

        msg.optJSONObject("error")?.let { err ->
            val text = err.optString("message", err.toString())
            ready.set(false)
            listener.onDisconnected("API error: $text", isError = true)
            return
        }

        msg.optJSONObject("goAway")?.let { ga ->
            listener.onGoAway(ga.optString("timeLeft", "soon"))
        }

        msg.optJSONObject("toolCall")?.let { tc ->
            val callsJson = tc.optJSONArray("functionCalls") ?: JSONArray()
            val calls = buildList {
                for (i in 0 until callsJson.length()) {
                    val obj = callsJson.getJSONObject(i)
                    add(
                        ToolFunctionCall(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            args = obj.optJSONObject("args") ?: JSONObject()
                        )
                    )
                }
            }
            if (calls.isNotEmpty()) listener.onToolCalls(calls)
        }

        msg.optJSONObject("serverContent")?.let { sc ->
            if (sc.optBoolean("interrupted", false)) {
                listener.onInterrupted()
            }

            sc.optJSONObject("inputTranscription")?.optString("text")
                ?.takeIf { it.isNotEmpty() }
                ?.let { listener.onInputTranscript(it) }

            sc.optJSONObject("outputTranscription")?.optString("text")
                ?.takeIf { it.isNotEmpty() }
                ?.let { listener.onOutputTranscript(it) }

            sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
                for (i in 0 until parts.length()) {
                    val part = parts.getJSONObject(i)
                    part.optJSONObject("inlineData")?.let { inline ->
                        val mime = inline.optString("mimeType")
                        val data = inline.optString("data")
                        if (mime.startsWith("audio/pcm") && data.isNotEmpty()) {
                            val pcm = Base64.decode(data, Base64.DEFAULT)
                            listener.onAudioChunk(pcm)
                        }
                    }
                    part.optString("text")
                        .takeIf { it.isNotEmpty() && !part.optBoolean("thought", false) }
                        ?.let { listener.onModelText(it) }
                }
            }

            if (sc.optBoolean("turnComplete", false)) {
                listener.onTurnComplete()
            }
        }
    }

    private fun buildSetupJson(
        settings: AppSettings,
        memories: List<MemoryItem>,
        recentContext: List<ChatMessage>
    ): JSONObject {
        val rawModel = settings.modelId.trim().ifEmpty { "gemini-4-live" }
        val normalizedModel = if (rawModel.startsWith("models/")) rawModel else "models/$rawModel"

        val instructionText = buildString {
            appendLine("Your name is ${settings.assistantName}.")
            if (settings.systemPersona.isNotBlank()) {
                appendLine(settings.systemPersona.trim())
            }
            appendLine("When the user shares personal preferences, facts about themselves, names, goals, or asks you to remember something, call save_memory.")
            appendLine("When the user asks you to forget something previously saved, call forget_memory.")
            if (settings.pcBridgeEnabled && settings.pcBridgeUrl.isNotBlank()) {
                appendLine("You are connected to the user's Windows PC running ${settings.assistantName} Voice Control.")
                appendLine("When the user asks to control their PC (open/close apps, volume, mute, brightness, media play/pause/next, screenshot, search browser, window snap, battery/CPU status, lock/sleep/shutdown, dictation, etc.), call control_pc with a clear concise natural command string.")
                appendLine("Report the tool result naturally and briefly.")
            }
            if (memories.isNotEmpty()) {
                appendLine()
                appendLine("Saved memories about the user:")
                memories.take(40).forEach { mem ->
                    appendLine("- [${mem.category}] ${mem.fact}")
                }
            }
            if (recentContext.isNotEmpty()) {
                appendLine()
                appendLine("Recent conversation context (continue naturally if relevant):")
                recentContext.takeLast(8).forEach { m ->
                    val label = if (m.role == MessageRole.USER) "User" else settings.assistantName
                    appendLine("$label: ${m.text.take(240)}")
                }
            }
        }.trim()

        val functionDeclarations = JSONArray()
            .put(
                JSONObject()
                    .put("name", "save_memory")
                    .put(
                        "description",
                        "Save a persistent fact or preference about the user to long-term memory."
                    )
                    .put(
                        "parameters",
                        JSONObject()
                            .put("type", "OBJECT")
                            .put(
                                "properties",
                                JSONObject()
                                    .put(
                                        "fact",
                                        JSONObject()
                                            .put("type", "STRING")
                                            .put("description", "Short standalone fact to remember.")
                                    )
                                    .put(
                                        "category",
                                        JSONObject()
                                            .put("type", "STRING")
                                            .put(
                                                "description",
                                                "Category such as Preference, Work, Personal, Project, or General."
                                            )
                                    )
                            )
                            .put("required", JSONArray().put("fact"))
                    )
            )
            .put(
                JSONObject()
                    .put("name", "forget_memory")
                    .put("description", "Remove memories matching a keyword or phrase.")
                    .put(
                        "parameters",
                        JSONObject()
                            .put("type", "OBJECT")
                            .put(
                                "properties",
                                JSONObject().put(
                                    "query",
                                    JSONObject()
                                        .put("type", "STRING")
                                        .put("description", "Keyword or topic to forget.")
                                )
                            )
                            .put("required", JSONArray().put("query"))
                    )
            )

        if (settings.pcBridgeEnabled && settings.pcBridgeUrl.isNotBlank()) {
            functionDeclarations
                .put(
                    JSONObject()
                        .put("name", "control_pc")
                        .put(
                            "description",
                            "Execute a voice command on the user's Windows PC via the Amster PC Bridge (e.g., 'open vs code', 'set volume to 40', 'mute', 'take a screenshot', 'battery status', 'search youtube for lofi')."
                        )
                        .put(
                            "parameters",
                            JSONObject()
                                .put("type", "OBJECT")
                                .put(
                                    "properties",
                                    JSONObject().put(
                                        "command",
                                        JSONObject()
                                            .put("type", "STRING")
                                            .put("description", "Plain English PC command.")
                                    )
                                )
                                .put("required", JSONArray().put("command"))
                        )
                )
                .put(
                    JSONObject()
                        .put("name", "get_pc_status")
                        .put("description", "Check whether the user's Windows PC bridge is online.")
                        .put("parameters", JSONObject().put("type", "OBJECT").put("properties", JSONObject()))
                )
        }

        val setup = JSONObject()
            .put("model", normalizedModel)
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseModalities", JSONArray().put("AUDIO"))
                    .put(
                        "speechConfig",
                        JSONObject().put(
                            "voiceConfig",
                            JSONObject().put(
                                "prebuiltVoiceConfig",
                                JSONObject().put("voiceName", settings.voiceName)
                            )
                        )
                    )
            )
            .put("inputAudioTranscription", JSONObject())
            .put("outputAudioTranscription", JSONObject())
            .put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", instructionText))
                )
            )
            .put(
                "tools",
                JSONArray().put(
                    JSONObject().put("functionDeclarations", functionDeclarations)
                )
            )

        return JSONObject().put("setup", setup)
    }
}
