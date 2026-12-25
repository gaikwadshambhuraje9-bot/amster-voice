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
    fun onGroundingSources(sources: List<com.amster.voice.data.WebSource>) {}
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

            sc.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks")?.let { chunks ->
                val sources = mutableListOf<com.amster.voice.data.WebSource>()
                for (i in 0 until chunks.length()) {
                    val web = chunks.getJSONObject(i).optJSONObject("web") ?: continue
                    val uri = web.optString("uri").trim()
                    val title = web.optString("title").trim().ifEmpty { uri }
                    if (uri.isNotEmpty()) {
                        sources.add(com.amster.voice.data.WebSource(title = title, uri = uri))
                    }
                }
                if (sources.isNotEmpty()) listener.onGroundingSources(sources)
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
            if (settings.phoneActionsEnabled) {
                appendLine("You can control this Android phone via safe, privacy-respecting tools: open_app, set_alarm, set_timer, show_alarms, show_timers, open_camera, toggle_flashlight, set_brightness, set_ringer_mode, set_dnd, adjust_volume, media_control, play_media, open_url_or_search, dial_number, draft_message, draft_email, create_calendar_event, open_settings, share_text, get_current_location, and get_device_status.")
                appendLine("Privacy rule: you do NOT read private messages, call logs, contacts, notifications, emails, or gallery files. For calls, texts, emails, and calendar events you open pre-filled drafts for the user to confirm and send themselves.")
            }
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

        if (settings.phoneActionsEnabled) {
            addPhoneFunctionDeclarations(functionDeclarations)
        }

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

        val toolsArray = JSONArray()
        if (settings.webSearchEnabled) {
            toolsArray.put(JSONObject().put("googleSearch", JSONObject()))
        }
        toolsArray.put(JSONObject().put("functionDeclarations", functionDeclarations))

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
            .put("tools", toolsArray)

        return JSONObject().put("setup", setup)
    }

    private fun fnDecl(
        name: String,
        description: String,
        properties: JSONObject = JSONObject(),
        required: List<String> = emptyList()
    ): JSONObject {
        val params = JSONObject()
            .put("type", "OBJECT")
            .put("properties", properties)
        if (required.isNotEmpty()) {
            params.put("required", JSONArray(required))
        }
        return JSONObject()
            .put("name", name)
            .put("description", description)
            .put("parameters", params)
    }

    private fun strProp(desc: String) = JSONObject().put("type", "STRING").put("description", desc)
    private fun intProp(desc: String) = JSONObject().put("type", "INTEGER").put("description", desc)
    private fun boolProp(desc: String) = JSONObject().put("type", "BOOLEAN").put("description", desc)

    private fun addPhoneFunctionDeclarations(arr: JSONArray) {
        arr.put(
            fnDecl(
                "open_app",
                "Open an installed app on this Android phone by name (e.g. YouTube, Spotify, Maps, Camera, WhatsApp, Chrome, Settings).",
                JSONObject().put("app_name", strProp("Display name of the app to launch.")),
                listOf("app_name")
            )
        )
        arr.put(
            fnDecl(
                "set_alarm",
                "Set an alarm using the phone's Clock app.",
                JSONObject()
                    .put("hour", intProp("Hour in 24-hour format (0-23)."))
                    .put("minute", intProp("Minute (0-59)."))
                    .put("label", strProp("Optional alarm label.")),
                listOf("hour", "minute")
            )
        )
        arr.put(
            fnDecl(
                "set_timer",
                "Start a countdown timer in the phone's Clock app.",
                JSONObject()
                    .put("seconds", intProp("Duration in seconds."))
                    .put("label", strProp("Optional timer label.")),
                listOf("seconds")
            )
        )
        arr.put(
            fnDecl(
                "toggle_flashlight",
                "Turn the phone's flashlight (torch) on or off.",
                JSONObject().put("enabled", boolProp("True to turn on, false to turn off.")),
                listOf("enabled")
            )
        )
        arr.put(
            fnDecl(
                "adjust_volume",
                "Set or change the phone's volume level.",
                JSONObject()
                    .put("level_percent", intProp("Target volume percentage (0-100)."))
                    .put("delta_percent", intProp("Optional relative change (e.g. 15 or -15)."))
                    .put("stream", strProp("One of: media, alarm, ring, call."))
            )
        )
        arr.put(
            fnDecl(
                "media_control",
                "Control currently playing music or video.",
                JSONObject().put("action", strProp("One of: play, pause, play_pause, next, previous, stop.")),
                listOf("action")
            )
        )
        arr.put(
            fnDecl(
                "play_media",
                "Search and play music, a song, artist, or video.",
                JSONObject().put("query", strProp("Song, artist, playlist, or video name.")),
                listOf("query")
            )
        )
        arr.put(
            fnDecl(
                "open_url_or_search",
                "Open a website URL or search Google, YouTube, Wikipedia, or Maps / navigate to a place.",
                JSONObject()
                    .put("query", strProp("URL, search phrase, or destination."))
                    .put("target", strProp("One of: google, youtube, maps, navigate, wikipedia, url.")),
                listOf("query")
            )
        )
        arr.put(
            fnDecl(
                "dial_number",
                "Open the phone dialer pre-filled with a number (user taps Call to confirm; never places calls silently).",
                JSONObject().put("phone_number", strProp("Phone number to dial.")),
                listOf("phone_number")
            )
        )
        arr.put(
            fnDecl(
                "draft_message",
                "Open the SMS app with a pre-filled draft message for the user to review and send.",
                JSONObject()
                    .put("phone_number", strProp("Optional recipient phone number."))
                    .put("text", strProp("Message text to draft.")),
                listOf("text")
            )
        )
        arr.put(
            fnDecl(
                "draft_email",
                "Open the user's email app with a pre-filled draft to review and send.",
                JSONObject()
                    .put("to", strProp("Optional recipient email."))
                    .put("subject", strProp("Email subject."))
                    .put("body", strProp("Email body.")),
                listOf("subject")
            )
        )
        arr.put(
            fnDecl(
                "create_calendar_event",
                "Open the Calendar app pre-filled with a new event for the user to save.",
                JSONObject()
                    .put("title", strProp("Event title."))
                    .put("duration_minutes", intProp("Duration in minutes (default 60)."))
                    .put("notes", strProp("Optional event description.")),
                listOf("title")
            )
        )
        arr.put(
            fnDecl(
                "open_settings",
                "Open any Android phone settings screen or floating quick-settings panel.",
                JSONObject().put("panel", strProp("One of: wifi, internet, mobile_data, volume, bluetooth, hotspot, airplane, nfc, display, brightness, dark_mode, sound, dnd, battery, battery_saver, location, storage, apps, notifications, privacy, security, accessibility, language, date, cast, vpn, developer, assistant, about, general.")),
                listOf("panel")
            )
        )
        arr.put(fnDecl("show_alarms", "Open the Clock app's alarms screen."))
        arr.put(fnDecl("show_timers", "Open the Clock app's timers screen."))
        arr.put(fnDecl("open_camera", "Launch the phone's Camera app."))
        arr.put(
            fnDecl(
                "set_brightness",
                "Adjust the phone's screen brightness or toggle adaptive brightness.",
                JSONObject()
                    .put("level_percent", intProp("Target brightness percentage (2-100)."))
                    .put("delta_percent", intProp("Relative change (e.g. 20 or -20)."))
                    .put("auto_mode", boolProp("Set adaptive/auto brightness on or off."))
            )
        )
        arr.put(
            fnDecl(
                "set_ringer_mode",
                "Set phone ringer mode to normal, vibrate, or silent.",
                JSONObject().put("mode", strProp("One of: normal, vibrate, silent.")),
                listOf("mode")
            )
        )
        arr.put(
            fnDecl(
                "set_dnd",
                "Turn Do Not Disturb mode on or off.",
                JSONObject().put("enabled", boolProp("True to enable DND, false to disable.")),
                listOf("enabled")
            )
        )
        arr.put(
            fnDecl(
                "get_current_location",
                "Get the user's current approximate/GPS location (city/area name and coordinates) for local weather, distance checks, or nearby questions."
            )
        )
        arr.put(
            fnDecl(
                "share_text",
                "Open the Android share sheet with text so the user can save a note or send it anywhere.",
                JSONObject().put("text", strProp("Text to share or save.")),
                listOf("text")
            )
        )
        arr.put(
            fnDecl(
                "get_device_status",
                "Get non-private phone status: battery percentage, charging state, Wi-Fi/mobile network type, volume, local time, and Android version."
            )
        )
    }
}
