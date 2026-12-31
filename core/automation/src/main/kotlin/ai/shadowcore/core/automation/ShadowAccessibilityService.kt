package ai.shadowcore.core.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine


/**
 * Generic accessibility automation. Reads whatever is visible on screen and,
 * only when the user asks, can:
 *   - tap a control by matching its visible text or description,
 *   - tap arbitrary coordinates,
 *   - type into a focused or named field,
 *   - scroll, go back, and open installed apps,
 *   - reply to notifications (see [ShadowNotificationListener]).
 *
 * Every action is classified by [ActionPolicy]; anything SEND/PAY/DELETE
 * first shows a confirmation dialog ([ConfirmationFlow]), and every action
 * is written to [AutomationDb] so the user can review and revoke.
 */
class ShadowAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var current: ShadowAccessibilityService? = null
            private set

        val isReady: Boolean get() = current != null
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onServiceConnected() {
        super.onServiceConnected()
        current = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        current = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        scope.cancel()
        current = null
        super.onDestroy()
    }

    // ---- reading the screen ----

    fun snapshot(maxDepth: Int = 12): ScreenNode? {
        val root = rootInActiveWindow ?: return null
        return ScreenNode.from(root, maxDepth = maxDepth)
    }

    fun visibleTexts(limit: Int = 200): List<String> {
        val tree = snapshot() ?: return emptyList()
        return tree.all()
            .mapNotNull { node -> node.visibleLabel().takeIf(String::isNotEmpty) }
            .distinct()
            .take(limit)
            .toList()
    }

    // ---- actions ----

    suspend fun tapByText(label: String): Result<Unit> = runAction("TAP", label) {
        val node = findClickableForLabel(label)
            ?: return@runAction false
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    suspend fun tapAt(x: Int, y: Int): Result<Unit> = runAction("TAP", "($x, $y)") {
        dispatchTap(x, y)
    }

    suspend fun typeIntoField(label: String, text: String): Result<Unit> =
        runAction("TYPE", "$label ← \"$text\"") {
            val field = findEditableForLabel(label)
                ?: rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: return@runAction false
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }

    suspend fun scrollForward(): Result<Unit> = runAction("SCROLL", "scroll forward") {
        val scrollable = snapshot()?.all()?.firstOrNull { it.scrollable }?.bounds
        if (scrollable != null) {
            dispatchSwipe(scrollable.centerX(), scrollable.centerY(), scrollable.centerX(), scrollable.centerY() - 300)
        } else {
            rootInActiveWindow?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) ?: false
        }
    }

    suspend fun scrollBackward(): Result<Unit> = runAction("SCROLL", "scroll backward") {
        val scrollable = snapshot()?.all()?.firstOrNull { it.scrollable }?.bounds
        if (scrollable != null) {
            dispatchSwipe(scrollable.centerX(), scrollable.centerY(), scrollable.centerX(), scrollable.centerY() + 300)
        } else {
            rootInActiveWindow?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) ?: false
        }
    }

    fun goBack() {
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    fun openApp(packageName: String): Boolean {
        val launch = packageManager.getLaunchIntentForPackage(packageName) ?: return false
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { startActivity(launch) }.isSuccess
    }

    // ---- internals ----

    private suspend fun runAction(
        actionType: String,
        target: String,
        perform: suspend () -> Boolean,
    ): Result<Unit> {
        val service = this
        val category = ActionPolicy.classify(target)
        val packageName = rootInActiveWindow?.packageName?.toString().orEmpty()

        if (ActionPolicy.requiresConfirmation(category)) {
            val approved = ConfirmationFlow.request(
                context = service,
                actionType = actionType,
                target = target,
                risk = ActionPolicy.describe(category),
            )
            if (!approved) {
                log(actionType, target, packageName, category, "DECLINED")
                return Result.failure(SecurityException("You declined this action"))
            }
        }

        val outcome = runCatching { perform() }.getOrElse { failure ->
            log(actionType, target, packageName, category, "FAILED")
            return Result.failure(failure)
        }
        log(actionType, target, packageName, category, if (outcome) "EXECUTED" else "FAILED")
        return if (outcome) {
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("The control did not respond to $actionType"))
        }
    }

    private fun log(
        actionType: String,
        target: String,
        packageName: String,
        category: ActionPolicy.Category,
        status: String,
    ) {
        scope.launch {
            AutomationDb.get(this@ShadowAccessibilityService).historyDao().insert(
                AutomationHistoryEntity(
                    timestamp = System.currentTimeMillis(),
                    actionType = actionType,
                    target = target.take(300),
                    packageName = packageName,
                    riskCategory = category.name,
                    status = status,
                ),
            )
        }
    }

    private fun findClickableForLabel(label: String): AccessibilityNodeInfo? {
        val matches = findByLabel(label)
        return matches.firstOrNull { it.isClickable }
            ?: matches.firstOrNull()?.clickableAncestor()
    }

    private fun findEditableForLabel(label: String): AccessibilityNodeInfo? {
        val matches = findByLabel(label)
        return matches.firstOrNull { it.isEditable }
            ?: matches.firstOrNull()?.editableAncestor()
    }

    private fun findByLabel(label: String): List<AccessibilityNodeInfo> {
        val root = rootInActiveWindow ?: return emptyList()
        val wanted = label.trim().lowercase()
        if (wanted.isEmpty()) return emptyList()
        val results = ArrayList<AccessibilityNodeInfo>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && results.size < 10) {
            val node = queue.removeFirst() ?: continue
            val nodeText = node.text?.toString()?.trim()?.lowercase().orEmpty()
            val description = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            if ((nodeText.isNotEmpty() && nodeText.contains(wanted)) ||
                (description.isNotEmpty() && description.contains(wanted))
            ) {
                results.add(node)
            }
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let { queue.add(it) }
            }
        }
        return results
    }

    private fun AccessibilityNodeInfo.clickableAncestor(): AccessibilityNodeInfo? {
        var node: AccessibilityNodeInfo? = this
        repeat(5) {
            node = node?.parent ?: return null
            if (node?.isClickable == true) return node
        }
        return null
    }

    private fun AccessibilityNodeInfo.editableAncestor(): AccessibilityNodeInfo? {
        var node: AccessibilityNodeInfo? = this
        repeat(5) {
            node = node?.parent ?: return null
            if (node?.isEditable == true) return node
        }
        return null
    }

    private suspend fun dispatchTap(x: Int, y: Int): Boolean {
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 60))
            .build()
        return dispatchGestureAwaiting(gesture)
    }

    private suspend fun dispatchSwipe(fromX: Int, fromY: Int, toX: Int, toY: Int): Boolean {
        val path = Path().apply {
            moveTo(fromX.toFloat(), fromY.toFloat())
            lineTo(toX.toFloat(), toY.toFloat())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 220))
            .build()
        return dispatchGestureAwaiting(gesture)
    }

    private suspend fun dispatchGestureAwaiting(gesture: GestureDescription): Boolean =
        suspendCancellableCoroutine { continuation ->
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (continuation.isActive) continuation.resumeWith(Result.success(true))
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (continuation.isActive) continuation.resumeWith(Result.success(false))
                    }
                },
                null,
            )
            if (!dispatched && continuation.isActive) continuation.resumeWith(Result.success(false))
        }
}
