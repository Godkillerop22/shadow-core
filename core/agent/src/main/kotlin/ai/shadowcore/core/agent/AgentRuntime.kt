package ai.shadowcore.core.agent

/** A capability the agent can invoke while working on a task. */
interface AgentTool {
    val name: String
    suspend fun run(input: String): String
}

/** A task handed to the agent, expressed in natural language. */
data class AgentTask(val instruction: String)

/**
 * Minimal on-device agent runtime: takes a task, runs tools against it and
 * returns a summary. Planning strategies and model backends plug in later.
 */
interface AgentRuntime {
    suspend fun run(task: AgentTask, tools: List<AgentTool> = emptyList()): String
}

/** Runs every tool once, in order, and joins their output. */
class SequentialAgentRuntime : AgentRuntime {
    override suspend fun run(task: AgentTask, tools: List<AgentTool>): String {
        val outputs = tools.map { tool -> "${tool.name}: ${tool.run(task.instruction)}" }
        return if (outputs.isEmpty()) task.instruction else outputs.joinToString(separator = "\n")
    }
}
