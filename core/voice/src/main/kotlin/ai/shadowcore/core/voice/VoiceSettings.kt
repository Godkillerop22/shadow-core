package ai.shadowcore.core.voice

import android.content.Context

/** Persona maps to one of the Live API's prebuilt voice names. */
enum class VoicePersona(val label: String, val geminiVoiceName: String) {
    MALE("Male", "Puck"),
    FEMALE("Female", "Kore"),
    NEUTRAL("Neutral", "Zephyr"),
}

/** Conversation languages the assistant understands and speaks. */
enum class AssistantLanguage(val label: String, val bcp47: String) {
    ENGLISH("English", "en-US"),
    HINDI("Hindi", "hi-IN"),
    HINGLISH("Hinglish", "en-IN"),
}

/**
 * User-tunable voice settings, persisted in plain SharedPreferences
 * (nothing here is secret — the Gemini key lives in encrypted storage).
 */
class VoiceSettings(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("shadow_voice_settings", Context.MODE_PRIVATE)

    /** The wake phrase, e.g. "hey shadow". Normalised to lowercase on save. */
    var wakePhrase: String
        get() = prefs.getString(KEY_WAKE_PHRASE, DEFAULT_WAKE).orEmpty()
        set(value) {
            prefs.edit().putString(
                KEY_WAKE_PHRASE,
                value.trim().lowercase().ifBlank { DEFAULT_WAKE },
            ).apply()
        }

    var persona: VoicePersona
        get() = runCatching {
            VoicePersona.valueOf(prefs.getString(KEY_PERSONA, VoicePersona.NEUTRAL.name).orEmpty())
        }.getOrDefault(VoicePersona.NEUTRAL)
        set(value) = prefs.edit().putString(KEY_PERSONA, value.name).apply()

    var language: AssistantLanguage
        get() = runCatching {
            AssistantLanguage.valueOf(prefs.getString(KEY_LANGUAGE, AssistantLanguage.ENGLISH.name).orEmpty())
        }.getOrDefault(AssistantLanguage.ENGLISH)
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value.name).apply()

    /** Live API model id — user-overridable, defaults to the current GA model. */
    var modelId: String
        get() = prefs.getString(KEY_MODEL, DEFAULT_MODEL).orEmpty()
        set(value) = prefs.edit().putString(KEY_MODEL, value.trim().ifBlank { DEFAULT_MODEL }).apply()

    /** Extra client-side barge-in: duck local playback when the mic spikes. */
    var localBargeIn: Boolean
        get() = prefs.getBoolean(KEY_LOCAL_BARGE_IN, true)
        set(value) = prefs.edit().putBoolean(KEY_LOCAL_BARGE_IN, value).apply()

    /** Whether the floating orb overlay should be shown. */
    var orbEnabled: Boolean
        get() = prefs.getBoolean(KEY_ORB, true)
        set(value) = prefs.edit().putBoolean(KEY_ORB, value).apply()

    companion object {
        const val DEFAULT_WAKE = "hey shadow"
        const val DEFAULT_MODEL = "gemini-live-1"
        private const val KEY_WAKE_PHRASE = "wake_phrase"
        private const val KEY_PERSONA = "persona"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_MODEL = "model_id"
        private const val KEY_LOCAL_BARGE_IN = "local_barge_in"
        private const val KEY_ORB = "orb_enabled"
    }
}
