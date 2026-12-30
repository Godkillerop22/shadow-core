package ai.shadowcore.app

import ai.shadowcore.core.agent.AgentToolRegistry
import ai.shadowcore.core.agent.TermuxBridge
import ai.shadowcore.core.memory.EntitlementRepository
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun BuilderScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val session = Graph.agentSession
    var toolId by remember { mutableStateOf(AgentToolRegistry.tools.first().id) }
    var prompt by remember { mutableStateOf("") }
    var tick by remember { mutableIntStateOf(0) }
    var gateMessage by remember { mutableStateOf("") }
    var locked by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        session.changed = { tick++ }
        val state = Graph.entitlement.state(EntitlementRepository.Feature.AGENT_TOOLS)
        locked = !state.allowed
        gateMessage = state.message
    }

    val termuxInstalled = remember { TermuxBridge.isTermuxInstalled(context) }
    val hasPermission = remember { TermuxBridge.hasRunCommandPermission(context) }
    val tool = remember(toolId) { AgentToolRegistry.byId(toolId) ?: AgentToolRegistry.tools.first() }
    val messages = remember(tick) { session.messages }

    ScreenScaffold(title = "Builder", onBack = onBack) {
        if (locked) {
            Text(text = "$gateMessage — open Settings to unlock.", style = MaterialTheme.typography.bodyMedium)
        }
        SectionNote(
            "This screen launches command-line coding tools inside Termux — the same way " +
                "a terminal would. You install and sign into each tool yourself; Shadow Core " +
                "never bundles, cracks or bypasses any tool's own licensing.",
        )

        if (!termuxInstalled) {
            Text(
                text = "Termux is not installed. Install the official build (F-Droid or GitHub " +
                    "releases), add the CLIs you want, then come back.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/termux/termux-app/releases")))
                }
            }) { Text("Open Termux releases") }
        } else if (!hasPermission) {
            Text(
                text = "Shadow Core needs Termux's RUN_COMMAND permission to launch your tools.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Text(text = "Tool", style = MaterialTheme.typography.titleMedium)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AgentToolRegistry.tools.forEach { candidate ->
                FilterChip(
                    selected = candidate.id == toolId,
                    onClick = { toolId = candidate.id },
                    label = { Text(candidate.displayName) },
                )
            }
        }
        Text(text = tool.blurb, style = MaterialTheme.typography.bodySmall)

        OutlinedTextField(
            value = prompt,
            onValueChange = { prompt = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("What should ${tool.displayName} do?") },
            minLines = 2,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    val text = prompt.trim()
                    if (text.isNotEmpty() && !locked) {
                        session.postPrompt(tool, text)
                        prompt = ""
                    } else if (locked) {
                        android.widget.Toast.makeText(context, gateMessage, android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                enabled = !session.busy && !locked,
            ) { Text(if (session.busy) "Running…" else "Run tool") }
            OutlinedButton(onClick = { session.clear() }, enabled = !session.busy) { Text("Clear") }
        }

        HorizontalDivider()

        if (messages.isEmpty()) {
            SectionNote("Output appears here. One command runs at a time; output is shown as the tool prints it.")
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(messages) { message ->
                    Surface(modifier = Modifier.fillMaxWidth(), tonalElevation = 1.dp) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = when (message.role) {
                                    ai.shadowcore.core.agent.BuilderSession.Role.USER -> "You"
                                    ai.shadowcore.core.agent.BuilderSession.Role.TOOL ->
                                        if (message.running) "Tool (running)" else "Tool"
                                    ai.shadowcore.core.agent.BuilderSession.Role.SYSTEM -> "System"
                                },
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Text(text = message.text, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
