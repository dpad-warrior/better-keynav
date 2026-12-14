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
import com.dpadwarrior.betterkeynav.accessibility.gestures.GestureGrid
import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePlan
import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePoint
import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds

/**
 * Draws the 3×4 gesture grid over the app: the keypad's cells with their keys, the finger's path
 * typed so far, and a status banner. Full screen and not touchable, like [QuickJumpOverlay], and
 * laid out in screen coordinates so the cells line up with where the gesture will land.
 */
class GestureGridOverlay(context: Context, style: () -> OverlayStyle) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val overlayView = GestureGridView(context, style)
    private var isAttached = false

    fun show(area: HintBounds, path: List<GesturePoint>, twoFinger: GesturePlan.TwoFinger?, lines: List<String>) {
        overlayView.update(area, path, twoFinger, lines)
        try {
            if (!isAttached) {
                windowManager.addView(overlayView, buildLayoutParams())
                isAttached = true
            }
        } catch (e: WindowManager.BadTokenException) {
            Log.w("BetterKeyNav", "Failed to show gesture grid", e)
            isAttached = false
        }
    }

    fun hide() {
        if (!isAttached) return
        try {
            windowManager.removeView(overlayView)
        } catch (e: IllegalArgumentException) {
            Log.w("BetterKeyNav", "Failed to hide gesture grid", e)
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
        // Same as QuickJumpOverlay: the area comes in screen coordinates, cutout included.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
    }
}

private class GestureGridView(context: Context, private val style: () -> OverlayStyle) : View(context) {

    private var area = HintBounds(0, 0, 0, 0)
    private var path: List<GesturePoint> = emptyList()
    private var twoFinger: GesturePlan.TwoFinger? = null
    private var lines: List<String> = emptyList()

    fun update(area: HintBounds, path: List<GesturePoint>, twoFinger: GesturePlan.TwoFinger?, lines: List<String>) {
        this.area = area
        this.path = path
        this.twoFinger = twoFinger
        this.lines = lines
        invalidate()
    }

    private val density = context.resources.displayMetrics.density
    private val banner = OverlayBanner(context)

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }

    private val shadePaint = Paint().apply {
        style = Paint.Style.FILL
        color = Color.argb(40, 0, 0, 0)
    }

    private val keyBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val keyTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 16f * density
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val pathPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val dotRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.WHITE
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val fill = style().fillColor(context)
        val solid = fill or (0xFF shl 24)
        val grid = GestureGrid(area)
        val cellWidth = grid.cellWidth.toFloat()
        val cellHeight = grid.cellHeight.toFloat()
        val left = area.left.toFloat()
        val top = area.top.toFloat()
        val right = left + cellWidth * GestureGrid.COLUMNS
        val bottom = top + cellHeight * GestureGrid.ROWS

        // A light shade and the cell lines: enough to see the cells, not to hide the app.
        canvas.drawRect(left, top, right, bottom, shadePaint)
        gridPaint.color = solid
        for (column in 1 until GestureGrid.COLUMNS) {
            val x = left + cellWidth * column
            canvas.drawLine(x, top, x, bottom, gridPaint)
        }
        for (row in 1 until GestureGrid.ROWS) {
            val y = top + cellHeight * row
            canvas.drawLine(left, y, right, y, gridPaint)
        }

        // Each cell's key at its center, which is exactly where a tap on it lands.
        keyBadgePaint.color = fill
        val badgeRadius = 14f * density
        for (key in GestureGrid.KEYS) {
            val center = grid.center(key)
            canvas.drawCircle(center.x.toFloat(), center.y.toFloat(), badgeRadius, keyBadgePaint)
            canvas.drawText(
                key.toString(),
                center.x.toFloat(),
                center.y + keyTextPaint.textSize * 0.35f,
                keyTextPaint
            )
        }

        // The path typed so far, with a dot on its last point; for two fingers, each one's path
        // with a dot where it ends.
        val fingers = twoFinger
        if (fingers != null) {
            for (finger in listOf(fingers.first, fingers.second)) {
                drawLine(canvas, finger, solid)
                drawDot(canvas, finger.last(), solid)
            }
        } else {
            drawLine(canvas, path, solid)
            path.lastOrNull()?.let { drawDot(canvas, it, solid) }
        }

        // On the line between the second and third rows: the one place it covers no key.
        banner.draw(canvas, width, lines, fill, centerY = top + cellHeight * 2)
    }

    /** A line through [points], dark-edged so it shows on any background. */
    private fun drawLine(canvas: Canvas, points: List<GesturePoint>, color: Int) {
        if (points.size < 2) return
        val line = Path().apply {
            moveTo(points[0].x.toFloat(), points[0].y.toFloat())
            for (point in points.drop(1)) lineTo(point.x.toFloat(), point.y.toFloat())
        }
        pathPaint.strokeWidth = 7f * density
        pathPaint.color = Color.argb(160, 0, 0, 0)
        canvas.drawPath(line, pathPaint)
        pathPaint.strokeWidth = 4f * density
        pathPaint.color = color
        canvas.drawPath(line, pathPaint)
    }

    private fun drawDot(canvas: Canvas, point: GesturePoint, color: Int) {
        dotPaint.color = color
        canvas.drawCircle(point.x.toFloat(), point.y.toFloat(), 9f * density, dotPaint)
        canvas.drawCircle(point.x.toFloat(), point.y.toFloat(), 9f * density, dotRingPaint)
    }
}
