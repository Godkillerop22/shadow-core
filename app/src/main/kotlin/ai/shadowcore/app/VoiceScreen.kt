package ai.shadowcore.app

import ai.shadowcore.core.memory.EntitlementRepository
import ai.shadowcore.core.memory.SecurePrefs
import ai.shadowcore.core.voice.AssistantLanguage
import ai.shadowcore.core.voice.VoiceForegroundService
import ai.shadowcore.core.voice.VoicePersona
import ai.shadowcore.core.voice.VoiceSettings
import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

@Composable
fun VoiceScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = Graph.voiceSettings

    var wakePhrase by remember { mutableStateOf(settings.wakePhrase) }
    var modelId by remember { mutableStateOf(settings.modelId) }
    var persona by remember { mutableStateOf(settings.persona) }
    var language by remember { mutableStateOf(settings.language) }
    var localBargeIn by remember { mutableStateOf(settings.localBargeIn) }
    var orbEnabled by remember { mutableStateOf(settings.orbEnabled) }
    var hasMic by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED,
        )
    }
    var entitlementText by remember { mutableStateOf("") }
    var locked by remember { mutableStateOf(false) }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMic = granted
    }
    val notificationsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val state = Graph.entitlement.state(EntitlementRepository.Feature.VOICE_LIVE)
        locked = !state.allowed
        entitlementText = state.message
    }

    fun refreshService() = VoiceForegroundService.refresh(context)

    ScreenScaffold(title = "Voice assistant", onBack = onBack) {
        if (locked) {
            Text(
                text = "$entitlementText — open Settings to unlock.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        SectionNote(
            "Say your wake phrase (or tap the orb) to start a live duplex session. " +
                "Recent turns are stored on-device; audio goes only to Google's Live API " +
                "using the key you paste in Settings.",
        )

        Text(text = "Wake phrase", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = wakePhrase,
                onValueChange = { wakePhrase = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("e.g. ${VoiceSettings.DEFAULT_WAKE}") },
            )
            Button(onClick = {
                settings.wakePhrase = wakePhrase
                refreshService()
            }) { Text("Save") }
        }

        Text(text = "Voice persona", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VoicePersona.entries.forEach { option ->
                FilterChip(
                    selected = persona == option,
                    onClick = {
                        persona = option
                        settings.persona = option
                        refreshService()
                    },
                    label = { Text(option.label) },
                )
            }
        }

        Text(text = "Language", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistantLanguage.entries.forEach { option ->
                FilterChip(
                    selected = language == option,
                    onClick = {
                        language = option
                        settings.language = option
                        refreshService()
                    },
                    label = { Text(option.label) },
                )
            }
        }

        Text(text = "Live model", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = modelId,
                onValueChange = { modelId = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("model id") },
            )
            Button(onClick = {
                settings.modelId = modelId
                refreshService()
            }) { Text("Save") }
        }

        SettingSwitch(
            title = "Local barge-in assist",
            subtitle = "Duck playback instantly when the mic spikes while I am speaking",
            checked = localBargeIn,
            onChecked = {
                localBargeIn = it
                settings.localBargeIn = it
            },
        )
        SettingSwitch(
            title = "Floating orb overlay",
            subtitle = "A draggable orb over any app; tap to talk",
            checked = orbEnabled,
            onChecked = {
                orbEnabled = it
                settings.orbEnabled = it
                refreshService()
            },
        )
        if (!Settings.canDrawOverlays(context)) {
            OutlinedButton(onClick = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}"),
                    ),
                )
            }) { Text("Allow \"Display over other apps\"") }
        }

        Text(
            text = if (hasMic) "Microphone permission granted" else "Microphone permission needed",
            style = MaterialTheme.typography.bodySmall,
        )
        if (!hasMic) {
            Button(onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }) {
                Text("Grant microphone")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                if (locked) {
                    android.widget.Toast.makeText(context, entitlementText, android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    VoiceForegroundService.start(context)
                    android.widget.Toast.makeText(context, "Voice service started", android.widget.Toast.LENGTH_SHORT).show()
                }
            }) { Text("Start listening") }
            OutlinedButton(onClick = {
                VoiceForegroundService.stop(context)
                android.widget.Toast.makeText(context, "Voice service stopped", android.widget.Toast.LENGTH_SHORT).show()
            }) { Text("Stop") }
        }

        Text(text = "Recent turns (on-device)", style = MaterialTheme.typography.titleMedium)
        val turns by Graph.voiceTurnDao.recent(10).collectAsState(initial = emptyList())
        if (turns.isEmpty()) {
            SectionNote("No turns recorded yet.")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                turns.forEach { turn ->
                    Text(
                        text = "${turn.role}: ${turn.text}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitch(title: String, subtitle: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}
