package ai.shadowcore.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ai.shadowcore.core.memory.EntitlementRepository

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppRoot()
                }
            }
        }
    }
}

private enum class ScreenNav { HOME, VOICE, AUTOMATION, HISTORY, BUILDER, CONNECTORS, MEMORIES, SETTINGS }

@Composable
private fun AppRoot() {
    var current by rememberSaveable { mutableStateOf(ScreenNav.HOME) }
    BackHandler(enabled = current != ScreenNav.HOME) { current = ScreenNav.HOME }
    when (current) {
        ScreenNav.HOME -> HomeScreen(onOpen = { current = it })
        ScreenNav.VOICE -> VoiceScreen(onBack = { current = ScreenNav.HOME })
        ScreenNav.AUTOMATION -> AutomationScreen(onBack = { current = ScreenNav.HOME }, onOpenHistory = { current = ScreenNav.HISTORY })
        ScreenNav.HISTORY -> HistoryScreen(onBack = { current = ScreenNav.HOME })
        ScreenNav.BUILDER -> BuilderScreen(onBack = { current = ScreenNav.HOME })
        ScreenNav.CONNECTORS -> ConnectorsScreen(onBack = { current = ScreenNav.HOME })
        ScreenNav.MEMORIES -> MemoriesScreen(onBack = { current = ScreenNav.HOME })
        ScreenNav.SETTINGS -> SettingsScreen(onBack = { current = ScreenNav.HOME })
    }
}

@Composable
private fun HomeScreen(onOpen: (ScreenNav) -> Unit) {
    var trialBanner by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val state = Graph.entitlement.state(EntitlementRepository.Feature.VOICE_LIVE)
        trialBanner = if (state.unlocked) "Unlocked — all Shadow Core features available"
        else state.message
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Text(text = "Shadow Core", style = MaterialTheme.typography.headlineLarge)
        Text(
            text = "Original voice assistant + on-device agent",
            style = MaterialTheme.typography.bodyMedium,
        )
        if (trialBanner.isNotEmpty()) {
            Text(text = trialBanner, style = MaterialTheme.typography.bodySmall)
        }
        FeatureCard("Voice assistant", "Wake phrase, floating orb, live duplex sessions") { onOpen(ScreenNav.VOICE) }
        FeatureCard("Automation", "Screen actions with confirmations and history") { onOpen(ScreenNav.AUTOMATION) }
        FeatureCard("Builder", "Run your own coding CLIs and see their output") { onOpen(ScreenNav.BUILDER) }
        FeatureCard("Connectors", "GitHub, Google Drive, Notion, Telegram") { onOpen(ScreenNav.CONNECTORS) }
        FeatureCard("Memories", "Encrypted facts you asked me to remember") { onOpen(ScreenNav.MEMORIES) }
        FeatureCard("Settings", "API keys, entitlement, privacy") { onOpen(ScreenNav.SETTINGS) }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun FeatureCard(title: String, subtitle: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 2.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun ScreenScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButtonSimple("← Back", onBack)
            Spacer(Modifier.width(8.dp))
            Text(text = title, style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(12.dp))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun TextButtonSimple(text: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick) {
        Text(text)
    }
}

@Composable
fun SectionNote(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodySmall)
}
