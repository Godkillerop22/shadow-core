package ai.shadowcore.core.agent

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * In-memory chat state for the builder screen: user posts a prompt for a
 * chosen CLI, the command runs in Termux and its output is appended to the
 * transcript. Plain callbacks keep this free of Android lifecycle deps.
 */
class BuilderSession(private val bridge: TermuxBridge) {

    enum class Role { USER, TOOL, SYSTEM }

    data class Message(
        val role: Role,
        val text: String,
        val toolId: String? = null,
        val running: Boolean = false,
    )

    var changed: (() -> Unit)? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val entries = mutableListOf<Message>()

    @Volatile
    private var inFlight = false

    val messages: List<Message> get() = entries.toList()

    val busy: Boolean get() = inFlight

    fun systemNotice(text: String) {
        entries += Message(Role.SYSTEM, text)
        changed?.invoke()
    }

    fun postPrompt(tool: AgentTool, prompt: String) {
        entries += Message(Role.USER, prompt, tool.id)
        if (inFlight) {
            entries += Message(Role.SYSTEM, "A command is already running — wait for it to finish before starting another one.")
            changed?.invoke()
            return
        }
        inFlight = true
        val runningIndex = entries.size
        entries += Message(Role.TOOL, "Running ${tool.displayName}…", tool.id, running = true)
        changed?.invoke()

        scope.launch {
            val result = bridge.run(tool.binaryName, tool.argsForPrompt(prompt), listener = null, toolId = tool.id)
            val formatted = result.formatted(tool.displayName)
            scope.launch {
                if (runningIndex in entries.indices) {
                    entries[runningIndex] = Message(Role.TOOL, formatted, tool.id)
                } else {
                    entries += Message(Role.TOOL, formatted, tool.id)
                }
                inFlight = false
                changed?.invoke()
            }
        }
    }

    fun clear() {
        if (inFlight) return
        entries.clear()
        changed?.invoke()
    }

    fun close() {
        scope.cancel()
    }
}
