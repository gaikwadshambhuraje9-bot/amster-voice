package com.amster.voice.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsStore(context: Context) {

    private val prefs: SharedPreferences = createSecurePrefs(context.applicationContext)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun createSecurePrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                "amster_secure_prefs",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Throwable) {
            // Fallback for devices/emulators where Keystore initialization fails
            context.getSharedPreferences("amster_prefs_fallback", Context.MODE_PRIVATE)
        }
    }

    private fun readSettings(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            apiKey = prefs.getString(KEY_API_KEY, defaults.apiKey) ?: defaults.apiKey,
            modelId = prefs.getString(KEY_MODEL_ID, defaults.modelId) ?: defaults.modelId,
            chatModelId = prefs.getString(KEY_CHAT_MODEL_ID, defaults.chatModelId)
                ?: defaults.chatModelId,
            assistantName = prefs.getString(KEY_ASSISTANT_NAME, defaults.assistantName)
                ?: defaults.assistantName,
            voiceName = prefs.getString(KEY_VOICE_NAME, defaults.voiceName) ?: defaults.voiceName,
            systemPersona = prefs.getString(KEY_PERSONA, defaults.systemPersona)
                ?: defaults.systemPersona,
            webSearchEnabled = prefs.getBoolean(KEY_WEB_SEARCH, defaults.webSearchEnabled),
            wakeWordEnabled = prefs.getBoolean(KEY_WAKE_ENABLED, defaults.wakeWordEnabled),
            wakePhrases = prefs.getString(KEY_WAKE_PHRASES, defaults.wakePhrases)
                ?: defaults.wakePhrases,
            pcBridgeEnabled = prefs.getBoolean(KEY_PC_ENABLED, defaults.pcBridgeEnabled),
            pcBridgeUrl = prefs.getString(KEY_PC_URL, defaults.pcBridgeUrl) ?: defaults.pcBridgeUrl,
            pcBridgeToken = prefs.getString(KEY_PC_TOKEN, defaults.pcBridgeToken)
                ?: defaults.pcBridgeToken,
            phoneActionsEnabled = prefs.getBoolean(KEY_PHONE_ACTIONS, defaults.phoneActionsEnabled),
            autoConnectOnLaunch = prefs.getBoolean(KEY_AUTO_CONNECT, defaults.autoConnectOnLaunch),
            sendTranscriptsToHistory = prefs.getBoolean(
                KEY_SAVE_HISTORY,
                defaults.sendTranscriptsToHistory
            ),
            cameraFpsIntervalMs = prefs.getLong(KEY_CAM_INTERVAL, defaults.cameraFpsIntervalMs)
                .coerceIn(500L, 5000L)
        )
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        save(next)
    }

    fun save(settings: AppSettings) {
        prefs.edit()
            .putString(KEY_API_KEY, settings.apiKey.trim())
            .putString(KEY_MODEL_ID, settings.modelId.trim().ifEmpty { ModelPreset.GEMINI_4_LIVE.modelId })
            .putString(KEY_CHAT_MODEL_ID, settings.chatModelId.trim().ifEmpty { ChatModelPreset.GEMINI_25_FLASH.modelId })
            .putString(KEY_ASSISTANT_NAME, settings.assistantName.trim().ifEmpty { "Amster" })
            .putString(KEY_VOICE_NAME, settings.voiceName.trim().ifEmpty { VoicePreset.CHARON.apiName })
            .putString(KEY_PERSONA, settings.systemPersona.trim())
            .putBoolean(KEY_WEB_SEARCH, settings.webSearchEnabled)
            .putBoolean(KEY_WAKE_ENABLED, settings.wakeWordEnabled)
            .putString(KEY_WAKE_PHRASES, settings.wakePhrases.trim().ifEmpty { "hey amster, ok amster, amster" })
            .putBoolean(KEY_PC_ENABLED, settings.pcBridgeEnabled)
            .putString(KEY_PC_URL, settings.pcBridgeUrl.trim().trimEnd('/'))
            .putString(KEY_PC_TOKEN, settings.pcBridgeToken.trim())
            .putBoolean(KEY_PHONE_ACTIONS, settings.phoneActionsEnabled)
            .putBoolean(KEY_AUTO_CONNECT, settings.autoConnectOnLaunch)
            .putBoolean(KEY_SAVE_HISTORY, settings.sendTranscriptsToHistory)
            .putLong(KEY_CAM_INTERVAL, settings.cameraFpsIntervalMs.coerceIn(500L, 5000L))
            .apply()
        _settings.value = readSettings()
    }

    private companion object {
        const val KEY_API_KEY = "gemini_api_key"
        const val KEY_MODEL_ID = "gemini_model_id"
        const val KEY_CHAT_MODEL_ID = "gemini_chat_model_id"
        const val KEY_ASSISTANT_NAME = "assistant_name"
        const val KEY_VOICE_NAME = "voice_name"
        const val KEY_PERSONA = "system_persona"
        const val KEY_WEB_SEARCH = "web_search_enabled"
        const val KEY_WAKE_ENABLED = "wake_word_enabled"
        const val KEY_WAKE_PHRASES = "wake_phrases"
        const val KEY_PC_ENABLED = "pc_bridge_enabled"
        const val KEY_PC_URL = "pc_bridge_url"
        const val KEY_PC_TOKEN = "pc_bridge_token"
        const val KEY_PHONE_ACTIONS = "phone_actions_enabled"
        const val KEY_AUTO_CONNECT = "auto_connect_on_launch"
        const val KEY_SAVE_HISTORY = "save_history"
        const val KEY_CAM_INTERVAL = "camera_fps_interval_ms"
    }
}
