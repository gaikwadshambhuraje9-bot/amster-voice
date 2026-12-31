package com.amster.voice

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.amster.voice.audio.AudioStreamEngine
import com.amster.voice.audio.LocalSpeechEngine
import com.amster.voice.audio.WakeWordListener
import com.amster.voice.camera.ImageEncoder
import com.amster.voice.data.AppSettings
import com.amster.voice.data.AttachedFile
import com.amster.voice.data.AttachmentHelper
import com.amster.voice.data.ChatMessage
import com.amster.voice.data.Conversation
import com.amster.voice.data.HistoryAndMemoryStore
import com.amster.voice.data.LivePhase
import com.amster.voice.data.LiveUiState
import com.amster.voice.data.MemoryItem
import com.amster.voice.data.MessageRole
import com.amster.voice.data.SettingsStore
import com.amster.voice.data.WebSource
import com.amster.voice.network.GeminiLiveClient
import com.amster.voice.network.GeminiLiveListener
import com.amster.voice.network.GeminiSearchClient
import com.amster.voice.network.PcBridgeClient
import com.amster.voice.network.ToolFunctionCall
import com.amster.voice.network.ZeroKeyAssistantEngine
import com.amster.voice.system.LocationHelper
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
    private val searchClient = GeminiSearchClient()
    private val phoneActions = PhoneActionExecutor(application)
    private val locationHelper = LocationHelper(application)
    private val zeroKeyEngine = ZeroKeyAssistantEngine(phoneActions, locationHelper)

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
    private val liveSourcesBuffer = mutableListOf<WebSource>()
    private var lastCameraFrameSentAt = 0L
    private var pendingTextAfterConnect: Pair<String, ByteArray?>? = null
    private var isInForeground = true
    private var hasMicPermission = false
    private var endVoiceAfterSpeech = false

    private val wakeListener = WakeWordListener(
        context = application,
        onWakeDetected = { trailing ->
            vibratePulse()
            viewModelScope.launch(Dispatchers.Main) {
                val prompt = trailing.trim().ifEmpty { null }
                startLiveSession(initialText = prompt)
            }
        },
        onActiveChanged = { listening ->
            _uiState.update {
                it.copy(
                    isWakeListening = listening,
                    statusHint = if (it.phase == LivePhase.DISCONNECTED) {
                        if (listening) "Listening for \"Hey Amshu\"…" else "Standby · tap Live or mic"
                    } else {
                        it.statusHint
                    }
                )
            }
        },
        onStatusMessage = { msg ->
            _uiState.update { it.copy(wakeStatusText = msg) }
        }
    )

    private val localSpeech: LocalSpeechEngine = LocalSpeechEngine(
        context = application,
        onPartialText = { partial ->
            if (_uiState.value.isDictating) {
                _uiState.update { it.copy(userCaption = partial) }
            } else {
                _uiState.update { it.copy(userCaption = partial, phase = LivePhase.LISTENING) }
            }
        },
        onFinalText = { spoken ->
            if (_uiState.value.isDictating) {
                _uiState.update { it.copy(isDictating = false, inputLevel = 0f) }
                sendTextMessage(spoken)
                syncWakeWordState()
            } else {
                handleZeroKeyQuery(spoken, speakReply = true)
            }
        },
        onLevel = { lvl ->
            _uiState.update { it.copy(inputLevel = it.inputLevel * 0.4f + lvl * 0.6f) }
        },
        onSpeakingChanged = { speaking ->
            val shouldContinueVoice = !speaking &&
                settings.value.apiKey.isBlank() &&
                _uiState.value.isLiveOverlayOpen &&
                !_uiState.value.isMuted &&
                !_uiState.value.isDictating &&
                !endVoiceAfterSpeech

            if (endVoiceAfterSpeech && !speaking) {
                endVoiceAfterSpeech = false
                endLiveSession()
                return@LocalSpeechEngine
            }

            _uiState.update {
                if (settings.value.apiKey.isNotBlank() || it.isDictating) {
                    if (!speaking) it.copy(speakingMessageId = null) else it
                } else {
                    it.copy(
                        phase = if (speaking) LivePhase.SPEAKING else if (shouldContinueVoice) LivePhase.LISTENING else LivePhase.DISCONNECTED,
                        outputLevel = if (speaking) 0.6f else 0f,
                        speakingMessageId = if (!speaking) null else it.speakingMessageId,
                        statusHint = when {
                            speaking -> "Speaking…"
                            shouldContinueVoice -> "Listening…"
                            else -> "Tap to talk"
                        }
                    )
                }
            }
            if (shouldContinueVoice) {
                // Continuous hands-free conversation loop just like a real assistant!
                viewModelScope.launch {
                    delay(360)
                    if (_uiState.value.isLiveOverlayOpen && _uiState.value.phase == LivePhase.LISTENING) {
                        localSpeech.startListeningOnce()
                    }
                }
            } else if (!speaking && settings.value.apiKey.isBlank()) {
                syncWakeWordState()
            }
        },
        onError = { msg ->
            _uiState.update {
                it.copy(
                    isDictating = false,
                    phase = if (it.isDictating) it.phase else LivePhase.DISCONNECTED,
                    inputLevel = 0f,
                    statusHint = if (msg.isNotBlank()) msg else "Tap the orb to talk again"
                )
            }
            syncWakeWordState()
        }
    )

    private val audioEngine: AudioStreamEngine = AudioStreamEngine(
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

    private val liveClient: GeminiLiveClient = GeminiLiveClient(object : GeminiLiveListener {
        override fun onSetupComplete() {
            viewModelScope.launch(Dispatchers.Main) {
                wakeListener.stop()
                audioEngine.start()
                audioEngine.setMuted(_uiState.value.isMuted)
                _uiState.update {
                    it.copy(
                        phase = LivePhase.LISTENING,
                        statusHint = "Listening…",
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

        override fun onGroundingSources(sources: List<WebSource>) {
            synchronized(transcriptLock) {
                val existing = liveSourcesBuffer.map { it.uri }.toSet()
                sources.forEach { if (it.uri !in existing) liveSourcesBuffer.add(it) }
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
                    phase = LivePhase.LISTENING,
                    statusHint = if (it.isMuted) "Muted · tap mic to unmute" else "Listening…",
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
                    isLiveOverlayOpen = isError && it.isLiveOverlayOpen,
                    statusHint = if (isError) "Connection issue" else "Standby",
                    errorMessage = if (isError) reason else null,
                    activeToolLabel = null,
                    outputLevel = 0f,
                    inputLevel = 0f
                )
            }
            syncWakeWordState()
        }
    })

    init {
        wakeListener.setWakePhrases(settings.value.wakePhrases)
        if (settings.value.pcBridgeEnabled && settings.value.pcBridgeUrl.isNotBlank()) {
            testPcBridge(silent = true)
        }
    }

    fun updateMicPermission(granted: Boolean) {
        hasMicPermission = granted
        syncWakeWordState()
    }

    fun onForegroundChanged(inForeground: Boolean) {
        isInForeground = inForeground
        if (!inForeground) {
            // Pause wake-word standby in background for privacy & battery
            wakeListener.stop()
        } else {
            syncWakeWordState()
        }
    }

    fun toggleWakeWord() {
        val next = !settings.value.wakeWordEnabled
        settingsStore.update { it.copy(wakeWordEnabled = next) }
        syncWakeWordState()
    }

    private fun syncWakeWordState() {
        val cfg = settings.value
        wakeListener.setWakePhrases(cfg.wakePhrases)
        val liveBusy = _uiState.value.phase != LivePhase.DISCONNECTED &&
            _uiState.value.phase != LivePhase.ERROR
        if (cfg.wakeWordEnabled && isInForeground && hasMicPermission && !liveBusy) {
            wakeListener.start()
        } else {
            wakeListener.stop()
        }
    }

    fun toggleLiveSession() {
        val phase = _uiState.value.phase
        if (phase == LivePhase.DISCONNECTED || phase == LivePhase.ERROR) {
            startLiveSession()
        } else {
            endLiveSession()
        }
    }

    fun startLiveSession(initialText: String? = null, initialImage: ByteArray? = null) {
        val cfg = settings.value
        wakeListener.stop()

        // Zero-Key Built-In Free Mode: works immediately with NO Gemini API key!
        if (cfg.apiKey.isBlank()) {
            _uiState.update {
                it.copy(
                    isLiveOverlayOpen = true,
                    errorMessage = null,
                    userCaption = initialText ?: "",
                    assistantCaption = ""
                )
            }
            if (!initialText.isNullOrBlank()) {
                handleZeroKeyQuery(initialText, speakReply = true)
            } else {
                _uiState.update {
                    it.copy(
                        phase = LivePhase.LISTENING,
                        statusHint = "Listening… speak naturally"
                    )
                }
                // Give Android's SpeechRecognizer 250ms to release the mic after wake detection
                viewModelScope.launch {
                    delay(250)
                    localSpeech.startListeningOnce()
                }
            }
            return
        }

        pendingTextAfterConnect = initialText?.let { it to initialImage }
        _uiState.update {
            it.copy(
                phase = LivePhase.CONNECTING,
                isLiveOverlayOpen = true,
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

    private fun handleZeroKeyQuery(
        rawText: String,
        speakReply: Boolean,
        attachedFile: AttachedFile? = null,
        hasImage: Boolean = false
    ) {
        val prompt = rawText.trim()
        if (prompt.isEmpty() && attachedFile == null && !hasImage) return

        // Graceful voice goodbye stops the continuous hands-free loop
        val lowStop = prompt.lowercase().trimEnd('.', '!', '?')
        if (speakReply && lowStop in setOf("bye", "goodbye", "stop", "stop listening", "that's all", "exit", "close voice")) {
            endVoiceAfterSpeech = true
            localSpeech.speak("Okay, talk soon.")
            return
        }
        val displayPrompt = buildString {
            if (attachedFile != null) append("📎 ${attachedFile.name}\n")
            if (hasImage) append("📷 Photo\n")
            append(prompt.ifEmpty { if (attachedFile != null) "Analyze this file" else "What's in this image?" })
        }.trim()
        appendMessage(MessageRole.USER, displayPrompt, hasImage = hasImage)
        _uiState.update {
            it.copy(
                userCaption = displayPrompt,
                assistantCaption = "",
                isSearching = !speakReply,
                phase = if (speakReply) LivePhase.THINKING else it.phase,
                statusHint = if (speakReply) "Thinking…" else it.statusHint
            )
        }
        viewModelScope.launch {
            val priorHistory = _activeConversation.value.messages.dropLast(1)
            val reply = zeroKeyEngine.respond(
                query = prompt,
                settings = settings.value,
                memories = memories.value,
                history = priorHistory,
                attachedFile = attachedFile,
                hasImage = hasImage
            )
            reply.saveMemoryFact?.let { store.addMemory(it, "Personal") }
            reply.forgetMemoryQuery?.let { store.removeMemoryMatching(it) }
            reply.toolLabel?.let { showTransientTool(it) }
            appendMessage(
                role = MessageRole.ASSISTANT,
                text = reply.text,
                sources = reply.sources,
                searchQueries = reply.searchQueries
            )
            _uiState.update {
                it.copy(
                    isSearching = false,
                    assistantCaption = reply.text,
                    errorMessage = null,
                    phase = if (speakReply) LivePhase.THINKING else LivePhase.DISCONNECTED
                )
            }
            if (speakReply) {
                localSpeech.speak(reply.text)
            }
        }
    }

    fun toggleSpeakMessage(messageId: String, text: String) {
        if (_uiState.value.speakingMessageId == messageId) {
            localSpeech.stopSpeaking()
            _uiState.update { it.copy(speakingMessageId = null) }
        } else {
            val clean = text.replace("**", "").replace("*", "")
            _uiState.update { it.copy(speakingMessageId = messageId) }
            localSpeech.speak(clean)
        }
    }

    fun endLiveSession() {
        endVoiceAfterSpeech = false
        pendingTextAfterConnect = null
        localSpeech.stopListening()
        localSpeech.stopSpeaking()
        liveClient.disconnect()
        audioEngine.stop()
        commitTurnBuffers()
        _uiState.update {
            it.copy(
                phase = LivePhase.DISCONNECTED,
                isLiveOverlayOpen = false,
                isCameraOpen = false,
                statusHint = "Standby",
                activeToolLabel = null,
                errorMessage = null,
                inputLevel = 0f,
                outputLevel = 0f
            )
        }
        syncWakeWordState()
    }

    fun minimizeLiveOverlay() {
        _uiState.update { it.copy(isLiveOverlayOpen = false) }
    }

    fun reopenLiveOverlay() {
        _uiState.update { it.copy(isLiveOverlayOpen = true) }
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

    fun toggleInlineDictation() {
        if (_uiState.value.isDictating) {
            localSpeech.stopListening()
            _uiState.update { it.copy(isDictating = false, inputLevel = 0f) }
            syncWakeWordState()
        } else {
            wakeListener.stop()
            _uiState.update { it.copy(isDictating = true, userCaption = "") }
            viewModelScope.launch {
                delay(180)
                localSpeech.startListeningOnce()
            }
        }
    }

    fun attachCameraBitmap(bitmap: Bitmap) {
        viewModelScope.launch(Dispatchers.IO) {
            val jpeg = AttachmentHelper.bitmapToJpeg(bitmap)
            _uiState.update { it.copy(attachedImagePreview = jpeg) }
            if (liveClient.isReady) {
                liveClient.sendImageFrame(jpeg)
                _uiState.update { it.copy(statusHint = "Camera photo shared · ask me about it!") }
            }
        }
    }

    fun attachFileFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val file = AttachmentHelper.readFile(getApplication(), uri) ?: return@launch
            _uiState.update { it.copy(attachedFile = file) }
        }
    }

    fun clearAttachedFile() {
        _uiState.update { it.copy(attachedFile = null) }
    }

    fun attachPhotoFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val jpeg = ImageEncoder.uriToJpeg(getApplication(), uri) ?: return@launch
            _uiState.update { it.copy(attachedImagePreview = jpeg) }
            if (liveClient.isReady) {
                liveClient.sendImageFrame(jpeg)
                _uiState.update { it.copy(statusHint = "Photo shared · ask me about it!") }
            }
        }
    }

    fun clearAttachedPhoto() {
        _uiState.update { it.copy(attachedImagePreview = null) }
    }

    /**
     * Gemini-style text & online search query.
     * - When in an active Live voice call, forwards directly to the live session.
     * - Otherwise uses Gemini REST API with real-time Google Search grounding and
     *   displays clickable source chips right below the answer!
     */
    fun sendTextMessage(rawText: String) {
        val text = rawText.trim()
        val image = _uiState.value.attachedImagePreview
        val file = _uiState.value.attachedFile
        if (text.isEmpty() && image == null && file == null) return

        val prompt = text.ifEmpty {
            when {
                file != null -> "Summarize and analyze ${file.name}."
                else -> "What do you see in this image?"
            }
        }
        val displayPrompt = buildString {
            if (file != null) append("📎 ${file.name}\n")
            if (image != null) append("📷 Photo\n")
            append(prompt)
        }.trim()

        val priorHistory = _activeConversation.value.messages
        _uiState.update {
            it.copy(
                userCaption = displayPrompt,
                assistantCaption = "",
                attachedImagePreview = null,
                attachedFile = null,
                errorMessage = null
            )
        }

        if (liveClient.isReady) {
            appendMessage(MessageRole.USER, displayPrompt, hasImage = image != null)
            audioEngine.flushPlayback()
            liveClient.sendTextTurn(prompt, image)
            _uiState.update { it.copy(phase = LivePhase.THINKING, statusHint = "Thinking…") }
            return
        }

        // Built-In Free Mode (no API key needed!)
        if (settings.value.apiKey.isBlank()) {
            handleZeroKeyQuery(
                rawText = prompt,
                speakReply = false,
                attachedFile = file,
                hasImage = image != null
            )
            return
        }

        appendMessage(MessageRole.USER, displayPrompt, hasImage = image != null)
        _uiState.update { it.copy(isSearching = true) }
        viewModelScope.launch {
            val res = searchClient.ask(
                settings = settings.value,
                memories = memories.value,
                history = priorHistory,
                prompt = prompt,
                attachedJpeg = image,
                attachedFile = file
            )
            _uiState.update {
                it.copy(
                    isSearching = false,
                    assistantCaption = res.text,
                    errorMessage = if (!res.ok) res.text else null
                )
            }
            if (res.ok) {
                appendMessage(
                    role = MessageRole.ASSISTANT,
                    text = res.text,
                    sources = res.sources,
                    searchQueries = res.searchQueries
                )
            }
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
                        showTransientTool("Searching $target…")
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
                    "show_alarms" -> {
                        showTransientTool("Opening Clock alarms…")
                        phoneActions.showAlarms().put("_name", call.name)
                    }
                    "show_timers" -> {
                        showTransientTool("Opening Clock timers…")
                        phoneActions.showTimers().put("_name", call.name)
                    }
                    "open_camera" -> {
                        showTransientTool("Opening Camera…")
                        phoneActions.openCamera().put("_name", call.name)
                    }
                    "set_brightness" -> {
                        val lvl = if (call.args.has("level_percent")) call.args.optInt("level_percent") else null
                        val delta = if (call.args.has("delta_percent")) call.args.optInt("delta_percent") else null
                        val auto = if (call.args.has("auto_mode")) call.args.optBoolean("auto_mode") else null
                        showTransientTool("Setting brightness…")
                        phoneActions.setBrightness(lvl, delta, auto).put("_name", call.name)
                    }
                    "set_ringer_mode" -> {
                        val mode = call.args.optString("mode", "normal")
                        showTransientTool("Ringer: $mode")
                        phoneActions.setRingerMode(mode).put("_name", call.name)
                    }
                    "set_dnd" -> {
                        val on = call.args.optBoolean("enabled", true)
                        showTransientTool(if (on) "DND ON" else "DND OFF")
                        phoneActions.setDoNotDisturb(on).put("_name", call.name)
                    }
                    "get_current_location" -> {
                        showTransientTool("Getting location…")
                        if (!locationHelper.hasLocationPermission()) {
                            JSONObject().put("_name", call.name)
                                .put("ok", false)
                                .put("message", "Location permission is not granted yet. Ask the user to allow Location in Android Settings.")
                        } else {
                            val loc = locationHelper.getCurrentLocation()
                            if (loc == null) {
                                JSONObject().put("_name", call.name)
                                    .put("ok", false)
                                    .put("message", "Could not get GPS/network location right now.")
                            } else {
                                JSONObject().put("_name", call.name)
                                    .put("ok", true)
                                    .put("latitude", loc.latitude)
                                    .put("longitude", loc.longitude)
                                    .put("place_name", loc.placeName ?: "Unknown")
                            }
                        }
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
        val (u, a, srcs) = synchronized(transcriptLock) {
            val userText = userTranscriptBuffer.toString().trim()
            val assistantText = assistantTranscriptBuffer.toString().trim()
            val sourcesCopy = liveSourcesBuffer.toList()
            userTranscriptBuffer.clear()
            assistantTranscriptBuffer.clear()
            liveSourcesBuffer.clear()
            Triple(userText, assistantText, sourcesCopy)
        }

        if (u.isNotEmpty()) {
            val lastUser = _activeConversation.value.messages.lastOrNull { it.role == MessageRole.USER }
            if (lastUser == null || !lastUser.text.equals(u, ignoreCase = true)) {
                appendMessage(MessageRole.USER, u)
            }
        }
        if (a.isNotEmpty()) {
            appendMessage(MessageRole.ASSISTANT, a, sources = srcs)
        }
    }

    private fun appendMessage(
        role: MessageRole,
        text: String,
        hasImage: Boolean = false,
        sources: List<WebSource> = emptyList(),
        searchQueries: List<String> = emptyList()
    ) {
        val msg = ChatMessage(
            role = role,
            text = text,
            hasImage = hasImage,
            sources = sources,
            searchQueries = searchQueries
        )
        val updated = _activeConversation.value.copy(
            messages = _activeConversation.value.messages + msg,
            updatedAt = System.currentTimeMillis()
        )
        _activeConversation.value = updated
        if (settings.value.sendTranscriptsToHistory && role != MessageRole.SYSTEM) {
            viewModelScope.launch { store.upsertConversation(updated) }
        }
    }

    private fun vibratePulse() {
        runCatching {
            val app = getApplication<Application>()
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (app.getSystemService(Application.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                app.getSystemService(Application.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(45L)
            }
        }
    }

    fun startNewConversation() {
        if (_uiState.value.phase != LivePhase.DISCONNECTED) {
            endLiveSession()
        }
        synchronized(transcriptLock) {
            userTranscriptBuffer.clear()
            assistantTranscriptBuffer.clear()
            liveSourcesBuffer.clear()
        }
        _activeConversation.value = Conversation()
        _uiState.update {
            it.copy(userCaption = "", assistantCaption = "", errorMessage = null)
        }
    }

    fun openConversation(conv: Conversation) {
        if (_uiState.value.phase != LivePhase.DISCONNECTED) {
            endLiveSession()
        }
        _activeConversation.value = conv
        _uiState.update {
            it.copy(
                userCaption = conv.messages.lastOrNull { m -> m.role == MessageRole.USER }?.text.orEmpty(),
                assistantCaption = conv.messages.lastOrNull { m -> m.role == MessageRole.ASSISTANT }?.text.orEmpty(),
                errorMessage = null,
                isLiveOverlayOpen = false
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
        wakeListener.setWakePhrases(newSettings.wakePhrases)
        syncWakeWordState()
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
        wakeListener.stop()
        localSpeech.shutdown()
        liveClient.disconnect()
        audioEngine.stop()
        super.onCleared()
    }
}
