package com.dpadwarrior.betterkeynav.accessibility

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.ceil

/**
 * Draws the rounded banner shared by Quick Jump's status badge and the Input Mode banner: a
 * first line in a larger size, then smaller detail lines, centered near the top of the view.
 *
 * Each line wraps to the view's width instead of running past the badge, which matters on small
 * keypad phones (the Qin F21 is 480px wide): text drawn with a single drawText call has no width
 * limit, so a long line used to spill out of both sides of its box.
 */
internal class OverlayBanner(context: Context) {

    private val density = context.resources.displayMetrics.density
    private val cornerRadius = 8f * density
    private val paddingHorizontal = 16f * density
    private val paddingVertical = 10f * density
    private val marginTop = 24f * density
    private val marginHorizontal = 12f * density
    private val lineSpacing = 4f * density

    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 18f * density
    }

    private val detailPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 13f * density
    }

    /**
     * Draws [lines] (title first) on a [fillColor] badge, centered at the top of a
     * [viewWidth]-wide view. With [compact], every line uses the small detail size, for a banner
     * that should cover as little as possible. With [centerY], the banner is centered on that
     * height instead of sitting at the top.
     */
    fun draw(
        canvas: Canvas,
        viewWidth: Int,
        lines: List<String>,
        fillColor: Int,
        compact: Boolean = false,
        centerY: Float? = null,
    ) {
        if (lines.isEmpty() || viewWidth <= 0) return
        val maxTextWidth = (viewWidth - marginHorizontal * 2 - paddingHorizontal * 2)
            .toInt().coerceAtLeast(1)

        val layouts = lines.mapIndexed { i, line ->
            val paint = if (i == 0 && !compact) titlePaint else detailPaint
            // Sized to the widest wrapped line, so a short banner stays a compact pill.
            val width = ceil(paint.measureText(line)).toInt().coerceIn(1, maxTextWidth)
            StaticLayout.Builder.obtain(line, 0, line.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(false)
                .build()
        }

        val textWidth = layouts.maxOf { it.width }.toFloat()
        val textHeight = layouts.sumOf { it.height }.toFloat() + lineSpacing * (layouts.size - 1)
        val badgeWidth = textWidth + paddingHorizontal * 2
        val left = (viewWidth - badgeWidth) / 2f
        val badgeHeight = textHeight + paddingVertical * 2
        val badgeTop = centerY?.let { it - badgeHeight / 2f } ?: marginTop
        val rect = RectF(left, badgeTop, left + badgeWidth, badgeTop + badgeHeight)
        badgePaint.color = fillColor
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, badgePaint)

        var top = badgeTop + paddingVertical
        for (layout in layouts) {
            canvas.save()
            canvas.translate((viewWidth - layout.width) / 2f, top)
            layout.draw(canvas)
            canvas.restore()
            top += layout.height + lineSpacing
        }
    }
}
