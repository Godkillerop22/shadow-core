package ai.shadowcore.core.connectors

import android.net.Uri
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Minimal OAuth 2.0 authorization-code engine (PKCE where the provider
 * supports it). The redirect comes back into the app through the
 * shadowcore://oauth/callback deep link handled by [OAuthCallbackActivity].
 */
class OAuthEngine(private val client: OkHttpClient = OkHttpClient()) {

    data class Credentials(val clientId: String, val clientSecret: String)

    data class Tokens(
        val accessToken: String,
        val refreshToken: String?,
        val expiresAt: Long?,
        val accountLabel: String?,
    )

    private val rng = SecureRandom()

    fun buildAuthorizeUrl(
        provider: Provider,
        creds: Credentials,
        redirectUri: String,
        state: String,
        verifier: String,
    ): String {
        val builder = Uri.parse(provider.authorizeUrl).buildUpon()
            .appendQueryParameter("client_id", creds.clientId)
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("state", state)
        if (provider.usesPkce) {
            builder.appendQueryParameter("code_challenge", s256(verifier))
                .appendQueryParameter("code_challenge_method", "S256")
        }
        if (provider.defaultScopes.isNotBlank()) {
            builder.appendQueryParameter("scope", provider.defaultScopes)
        }
        if (provider == Provider.NOTION) {
            builder.appendQueryParameter("owner", "user")
        }
        return builder.build().toString()
    }

    suspend fun exchangeCode(
        provider: Provider,
        creds: Credentials,
        code: String,
        redirectUri: String,
        verifier: String,
    ): Tokens = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("client_id", creds.clientId)
            .add("redirect_uri", redirectUri)
        if (provider.usesPkce && verifier.isNotBlank()) {
            form.add("code_verifier", verifier)
        }
        if (!provider.usesBasicAuth && creds.clientSecret.isNotBlank()) {
            form.add("client_secret", creds.clientSecret)
        }
        val request = Request.Builder()
            .url(provider.tokenUrl)
            .header("Accept", "application/json")
            .post(form.build())
        if (provider.usesBasicAuth) {
            request.header(
                "Authorization",
                okhttp3.Credentials.basic(creds.clientId, creds.clientSecret),
            )
        }
        client.newCall(request.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(body) }.getOrNull()
                ?: error("Token response was not JSON (HTTP ${response.code}): ${body.take(200)}")
            if (!response.isSuccessful) {
                error("Token exchange failed (HTTP ${response.code}): ${json.optString("error_description").ifBlank { json.optString("error").ifBlank { body.take(200) } }}")
            }
            Tokens(
                accessToken = json.getString("access_token"),
                refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() },
                expiresAt = json.optLong("expires_in", 0).takeIf { it > 0 }
                    ?.let { System.currentTimeMillis() + it * 1000 },
                accountLabel = json.optString("workspace_name").takeIf { it.isNotBlank() }
                    ?: json.optString("owner", "").takeIf { it.isNotBlank() },
            )
        }
    }

    fun newState(): String = random(20)

    fun newVerifier(): String = random(48)

    private fun s256(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun random(length: Int): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
        return buildString { repeat(length) { append(alphabet[rng.nextInt(alphabet.length)]) } }
    }
}
