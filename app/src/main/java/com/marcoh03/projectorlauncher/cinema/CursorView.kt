package com.marcoh03.projectorlauncher.cinema

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View

/**
 * A mouse pointer moved with the remote's arrows, for web pages that weren't made for a remote.
 * OK = click, holding an arrow speeds the pointer up, pushing against an edge scrolls the page.
 */
class CursorView(context: Context, private val target: View) : View(context) {
    private var x = 0f
    private var y = 0f
    private var heldSince = 0L
    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 2f * density }
    private val arrow = Path()

    init {
        isFocusable = false
        isClickable = false
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (x == 0f && y == 0f) { x = w / 2f; y = h / 2f }
    }

    override fun onDraw(canvas: Canvas) {
        val s = 22f * density
        arrow.reset()
        arrow.moveTo(x, y)
        arrow.lineTo(x, y + s)
        arrow.lineTo(x + s * 0.28f, y + s * 0.75f)
        arrow.lineTo(x + s * 0.48f, y + s * 1.1f)
        arrow.lineTo(x + s * 0.62f, y + s * 1.02f)
        arrow.lineTo(x + s * 0.42f, y + s * 0.68f)
        arrow.lineTo(x + s * 0.78f, y + s * 0.68f)
        arrow.close()
        canvas.drawPath(arrow, fill)
        canvas.drawPath(arrow, stroke)
    }

    /** Returns true if the key was used by the pointer. */
    fun onKey(event: KeyEvent): Boolean {
        val dx: Int; val dy: Int
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> { dx = -1; dy = 0 }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { dx = 1; dy = 0 }
            KeyEvent.KEYCODE_DPAD_UP -> { dx = 0; dy = -1 }
            KeyEvent.KEYCODE_DPAD_DOWN -> { dx = 0; dy = 1 }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (event.action == KeyEvent.ACTION_UP) click()
                return true
            }
            else -> return false
        }
        if (event.action != KeyEvent.ACTION_DOWN) { heldSince = 0; return true }
        val now = SystemClock.uptimeMillis()
        if (event.repeatCount == 0) heldSince = now
        val held = now - heldSince
        val step = density * when {
            held > 1200 -> 42f
            held > 500 -> 24f
            else -> 12f
        }
        val nx = x + dx * step
        val ny = y + dy * step
        val margin = 2f
        // Pushing against an edge scrolls whatever is under the pointer (the page, or a row of posters).
        if (ny < margin || ny > height - margin || nx < margin || nx > width - margin) {
            scroll(-dx * 160f * density, -dy * 160f * density)
        }
        x = nx.coerceIn(margin, width - margin)
        y = ny.coerceIn(margin, height - margin)
        hover()
        invalidate()
        return true
    }

    private fun hover() {
        val t = SystemClock.uptimeMillis()
        val e = MotionEvent.obtain(t, t, MotionEvent.ACTION_HOVER_MOVE, x, y, 0)
        e.source = InputDevice.SOURCE_MOUSE
        target.dispatchGenericMotionEvent(e)
        e.recycle()
    }

    private fun click() {
        val t = SystemClock.uptimeMillis()
        touch(MotionEvent.ACTION_DOWN, t, t, x, y)
        touch(MotionEvent.ACTION_UP, t, t + 60, x, y)
    }

    /** A quick finger drag at the pointer, which the page turns into scrolling. */
    private fun scroll(dx: Float, dy: Float) {
        val t = SystemClock.uptimeMillis()
        val sx = x.coerceIn(width * 0.1f, width * 0.9f)
        val sy = y.coerceIn(height * 0.1f, height * 0.9f)
        touch(MotionEvent.ACTION_DOWN, t, t, sx, sy)
        for (i in 1..5) touch(MotionEvent.ACTION_MOVE, t, t + i * 16L, sx + dx * i / 5, sy + dy * i / 5)
        touch(MotionEvent.ACTION_UP, t, t + 100, sx + dx, sy + dy)
    }

    private fun touch(action: Int, down: Long, time: Long, px: Float, py: Float) {
        val e = MotionEvent.obtain(down, time, action, px, py, 0)
        e.source = InputDevice.SOURCE_TOUCHSCREEN
        target.dispatchTouchEvent(e)
        e.recycle()
    }
}
