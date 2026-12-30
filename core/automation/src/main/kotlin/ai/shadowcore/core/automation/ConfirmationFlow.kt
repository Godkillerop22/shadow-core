package ai.shadowcore.core.automation

import android.content.Context
import android.content.Intent
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Routes background automation actions to a visible confirmation dialog
 * ([ConfirmActionActivity]) and carries the user's answer back. Requests
 * time out as "not approved" — silence never means consent.
 */
object ConfirmationFlow {

    const val EXTRA_REQUEST_ID = "ai.shadowcore.automation.EXTRA_REQUEST_ID"
    const val EXTRA_ACTION_TYPE = "ai.shadowcore.automation.EXTRA_ACTION_TYPE"
    const val EXTRA_TARGET = "ai.shadowcore.automation.EXTRA_TARGET"
    const val EXTRA_RISK = "ai.shadowcore.automation.EXTRA_RISK"

    private const val TIMEOUT_MS = 45_000L

    private val pending = ConcurrentHashMap<Long, CompletableDeferred<Boolean>>()
    private val nextId = AtomicLong(1)

    suspend fun request(context: Context, actionType: String, target: String, risk: String): Boolean {
        val id = nextId.incrementAndGet()
        val deferred = CompletableDeferred<Boolean>()
        pending[id] = deferred
        val intent = Intent(context, ConfirmActionActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(EXTRA_REQUEST_ID, id)
            putExtra(EXTRA_ACTION_TYPE, actionType)
            putExtra(EXTRA_TARGET, target)
            putExtra(EXTRA_RISK, risk)
        }
        val shown = runCatching { context.startActivity(intent) }.isSuccess
        if (!shown) {
            pending.remove(id)
            return false
        }
        val answer = runCatching {
            withTimeoutOrNull(TIMEOUT_MS) { deferred.await() }
        }.getOrNull()
        pending.remove(id)
        return answer == true
    }

    fun complete(requestId: Long, approved: Boolean) {
        pending[requestId]?.complete(approved)
    }
}
