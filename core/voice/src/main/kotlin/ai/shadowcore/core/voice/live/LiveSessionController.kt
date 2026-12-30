package ai.shadowcore.core.voice.live

import android.util.Base64
import ai.shadowcore.core.voice.AssistantLanguage
import ai.shadowcore.core.voice.VoicePersona

/**
 * One live voice conversation: wires mic capture to the Gemini Live
 * WebSocket and model audio back to the speaker, handles barge-in (server
 * VAD is authoritative, local RMS ducking assists), and emits transcripts.
 */
class LiveSessionController(
    private val apiKey: String,
    private val modelId: String,
    private val persona: VoicePersona,
    private val language: AssistantLanguage,
    private val localBargeIn: Boolean,
    private val callbacks: Callbacks,
) : GeminiLiveClient.Listener {

    enum class SessionState { IDLE, CONNECTING, LISTENING, SPEAKING, CLOSED }

    interface Callbacks {
        fun onStateChanged(state: SessionState)
        fun onTranscript(role: String, text: String)
        fun onError(message: String)
        fun onMicLevel(rms: Double)
    }

    @Volatile
    private var client: GeminiLiveClient? = null

    private val audio = LiveAudioEngine()
    private val inputTranscript = StringBuilder()
    private val outputTranscript = StringBuilder()

    @Volatile
    var state: SessionState = SessionState.IDLE
        private set

    fun start() {
        setState(SessionState.CONNECTING)
        audio.onMicRms = { rms -> callbacks.onMicLevel(rms) }
        audio.onLocalBargeIn = {
            if (localBargeIn && state == SessionState.SPEAKING) {
                audio.stopPlayback()
                setState(SessionState.LISTENING)
            }
        }
        val liveClient = GeminiLiveClient(apiKey, this)
        client = liveClient
        liveClient.connect(modelId, persona.geminiVoiceName, language.bcp47, systemInstruction())
    }

    fun sendText(text: String) {
        client?.sendText(text)
    }

    fun stop() {
        client?.close()
        client = null
        audio.release()
        setState(SessionState.CLOSED)
    }

    // ---- GeminiLiveClient.Listener ----

    override fun onSetupComplete() {
        inputTranscript.setLength(0)
        outputTranscript.setLength(0)
        audio.startCapture { chunk ->
            val base64 = Base64.encodeToString(chunk, Base64.NO_WRAP)
            client?.sendAudioChunk(base64)
        }
        setState(SessionState.LISTENING)
    }

    override fun onAudioChunk(pcmBase64: String) {
        if (state != SessionState.SPEAKING) {
            audio.startPlayback()
            setState(SessionState.SPEAKING)
        }
        audio.playPcm(Base64.decode(pcmBase64, Base64.DEFAULT))
    }

    override fun onInterrupted() {
        audio.stopPlayback()
        flushTranscripts()
        setState(SessionState.LISTENING)
    }

    override fun onTurnComplete() {
        audio.stopPlayback()
        flushTranscripts()
        setState(SessionState.LISTENING)
    }

    override fun onInputTranscript(text: String) {
        inputTranscript.append(text)
    }

    override fun onOutputTranscript(text: String) {
        outputTranscript.append(text)
    }

    override fun onClosed(error: String?) {
        audio.release()
        setState(SessionState.CLOSED)
        if (error != null) {
            callbacks.onError("Live session ended: $error")
        }
    }

    private fun flushTranscripts() {
        val heard = inputTranscript.toString().trim()
        if (heard.isNotEmpty()) {
            callbacks.onTranscript(ROLE_USER, heard)
            inputTranscript.setLength(0)
        }
        val said = outputTranscript.toString().trim()
        if (said.isNotEmpty()) {
            callbacks.onTranscript(ROLE_ASSISTANT, said)
            outputTranscript.setLength(0)
        }
    }

    private fun setState(next: SessionState) {
        state = next
        callbacks.onStateChanged(next)
    }

    /**
     * Original persona instruction written for Shadow Core. Hinglish asks
     * the model to blend Hindi and English the way the user speaks.
     */
    private fun systemInstruction(): String = buildString {
        append("You are Shadow Core, a helpful voice assistant running on the user's Android phone. ")
        when (language) {
            AssistantLanguage.ENGLISH -> append("Speak natural, friendly English. ")
            AssistantLanguage.HINDI -> append("Speak natural Hindi (Devanagari words, spoken warmly). ")
            AssistantLanguage.HINGLISH -> append("Speak Hinglish: the same blend of Hindi and English the user uses, switching mid-sentence the way people do in casual Indian conversation. ")
        }
        append("Keep spoken answers short and conversational — usually two or three sentences. ")
        append("Never read out code, links or long lists unless asked. ")
        append("Voice persona: ${persona.label.lowercase()}.")
    }

    companion object {
        const val ROLE_USER = "user"
        const val ROLE_ASSISTANT = "assistant"
    }
}
