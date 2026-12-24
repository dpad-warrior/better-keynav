package com.dpadwarrior.betterkeynav.accessibility

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

/**
 * Draws a border around the currently dpad-focused view, using an accessibility overlay
 * window. Some OEM skins suppress the platform's own focus ring, so this gives a visible
 * focus indicator regardless of skin/theme.
 *
 * The window covers the whole screen and only the border drawn in it moves. A window the size of
 * the border would have to be moved instead, and Android animates that, so it trails the focus.
 */
class FocusHighlightOverlay(context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val overlayView = FocusHighlightView(context)
    private var isAttached = false

    fun show(bounds: Rect) {
        if (bounds.width() <= 0 || bounds.height() <= 0) {
            hide()
            return
        }

        overlayView.target = Rect(bounds)
        if (isAttached) return
        try {
            windowManager.addView(overlayView, buildLayoutParams())
            isAttached = true
        } catch (e: WindowManager.BadTokenException) {
            Log.w("BetterKeyNav", "Failed to show focus highlight overlay", e)
        }
    }

    fun hide() {
        if (!isAttached) return
        try {
            windowManager.removeView(overlayView)
        } catch (e: IllegalArgumentException) {
            Log.w("BetterKeyNav", "Failed to hide focus highlight overlay", e)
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
        // The target comes from getBoundsInScreen(), which includes the cutout area. Without
        // this, the window avoids the cutout on devices that have one.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
    }
}

/**
 * Mirrors [com.dpadwarrior.betterkeynav.views.BetterKeyNavTheme]'s color resolution (dynamic
 * color on API 31+, falling back to the M3 baseline palette) so the overlay's accent matches
 * the rest of the app, even though it's drawn outside of Compose over another app's window.
 */
internal fun resolveFocusPrimaryColor(context: Context): Int {
    val isDarkTheme = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
        Configuration.UI_MODE_NIGHT_YES
    val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (isDarkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (isDarkTheme) darkColorScheme() else lightColorScheme()
    }
    return colorScheme.primary.toArgb()
}

/**
 * Fill for overlay labels drawn with white text (hint badges, status and Input Mode banners).
 * Always the light scheme's primary, a dark tone, so white text stays readable. In dark theme,
 * [resolveFocusPrimaryColor] gives a pale tone meant for dark text, which washes white text out.
 */
internal fun resolveOverlayLabelColor(context: Context): Int {
    val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicLightColorScheme(context)
    } else {
        lightColorScheme()
    }
    return colorScheme.primary.toArgb()
}

private class FocusHighlightView(context: Context) : View(context) {

    /** The focused item, in screen coordinates. */
    var target = Rect()
        set(value) {
            if (value == field) return
            field = value
            invalidate()
        }

    private val density = context.resources.displayMetrics.density

    // M3 shape scale's "small" corner radius (ShapeDefaults.Small).
    private val cornerRadius = 8f * density

    // A 2dp stroke in the theme's primary color, see-through so it marks the item without
    // shouting: on a monochrome theme the primary is plain black.
    private val primary = resolveFocusPrimaryColor(context)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = ColorUtils.setAlphaComponent(primary, 115)
    }

    // A fainter, wider stroke underneath in the opposite tone. It hardly shows where the border
    // stands out by itself, and carries it where the app is the border's own color.
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f * density
        color = if (ColorUtils.calculateLuminance(primary) < 0.5) {
            Color.argb(90, 255, 255, 255)
        } else {
            Color.argb(90, 0, 0, 0)
        }
    }

    private val rect = RectF()
    private val origin = IntArray(2)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        getLocationOnScreen(origin)
        rect.set(target)
        rect.offset(-origin[0].toFloat(), -origin[1].toFloat())
        val inset = haloPaint.strokeWidth / 2f
        rect.inset(inset, inset)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, haloPaint)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, borderPaint)
    }
}
