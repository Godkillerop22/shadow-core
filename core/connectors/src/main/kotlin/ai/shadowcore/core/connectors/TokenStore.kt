package ai.shadowcore.core.connectors

import ai.shadowcore.core.memory.SecurePrefs
import android.content.Context

/**
 * Per-provider token storage, encrypted at rest via [SecurePrefs].
 * The user's own OAuth client id/secret and the Telegram bot token live
 * here too, keyed by provider name.
 */
class TokenStore(context: Context) {

    private val prefs = SecurePrefs.get(context.applicationContext)

    fun save(provider: Provider, tokens: OAuthEngine.Tokens) {
        prefs.edit()
            .putString(key(provider, KEY_ACCESS), tokens.accessToken)
            .putString(key(provider, KEY_REFRESH), tokens.refreshToken)
            .putString(key(provider, KEY_EXPIRES), tokens.expiresAt?.toString())
            .putString(key(provider, KEY_ACCOUNT), tokens.accountLabel)
            .apply()
    }

    fun accessToken(provider: Provider): String? =
        prefs.getString(key(provider, KEY_ACCESS), null)?.takeIf { it.isNotBlank() }

    fun accountLabel(provider: Provider): String? =
        prefs.getString(key(provider, KEY_ACCOUNT), null)

    fun saveBotToken(provider: Provider, token: String) {
        prefs.edit().putString(key(provider, KEY_ACCESS), token.trim()).apply()
    }

    fun botToken(provider: Provider): String? = accessToken(provider)

    fun saveClientCredentials(provider: Provider, clientId: String, clientSecret: String) {
        prefs.edit()
            .putString(key(provider, KEY_CLIENT_ID), clientId.trim())
            .putString(key(provider, KEY_CLIENT_SECRET), clientSecret.trim())
            .apply()
    }

    fun clientId(provider: Provider): String? =
        prefs.getString(key(provider, KEY_CLIENT_ID), null)?.takeIf { it.isNotBlank() }

    fun clientSecret(provider: Provider): String? =
        prefs.getString(key(provider, KEY_CLIENT_SECRET), null)?.takeIf { it.isNotBlank() }

    fun isConnected(provider: Provider): Boolean = !accessToken(provider).isNullOrBlank()

    fun clear(provider: Provider) {
        prefs.edit()
            .remove(key(provider, KEY_ACCESS))
            .remove(key(provider, KEY_REFRESH))
            .remove(key(provider, KEY_EXPIRES))
            .remove(key(provider, KEY_ACCOUNT))
            .apply()
    }

    private fun key(provider: Provider, suffix: String) = "${provider.name.lowercase()}_$suffix"

    private companion object {
        const val KEY_ACCESS = "access_token"
        const val KEY_REFRESH = "refresh_token"
        const val KEY_EXPIRES = "expires_at"
        const val KEY_ACCOUNT = "account_label"
        const val KEY_CLIENT_ID = "client_id"
        const val KEY_CLIENT_SECRET = "client_secret"
    }
}
