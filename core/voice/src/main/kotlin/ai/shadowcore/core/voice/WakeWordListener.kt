package ai.shadowcore.core.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Always-on wake-phrase spotter built on the platform SpeechRecognizer
 * (offline preferred, partial results on). It restarts itself with a short
 * backoff after errors and matches the user's configured wake phrase
 * against normalised partial transcripts, with a small edit-distance
 * tolerance for misheard words.
 *
 * Must be created and started on the main thread (SpeechRecognizer rule).
 */
class WakeWordListener(
    private val context: Context,
    private val localeTag: String,
    private val wakePhrase: String,
    private val onWake: () -> Unit,
) : RecognitionListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val normalizedWake = normalize(wakePhrase)
    private val wakeTokens = normalizedWake.split(' ').filter { it.isNotBlank() }

    private var recognizer: SpeechRecognizer? = null

    @Volatile
    private var running = false

    private var consecutiveErrors = 0

    fun start() {
        running = true
        consecutiveErrors = 0
        beginListening()
    }

    fun stop() {
        running = false
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    private fun beginListening() {
        if (!running) return
        runCatching { recognizer?.destroy() }
        val fresh = SpeechRecognizer.createSpeechRecognizer(context)
        fresh.setRecognitionListener(this)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        fresh.startListening(intent)
        recognizer = fresh
    }

    override fun onPartialResults(partialResults: Bundle?) {
        val candidates = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return
        for (candidate in candidates) {
            if (matchesWakePhrase(candidate)) {
                onWake()
                return
            }
        }
    }

    override fun onResults(results: Bundle?) {
        // A result without the wake phrase simply starts the next listen window.
        if (running) beginListening()
    }

    override fun onError(error: Int) {
        consecutiveErrors++
        if (!running) return
        val delay = backoffMillis(consecutiveErrors)
        mainHandler.postDelayed({ beginListening() }, delay)
    }

    override fun onReadyForSpeech(params: Bundle?) {
        consecutiveErrors = 0
    }

    override fun onBeginningOfSpeech() = Unit
    override fun onRmsChanged(rmsdB: Float) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() = Unit
    override fun onEvent(eventType: Int, params: Bundle?) = Unit

    private fun backoffMillis(errors: Int): Long =
        listOf(500L, 1_000L, 2_000L, 5_000L, 10_000L).getOrElse(errors - 1) { 10_000L }

    private fun matchesWakePhrase(spoken: String): Boolean {
        val text = normalize(spoken)
        if (normalizedWake.isBlank()) return false
        if (text.contains(normalizedWake)) return true
        val tokens = text.split(' ').filter { it.isNotBlank() }
        if (tokens.size < wakeTokens.size) return false
        val window = wakeTokens.size
        for (start in 0..tokens.size - window) {
            val slice = tokens.subList(start, start + window).joinToString(" ")
            if (levenshtein(slice, normalizedWake) <= tolerance(normalizedWake)) return true
        }
        return false
    }

    private fun tolerance(target: String) = (target.length / 4).coerceAtLeast(1)

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val current = IntArray(b.length + 1)
            current[0] = i + 1
            for (j in b.indices) {
                val substitution = previous[j] + if (a[i] == b[j]) 0 else 1
                current[j + 1] = minOf(current[j] + 1, previous[j + 1] + 1, substitution)
            }
            previous = current
        }
        return previous[b.length]
    }

    companion object {
        fun normalize(value: String): String =
            value.lowercase().trim().replace(Regex("\\s+"), " ")
    }
}
