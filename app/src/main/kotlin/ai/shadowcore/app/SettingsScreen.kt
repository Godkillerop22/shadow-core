package ai.shadowcore.app

import ai.shadowcore.core.memory.EntitlementRepository
import ai.shadowcore.core.memory.SecurePrefs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val entitlement = Graph.entitlement

    var geminiKey by remember { mutableStateOf("") }
    var unlockCode by remember { mutableStateOf("") }
    var generatedCode by remember { mutableStateOf("") }
    var entitlementText by remember { mutableStateOf("") }
    var unlocked by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        geminiKey = Graph.securePrefs.getString(SecurePrefs.KEY_GEMINI_API_KEY, null).orEmpty()
        val state = entitlement.state(EntitlementRepository.Feature.VOICE_LIVE)
        unlocked = state.unlocked
        entitlementText = state.message
    }

    fun refreshEntitlement() {
        scope.launch {
            val state = entitlement.state(EntitlementRepository.Feature.VOICE_LIVE)
            unlocked = state.unlocked
            entitlementText = state.message
        }
    }

    ScreenScaffold(title = "Settings", onBack = onBack) {
        Text(text = "Gemini API key", style = MaterialTheme.typography.titleMedium)
        SectionNote(
            "Live voice sessions call Google's Gemini Live API directly from this device " +
                "using your own key. It is stored encrypted on-device and never bundled, " +
                "proxied or synced by Shadow Core.",
        )
        OutlinedTextField(
            value = geminiKey,
            onValueChange = { geminiKey = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("AIza…") },
        )
        Button(onClick = {
            Graph.securePrefs.edit().putString(SecurePrefs.KEY_GEMINI_API_KEY, geminiKey.trim()).apply()
            android.widget.Toast.makeText(context, "Key saved (encrypted on-device)", android.widget.Toast.LENGTH_SHORT).show()
        }) { Text("Save key") }

        HorizontalDivider()

        Text(text = "Unlock Shadow Core", style = MaterialTheme.typography.titleMedium)
        Text(text = entitlementText, style = MaterialTheme.typography.bodyMedium)
        if (!unlocked) {
            OutlinedTextField(
                value = unlockCode,
                onValueChange = { unlockCode = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Unlock code (XXXX…16 characters)") },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    scope.launch {
                        val ok = entitlement.unlock(unlockCode)
                        android.widget.Toast.makeText(
                            context,
                            if (ok) "Unlocked — thank you!" else "That code is not valid",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                        if (ok) refreshEntitlement()
                    }
                }) { Text("Unlock") }
                OutlinedButton(onClick = { generatedCode = entitlement.generateCode() }) {
                    Text("Generate test code")
                }
            }
            if (generatedCode.isNotEmpty()) {
                Text(text = "Test code: $generatedCode", style = MaterialTheme.typography.bodySmall)
            }
        }

        HorizontalDivider()

        Text(text = "Privacy", style = MaterialTheme.typography.titleMedium)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("• No analytics SDKs. No crash reporting. Nothing about you leaves the device except what you explicitly trigger.", style = MaterialTheme.typography.bodySmall)
            Text("• Voice audio streams only to Google's Live API endpoint with your own key, during a session you started.", style = MaterialTheme.typography.bodySmall)
            Text("• Memories, history and tokens are stored encrypted on-device; export only happens when you ask.", style = MaterialTheme.typography.bodySmall)
            Text("• The entitlement system is Shadow Core's own local licensing layer and only gates features built into this app — never any third-party tool you install yourself.", style = MaterialTheme.typography.bodySmall)
        }

        HorizontalDivider()

        Text(text = "About", style = MaterialTheme.typography.titleMedium)
        Text(
            text = "Shadow Core is an original, clean-room build inspired by voice-assistant " +
                "and on-device coding-agent concepts. It contains no code, assets, strings " +
                "or UI design from any commercial or third-party app.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
