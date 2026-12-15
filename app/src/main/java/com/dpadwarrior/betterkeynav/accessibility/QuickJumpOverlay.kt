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
import com.dpadwarrior.betterkeynav.accessibility.hints.BadgeRect
import com.dpadwarrior.betterkeynav.accessibility.hints.HintBadgeLayout

/**
 * Draws a labeled badge (digits or letters) over the focusable/clickable elements on the current
 * page for Quick Jump mode: pressing the matching key moves focus straight to it (or clicks it
 * while the click modifier is held), no confirm key needed. Unlike [FocusHighlightOverlay] (one window sized/positioned to a single
 * view), this is a single full-screen overlay window whose view draws every badge in one
 * [Canvas] pass.
 */
class QuickJumpOverlay(context: Context, style: () -> OverlayStyle) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val overlayView = QuickJumpOverlayView(context, style)
    private var isAttached = false

    /**
     * What the status badge at the top says: what picking a hint does (switches live while the
     * click modifier is held), how to reach the other action, and page info when there's more
     * than one page.
     */
    data class Status(
        /** Whether picking a hint now clicks (true) or focuses (false). */
        val clickMode: Boolean,
        val modifierName: String?,
        val page: Int,
        val pageCount: Int,
        /** Whether the click modifier is held, which swaps the tap action. */
        val modifierHeld: Boolean = false,
    ) {
        val lines: List<String>
            get() = listOfNotNull(
                if (clickMode) "Quick Jump: click" else "Quick Jump: focus",
                listOfNotNull(
                    modifierName?.takeUnless { modifierHeld }
                        ?.let { "hold $it to ${if (clickMode) "focus" else "click"}" },
                    "Page $page of $pageCount  ◄►".takeIf { pageCount > 1 },
                )
                    // No-break spaces inside each part: on a narrow screen the line wraps
                    // between the parts, never in the middle of one.
                    .map { it.replace(' ', '\u00A0') }
                    .joinToString("  ·  ").ifEmpty { null },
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

private class QuickJumpOverlayView(context: Context, private val style: () -> OverlayStyle) : View(context) {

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
    }

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 14f * density
        textAlign = Paint.Align.LEFT
    }

    private val statusBanner = OverlayBanner(context)
    private val badgeGap = 2f * density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        // Read on every draw, so a change in settings shows the next time Quick Jump opens.
        val fill = style().fillColor(context)
        badgePaint.color = fill
        val badgeHeight = textPaint.textSize + paddingVertical * 2
        val wanted = labels.map { (text, bounds) ->
            BadgeRect(
                left = bounds.left.toFloat(),
                top = bounds.top.toFloat(),
                width = textPaint.measureText(text) + paddingHorizontal * 2,
                height = badgeHeight,
            )
        }
        val placed = HintBadgeLayout.place(wanted, width.toFloat(), height.toFloat(), badgeGap)
        for ((index, box) in placed.withIndex()) {
            val badgeRect = RectF(box.left, box.top, box.right, box.bottom)
            canvas.drawRoundRect(badgeRect, cornerRadius, cornerRadius, badgePaint)
            canvas.drawText(
                labels[index].first,
                box.left + paddingHorizontal,
                box.top + paddingVertical + textPaint.textSize * 0.85f,
                textPaint
            )
        }

        statusBanner.draw(canvas, width, statusLines, fill)
    }
}
