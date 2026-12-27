package com.dpadwarrior.betterkeynav.accessibility

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator

/**
 * Shows where a dispatched gesture's fingers are: a translucent white dot with a black outline per
 * finger, that follows the stroke and fades when it lifts. A full-screen accessibility overlay that takes no
 * touches.
 *
 * The window is added ahead of the first gesture ([prepare]) and then stays until [release],
 * drawing no dots between gestures. Adding a window, and the first frame that sets up rendering,
 * block the main thread (about half a second on a slow emulator): during a gesture that delays
 * its key events and continued strokes, so a short tap reads as a long press. So the view stays
 * visible and draws nothing when idle, rather than being hidden, and that first frame happens
 * when the window is added.
 */
class GestureCueOverlay(context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val view = GestureCueView(context)
    private var isAttached = false
    private var animator: ValueAnimator? = null

    /** The fingers go down at [points], one dot each. */
    fun down(points: List<GesturePoint>) {
        animator?.cancel()
        attach()
        if (!isAttached) return
        view.alpha = 1f
        view.moveTo(FloatArray(points.size * 2) { if (it % 2 == 0) points[it / 2].x.toFloat() else points[it / 2].y.toFloat() })
    }

    /** The fingers move to [points] over [durationMs]. */
    fun moveTo(points: List<GesturePoint>, durationMs: Long) {
        animator?.cancel()
        val from = view.dots
        val to = FloatArray(points.size * 2) { if (it % 2 == 0) points[it / 2].x.toFloat() else points[it / 2].y.toFloat() }
        if (from.size != to.size) return
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = LinearInterpolator()
            addUpdateListener {
                val t = it.animatedFraction
                view.moveTo(FloatArray(to.size) { i -> from[i] + (to[i] - from[i]) * t })
            }
            start()
        }
    }

    /** The fingers lift: the dots fade out, then are cleared (the window stays). */
    fun lift() {
        if (!isAttached) return
        animator?.cancel()
        animator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = FADE_MS
            addUpdateListener { view.alpha = it.animatedValue as Float }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (view.alpha == 0f) {
                        view.moveTo(FloatArray(0))
                        view.alpha = 1f
                    }
                }
            })
            start()
        }
    }

    /**
     * Adds the window, with no dots, ahead of the first gesture, so adding it and drawing its first
     * frame don't block the main thread during one (see the class doc).
     */
    fun prepare() = attach()

    private fun attach() {
        if (isAttached) return
        try {
            windowManager.addView(view, layoutParams())
            isAttached = true
        } catch (e: WindowManager.BadTokenException) {
            Log.w("BetterKeyNav", "Failed to show gesture cue overlay", e)
        }
    }

    /** Takes the window away, for good: the service is going, or the dots are switched off. */
    fun release() {
        animator?.cancel()
        if (!isAttached) return
        try {
            windowManager.removeView(view)
        } catch (e: IllegalArgumentException) {
            Log.w("BetterKeyNav", "Failed to hide gesture cue overlay", e)
        } finally {
            isAttached = false
        }
    }

    private fun layoutParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        // Gesture coordinates are screen coordinates, cutout included.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
    }

    private companion object {
        const val FADE_MS = 200L
    }
}

private class GestureCueView(context: Context) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val radius = 14f * density
    private val location = IntArray(2)

    // x, y of each dot, in turn.
    var dots = FloatArray(0)
        private set

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(160, 255, 255, 255)
    }

    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.BLACK
    }

    fun moveTo(positions: FloatArray) {
        dots = positions
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // In case the window doesn't start at the screen's top-left corner.
        getLocationOnScreen(location)
        for (i in 0 until dots.size / 2) {
            val x = dots[i * 2] - location[0]
            val y = dots[i * 2 + 1] - location[1]
            canvas.drawCircle(x, y, radius, fillPaint)
            canvas.drawCircle(x, y, radius, outlinePaint)
        }
    }
}
