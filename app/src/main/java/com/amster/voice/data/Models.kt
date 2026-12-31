package com.amster.voice.data

import java.util.UUID

enum class VoicePreset(val apiName: String, val label: String, val tone: String) {
    KORE("Kore", "Kore", "Firm & clear"),
    PUCK("Puck", "Puck", "Upbeat & lively"),
    CHARON("Charon", "Charon", "Deep & informative"),
    AOEDE("Aoede", "Aoede", "Warm & breezy"),
    FENRIR("Fenrir", "Fenrir", "Excitable & bold"),
    ZEPHYR("Zephyr", "Zephyr", "Bright & crisp"),
    ORUS("Orus", "Orus", "Grounded & steady"),
    LEDA("Leda", "Leda", "Youthful & friendly");

    companion object {
        fun fromApiName(name: String): VoicePreset =
            entries.firstOrNull { it.apiName.equals(name, ignoreCase = true) } ?: PUCK
    }
}

enum class ModelPreset(val modelId: String, val label: String, val note: String) {
    GEMINI_4_LIVE("gemini-4-live", "Gemini 4 Live", "Latest flagship voice & vision"),
    GEMINI_LIVE_1("gemini-live-1", "Gemini Live 1", "Stable production voice agent"),
    GEMINI_38_LIVE("gemini-3.8-live", "Gemini 3.8 Live", "Low-latency voice & vision"),
    GEMINI_25_FLASH_AUDIO(
        "gemini-2.5-flash-native-audio-preview-09-2025",
        "Gemini 2.5 Flash Audio",
        "Legacy native-audio preview"
    )
}

enum class ChatModelPreset(val modelId: String, val label: String) {
    GEMINI_25_FLASH("gemini-2.5-flash", "Gemini 2.5 Flash"),
    GEMINI_25_PRO("gemini-2.5-pro", "Gemini 2.5 Pro"),
    GEMINI_20_FLASH("gemini-2.0-flash", "Gemini 2.0 Flash")
}

data class AppSettings(
    val apiKey: String = "",
    val modelId: String = ModelPreset.GEMINI_4_LIVE.modelId,
    val chatModelId: String = ChatModelPreset.GEMINI_25_FLASH.modelId,
    val assistantName: String = "Sora",
    val voiceName: String = VoicePreset.AOEDE.apiName,
    val systemPersona: String = "You are Sora, a thoughtful, warm, and genuinely helpful personal AI assistant. Answer clearly and directly in natural language—concise when spoken, well-structured when written. Use web search whenever current facts, news, weather, prices, or live details matter.",
    val webSearchEnabled: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val wakePhrases: String = "hey sora, ok sora, okay sora, sora",
    val pcBridgeEnabled: Boolean = true,
    val pcBridgeUrl: String = "",
    val pcBridgeToken: String = "",
    val phoneActionsEnabled: Boolean = true,
    val autoConnectOnLaunch: Boolean = false,
    val sendTranscriptsToHistory: Boolean = true,
    val cameraFpsIntervalMs: Long = 1200L
)

data class WebSource(
    val title: String,
    val uri: String
)

data class AttachedFile(
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val textContent: String? = null,
    val rawBytes: ByteArray? = null
)

enum class MessageRole { USER, ASSISTANT, TOOL, SYSTEM }

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val hasImage: Boolean = false,
    val sources: List<WebSource> = emptyList(),
    val searchQueries: List<String> = emptyList()
)

data class Conversation(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New conversation",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val messages: List<ChatMessage> = emptyList()
)

data class MemoryItem(
    val id: String = UUID.randomUUID().toString(),
    val fact: String,
    val category: String = "General",
    val createdAt: Long = System.currentTimeMillis()
)

enum class LivePhase {
    DISCONNECTED,
    CONNECTING,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR
}

data class LiveUiState(
    val phase: LivePhase = LivePhase.DISCONNECTED,
    val isLiveOverlayOpen: Boolean = false,
    val isSearching: Boolean = false,
    val isDictating: Boolean = false,
    val isWakeListening: Boolean = false,
    val wakeStatusText: String = "",
    val isMuted: Boolean = false,
    val isCameraOpen: Boolean = false,
    val userCaption: String = "",
    val assistantCaption: String = "",
    val statusHint: String = "Tap the circle to talk",
    val inputLevel: Float = 0f,
    val outputLevel: Float = 0f,
    val errorMessage: String? = null,
    val speakingMessageId: String? = null,
    val activeToolLabel: String? = null,
    val attachedImagePreview: ByteArray? = null,
    val attachedFile: AttachedFile? = null,
    val pcBridgeStatus: String = "Not configured"
)
