package ai.shadowcore.core.automation

/** A single device-side action Shadow Core is allowed to perform. */
interface AutomationAction {
    val id: String
    val description: String
}

/**
 * Turns user intents into concrete on-device actions.
 *
 * Implementations must only carry out actions the user has explicitly granted
 * permission for, and should surface every action to the user before running it.
 */
interface AutomationEngine {
    suspend fun perform(action: AutomationAction): Result<Unit>
}

/** Placeholder engine that performs nothing; real backends plug in here. */
class NoopAutomationEngine : AutomationEngine {
    override suspend fun perform(action: AutomationAction): Result<Unit> = Result.success(Unit)
}
