package com.amster.voice.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID

/**
 * Built-in Android Speech-to-Text + Text-to-Speech engine so Amster works
 * immediately with natural voice input & spoken replies even with ZERO API key!
 */
class LocalSpeechEngine(
    private val context: Context,
    private val onPartialText: (String) -> Unit,
    private val onFinalText: (String) -> Unit,
    private val onLevel: (Float) -> Unit,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onError: (String) -> Unit
) : TextToSpeech.OnInitListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    init {
        tts = runCatching { TextToSpeech(context.applicationContext, this) }.getOrNull()
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            ttsReady = true
            tts?.language = Locale.getDefault()
            tts?.setSpeechRate(1.02f)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    mainHandler.post { onSpeakingChanged(true) }
                }

                override fun onDone(utteranceId: String?) {
                    mainHandler.post { onSpeakingChanged(false) }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    mainHandler.post { onSpeakingChanged(false) }
                }
            })
        }
    }

    fun startListeningOnce() {
        mainHandler.post {
            stopSpeaking()
            stopListening()
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                onError("Voice recognition isn't available on this phone. You can type your request below.")
                return@post
            }

            val sr = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
                ?: run {
                    onError("Could not start speech recognizer.")
                    return@post
                }

            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {
                    val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    onLevel(norm)
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {
                    onLevel(0f)
                }

                override fun onError(error: Int) {
                    onLevel(0f)
                    destroyRecognizer()
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> ""
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                        else -> "Couldn't hear that—tap the orb to try again."
                    }
                    onError(msg)
                }

                override fun onResults(results: Bundle?) {
                    onLevel(0f)
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    destroyRecognizer()
                    if (text.isNotEmpty()) onFinalText(text) else onError("")
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                        .orEmpty()
                    if (text.isNotEmpty()) onPartialText(text)
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            }

            recognizer = sr
            runCatching { sr.startListening(intent) }.onFailure {
                destroyRecognizer()
                onError("Could not start microphone listening.")
            }
        }
    }

    fun speak(text: String) {
        if (!ttsReady || text.isBlank()) return
        mainHandler.post {
            val clean = text.take(900)
            val id = UUID.randomUUID().toString()
            runCatching {
                tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, id)
            }
        }
    }

    fun stopSpeaking() {
        runCatching { tts?.stop() }
        onSpeakingChanged(false)
    }

    fun stopListening() {
        mainHandler.post {
            destroyRecognizer()
            onLevel(0f)
        }
    }

    fun shutdown() {
        stopListening()
        stopSpeaking()
        runCatching { tts?.shutdown() }
        tts = null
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
