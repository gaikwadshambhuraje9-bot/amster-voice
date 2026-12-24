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
 * On-demand Wake-Word Standby Listener.
 *
 * Uses Android's built-in SpeechRecognizer (preferring offline recognition when
 * available) so NOTHING is streamed to Gemini cloud servers while in standby.
 * Only when the user speaks one of their configured wake phrases (e.g.
 * "hey amster", "ok amster", "amster") does it trigger [onWakeDetected] with
 * any trailing spoken command attached.
 */
class WakeWordListener(
    private val context: Context,
    private val onWakeDetected: (trailingCommand: String) -> Unit,
    private val onActiveChanged: (Boolean) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var shouldRun = false
    private var wakePhrases: List<String> = listOf("hey amster", "ok amster", "okay amster", "amster")

    fun setWakePhrases(csv: String) {
        val parsed = csv.split(",")
            .map { it.trim().lowercase(Locale.getDefault()) }
            .filter { it.isNotEmpty() }
            .sortedByDescending { it.length }
        if (parsed.isNotEmpty()) wakePhrases = parsed
    }

    fun start() {
        mainHandler.post {
            if (shouldRun) return@post
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                onActiveChanged(false)
                return@post
            }
            shouldRun = true
            onActiveChanged(true)
            ensureRecognizerAndListen()
        }
    }

    fun stop() {
        mainHandler.post {
            shouldRun = false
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

        val sr = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
            ?: run {
                shouldRun = false
                onActiveChanged(false)
                return
            }

        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                if (!shouldRun) return
                val delayMs = when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        shouldRun = false
                        onActiveChanged(false)
                        return
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 900L
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 250L
                    else -> 1200L
                }
                scheduleRestart(delayMs)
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
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        }

        recognizer = sr
        runCatching { sr.startListening(intent) }.onFailure {
            scheduleRestart(1200L)
        }
    }

    private fun handleCandidates(candidates: List<String>) {
        if (!shouldRun) return
        val matched = checkWake(candidates)
        if (matched != null) {
            shouldRun = false
            destroyRecognizer()
            onActiveChanged(false)
            onWakeDetected(matched)
        } else {
            scheduleRestart(220L)
        }
    }

    private fun checkWake(candidates: List<String>): String? {
        for (raw in candidates) {
            val lower = raw.lowercase(Locale.getDefault()).trim()
            for (phrase in wakePhrases) {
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
