package com.dpadwarrior.betterkeynav.accessibility

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePoint
import kotlin.math.ceil

/**
 * The pointer's arrow, over any app. Like [FocusHighlightOverlay], the window covers the screen
 * and isn't touchable, and only the arrow in it moves: moving a window is slower, and animated.
 */
class PointerArrowOverlay(context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val arrow = ArrowView(context)
    private val root = FrameLayout(context).apply {
        addView(arrow, FrameLayout.LayoutParams(arrow.size, arrow.size, Gravity.TOP or Gravity.LEFT))
    }
    private val origin = IntArray(2)
    private var isAttached = false

    /** Shows the arrow with its tip at [point], in screen coordinates. */
    fun show(point: GesturePoint, pressed: Boolean) {
        if (isAttached) root.getLocationOnScreen(origin) else origin.fill(0)
        arrow.translationX = point.x - origin[0] - arrow.tip
        arrow.translationY = point.y - origin[1] - arrow.tip
        arrow.isDown = pressed
        if (isAttached) return
        try {
            windowManager.addView(root, buildLayoutParams())
            isAttached = true
        } catch (e: WindowManager.BadTokenException) {
            Log.w("BetterKeyNav", "Failed to show the pointer", e)
        }
    }

    fun hide() {
        if (!isAttached) return
        try {
            windowManager.removeView(root)
        } catch (e: IllegalArgumentException) {
            Log.w("BetterKeyNav", "Failed to hide the pointer", e)
        } finally {
            isAttached = false
        }
    }

    private fun buildLayoutParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        // Same as the other overlays: positions are in screen coordinates, cutout included.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
    }
}

private class ArrowView(context: Context) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val outline = 2f * density

    /** How far the arrow's tip is from the view's corner, to leave room for the outline. */
    val tip = outline
    val size = ceil(26f * density).toInt()

    /** OK is down: the arrow fills with the accent color. */
    var isDown = false
        set(value) {
            if (value == field) return
            field = value
            invalidate()
        }

    // Black with a white outline, so it shows on any app.
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = outline * 2
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }

    private val shape = Path().apply {
        val points = listOf(0f to 0f, 0f to 17f, 4.2f to 13.2f, 7f to 19.4f, 9.8f to 18.2f, 7f to 12.2f, 12.4f to 12.2f)
        points.forEachIndexed { index, (x, y) ->
            val px = tip + x * density
            val py = tip + y * density
            if (index == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }

    override fun onDraw(canvas: Canvas) {
        fill.color = if (isDown) Color.rgb(224, 160, 48) else Color.BLACK
        canvas.drawPath(shape, edge)
        canvas.drawPath(shape, fill)
    }
}
