package com.dpadwarrior.betterkeynav.accessibility

import android.content.Context
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * A floating banner announcing that Input Mode is active, drawn like the status badge
 * [QuickJumpOverlay] shows for hint mode. Shown while the user is actually editing a focused text
 * field, when the app's key interception (button mappings) is suspended so keystrokes type
 * normally.
 *
 * It stays up for the whole session, often over the very field being typed into, so it only
 * spells out the details for a few seconds and then shrinks to a small "Input mode" pill.
 */
class InputModeOverlay(context: Context, style: () -> OverlayStyle) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val overlayView = InputModeOverlayView(context, style)
    private var isAttached = false

    private val collapseRunnable = Runnable { overlayView.expanded = false }

    fun show() {
        overlayView.removeCallbacks(collapseRunnable)
        overlayView.expanded = true
        try {
            if (!isAttached) {
                windowManager.addView(overlayView, buildLayoutParams())
                isAttached = true
            }
            overlayView.postDelayed(collapseRunnable, EXPANDED_MS)
        } catch (e: WindowManager.BadTokenException) {
            Log.w("BetterKeyNav", "Failed to show input mode overlay", e)
            isAttached = false
        }
    }

    fun hide() {
        overlayView.removeCallbacks(collapseRunnable)
        if (!isAttached) return
        try {
            windowManager.removeView(overlayView)
        } catch (e: IllegalArgumentException) {
            Log.w("BetterKeyNav", "Failed to hide input mode overlay", e)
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
    }

    private companion object {
        const val EXPANDED_MS = 3_000L
    }
}

private class InputModeOverlayView(context: Context, private val style: () -> OverlayStyle) : View(context) {

    private val banner = OverlayBanner(context)

    var expanded = true
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val fill = style().fillColor(context)
        if (expanded) {
            banner.draw(canvas, width, listOf("Input mode", "Keys type normally  ·  Back to exit"), fill)
        } else {
            banner.draw(canvas, width, listOf("Input mode"), fill, compact = true)
        }
    }
}
