package ai.shadowcore.core.connectors

import android.content.Context
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Orchestrates connecting, disconnecting and talking to each provider.
 * The OAuth client id (and secret, where required) always come from the
 * user's Settings — Shadow Core never ships a shared or hardcoded app.
 */
class ConnectorRepository(private val context: Context) {

    data class PendingAuth(
        val provider: Provider,
        val verifier: String,
        val deferred: CompletableDeferred<Result<OAuthEngine.Tokens>>,
    )

    private val engine = OAuthEngine()
    private val tokens = TokenStore(context)
    private val api = ConnectorClient()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pendingAuth = ConcurrentHashMap<String, PendingAuth>()

    /** Status labels, e.g. "Connected as octocat" — surfaced in the UI. */
    private val statuses = ConcurrentHashMap<Provider, String>()

    fun status(provider: Provider): String? = statuses[provider]

    fun isConnected(provider: Provider): Boolean = tokens.isConnected(provider)

    fun saveClientCredentials(provider: Provider, clientId: String, clientSecret: String) {
        tokens.saveClientCredentials(provider, clientId, clientSecret)
    }

    fun storedClientId(provider: Provider): String? = tokens.clientId(provider)

    fun storedClientSecret(provider: Provider): String? = tokens.clientSecret(provider)

    fun saveBotToken(provider: Provider, token: String) {
        tokens.saveBotToken(provider, token)
        statuses[provider] = "Bot token saved — send a test message to verify."
    }

    fun botToken(provider: Provider): String? = tokens.botToken(provider)

    /** Opens the provider's OAuth page in a browser tab and waits for the callback. */
    suspend fun connect(provider: Provider): Result<String> {
        if (provider == Provider.TELEGRAM) {
            return Result.failure(IllegalArgumentException("Telegram has no user OAuth — paste a bot token from @BotFather in Settings instead."))
        }
        val clientId = tokens.clientId(provider)
        if (clientId.isNullOrBlank()) {
            return Result.failure(IllegalStateException("First paste your own ${provider.displayName} OAuth client ID in Settings."))
        }
        val creds = OAuthEngine.Credentials(clientId, tokens.clientSecret(provider).orEmpty())
        val state = engine.newState()
        val verifier = engine.newVerifier()
        val deferred = CompletableDeferred<Result<OAuthEngine.Tokens>>()
        pendingAuth[state] = PendingAuth(provider, verifier, deferred)

        val url = engine.buildAuthorizeUrl(provider, creds, REDIRECT_URI, state, verifier)
        CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(url))

        val outcome = withTimeoutOrNull(AUTH_TIMEOUT_MS) { deferred.await() }
            ?: Result.failure(IllegalStateException("Timed out waiting for the ${provider.displayName} authorization."))
        pendingAuth.remove(state)

        return outcome.mapCatching { tokensResult ->
            tokens.save(provider, tokensResult)
            val label = when (provider) {
                Provider.GITHUB -> "Connected as " + api.githubWhoAmI(tokensResult.accessToken)
                Provider.NOTION -> "Connected — " + api.notionSearch(tokensResult.accessToken)
                else -> "Connected."
            }
            statuses[provider] = label
            label
        }.recoverCatching { failure ->
            throw failure
        }
    }

    fun onOAuthCallback(state: String?, code: String?, error: String?): Boolean {
        val pending = state?.let { pendingAuth[it] } ?: return false
        if (error != null || code.isNullOrBlank()) {
            pending.deferred.complete(Result.failure(IllegalStateException("Authorization failed: ${error ?: "no code returned"}")))
            return true
        }
        scope.launch {
            val clientId = tokens.clientId(pending.provider).orEmpty()
            val creds = OAuthEngine.Credentials(clientId, tokens.clientSecret(pending.provider).orEmpty())
            val result = runCatching {
                engine.exchangeCode(pending.provider, creds, code, REDIRECT_URI, pending.verifier)
            }
            pending.deferred.complete(result)
        }
        return true
    }

    fun disconnect(provider: Provider) {
        tokens.clear(provider)
        statuses.remove(provider)
    }

    /** Uploads a backup file to the user's Drive (drive.file scope). */
    suspend fun exportToDrive(fileName: String, bytes: ByteArray): Result<String> {
        val token = tokens.accessToken(Provider.GOOGLE_DRIVE)
            ?: return Result.failure(IllegalStateException("Connect Google Drive first."))
        return runCatching { api.driveUpload(token, fileName, bytes) }
    }

    suspend fun sendTelegram(chatId: String, text: String): Result<Boolean> {
        val token = tokens.botToken(Provider.TELEGRAM)
            ?: return Result.failure(IllegalStateException("Paste your Telegram bot token first."))
        return runCatching { api.telegramSend(token, chatId, text) }
    }

    companion object {
        const val REDIRECT_URI = "shadowcore://oauth/callback"
        const val AUTH_TIMEOUT_MS = 5 * 60_000L

        @Volatile
        private var singleton: ConnectorRepository? = null

        /** Single instance per process so callback routing works everywhere. */
        fun getInstance(context: Context): ConnectorRepository = singleton ?: synchronized(this) {
            singleton ?: ConnectorRepository(context.applicationContext).also { singleton = it }
        }
    }
}
