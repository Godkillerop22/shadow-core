package ai.shadowcore.core.automation

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/**
 * A generic snapshot of whatever controls are visible on screen — text,
 * descriptions, class names, bounds and interactivity. Knows nothing about
 * any specific app; works on every app's accessibility tree alike.
 */
data class ScreenNode(
    val text: String?,
    val contentDescription: String?,
    val className: String?,
    val viewId: String?,
    val bounds: Rect,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val children: List<ScreenNode>,
) {
    fun label(): String = text ?: contentDescription ?: ""

    fun visibleLabel(): String = label().trim()

    fun all(): Sequence<ScreenNode> = sequence {
        yield(this@ScreenNode)
        children.forEach { yieldAll(it.all()) }
    }

    companion object {
        fun from(
            info: AccessibilityNodeInfo,
            depth: Int = 0,
            maxDepth: Int = 12,
            maxNodes: Int = 800,
        ): ScreenNode? {
            if (depth > maxDepth || maxNodes <= 0) return null
            val bounds = Rect().also(info::getBoundsInScreen)
            val childList = ArrayList<ScreenNode>()
            var budget = maxNodes - 1
            for (index in 0 until info.childCount) {
                val child = info.getChild(index) ?: continue
                val mapped = from(child, depth + 1, maxDepth, budget)
                if (mapped != null) {
                    childList.add(mapped)
                    budget -= countNodes(mapped)
                }
            }
            return ScreenNode(
                text = info.text?.toString(),
                contentDescription = info.contentDescription?.toString(),
                className = info.className?.toString(),
                viewId = info.viewIdResourceName,
                bounds = bounds,
                clickable = info.isClickable,
                editable = info.isEditable,
                scrollable = info.isScrollable,
                children = childList,
            )
        }

        private fun countNodes(node: ScreenNode): Int = node.all().count()
    }
}
