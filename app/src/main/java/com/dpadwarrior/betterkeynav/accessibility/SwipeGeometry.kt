package com.dpadwarrior.betterkeynav.accessibility

/** Direction the finger moves during a swipe. */
enum class SwipeDirection(val isVertical: Boolean) {
    UP(true),
    DOWN(true),
    LEFT(false),
    RIGHT(false)
}

/** Plain-int rectangle, so the geometry stays free of Android framework types. */
data class SwipeBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

data class SwipePath(val startX: Int, val startY: Int, val endX: Int, val endY: Int)

/** Pure geometry for swipes dispatched inside a focused element. */
object SwipeGeometry {
    /** A focused element shorter than this along the swipe axis is swapped for a larger ancestor. */
    const val MIN_SWIPE_SPAN_DP = 120

    /** Margin kept from every screen edge, to avoid the back / shade / home gesture zones. */
    const val SYSTEM_GESTURE_EDGE_DP = 32

    /** Share of the span left untouched at each end of the swipe. */
    private const val END_INSET_FRACTION = 0.15f

    fun intersect(a: SwipeBounds, b: SwipeBounds): SwipeBounds? {
        val r = SwipeBounds(maxOf(a.left, b.left), maxOf(a.top, b.top), minOf(a.right, b.right), minOf(a.bottom, b.bottom))
        return r.takeIf { it.width > 0 && it.height > 0 }
    }

    /** Length of [bounds] along the swipe axis once clipped to the screen; 0 if off screen. */
    fun clippedSpan(bounds: SwipeBounds, screenW: Int, screenH: Int, direction: SwipeDirection): Int {
        val clipped = intersect(bounds, SwipeBounds(0, 0, screenW, screenH)) ?: return 0
        return if (direction.isVertical) clipped.height else clipped.width
    }

    /**
     * The swipe inside [bounds]: clipped to the screen, kept [SYSTEM_GESTURE_EDGE_DP] from every
     * screen edge, then inset 15% of the span at both ends along the swipe axis, running along
     * the centre line. Null if nothing usable is left.
     */
    fun computeSwipe(
        bounds: SwipeBounds,
        screenW: Int,
        screenH: Int,
        direction: SwipeDirection,
        density: Float
    ): SwipePath? {
        val edge = (SYSTEM_GESTURE_EDGE_DP * density).toInt()
        val safeScreen = SwipeBounds(edge, edge, screenW - edge, screenH - edge)
        val area = intersect(bounds, SwipeBounds(0, 0, screenW, screenH))
            ?.let { intersect(it, safeScreen) } ?: return null
        val span = if (direction.isVertical) area.height else area.width
        if (span <= 0) return null
        val inset = (span * END_INSET_FRACTION).toInt()
        if (span - 2 * inset <= 0) return null
        val cx = (area.left + area.right) / 2
        val cy = (area.top + area.bottom) / 2
        return when (direction) {
            SwipeDirection.UP -> SwipePath(cx, area.bottom - inset, cx, area.top + inset)
            SwipeDirection.DOWN -> SwipePath(cx, area.top + inset, cx, area.bottom - inset)
            SwipeDirection.LEFT -> SwipePath(area.right - inset, cy, area.left + inset, cy)
            SwipeDirection.RIGHT -> SwipePath(area.left + inset, cy, area.right - inset, cy)
        }
    }
}
