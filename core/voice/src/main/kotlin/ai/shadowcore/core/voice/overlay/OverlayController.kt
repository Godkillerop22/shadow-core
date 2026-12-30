package ai.shadowcore.core.voice.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import kotlin.math.abs

/**
 * Adds and removes the floating orb window (TYPE_APPLICATION_OVERLAY).
 * Drag to move it, tap to start/stop a session, long-press to dismiss.
 * The caller must verify Settings.canDrawOverlays(context) first.
 */
class OverlayController(
    private val context: Context,
    private val onTap: () -> Unit,
    private val onLongPress: () -> Unit,
) {

    private val windowManager =
        context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var orb: OrbView? = null

    val isShowing: Boolean get() = orb != null

    @SuppressLint("ClickableViewAccessibility")
    fun show(initialX: Int = 40, initialY: Int = 220) {
        if (orb != null) return
        val size = (72 * context.resources.displayMetrics.density).toInt()
        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = initialX
            y = initialY
        }

        val view = OrbView(context)
        var downX = 0f
        var downY = 0f
        var moved = false
        var longFired = false
        val longPressRunnable = Runnable {
            if (!moved && !longFired) {
                longFired = true
                onLongPress()
            }
        }

        view.setOnTouchListener { overlayView, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    moved = false
                    longFired = false
                    mainHandler.postDelayed(longPressRunnable, LONG_PRESS_MS)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (!moved && (abs(dx) > SLOP || abs(dy) > SLOP)) {
                        moved = true
                        mainHandler.removeCallbacks(longPressRunnable)
                    }
                    if (moved) {
                        params.x += dx.toInt()
                        params.y += dy.toInt()
                        downX = event.rawX
                        downY = event.rawY
                        runCatching { windowManager.updateViewLayout(overlayView, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    if (event.actionMasked == MotionEvent.ACTION_UP && !moved && !longFired) {
                        onTap()
                    }
                    true
                }
                else -> false
            }
        }

        runCatching { windowManager.addView(view, params) }
            .onSuccess { orb = view }
    }

    fun setActive(active: Boolean) {
        orb?.active = active
    }

    fun dismiss() {
        orb?.let { current ->
            runCatching { windowManager.removeView(current) }
        }
        orb = null
    }

    private companion object {
        const val LONG_PRESS_MS = 600L
        const val SLOP = 12f
    }
}
