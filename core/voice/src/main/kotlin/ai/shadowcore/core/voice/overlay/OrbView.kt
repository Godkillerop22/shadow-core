package ai.shadowcore.core.voice.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View

/**
 * The floating orb: an original soft-gradient circle that glows while a
 * live session is active. Drawn entirely in code — no third-party art.
 */
class OrbView(context: Context) : View(context) {

    var active: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 6f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val radius = minOf(cx, cy) * 0.62f
        val colors = if (active) {
            intArrayOf(0xFFB3E7FF.toInt(), 0xFF3D6BFF.toInt(), 0xFF12151C.toInt())
        } else {
            intArrayOf(0xFFC9CDD6.toInt(), 0xFF5A6070.toInt(), 0xFF14171C.toInt())
        }
        fillPaint.shader = RadialGradient(
            cx, cy - radius / 3f, radius * 1.25f,
            colors, floatArrayOf(0f, 0.75f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(cx, cy, radius, fillPaint)
        ringPaint.color = if (active) 0x88FFFFFF.toInt() else 0x33FFFFFF.toInt()
        canvas.drawCircle(cx, cy, radius + 10f, ringPaint)
    }
}
