package com.amster.voice.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Reliable Wake-Word Standby Listener for all Android phones.
 *
 * Key fixes for real-world Android devices:
 * - Does NOT force EXTRA_PREFER_OFFLINE (which breaks silently with
 *   ERROR_LANGUAGE_UNAVAILABLE on phones without offline packs downloaded).
 * - Matches common phonetic speech-to-text variants of "Amshu"
 *   (e.g. "anshu", "am su", "am shoe", "amsho", "omshu", "amsu", "am sue").
 * - Uses safe exponential backoff on busy/client errors and cleanly resets
 *   SpeechRecognizer so it doesn't freeze after silence timeouts.
 */
class WakeWordListener(
    private val context: Context,
    private val onWakeDetected: (trailingCommand: String) -> Unit,
    private val onActiveChanged: (Boolean) -> Unit,
    private val onStatusMessage: (String) -> Unit = {}
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var shouldRun = false
    private var consecutiveErrors = 0
    private var userWakePhrases: List<String> = listOf("hey amshu", "ok amshu", "okay amshu", "amshu")

    // Phonetic aliases so Google/Samsung/OEM STT reliably recognizes "Amshu"
    private val phoneticAmshuAliases = listOf(
        "hey amshu", "ok amshu", "okay amshu", "hi amshu", "amshu",
        "hey anshu", "ok anshu", "okay anshu", "hi anshu", "anshu", "anshul",
        "hey amsu", "ok amsu", "amsu", "am su", "am shoe", "i'm shoe",
        "hey am shoe", "hey am sue", "am sue", "amsho", "am show",
        "hey omshu", "omshu", "anshuu", "amshoo", "aanshu"
    )

    fun setWakePhrases(csv: String) {
        val parsed = csv.split(",")
            .map { it.trim().lowercase(Locale.getDefault()) }
            .filter { it.isNotEmpty() }
            .sortedByDescending { it.length }
        if (parsed.isNotEmpty()) userWakePhrases = parsed
    }

    fun start() {
        mainHandler.post {
            if (shouldRun) return@post
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                onActiveChanged(false)
                onStatusMessage("Speech recognition service unavailable on this device")
                return@post
            }
            shouldRun = true
            consecutiveErrors = 0
            onActiveChanged(true)
            onStatusMessage("Listening for \"Hey Amshu\"…")
            ensureRecognizerAndListen()
        }
    }

    fun stop() {
        mainHandler.post {
            shouldRun = false
            consecutiveErrors = 0
            mainHandler.removeCallbacks(restartRunnable)
            destroyRecognizer()
            onActiveChanged(false)
        }
    }

    private val restartRunnable = Runnable {
        if (shouldRun) ensureRecognizerAndListen()
    }

    private fun ensureRecognizerAndListen() {
        if (!shouldRun) return
        destroyRecognizer()

        val sr = runCatching { SpeechRecognizer.createSpeechRecognizer(context.applicationContext) }.getOrNull()
            ?: run {
                shouldRun = false
                onActiveChanged(false)
                onStatusMessage("Could not initialize speech recognizer")
                return
            }

        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                consecutiveErrors = 0
                onStatusMessage("Listening for \"Hey Amshu\"…")
            }

            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                if (!shouldRun) return
                when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        shouldRun = false
                        onActiveChanged(false)
                        onStatusMessage("Microphone permission needed for wake word")
                        return
                    }
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        consecutiveErrors = 0
                        scheduleRestart(350L)
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        consecutiveErrors++
                        scheduleRestart((800L * consecutiveErrors).coerceAtMost(3500L))
                    }
                    SpeechRecognizer.ERROR_AUDIO,
                    SpeechRecognizer.ERROR_CLIENT -> {
                        consecutiveErrors++
                        if (consecutiveErrors > 6) {
                            onStatusMessage("Wake paused (mic busy by another app)")
                            scheduleRestart(4000L)
                        } else {
                            scheduleRestart((700L * consecutiveErrors).coerceAtMost(3000L))
                        }
                    }
                    else -> {
                        consecutiveErrors++
                        scheduleRestart((1000L * consecutiveErrors).coerceAtMost(4000L))
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                handleCandidates(matches)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                if (checkWake(matches) != null) {
                    handleCandidates(matches)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            // Keep online/hybrid default so devices without offline packs work cleanly!
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }

        recognizer = sr
        runCatching { sr.startListening(intent) }.onFailure {
            scheduleRestart(1500L)
        }
    }

    private fun handleCandidates(candidates: List<String>) {
        if (!shouldRun) return
        val matched = checkWake(candidates)
        if (matched != null) {
            shouldRun = false
            destroyRecognizer()
            onActiveChanged(false)
            onStatusMessage("Wake word detected!")
            onWakeDetected(matched)
        } else {
            scheduleRestart(300L)
        }
    }

    private fun checkWake(candidates: List<String>): String? {
        val allPhrases = (userWakePhrases + phoneticAmshuAliases)
            .distinct()
            .sortedByDescending { it.length }

        for (raw in candidates) {
            val lower = raw.lowercase(Locale.getDefault()).trim()
            for (phrase in allPhrases) {
                val idx = lower.indexOf(phrase)
                if (idx >= 0) {
                    val after = raw.substring((idx + phrase.length).coerceAtMost(raw.length))
                        .trim(' ', ',', '.', '!', '?', ':', ';', '-')
                    return after
                }
            }
        }
        return null
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartRunnable)
        mainHandler.postDelayed(restartRunnable, delayMs)
    }

    private fun destroyRecognizer() {
        runCatching {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }
}
