package ai.shadowcore.app

import ai.shadowcore.core.agent.BuilderSession
import ai.shadowcore.core.agent.TermuxBridge
import ai.shadowcore.core.automation.AutomationDb
import ai.shadowcore.core.connectors.ConnectorRepository
import ai.shadowcore.core.memory.EntitlementRepository
import ai.shadowcore.core.memory.MemoryRepository
import ai.shadowcore.core.memory.SecurePrefs
import ai.shadowcore.core.voice.VoiceSettings
import ai.shadowcore.core.voice.data.VoiceHistoryDb
import android.app.Application
import android.content.Context

/** Application entry point: wires up the tiny service locator below. */
class ShadowApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
    }
}

/**
 * Process-wide singletons. Deliberately plain — no DI framework — so the
 * whole graph is readable in one glance.
 */
object Graph {

    lateinit var appContext: Context
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    val voiceSettings: VoiceSettings by lazy { VoiceSettings(appContext) }
    val entitlement: EntitlementRepository by lazy { EntitlementRepository(appContext) }
    val memoryRepository: MemoryRepository by lazy { MemoryRepository(appContext) }
    val connectors: ConnectorRepository by lazy { ConnectorRepository.getInstance(appContext) }
    val agentSession: BuilderSession by lazy { BuilderSession(TermuxBridge(appContext)) }

    val securePrefs get() = SecurePrefs.get(appContext)
    val voiceTurnDao get() = VoiceHistoryDb.get(appContext).turnDao()
    val automationHistoryDao get() = AutomationDb.get(appContext).historyDao()
}
