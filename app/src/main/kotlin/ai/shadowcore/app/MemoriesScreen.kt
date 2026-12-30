package ai.shadowcore.app

import ai.shadowcore.core.memory.EntitlementRepository
import ai.shadowcore.core.memory.MemoryFactEntity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun MemoriesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = Graph.memoryRepository

    var newText by remember { mutableStateOf("") }
    var facts by remember { mutableStateOf<List<MemoryFactEntity>>(emptyList()) }
    var exportBytes by remember { mutableStateOf<ByteArray?>(null) }
    var gateMessage by remember { mutableStateOf("") }
    var locked by remember { mutableStateOf(false) }
    val format = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault())

    fun reload() {
        scope.launch { facts = repository.all() }
    }

    LaunchedEffect(Unit) {
        val state = Graph.entitlement.state(EntitlementRepository.Feature.MEMORY_EXPORT)
        locked = !state.allowed
        gateMessage = state.message
        reload()
    }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        val bytes = exportBytes
        if (uri != null && bytes != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(bytes)
                }
            }.onSuccess {
                android.widget.Toast.makeText(context, "Backup saved", android.widget.Toast.LENGTH_SHORT).show()
            }.onFailure {
                android.widget.Toast.makeText(context, "Save failed: ${it.message}", android.widget.Toast.LENGTH_LONG).show()
            }
        }
        exportBytes = null
    }

    fun exportAndPickDestination() {
        scope.launch {
            exportBytes = repository.exportJson()
            saveLauncher.launch("shadow-core-memory-${System.currentTimeMillis()}.json")
        }
    }

    fun exportToDrive() {
        scope.launch {
            val bytes = repository.exportJson()
            val result = Graph.connectors.exportToDrive(
                "shadow-core-memory-${System.currentTimeMillis()}.json",
                bytes,
            )
            val message = result.fold({ "Uploaded to Drive (file id ${it})" }, { it.message ?: "Failed" })
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    ScreenScaffold(title = "Memories", onBack = onBack) {
        SectionNote(
            "Facts you explicitly ask Shadow Core to remember. Stored in an " +
                "SQLCipher-encrypted database on this device; the key never leaves it. " +
                "View, delete or export everything at any time.",
        )

        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = newText,
                onValueChange = { newText = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("Remember that…") },
            )
            Button(
                onClick = {
                    val text = newText.trim()
                    if (text.isNotEmpty()) {
                        scope.launch {
                            repository.remember(text)
                            newText = ""
                            reload()
                        }
                    }
                },
            ) { Text("Remember") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { exportAndPickDestination() }) { Text("Export to file") }
            OutlinedButton(
                onClick = {
                    if (locked) {
                        android.widget.Toast.makeText(context, gateMessage, android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        exportToDrive()
                    }
                },
            ) { Text("Backup to Drive") }
        }
        if (locked) {
            Text(text = gateMessage, style = MaterialTheme.typography.bodySmall)
        }

        HorizontalDivider()

        if (facts.isEmpty()) {
            SectionNote("Nothing remembered yet.")
        } else {
            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(facts, key = { it.id }) { fact ->
                    Surface(modifier = Modifier.fillMaxWidth(), tonalElevation = 1.dp) {
                        Row(modifier = Modifier.padding(12.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = fact.text, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = format.format(Date(fact.createdAt)),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            TextButton(onClick = {
                                scope.launch {
                                    repository.delete(fact.id)
                                    reload()
                                }
                            }) { Text("Delete") }
                        }
                    }
                }
            }
            OutlinedButton(onClick = {
                scope.launch {
                    repository.clear()
                    reload()
                }
            }) { Text("Forget everything") }
        }
    }
}
