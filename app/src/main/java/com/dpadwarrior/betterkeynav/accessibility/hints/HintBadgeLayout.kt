package com.dpadwarrior.betterkeynav.accessibility.hints

/** A hint badge's box on screen, in pixels. */
data class BadgeRect(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height

    fun intersects(other: BadgeRect): Boolean =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom
}

/**
 * Places Quick Jump hint badges so none covers another. Each badge wants its target's top-left
 * corner, but nested targets often share that corner (a card, its title and its first button),
 * which stacked their labels into one unreadable pile. A badge that would overlap one already
 * placed moves just right of it, or onto the next line when there's no room left on the right.
 * Every badge is also kept inside the screen.
 *
 * Kept framework-free so it runs in plain JVM tests.
 */
object HintBadgeLayout {

    /** [badges] are the wanted boxes, in label order; returns the placed boxes in the same order. */
    fun place(badges: List<BadgeRect>, screenWidth: Float, screenHeight: Float, gap: Float): List<BadgeRect> {
        val placed = mutableListOf<BadgeRect>()
        for (wanted in badges) {
            val startLeft = wanted.left.coerceIn(0f, (screenWidth - wanted.width).coerceAtLeast(0f))
            var box = wanted.copy(
                left = startLeft,
                top = wanted.top.coerceIn(0f, (screenHeight - wanted.height).coerceAtLeast(0f)),
            )
            // Each move clears one placed badge, so this many tries is always enough to finish.
            repeat(placed.size * 2 + 1) {
                val blocker = placed.firstOrNull { it.intersects(box) } ?: return@repeat
                box = if (blocker.right + gap + box.width <= screenWidth) {
                    box.copy(left = blocker.right + gap)
                } else {
                    box.copy(left = startLeft, top = blocker.bottom + gap)
                }
            }
            placed += box
        }
        return placed
    }
}
