package com.dpadwarrior.betterkeynav.accessibility

import android.content.Context
import android.graphics.Color

/** Fill colors for Quick Jump's labels and the overlay banners. All dark enough for white text. */
enum class OverlayColor(val argb: Int?) {
    /** The app theme's primary color (the wallpaper's on Android 12+). */
    THEME(null),
    BLUE(0xFF1A56C4.toInt()),
    GREEN(0xFF1B7A3A.toInt()),
    ORANGE(0xFFB45300.toInt()),
    RED(0xFFC62828.toInt()),
    PURPLE(0xFF6A1B9A.toInt()),
    GREY(0xFF37474F.toInt()),
}

/**
 * How the Quick Jump labels, the Quick Jump status banner and the Input Mode banner look. The
 * text stays fully opaque at every opacity: only the fill behind it lets the app show through.
 */
data class OverlayStyle(
    val color: OverlayColor = OverlayColor.THEME,
    val opacityPercent: Int = 100,
) {
    fun fillColor(context: Context): Int {
        val base = color.argb ?: resolveOverlayLabelColor(context)
        val alpha = (opacityPercent.coerceIn(MIN_OPACITY, 100) * 255 + 50) / 100
        return Color.argb(alpha, Color.red(base), Color.green(base), Color.blue(base))
    }

    companion object {
        const val MIN_OPACITY = 30

        /** The steps the settings row cycles through. */
        val OPACITY_STEPS = listOf(100, 85, 70, 55, 40)
    }
}
