package ai.shadowcore.app

import ai.shadowcore.core.connectors.Provider
import ai.shadowcore.core.memory.EntitlementRepository
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun ConnectorsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val connectors = Graph.connectors

    var locked by remember { mutableStateOf(false) }
    var gateMessage by remember { mutableStateOf("") }
    var statuses by remember { mutableStateOf(mapOf<Provider, String>()) }

    LaunchedEffect(Unit) {
        val state = Graph.entitlement.state(EntitlementRepository.Feature.CONNECTORS)
        locked = !state.allowed
        gateMessage = state.message
    }

    fun refreshStatuses() {
        statuses = Provider.entries.associateWith { provider ->
            when {
                connectors.isConnected(provider) -> connectors.status(provider) ?: "Connected"
                else -> "Not connected"
            }
        }
    }

    LaunchedEffect(Unit) { refreshStatuses() }

    fun report(result: Result<*>) {
        val message = result.fold({ it.toString() }, { it.message ?: "Failed" })
        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
        refreshStatuses()
    }

    ScreenScaffold(title = "Connectors", onBack = onBack) {
        if (locked) {
            Text(text = "$gateMessage — open Settings to unlock.", style = MaterialTheme.typography.bodyMedium)
        }
        SectionNote(
            "You register your own OAuth application with each provider and paste its " +
                "client id here (plus the secret where the provider requires one). Tokens " +
                "are stored encrypted on this device. Shadow Core never ships or proxies " +
                "a shared credential. Telegram has no user OAuth — it uses a bot token " +
                "you create with @BotFather.",
        )

        Provider.entries.forEach { provider ->
            Surface(modifier = Modifier.fillMaxWidth(), tonalElevation = 1.dp) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = provider.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(text = statuses[provider] ?: "Not connected", style = MaterialTheme.typography.bodySmall)

                    if (provider == Provider.TELEGRAM) {
                        TelegramSection(
                            enabled = !locked,
                            onSave = { token, chatId ->
                                connectors.saveBotToken(provider, token)
                                refreshStatuses()
                            },
                            onSendTest = { chatId ->
                                scope.launch { report(connectors.sendTelegram(chatId, "Shadow Core test message")) }
                            },
                        )
                    } else {
                        OAuthSection(
                            provider = provider,
                            enabled = !locked,
                            connectors = connectors,
                            onSaved = { refreshStatuses() },
                        )
                    }
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun OAuthSection(
    provider: Provider,
    enabled: Boolean,
    connectors: ai.shadowcore.core.connectors.ConnectorRepository,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var clientId by remember(provider) { mutableStateOf("") }
    var clientSecret by remember(provider) { mutableStateOf("") }

    // Prefill from encrypted storage once.
    LaunchedEffect(provider) {
        clientId = connectors.storedClientId(provider).orEmpty()
        clientSecret = connectors.storedClientSecret(provider).orEmpty()
    }

    OutlinedTextField(
        value = clientId,
        onValueChange = { clientId = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        enabled = enabled,
        label = { Text("Your ${provider.displayName} OAuth client ID") },
    )
    if (provider.needsSecret) {
        OutlinedTextField(
            value = clientSecret,
            onValueChange = { clientSecret = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = enabled,
            label = { Text("Your ${provider.displayName} OAuth client secret") },
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            enabled = enabled && clientId.isNotBlank(),
            onClick = {
                connectors.saveClientCredentials(provider, clientId, clientSecret)
                onSaved()
                android.widget.Toast.makeText(context, "Credentials saved (encrypted on-device)", android.widget.Toast.LENGTH_SHORT).show()
            },
        ) { Text("Save credentials") }
        OutlinedButton(
            enabled = enabled && clientId.isNotBlank(),
            onClick = {
                connectors.saveClientCredentials(provider, clientId, clientSecret)
                scope.launch {
                    val result = connectors.connect(provider)
                    report2(context, result)
                }
            },
        ) { Text("Connect") }
        OutlinedButton(enabled = enabled, onClick = {
            connectors.disconnect(provider)
            onSaved()
            android.widget.Toast.makeText(context, "Disconnected", android.widget.Toast.LENGTH_SHORT).show()
        }) { Text("Disconnect") }
    }
}

@Composable
private fun TelegramSection(
    enabled: Boolean,
    onSave: (String, String) -> Unit,
    onSendTest: (String) -> Unit,
) {
    var botToken by remember { mutableStateOf("") }
    var chatId by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        botToken = TokenReader.botToken() ?: ""
    }

    OutlinedTextField(
        value = botToken,
        onValueChange = { botToken = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        enabled = enabled,
        label = { Text("Bot token from @BotFather") },
    )
    OutlinedTextField(
        value = chatId,
        onValueChange = { chatId = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        enabled = enabled,
        label = { Text("Your chat id (message the bot, then check getUpdates)") },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            enabled = enabled && botToken.isNotBlank(),
            onClick = { onSave(botToken, chatId) },
        ) { Text("Save token") }
        OutlinedButton(
            enabled = enabled && chatId.isNotBlank(),
            onClick = { onSendTest(chatId) },
        ) { Text("Send test message") }
    }
}

/** Read-through helper so composables never touch SecurePrefs directly. */
private object TokenReader {
    fun botToken(): String? = Graph.connectors.botToken(Provider.TELEGRAM)
}

private fun report2(context: android.content.Context, result: Result<*>) {
    val message = result.fold({ it.toString() }, { it.message ?: "Failed" })
    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
}
