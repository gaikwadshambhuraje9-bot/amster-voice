package com.amster.voice

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.amster.voice.audio.AudioStreamEngine
import com.amster.voice.camera.ImageEncoder
import com.amster.voice.data.AppSettings
import com.amster.voice.data.ChatMessage
import com.amster.voice.data.Conversation
import com.amster.voice.data.HistoryAndMemoryStore
import com.amster.voice.data.LivePhase
import com.amster.voice.data.LiveUiState
import com.amster.voice.data.MemoryItem
import com.amster.voice.data.MessageRole
import com.amster.voice.data.SettingsStore
import com.amster.voice.network.GeminiLiveClient
import com.amster.voice.network.GeminiLiveListener
import com.amster.voice.network.PcBridgeClient
import com.amster.voice.network.ToolFunctionCall
import com.amster.voice.system.PhoneActionExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

class AssistantViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsStore = SettingsStore(application)
    private val store = HistoryAndMemoryStore(application)
    private val pcBridge = PcBridgeClient()
    private val phoneActions = PhoneActionExecutor(application)

    val settings: StateFlow<AppSettings> = settingsStore.settings
    val conversations: StateFlow<List<Conversation>> = store.conversations
    val memories: StateFlow<List<MemoryItem>> = store.memories

    private val _uiState = MutableStateFlow(LiveUiState())
    val uiState: StateFlow<LiveUiState> = _uiState.asStateFlow()

    private val _activeConversation = MutableStateFlow(Conversation())
    val activeConversation: StateFlow<Conversation> = _activeConversation.asStateFlow()

    private val transcriptLock = Any()
    private val userTranscriptBuffer = StringBuilder()
    private val assistantTranscriptBuffer = StringBuilder()
    private var lastCameraFrameSentAt = 0L
    private var pendingTextAfterConnect: Pair<String, ByteArray?>? = null

    private val audioEngine = AudioStreamEngine(
        context = application,
        scope = viewModelScope,
        onMicChunk = { bytes, len -> liveClient.sendPcmAudio(bytes, len) },
        onInputLevel = { lvl ->
            _uiState.update { state ->
                state.copy(inputLevel = state.inputLevel * 0.45f + lvl * 0.55f)
            }
        },
        onOutputLevel = { lvl ->
            _uiState.update { state ->
                state.copy(outputLevel = state.outputLevel * 0.35f + lvl * 0.65f)
            }
        }
    )

    private val liveClient = GeminiLiveClient(object : GeminiLiveListener {
        override fun onSetupComplete() {
            viewModelScope.launch(Dispatchers.Main) {
                audioEngine.start()
                audioEngine.setMuted(_uiState.value.isMuted)
                _uiState.update {
                    it.copy(
                        phase = LivePhase.LISTENING,
                        statusHint = "Listening… speak naturally",
                        errorMessage = null
                    )
                }
                pendingTextAfterConnect?.let { (txt, img) ->
                    pendingTextAfterConnect = null
                    liveClient.sendTextTurn(txt, img)
                    _uiState.update { it.copy(phase = LivePhase.THINKING, statusHint = "Thinking…") }
                }
            }
        }

        override fun onAudioChunk(pcm24k: ByteArray) {
            if (_uiState.value.phase != LivePhase.SPEAKING) {
                _uiState.update {
                    it.copy(
                        phase = LivePhase.SPEAKING,
                        statusHint = "${settings.value.assistantName} is speaking · interrupt anytime"
                    )
                }
            }
            audioEngine.playPcm24k(pcm24k)
        }

        override fun onInputTranscript(text: String) {
            val snapshot = synchronized(transcriptLock) {
                userTranscriptBuffer.append(text)
                userTranscriptBuffer.toString().trim()
            }
            _uiState.update {
                it.copy(
                    userCaption = snapshot,
                    phase = if (it.phase == LivePhase.SPEAKING) it.phase else LivePhase.THINKING
                )
            }
        }

        override fun onOutputTranscript(text: String) {
            val snapshot = synchronized(transcriptLock) {
                assistantTranscriptBuffer.append(text)
                assistantTranscriptBuffer.toString().trim()
            }
            _uiState.update { it.copy(assistantCaption = snapshot) }
        }

        override fun onModelText(text: String) {
            val snapshot = synchronized(transcriptLock) {
                if (assistantTranscriptBuffer.isEmpty()) {
                    assistantTranscriptBuffer.append(text)
                    assistantTranscriptBuffer.toString().trim()
                } else null
            }
            if (snapshot != null) {
                _uiState.update { it.copy(assistantCaption = snapshot) }
            }
        }

        override fun onInterrupted() {
            audioEngine.flushPlayback()
            commitTurnBuffers()
            _uiState.update {
                it.copy(
                    phase = LivePhase.LISTENING,
                    statusHint = "Listening…",
                    outputLevel = 0f
                )
            }
        }

        override fun onTurnComplete() {
            commitTurnBuffers()
            _uiState.update {
                it.copy(
                    phase = if (it.isMuted) LivePhase.LISTENING else LivePhase.LISTENING,
                    statusHint = if (it.isMuted) "Muted · tap mic or type below" else "Listening…",
                    outputLevel = 0f,
                    activeToolLabel = null
                )
            }
        }

        override fun onToolCalls(calls: List<ToolFunctionCall>) {
            handleToolCalls(calls)
        }

        override fun onGoAway(timeLeft: String) {
            _uiState.update { it.copy(statusHint = "Session refreshing soon ($timeLeft)") }
        }

        override fun onDisconnected(reason: String, isError: Boolean) {
            audioEngine.stop()
            commitTurnBuffers()
            _uiState.update {
                it.copy(
                    phase = if (isError) LivePhase.ERROR else LivePhase.DISCONNECTED,
                    statusHint = if (isError) "Connection issue" else "Tap the orb to start talking",
                    errorMessage = if (isError) reason else null,
                    activeToolLabel = null,
                    outputLevel = 0f,
                    inputLevel = 0f
                )
            }
        }
    })

    init {
        if (settings.value.pcBridgeEnabled && settings.value.pcBridgeUrl.isNotBlank()) {
            testPcBridge(silent = true)
        }
    }

    fun toggleSession() {
        val phase = _uiState.value.phase
        if (phase == LivePhase.DISCONNECTED || phase == LivePhase.ERROR) {
            startSession()
        } else {
            endSession()
        }
    }

    fun startSession(initialText: String? = null, initialImage: ByteArray? = null) {
        val cfg = settings.value
        if (cfg.apiKey.isBlank()) {
            _uiState.update {
                it.copy(
                    phase = LivePhase.ERROR,
                    statusHint = "API key needed",
                    errorMessage = "Add your Google AI Studio Gemini API key in Settings first."
                )
            }
            return
        }

        pendingTextAfterConnect = initialText?.let { it to initialImage }
        _uiState.update {
            it.copy(
                phase = LivePhase.CONNECTING,
                statusHint = "Connecting to ${cfg.assistantName}…",
                errorMessage = null,
                userCaption = initialText ?: "",
                assistantCaption = ""
            )
        }

        liveClient.connect(
            settings = cfg,
            memories = memories.value,
            recentContext = _activeConversation.value.messages
        )
    }

    fun endSession() {
        pendingTextAfterConnect = null
        liveClient.disconnect()
        audioEngine.stop()
        commitTurnBuffers()
        _uiState.update {
            it.copy(
                phase = LivePhase.DISCONNECTED,
                isCameraOpen = false,
                statusHint = "Tap the orb to start talking",
                activeToolLabel = null,
                inputLevel = 0f,
                outputLevel = 0f
            )
        }
    }

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        audioEngine.setMuted(next)
        _uiState.update {
            it.copy(
                isMuted = next,
                statusHint = if (next && it.phase == LivePhase.LISTENING) {
                    "Muted · tap mic to unmute"
                } else if (it.phase == LivePhase.LISTENING) {
                    "Listening…"
                } else {
                    it.statusHint
                }
            )
        }
    }

    fun setCameraOpen(open: Boolean) {
        _uiState.update { it.copy(isCameraOpen = open) }
    }

    fun onCameraFrame(jpegBytes: ByteArray) {
        if (!liveClient.isReady || !_uiState.value.isCameraOpen) return
        val now = System.currentTimeMillis()
        val interval = settings.value.cameraFpsIntervalMs
        if (now - lastCameraFrameSentAt < interval) return
        lastCameraFrameSentAt = now
        liveClient.sendImageFrame(jpegBytes)
    }

    fun attachPhotoFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val jpeg = ImageEncoder.uriToJpeg(getApplication(), uri) ?: return@launch
            _uiState.update { it.copy(attachedImagePreview = jpeg) }
            // Also stream the frame immediately if a live voice session is active so user can just ask about it!
            if (liveClient.isReady) {
                liveClient.sendImageFrame(jpeg)
                _uiState.update { it.copy(statusHint = "Photo shared · ask me about it!") }
            }
        }
    }

    fun clearAttachedPhoto() {
        _uiState.update { it.copy(attachedImagePreview = null) }
    }

    fun sendTextMessage(rawText: String) {
        val text = rawText.trim()
        val image = _uiState.value.attachedImagePreview
        if (text.isEmpty() && image == null) return

        val prompt = text.ifEmpty { "What do you see in this image?" }
        appendMessage(MessageRole.USER, prompt, hasImage = image != null)
        _uiState.update {
            it.copy(
                userCaption = prompt,
                assistantCaption = "",
                attachedImagePreview = null
            )
        }

        if (liveClient.isReady) {
            audioEngine.flushPlayback()
            liveClient.sendTextTurn(prompt, image)
            _uiState.update { it.copy(phase = LivePhase.THINKING, statusHint = "Thinking…") }
        } else {
            startSession(initialText = prompt, initialImage = image)
        }
    }

    private fun handleToolCalls(calls: List<ToolFunctionCall>) {
        viewModelScope.launch(Dispatchers.IO) {
            val responses = mutableListOf<Pair<String, JSONObject>>()
            val cfg = settings.value

            for (call in calls) {
                val resultJson = when (call.name) {
                    "save_memory" -> {
                        val fact = call.args.optString("fact").trim()
                        val cat = call.args.optString("category", "General").trim()
                        if (fact.isNotEmpty()) {
                            store.addMemory(fact, cat)
                            showTransientTool("Saved memory: ${fact.take(36)}")
                            appendMessage(MessageRole.TOOL, "Remembered: $fact")
                            JSONObject().put("_name", call.name).put("status", "saved").put("fact", fact)
                        } else {
                            JSONObject().put("_name", call.name).put("status", "error").put("message", "Empty fact")
                        }
                    }

                    "forget_memory" -> {
                        val q = call.args.optString("query").trim()
                        val removed = store.removeMemoryMatching(q)
                        showTransientTool("Removed $removed memor${if (removed == 1) "y" else "ies"}")
                        JSONObject()
                            .put("_name", call.name)
                            .put("status", "ok")
                            .put("removed_count", removed)
                    }

                    "control_pc" -> {
                        val cmd = call.args.optString("command").trim()
                        showTransientTool("PC: $cmd")
                        val res = pcBridge.executeCommand(cfg.pcBridgeUrl, cfg.pcBridgeToken, cmd)
                        appendMessage(MessageRole.TOOL, "PC [$cmd] → ${res.message}")
                        JSONObject()
                            .put("_name", call.name)
                            .put("ok", res.ok)
                            .put("message", res.message)
                            .put("action", res.action)
                            .put("needs_confirm", res.needsConfirm)
                    }

                    "get_pc_status" -> {
                        showTransientTool("Checking PC bridge…")
                        val res = pcBridge.healthCheck(cfg.pcBridgeUrl, cfg.pcBridgeToken)
                        _uiState.update { it.copy(pcBridgeStatus = res.message) }
                        JSONObject()
                            .put("_name", call.name)
                            .put("online", res.ok)
                            .put("message", res.message)
                    }

                    // --- Safe, privacy-respecting Android phone actions ---
                    "open_app" -> {
                        val name = call.args.optString("app_name")
                        showTransientTool("Opening $name…")
                        phoneActions.openApp(name).put("_name", call.name)
                    }
                    "set_alarm" -> {
                        val h = call.args.optInt("hour", 7)
                        val m = call.args.optInt("minute", 0)
                        val lbl = call.args.optString("label")
                        showTransientTool("Setting alarm…")
                        phoneActions.setAlarm(h, m, lbl).put("_name", call.name)
                    }
                    "set_timer" -> {
                        val secs = call.args.optInt("seconds", 60)
                        val lbl = call.args.optString("label")
                        showTransientTool("Starting timer…")
                        phoneActions.setTimer(secs, lbl).put("_name", call.name)
                    }
                    "toggle_flashlight" -> {
                        val on = call.args.optBoolean("enabled", true)
                        showTransientTool(if (on) "Flashlight ON" else "Flashlight OFF")
                        phoneActions.toggleFlashlight(on).put("_name", call.name)
                    }
                    "adjust_volume" -> {
                        val lvl = if (call.args.has("level_percent")) call.args.optInt("level_percent") else null
                        val delta = if (call.args.has("delta_percent")) call.args.optInt("delta_percent") else null
                        val stream = call.args.optString("stream", "media")
                        showTransientTool("Adjusting $stream volume…")
                        phoneActions.adjustVolume(lvl, delta, stream).put("_name", call.name)
                    }
                    "media_control" -> {
                        val act = call.args.optString("action")
                        showTransientTool("Media: $act")
                        phoneActions.mediaControl(act).put("_name", call.name)
                    }
                    "play_media" -> {
                        val q = call.args.optString("query")
                        showTransientTool("Playing: ${q.take(28)}")
                        phoneActions.playMedia(q).put("_name", call.name)
                    }
                    "open_url_or_search" -> {
                        val q = call.args.optString("query")
                        val target = call.args.optString("target", "google")
                        showTransientTool("Opening $target…")
                        phoneActions.openUrlOrSearch(q, target).put("_name", call.name)
                    }
                    "dial_number" -> {
                        val num = call.args.optString("phone_number")
                        showTransientTool("Opening dialer…")
                        phoneActions.dialNumber(num).put("_name", call.name)
                    }
                    "draft_message" -> {
                        val num = call.args.optString("phone_number")
                        val body = call.args.optString("text")
                        showTransientTool("Drafting message…")
                        phoneActions.draftMessage(num, body).put("_name", call.name)
                    }
                    "draft_email" -> {
                        val to = call.args.optString("to")
                        val subj = call.args.optString("subject")
                        val body = call.args.optString("body")
                        showTransientTool("Drafting email…")
                        phoneActions.draftEmail(to, subj, body).put("_name", call.name)
                    }
                    "create_calendar_event" -> {
                        val title = call.args.optString("title")
                        val dur = call.args.optInt("duration_minutes", 60)
                        val notes = call.args.optString("notes")
                        showTransientTool("Creating calendar draft…")
                        phoneActions.createCalendarEvent(title, null, dur, notes).put("_name", call.name)
                    }
                    "open_settings" -> {
                        val panel = call.args.optString("panel", "general")
                        showTransientTool("Opening $panel settings…")
                        phoneActions.openSettings(panel).put("_name", call.name)
                    }
                    "share_text" -> {
                        val text = call.args.optString("text")
                        showTransientTool("Opening share sheet…")
                        phoneActions.shareText(text).put("_name", call.name)
                    }
                    "get_device_status" -> {
                        showTransientTool("Reading device status…")
                        phoneActions.getDeviceStatus().put("_name", call.name)
                    }

                    else -> JSONObject()
                        .put("_name", call.name)
                        .put("ok", false)
                        .put("message", "Unknown tool: ${call.name}")
                }
                responses.add(call.id to resultJson)
            }
            liveClient.sendToolResponse(responses)
        }
    }

    private fun showTransientTool(label: String) {
        _uiState.update { it.copy(activeToolLabel = label) }
        viewModelScope.launch {
            delay(3200)
            _uiState.update {
                if (it.activeToolLabel == label) it.copy(activeToolLabel = null) else it
            }
        }
    }

    private fun commitTurnBuffers() {
        val (u, a) = synchronized(transcriptLock) {
            val userText = userTranscriptBuffer.toString().trim()
            val assistantText = assistantTranscriptBuffer.toString().trim()
            userTranscriptBuffer.clear()
            assistantTranscriptBuffer.clear()
            userText to assistantText
        }

        if (u.isNotEmpty()) {
            // Avoid duplicating a typed message already appended by sendTextMessage()
            val lastUser = _activeConversation.value.messages.lastOrNull { it.role == MessageRole.USER }
            if (lastUser == null || !lastUser.text.equals(u, ignoreCase = true)) {
                appendMessage(MessageRole.USER, u)
            }
        }
        if (a.isNotEmpty()) {
            appendMessage(MessageRole.ASSISTANT, a)
        }
    }

    private fun appendMessage(role: MessageRole, text: String, hasImage: Boolean = false) {
        val msg = ChatMessage(role = role, text = text, hasImage = hasImage)
        val updated = _activeConversation.value.copy(
            messages = _activeConversation.value.messages + msg,
            updatedAt = System.currentTimeMillis()
        )
        _activeConversation.value = updated
        if (settings.value.sendTranscriptsToHistory && role != MessageRole.SYSTEM) {
            viewModelScope.launch { store.upsertConversation(updated) }
        }
    }

    fun startNewConversation() {
        if (_uiState.value.phase != LivePhase.DISCONNECTED) {
            endSession()
        }
        synchronized(transcriptLock) {
            userTranscriptBuffer.clear()
            assistantTranscriptBuffer.clear()
        }
        _activeConversation.value = Conversation()
        _uiState.update {
            it.copy(userCaption = "", assistantCaption = "", errorMessage = null)
        }
    }

    fun openConversation(conv: Conversation) {
        if (_uiState.value.phase != LivePhase.DISCONNECTED) {
            endSession()
        }
        _activeConversation.value = conv
        _uiState.update {
            it.copy(
                userCaption = conv.messages.lastOrNull { m -> m.role == MessageRole.USER }?.text.orEmpty(),
                assistantCaption = conv.messages.lastOrNull { m -> m.role == MessageRole.ASSISTANT }?.text.orEmpty(),
                errorMessage = null
            )
        }
    }

    fun deleteConversation(id: String) {
        viewModelScope.launch {
            store.deleteConversation(id)
            if (_activeConversation.value.id == id) {
                _activeConversation.value = Conversation()
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            store.clearAllConversations()
            _activeConversation.value = Conversation()
        }
    }

    fun addManualMemory(fact: String, category: String = "Personal") {
        if (fact.isBlank()) return
        viewModelScope.launch { store.addMemory(fact, category) }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch { store.removeMemoryById(id) }
    }

    fun clearMemories() {
        viewModelScope.launch { store.clearAllMemories() }
    }

    fun saveSettings(newSettings: AppSettings) {
        settingsStore.save(newSettings)
        if (newSettings.pcBridgeEnabled && newSettings.pcBridgeUrl.isNotBlank()) {
            testPcBridge(silent = false)
        } else {
            _uiState.update { it.copy(pcBridgeStatus = "Disabled") }
        }
    }

    fun testPcBridge(silent: Boolean = false, overrideUrl: String? = null, overrideToken: String? = null) {
        val cfg = settings.value
        val url = overrideUrl ?: cfg.pcBridgeUrl
        val token = overrideToken ?: cfg.pcBridgeToken
        if (!silent) _uiState.update { it.copy(pcBridgeStatus = "Testing…") }
        viewModelScope.launch {
            val res = pcBridge.healthCheck(url, token)
            _uiState.update { it.copy(pcBridgeStatus = res.message) }
        }
    }

    override fun onCleared() {
        liveClient.disconnect()
        audioEngine.stop()
        super.onCleared()
    }
}
