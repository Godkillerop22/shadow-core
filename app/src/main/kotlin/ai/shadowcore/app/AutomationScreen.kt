package ai.shadowcore.app

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import ai.shadowcore.core.automation.ShadowAccessibilityService
import ai.shadowcore.core.automation.ShadowNotificationListener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AutomationScreen(onBack: () -> Unit, onOpenHistory: () -> Unit) {
    val context = LocalContext.current

    ScreenScaffold(title = "Automation", onBack = onBack) {
        Text(text = "What this can do (exactly)", style = MaterialTheme.typography.titleMedium)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("• Read the text and controls visible on your screen", style = MaterialTheme.typography.bodySmall)
            Text("• Tap a control by matching its visible text or description", style = MaterialTheme.typography.bodySmall)
            Text("• Tap coordinates, type into fields, scroll, go back", style = MaterialTheme.typography.bodySmall)
            Text("• Open any app you have installed, when you ask", style = MaterialTheme.typography.bodySmall)
            Text("• Read incoming notifications and reply through the app's own reply box", style = MaterialTheme.typography.bodySmall)
            Text("• Always ask you to confirm before anything that could SEND, PAY or DELETE", style = MaterialTheme.typography.bodySmall)
        }

        SectionNote(
            "It works generically with any app's visible controls and never targets one " +
                "specific app's private UI. Every action is logged to a history screen " +
                "you can review, and everything stays on this device.",
        )

        Text(
            text = if (ShadowAccessibilityService.isReady) {
                "Accessibility service: connected"
            } else {
                "Accessibility service: not enabled yet"
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
            Text("Enable in accessibility settings")
        }

        Text(
            text = if (ShadowNotificationListener.isReady) {
                "Notification listener: connected"
            } else {
                "Notification listener: not enabled yet"
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }) {
            Text("Enable in notification settings")
        }

        OutlinedButton(onClick = onOpenHistory) { Text("Open action history") }
    }
}

@Composable
fun HistoryScreen(onBack: () -> Unit) {
    val entries by Graph.automationHistoryDao.recent().collectAsState(initial = emptyList())
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val format = SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault())

    ScreenScaffold(title = "Action history", onBack = onBack) {
        SectionNote(
            "Every automated action lands here. Delete any row to revoke it from the " +
                "log; clearing all wipes the history from this device.",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { scope.launch { Graph.automationHistoryDao.clear() } }) {
                Text("Clear all")
            }
        }
        if (entries.isEmpty()) {
            SectionNote("No automated actions yet.")
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(entries, key = { it.id }) { entry ->
                    Surface(modifier = Modifier.fillMaxWidth(), tonalElevation = 1.dp) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "${entry.actionType} · ${entry.riskCategory} · ${entry.status}",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                TextButton(onClick = {
                                    scope.launch { Graph.automationHistoryDao.delete(entry.id) }
                                }) { Text("Delete") }
                            }
                            Text(text = entry.target, style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = "${entry.packageName} · ${format.format(Date(entry.timestamp))}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
