package com.dpadwarrior.betterkeynav.accessibility

import android.content.Context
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

/**
 * Draws a labeled badge (digits or letters) over the focusable/clickable elements on the current
 * page for Quick Jump mode: pressing the matching key moves focus straight to it (or clicks it
 * while the click modifier is held), no confirm key needed. Unlike [FocusHighlightOverlay] (one window sized/positioned to a single
 * view), this is a single full-screen overlay window whose view draws every badge in one
 * [Canvas] pass.
 */
class QuickJumpOverlay(context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val overlayView = QuickJumpOverlayView(context)
    private var isAttached = false

    /**
     * What the status badge at the top says: the mode (switches live to "Click mode" while the
     * click modifier is held), how to reach the other mode, and page info when there's more than
     * one page.
     */
    data class Status(
        val clickMode: Boolean,
        val modifierName: String?,
        val page: Int,
        val pageCount: Int,
    ) {
        val lines: List<String>
            get() = listOfNotNull(
                if (clickMode) "Click mode" else "Quick Jump",
                listOfNotNull(
                    modifierName?.takeUnless { clickMode }?.let { "hold $it to click" },
                    "Page $page of $pageCount  ◄►".takeIf { pageCount > 1 },
                ).joinToString("  ·  ").ifEmpty { null },
            )
    }

    /** Shows (or updates, e.g. after paging) the badges for the current page. */
    fun show(labels: List<Pair<String, Rect>>, status: Status) {
        overlayView.labels = labels
        overlayView.statusLines = status.lines
        try {
            if (!isAttached) {
                windowManager.addView(overlayView, buildLayoutParams())
                isAttached = true
            }
        } catch (e: WindowManager.BadTokenException) {
            Log.w("BetterKeyNav", "Failed to show quick jump overlay", e)
            isAttached = false
        }
    }

    /** Updates only the status badge, e.g. when the click modifier is pressed or released. */
    fun updateStatus(status: Status) {
        overlayView.statusLines = status.lines
    }

    fun hide() {
        if (!isAttached) return
        try {
            windowManager.removeView(overlayView)
        } catch (e: IllegalArgumentException) {
            Log.w("BetterKeyNav", "Failed to hide quick jump overlay", e)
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
        // Target bounds come from getBoundsInScreen(), which includes the cutout area. Without
        // this, the window avoids the cutout on devices that have one, shifting this overlay's
        // content down relative to those bounds and misaligning every badge below the cutout.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
    }
}

private class QuickJumpOverlayView(context: Context) : View(context) {

    var labels: List<Pair<String, Rect>> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    /** Status badge lines: the mode first (drawn larger), then modifier hint and page info. */
    var statusLines: List<String> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    private val density = context.resources.displayMetrics.density
    private val cornerRadius = 4f * density
    private val paddingHorizontal = 6f * density
    private val paddingVertical = 3f * density

    // Filled (not outlined) so the number stays legible over arbitrary app content underneath,
    // matching the convention used by browser "link hint" overlays this feature is modeled on.
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = resolveOverlayLabelColor(context)
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 14f * density
        textAlign = Paint.Align.LEFT
    }

    private val pageInfoCornerRadius = 8f * density
    private val pageInfoPaddingHorizontal = 16f * density
    private val pageInfoPaddingVertical = 10f * density
    private val pageInfoMarginTop = 24f * density

    private val pageInfoBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = resolveOverlayLabelColor(context)
    }

    private val pageInfoTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 18f * density
        textAlign = Paint.Align.CENTER
    }

    private val statusDetailTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 13f * density
        textAlign = Paint.Align.CENTER
    }
    private val statusLineSpacing = 4f * density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for ((text, bounds) in labels) {
            val textWidth = textPaint.measureText(text)
            val badgeLeft = bounds.left.toFloat()
            val badgeTop = bounds.top.toFloat()
            val badgeRect = RectF(
                badgeLeft,
                badgeTop,
                badgeLeft + textWidth + paddingHorizontal * 2,
                badgeTop + textPaint.textSize + paddingVertical * 2
            )
            canvas.drawRoundRect(badgeRect, cornerRadius, cornerRadius, badgePaint)
            canvas.drawText(
                text,
                badgeLeft + paddingHorizontal,
                badgeTop + paddingVertical + textPaint.textSize * 0.85f,
                textPaint
            )
        }

        if (statusLines.isEmpty()) return
        val lines = statusLines.mapIndexed { i, line ->
            line to if (i == 0) pageInfoTextPaint else statusDetailTextPaint
        }
        val textWidth = lines.maxOf { (line, paint) -> paint.measureText(line) }
        val textHeight = lines.sumOf { (_, paint) -> paint.textSize.toDouble() }.toFloat() +
            statusLineSpacing * (lines.size - 1)
        val badgeWidth = textWidth + pageInfoPaddingHorizontal * 2
        val badgeHeight = textHeight + pageInfoPaddingVertical * 2
        val left = (width - badgeWidth) / 2f
        val rect = RectF(left, pageInfoMarginTop, left + badgeWidth, pageInfoMarginTop + badgeHeight)
        canvas.drawRoundRect(rect, pageInfoCornerRadius, pageInfoCornerRadius, pageInfoBadgePaint)
        var lineTop = pageInfoMarginTop + pageInfoPaddingVertical
        for ((line, paint) in lines) {
            canvas.drawText(line, width / 2f, lineTop + paint.textSize * 0.85f, paint)
            lineTop += paint.textSize + statusLineSpacing
        }
    }
}
