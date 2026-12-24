package com.amster.voice.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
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
 * Universal low-latency bidirectional PCM engine (Android 7.0+ / API 24–35):
 * - Automatically detects wired/Bluetooth headsets vs speakerphone
 * - Falls back from VOICE_COMMUNICATION to MIC if a phone OEM rejects it
 * - Gracefully handles missing AcousticEchoCanceler / NoiseSuppressor hardware
 * - Mic capture: 16 kHz, mono, 16-bit PCM (~100 ms chunks)
 * - Speaker playback: 24 kHz, mono, 16-bit PCM with instant barge-in flush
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

        runCatching {
            previousAudioMode = audioManager.mode
            @Suppress("DEPRECATION")
            previousSpeakerOn = audioManager.isSpeakerphoneOn
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            // Only force speakerphone when no wired/Bluetooth headset is connected
            if (!hasExternalAudioOutput()) {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = true
            }
        }

        startOutputTrack()
        startInputCapture()
    }

    private fun hasExternalAudioOutput(): Boolean {
        return runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { dev ->
                val isBle = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                    dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                val isUsbHeadset = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                    dev.type == AudioDeviceInfo.TYPE_USB_HEADSET
                isBle || isUsbHeadset ||
                    dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    dev.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            }
        }.getOrDefault(false)
    }

    private fun startOutputTrack() {
        synchronized(trackLock) {
            val minBuf = AudioTrack.getMinBufferSize(
                OUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(OUT_SAMPLE_RATE / 5 * 2)

            val built = runCatching {
                AudioTrack.Builder()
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
            }.getOrNull()

            built?.play()
            track = built
        }
    }

    @SuppressLint("MissingPermission")
    private fun startInputCapture() {
        val minBuf = AudioRecord.getMinBufferSize(
            IN_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(3200)
        val chunkBytes = 3200 // 100ms at 16kHz * 2 bytes
        val bufferSize = (minBuf * 2).coerceAtLeast(chunkBytes * 2)

        // Try VOICE_COMMUNICATION first (best AEC), fall back to MIC for budget/OEM phones
        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.MIC
        )
        var audioRecord: AudioRecord? = null
        for (src in sources) {
            val candidate = runCatching {
                AudioRecord(
                    src,
                    IN_SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            }.getOrNull()
            if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                audioRecord = candidate
                break
            } else {
                runCatching { candidate?.release() }
            }
        }

        if (audioRecord == null) {
            running.set(false)
            return
        }

        val sessionId = audioRecord.audioSessionId
        if (runCatching { AcousticEchoCanceler.isAvailable() }.getOrDefault(false)) {
            echoCanceler = runCatching {
                AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
            }.getOrNull()
        }
        if (runCatching { NoiseSuppressor.isAvailable() }.getOrDefault(false)) {
            noiseSuppressor = runCatching {
                NoiseSuppressor.create(sessionId)?.apply { enabled = true }
            }.getOrNull()
        }

        recorder = audioRecord
        runCatching { audioRecord.startRecording() }.onFailure {
            stop()
            return
        }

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
        return (rms * 5.2f).coerceIn(0f, 1f)
    }

    companion object {
        const val IN_SAMPLE_RATE = 16_000
        const val OUT_SAMPLE_RATE = 24_000
    }
}
