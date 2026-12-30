package ai.shadowcore.core.agent

/**
 * CLIs the user can opt into from the builder screen. Each one must be
 * installed and signed into by the user inside Termux; Shadow Core only
 * provides the launch button and shows the output. Arg shapes follow each
 * tool's documented non-interactive mode and can be tuned per tool.
 */
data class AgentTool(
    val id: String,
    val displayName: String,
    val binaryName: String,
    val blurb: String,
    val argsForPrompt: (String) -> List<String>,
)

object AgentToolRegistry {

    val tools: List<AgentTool> = listOf(
        AgentTool(
            id = "opencode",
            displayName = "OpenCode",
            binaryName = "opencode",
            blurb = "Free / bring-your-own-key coding agent CLI",
            argsForPrompt = { prompt -> listOf("run", prompt) },
        ),
        AgentTool(
            id = "claude",
            displayName = "Claude Code",
            binaryName = "claude",
            blurb = "Anthropic's CLI — you sign in yourself inside Termux",
            argsForPrompt = { prompt -> listOf("-p", prompt) },
        ),
        AgentTool(
            id = "codex",
            displayName = "Codex CLI",
            binaryName = "codex",
            blurb = "OpenAI's CLI — you sign in yourself inside Termux",
            argsForPrompt = { prompt -> listOf("exec", prompt) },
        ),
        AgentTool(
            id = "rea",
            displayName = "REA",
            binaryName = "rea",
            blurb = "Android reverse-engineering MCP (morluto/rea, MIT)",
            argsForPrompt = { prompt -> listOf(prompt) },
        ),
        AgentTool(
            id = "craft-anything",
            displayName = "Craft Anything",
            binaryName = "craft-anything",
            blurb = "Study shipped software (storytold/craft-anything)",
            argsForPrompt = { prompt -> listOf(prompt) },
        ),
    )

    fun byId(id: String): AgentTool? = tools.firstOrNull { it.id == id }
}
