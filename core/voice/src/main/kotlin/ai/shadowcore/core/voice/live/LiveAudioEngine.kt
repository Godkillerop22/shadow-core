package ai.shadowcore.core.voice.live

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import java.util.concurrent.Executors
import kotlin.math.sqrt

/**
 * Real-time audio I/O for a live voice session.
 *
 * - Capture: 16 kHz mono PCM16 from VOICE_COMMUNICATION, with platform
 *   acoustic echo cancellation + noise suppression when the device offers
 *   them (this is what keeps the assistant from hearing its own speaker).
 * - Playback: 24 kHz mono PCM16, the Live API's output rate.
 * - Local barge-in: while model audio is playing, a sustained mic RMS spike
 *   fires [onLocalBargeIn] so playback can stop immediately; the server's
 *   own VAD interruption remains the authoritative signal.
 */
class LiveAudioEngine {

    var onMicRms: ((Double) -> Unit)? = null
    var onLocalBargeIn: (() -> Unit)? = null

    @Volatile
    private var record: AudioRecord? = null

    @Volatile
    private var track: AudioTrack? = null

    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null

    private val playbackExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "shadow-playback").apply { isDaemon = true }
    }
    private var captureThread: Thread? = null

    @Volatile
    private var capturing = false

    @Volatile
    private var playbackActive = false

    private var bargeInStreak = 0

    @SuppressLint("MissingPermission")
    fun startCapture(onChunk: (ByteArray) -> Unit) {
        if (capturing) return
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_IN, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        )
        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            SAMPLE_RATE_IN,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(minBuffer, CHUNK_BYTES) * 4,
        )
        record = audioRecord
        runCatching {
            if (AcousticEchoCanceler.isAvailable()) {
                aec = AcousticEchoCanceler.create(audioRecord.audioSessionId)?.apply { enabled = true }
            }
            if (NoiseSuppressor.isAvailable()) {
                ns = NoiseSuppressor.create(audioRecord.audioSessionId)?.apply { enabled = true }
            }
        }
        capturing = true
        bargeInStreak = 0
        audioRecord.startRecording()
        captureThread = Thread({
            val buffer = ByteArray(CHUNK_BYTES)
            while (capturing) {
                val read = runCatching { audioRecord.read(buffer, 0, buffer.size) }.getOrDefault(0)
                if (read <= 0) continue
                val chunk = buffer.copyOf(read)
                var sumSquares = 0.0
                var index = 0
                while (index + 1 < read) {
                    val sample = ((chunk[index].toInt() and 0xFF) or (chunk[index + 1].toInt() shl 8)).toShort().toDouble()
                    sumSquares += sample * sample
                    index += 2
                }
                val frames = (read / 2).coerceAtLeast(1)
                val rms = sqrt(sumSquares / frames)
                onMicRms?.invoke(rms)
                if (playbackActive && rms > LOCAL_BARGE_IN_RMS) {
                    bargeInStreak++
                    if (bargeInStreak >= LOCAL_BARGE_IN_FRAMES) {
                        bargeInStreak = 0
                        onLocalBargeIn?.invoke()
                    }
                } else {
                    bargeInStreak = 0
                }
                onChunk(chunk)
            }
        }, "shadow-capture").apply { isDaemon = true; start() }
    }

    fun stopCapture() {
        capturing = false
        captureThread = null
        runCatching { record?.stop() }
        runCatching { record?.release() }
        record = null
        runCatching { aec?.release() }
        runCatching { ns?.release() }
        aec = null
        ns = null
    }

    fun playPcm(bytes: ByteArray) {
        if (!playbackActive) return
        playbackExecutor.submit {
            val current = track ?: return@submit
            runCatching { current.write(bytes, 0, bytes.size) }
        }
    }

    /** Starts (or restarts) playback after a silent period. */
    fun startPlayback() {
        if (!playbackActive) {
            playbackActive = true
            if (track == null) {
                val minBuffer = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE_OUT, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                )
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE_OUT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(maxOf(minBuffer, 65_536))
                    .build()
            }
            runCatching { track?.play() }
        }
    }

    /** Barge-in: drop everything queued and go silent immediately. */
    fun stopPlayback() {
        playbackActive = false
        playbackExecutor.submit {
            val current = track ?: return@submit
            runCatching {
                current.pause()
                current.flush()
            }
        }
    }

    fun release() {
        stopCapture()
        playbackActive = false
        playbackExecutor.submit {
            runCatching { track?.stop() }
            runCatching { track?.release() }
            track = null
        }
    }

    companion object {
        const val SAMPLE_RATE_IN = 16_000
        const val SAMPLE_RATE_OUT = 24_000
        private const val CHUNK_BYTES = 1_600 // 50 ms of 16 kHz mono PCM16
        private const val LOCAL_BARGE_IN_RMS = 2_200.0
        private const val LOCAL_BARGE_IN_FRAMES = 3
    }
}
