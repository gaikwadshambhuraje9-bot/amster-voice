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
    GEMINI_4_LIVE("gemini-4-live", "Gemini 4 Live", "Latest flagship (recommended)"),
    GEMINI_LIVE_1("gemini-live-1", "Gemini Live 1", "Stable production voice agent"),
    GEMINI_38_LIVE("gemini-3.8-live", "Gemini 3.8 Live", "Low-latency voice & vision"),
    GEMINI_25_FLASH_AUDIO(
        "gemini-2.5-flash-native-audio-preview-09-2025",
        "Gemini 2.5 Flash Audio",
        "Legacy native-audio preview"
    )
}

data class AppSettings(
    val apiKey: String = "",
    val modelId: String = ModelPreset.GEMINI_4_LIVE.modelId,
    val assistantName: String = "Amster",
    val voiceName: String = VoicePreset.CHARON.apiName,
    val systemPersona: String = "You are a witty, sharp, ultra-helpful personal voice assistant. Keep spoken replies concise, natural, and conversational unless the user asks for depth.",
    val pcBridgeEnabled: Boolean = true,
    val pcBridgeUrl: String = "",
    val pcBridgeToken: String = "",
    val phoneActionsEnabled: Boolean = true,
    val autoConnectOnLaunch: Boolean = false,
    val sendTranscriptsToHistory: Boolean = true,
    val cameraFpsIntervalMs: Long = 1200L
)

enum class MessageRole { USER, ASSISTANT, TOOL, SYSTEM }

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val hasImage: Boolean = false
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
    val isMuted: Boolean = false,
    val isCameraOpen: Boolean = false,
    val userCaption: String = "",
    val assistantCaption: String = "",
    val statusHint: String = "Tap the orb to start talking",
    val inputLevel: Float = 0f,
    val outputLevel: Float = 0f,
    val errorMessage: String? = null,
    val activeToolLabel: String? = null,
    val attachedImagePreview: ByteArray? = null,
    val pcBridgeStatus: String = "Not configured"
)
