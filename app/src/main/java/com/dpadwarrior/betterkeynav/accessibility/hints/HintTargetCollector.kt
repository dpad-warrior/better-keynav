package com.dpadwarrior.betterkeynav.accessibility.hints

/** Screen-space bounds, kept framework-free so the collector runs in plain JVM tests. */
data class HintBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val isEmpty: Boolean get() = right <= left || bottom <= top
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2

    fun contains(x: Int, y: Int): Boolean = x in left until right && y in top until bottom

    /** The part inside [other] too; empty when they don't overlap. */
    fun intersect(other: HintBounds) = HintBounds(
        maxOf(left, other.left), maxOf(top, other.top), minOf(right, other.right), minOf(bottom, other.bottom)
    )
}

/** Read-only access to a node tree. The service adapts AccessibilityNodeInfo; tests use fakes. */
interface HintNodeSource<N> {
    fun children(node: N): List<N>
    fun isFocusable(node: N): Boolean
    fun isClickable(node: N): Boolean
    fun isVisibleToUser(node: N): Boolean
    fun bounds(node: N): HintBounds
}

/**
 * One on-screen window to collect from. [isActive] marks the window that has input/a11y focus
 * (the foreground app, or System UI itself when the shade/lockscreen is up); [isSystemUi] marks a
 * System UI window drawn over it, such as a heads-up notification. [layer] is the window's
 * z-order (higher draws on top).
 */
data class HintWindow<N>(
    val root: N,
    val isActive: Boolean,
    val isSystemUi: Boolean,
    val layer: Int,
    val bounds: HintBounds,
)

data class HintTarget<N>(val node: N, val bounds: HintBounds)

/**
 * Collects Quick Jump hint targets across windows and orders them for labeling.
 *
 * - Windows: the active window plus any System UI windows over it; everything else (other
 *   apps' windows in split screen, the IME, accessibility overlays) is ignored.
 * - Nodes: visible, non-empty, and focusable - or, when [includeClickable] is set (always, for
 *   Quick Jump), clickable too, since System UI and Compose controls (QS tiles, notification actions, PIN pad
 *   keys) are often clickable without being focusable.
 * - Occlusion: a node whose center lies under a higher-layer included window is dropped, so e.g.
 *   app content behind a heads-up notification doesn't get a hint that can't be seen.
 * - Duplicates: a node with exactly the same bounds as an earlier (ancestor, in pre-order) target
 *   is dropped - a clickable row wrapping a single clickable child would otherwise get two
 *   stacked hints.
 * - Order: top-to-bottom in [rowBucketPx]-tall rows (tolerating small vertical misalignment
 *   within a visual row), then left-to-right, matching how a user scans the screen.
 */
class HintTargetCollector<N>(
    private val source: HintNodeSource<N>,
    private val rowBucketPx: Int,
) {
    init {
        require(rowBucketPx > 0) { "rowBucketPx must be positive" }
    }

    fun collect(windows: List<HintWindow<N>>, includeClickable: Boolean): List<HintTarget<N>> {
        val included = windows.filter { it.isActive || it.isSystemUi }
        val seenBounds = HashSet<HintBounds>()
        val targets = mutableListOf<HintTarget<N>>()

        for (window in included) {
            val coveringWindows = included.filter { it !== window && it.layer > window.layer }
            collectFrom(window.root, includeClickable) { node, bounds ->
                val occluded = coveringWindows.any { it.bounds.contains(bounds.centerX, bounds.centerY) }
                if (!occluded && seenBounds.add(bounds)) targets.add(HintTarget(node, bounds))
            }
        }

        return targets.sortedWith(compareBy({ it.bounds.top / rowBucketPx }, { it.bounds.left }))
    }

    private fun collectFrom(node: N, includeClickable: Boolean, onCandidate: (N, HintBounds) -> Unit) {
        val actionable = source.isFocusable(node) || (includeClickable && source.isClickable(node))
        if (actionable && source.isVisibleToUser(node)) {
            val bounds = source.bounds(node)
            if (!bounds.isEmpty) onCandidate(node, bounds)
        }
        for (child in source.children(node)) collectFrom(child, includeClickable, onCandidate)
    }
}
