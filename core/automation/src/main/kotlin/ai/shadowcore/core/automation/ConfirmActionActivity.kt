package ai.shadowcore.core.automation

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle

/**
 * The one-and-only confirmation step before Shadow Core performs anything
 * that could send, pay or delete. Shows exactly what will happen and which
 * risk category the action fell into. Declining (or ignoring) cancels.
 */
class ConfirmActionActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val requestId = intent.getLongExtra(ConfirmationFlow.EXTRA_REQUEST_ID, -1)
        val actionType = intent.getStringExtra(ConfirmationFlow.EXTRA_ACTION_TYPE) ?: "ACTION"
        val target = intent.getStringExtra(ConfirmationFlow.EXTRA_TARGET).orEmpty()
        val risk = intent.getStringExtra(ConfirmationFlow.EXTRA_RISK).orEmpty()

        if (requestId <= 0 || savedInstanceState != null) {
            ConfirmationFlow.complete(requestId, false)
            finish()
            return
        }

        val message = buildString {
            append("Shadow Core wants to perform a ")
            append(actionType)
            append(" action:\n\n“")
            append(target)
            append("”\n\n")
            append(risk.ifBlank { "Review this action before allowing it." })
            append("\n\nAllow it once?")
        }

        AlertDialog.Builder(this)
            .setTitle("Confirm before Shadow Core acts")
            .setMessage(message)
            .setPositiveButton("Allow once") { _, _ ->
                ConfirmationFlow.complete(requestId, true)
                finish()
            }
            .setNegativeButton("Cancel") { _, _ ->
                ConfirmationFlow.complete(requestId, false)
                finish()
            }
            .setOnCancelListener {
                ConfirmationFlow.complete(requestId, false)
                finish()
            }
            .show()
    }
}
