package com.amster.voice.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/**
 * Low-latency bidirectional PCM engine matching Gemini Live API audio specs:
 * - Mic capture: 16 kHz, mono, 16-bit signed little-endian PCM (~100 ms chunks)
 * - Speaker playback: 24 kHz, mono, 16-bit signed little-endian PCM with instant barge-in flush
 */
class AudioStreamEngine(
    context: Context,
    private val scope: CoroutineScope,
    private val onMicChunk: (ByteArray, Int) -> Unit,
    private val onInputLevel: (Float) -> Unit,
    private val onOutputLevel: (Float) -> Unit
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var recorder: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var recordJob: Job? = null

    private var track: AudioTrack? = null
    private val trackLock = Any()

    private val running = AtomicBoolean(false)
    private val muted = AtomicBoolean(false)

    private var previousAudioMode: Int = AudioManager.MODE_NORMAL
    private var previousSpeakerOn: Boolean = false

    fun setMuted(isMuted: Boolean) {
        muted.set(isMuted)
        if (isMuted) onInputLevel(0f)
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (running.getAndSet(true)) return

        // Switch to voice-communication mode so hardware AEC works nicely on speakerphone
        runCatching {
            previousAudioMode = audioManager.mode
            @Suppress("DEPRECATION")
            previousSpeakerOn = audioManager.isSpeakerphoneOn
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = true
        }

        startOutputTrack()
        startInputCapture()
    }

    private fun startOutputTrack() {
        synchronized(trackLock) {
            val minBuf = AudioTrack.getMinBufferSize(
                OUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(OUT_SAMPLE_RATE / 5 * 2)

            val built = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(OUT_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .build()
                )
                .setBufferSizeInBytes(minBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            built.play()
            track = built
        }
    }

    @SuppressLint("MissingPermission")
    private fun startInputCapture() {
        val minBuf = AudioRecord.getMinBufferSize(
            IN_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val chunkBytes = 3200 // 100ms at 16kHz * 2 bytes
        val bufferSize = (minBuf * 2).coerceAtLeast(chunkBytes * 2)

        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            IN_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )
        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord.release()
            running.set(false)
            return
        }

        val sessionId = audioRecord.audioSessionId
        if (AcousticEchoCanceler.isAvailable()) {
            echoCanceler = runCatching {
                AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
            }.getOrNull()
        }
        if (NoiseSuppressor.isAvailable()) {
            noiseSuppressor = runCatching {
                NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            }.getOrNull()
        }

        recorder = audioRecord
        audioRecord.startRecording()

        recordJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(chunkBytes)
            while (isActive && running.get()) {
                val read = audioRecord.read(buffer, 0, buffer.size)
                if (read > 0) {
                    if (muted.get()) {
                        onInputLevel(0f)
                        continue
                    }
                    onInputLevel(computeRmsLevel(buffer, read))
                    onMicChunk(buffer.copyOf(read), read)
                }
            }
        }
    }

    fun playPcm24k(pcmBytes: ByteArray) {
        if (!running.get() || pcmBytes.isEmpty()) return
        onOutputLevel(computeRmsLevel(pcmBytes, pcmBytes.size))
        synchronized(trackLock) {
            val active = track ?: return
            if (active.playState != AudioTrack.PLAYSTATE_PLAYING) {
                runCatching { active.play() }
            }
            var offset = 0
            while (offset < pcmBytes.size && running.get()) {
                val written = active.write(pcmBytes, offset, pcmBytes.size - offset)
                if (written <= 0) break
                offset += written
            }
        }
    }

    /** Immediately cuts off assistant audio when the user barges in. */
    fun flushPlayback() {
        onOutputLevel(0f)
        synchronized(trackLock) {
            val active = track ?: return
            runCatching {
                active.pause()
                active.flush()
                active.play()
            }
        }
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        recordJob?.cancel()
        recordJob = null

        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null

        runCatching {
            recorder?.stop()
            recorder?.release()
        }
        recorder = null

        synchronized(trackLock) {
            runCatching {
                track?.pause()
                track?.flush()
                track?.stop()
                track?.release()
            }
            track = null
        }

        runCatching {
            audioManager.mode = previousAudioMode
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = previousSpeakerOn
        }

        onInputLevel(0f)
        onOutputLevel(0f)
    }

    private fun computeRmsLevel(pcm: ByteArray, length: Int): Float {
        val samples = length / 2
        if (samples <= 0) return 0f
        val bb = ByteBuffer.wrap(pcm, 0, samples * 2).order(ByteOrder.LITTLE_ENDIAN)
        var sumSq = 0.0
        for (i in 0 until samples) {
            val s = bb.short / 32768.0
            sumSq += s * s
        }
        val rms = sqrt(sumSq / samples).toFloat()
        // Boost gentle speech into a lively 0..1 animation range
        return (rms * 5.2f).coerceIn(0f, 1f)
    }

    companion object {
        const val IN_SAMPLE_RATE = 16_000
        const val OUT_SAMPLE_RATE = 24_000
    }
}
