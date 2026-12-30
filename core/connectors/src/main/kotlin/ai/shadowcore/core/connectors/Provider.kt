package ai.shadowcore.core.connectors

/**
 * Connectable services. Every OAuth endpoint points at the provider's own
 * official authorization server, and the client id / secret belong to the
 * OAuth app **the user registers themselves** and pastes into Settings.
 * Shadow Core never bundles, shares or proxies credentials.
 *
 * Telegram has no user-facing OAuth API; it is connected with a bot token
 * the user creates with @BotFather and pastes into Settings.
 */
enum class Provider(
    val displayName: String,
    val authorizeUrl: String,
    val tokenUrl: String,
    val defaultScopes: String,
    val usesPkce: Boolean,
    val usesBasicAuth: Boolean,
    val needsSecret: Boolean,
) {
    GITHUB(
        displayName = "GitHub",
        authorizeUrl = "https://github.com/login/oauth/authorize",
        tokenUrl = "https://github.com/login/oauth/access_token",
        defaultScopes = "repo read:user",
        usesPkce = true,
        usesBasicAuth = false,
        needsSecret = false,
    ),
    GOOGLE_DRIVE(
        displayName = "Google Drive",
        authorizeUrl = "https://accounts.google.com/o/oauth2/v2/auth",
        tokenUrl = "https://oauth2.googleapis.com/token",
        defaultScopes = "https://www.googleapis.com/auth/drive.file",
        usesPkce = true,
        usesBasicAuth = false,
        needsSecret = false,
    ),
    NOTION(
        displayName = "Notion",
        authorizeUrl = "https://api.notion.com/v1/oauth/authorize",
        tokenUrl = "https://api.notion.com/v1/oauth/token",
        defaultScopes = "",
        usesPkce = false,
        usesBasicAuth = true,
        needsSecret = true,
    ),
    TELEGRAM(
        displayName = "Telegram",
        authorizeUrl = "",
        tokenUrl = "",
        defaultScopes = "",
        usesPkce = false,
        usesBasicAuth = false,
        needsSecret = false,
    ),
}
