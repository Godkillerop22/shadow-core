package ai.shadowcore.core.voice

/**
 * Shadow Core's voice pipeline contract: speech capture on the way in and
 * synthesis on the way out. Concrete recogniser and synthesiser backends are
 * supplied at runtime so the app never depends on a single speech vendor.
 */
interface VoiceEngine {
    /** Begins a listening session; every recognised transcript lands in [onTranscript]. */
    fun startListening(onTranscript: (String) -> Unit)

    /** Cancels the active listening session, if any. */
    fun stopListening()

    /** Speaks [text] to the user through the configured synthesiser. */
    fun speak(text: String)
}

/** Placeholder engine that stays silent until a real speech backend is wired in. */
class NoopVoiceEngine : VoiceEngine {
    override fun startListening(onTranscript: (String) -> Unit) = Unit
    override fun stopListening() = Unit
    override fun speak(text: String) = Unit
}
