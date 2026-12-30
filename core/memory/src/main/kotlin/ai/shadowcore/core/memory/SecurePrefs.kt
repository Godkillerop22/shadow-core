package ai.shadowcore.core.memory

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Encrypted key-value storage for secrets the user pastes in at runtime
 * (API keys, OAuth client ids and tokens). Nothing here is ever shipped
 * with the app or synced off the device.
 */
object SecurePrefs {

    /** Key under which the user's Gemini API key is stored (never bundled). */
    const val KEY_GEMINI_API_KEY = "gemini_api_key"

    @Volatile
    private var instance: SharedPreferences? = null

    fun get(context: Context): SharedPreferences = instance ?: synchronized(this) {
        instance ?: create(context.applicationContext).also { instance = it }
    }

    private fun create(context: Context): SharedPreferences = EncryptedSharedPreferences.create(
        context,
        "shadow_secure_prefs",
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
}
