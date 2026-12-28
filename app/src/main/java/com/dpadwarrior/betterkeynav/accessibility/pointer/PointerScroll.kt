package com.dpadwarrior.betterkeynav.accessibility.pointer

import com.dpadwarrior.betterkeynav.accessibility.ScreenNode
import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePoint
import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollAction
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollNode
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollOrientation
import com.dpadwarrior.betterkeynav.accessibility.scroll.TallFocusScroll
import com.dpadwarrior.betterkeynav.accessibility.scroll.VerticalDirection

/** Decides how the pointer scrolls what is under it. */
object PointerScroll {

    /**
     * The finger's path to scroll towards [direction], or null if a swipe would do harm instead:
     * where nothing scrolls that way, an app takes a finger that goes down and up on the same row
     * for a tap on it.
     */
    fun path(root: ScreenNode?, pointer: PointerMotion, direction: PointerDirection): List<GesturePoint>? {
        if (root == null) return pointer.scrollPath(direction)
        val (x, y) = pointer.point
        val here = HintBounds(x, y, x + 1, y + 1)
        val scroller = Search(pointer, direction, here).nearest(root) { it.toScrollNode().scrolls(direction) }
        if (scroller != null) return pointer.scrollPath(direction, scroller.bounds)

        return swipePath(root, pointer, direction)
    }

    /**
     * Like [path], for a pointer pushed against the edge in [direction]. A title or a navigation bar
     * often lies along the edge, so it scrolls the nearest thing that can, up to half a screen away.
     */
    fun edgePath(root: ScreenNode?, pointer: PointerMotion, direction: PointerDirection): List<GesturePoint>? {
        if (root == null) return pointer.scrollPath(direction)
        val search = Search(pointer, direction, reachFrom(pointer, direction))
        val scroller = search.nearest(root) { it.toScrollNode().scrolls(direction) }
        if (scroller != null) return pointer.scrollPath(direction, scroller.bounds)
        // A list at its end: pulling it further would refresh it, over and over.
        if (search.nearest(root) { it.toScrollNode().scrolls(direction.opposite) } != null) return null
        return swipePath(root, pointer, direction)
    }

    private fun swipePath(
        root: ScreenNode,
        pointer: PointerMotion,
        direction: PointerDirection,
    ): List<GesturePoint>? {
        // Maps, games and the like don't say that they scroll. They fill much of the screen,
        // unlike the rows and buttons a swipe would press.
        val screenSize = pointer.area.size
        val path = pointer.scrollPath(direction, Search(pointer, direction, pointer.area).withoutBars(root))
        val pressed = boundsAt(root, path.first()) { node, bounds ->
            (node.isClickable || node.isLongClickable) && bounds.has(path.last()) && bounds.size < screenSize / 2
        }
        return path.takeIf { pressed == null }
    }

    /** A line from the pointer to half a screen away from the edge. */
    private fun reachFrom(pointer: PointerMotion, direction: PointerDirection): HintBounds {
        val (x, y) = pointer.point
        val width = (pointer.area.right - pointer.area.left) / 2
        val height = (pointer.area.bottom - pointer.area.top) / 2
        return when (direction) {
            PointerDirection.UP -> HintBounds(x, y, x + 1, y + height)
            PointerDirection.DOWN -> HintBounds(x, y - height, x + 1, y + 1)
            PointerDirection.LEFT -> HintBounds(x, y, x + width, y + 1)
            PointerDirection.RIGHT -> HintBounds(x - width, y, x + 1, y + 1)
        }
    }

    /** The [bounds] of what was looked for that a finger can reach, and its distance from the edge. */
    private class Found(val bounds: HintBounds, val gap: Int)

    /** Looks for what to scroll on [reach], towards [direction]. */
    private class Search(pointer: PointerMotion, val direction: PointerDirection, val reach: HintBounds) {
        private val screenSize = pointer.area.size

        // Where the finger can pass.
        private val line = pointer.scrollPath(direction).first().let { (x, y) ->
            val area = pointer.area
            if (direction.dx != 0) HintBounds(area.left, y, area.right, y + 1)
            else HintBounds(x, area.top, x + 1, area.bottom)
        }

        /**
         * The node that [matches] and is closest to the edge, innermost first, without
         * the bars drawn over it: a browser's page goes on under its toolbars, where a finger
         * would land on them.
         */
        fun nearest(node: ScreenNode, depth: Int = 0, matches: (ScreenNode) -> Boolean): Found? {
            val bounds = node.boundsInScreen()
            if (depth > MAX_DEPTH || !node.isVisibleToUser || !bounds.meets(reach)) return null
            var best: Found? = null
            var bestIndex = 0
            for (i in node.childCount - 1 downTo 0) {
                val child = node.child(i) ?: continue
                val found = nearest(child, depth + 1, matches)
                child.recycle()
                if (found == null) continue
                if (best == null || found.gap < best.gap) {
                    best = found
                    bestIndex = i
                }
            }
            val gap = bounds.gap(reach, direction)
            if ((best == null || gap < best.gap) && matches(node)) return Found(bounds, gap)
            if (best == null) return null
            var free: HintBounds = best.bounds
            // Children drawn later are on top.
            for (i in bestIndex + 1 until node.childCount) {
                val child = node.child(i) ?: continue
                free = uncovered(free, child, depth + 1, atLeast = best.bounds.size / 2)
                child.recycle()
            }
            return Found(free, best.gap)
        }

        /** The screen without the bars at its edges. */
        fun withoutBars(root: ScreenNode): HintBounds = uncovered(reach, root, depth = 0, atLeast = screenSize / 2)

        /**
         * What is left of [bounds] outside the bars and buttons in [node]. Something in the middle,
         * such as a dialog, leaves no room to go around it: [atLeast] this much has to remain.
         */
        private fun uncovered(bounds: HintBounds, node: ScreenNode, depth: Int, atLeast: Int): HintBounds {
            val cover = node.boundsInScreen()
            if (depth > MAX_DEPTH || !node.isVisibleToUser || !cover.meets(line) || !cover.meets(bounds)) return bounds
            if (cover.size >= screenSize / 2) {
                // Too big for a bar: a see-through layer that may hold some.
                var left = bounds
                for (i in 0 until node.childCount) {
                    val child = node.child(i) ?: continue
                    left = uncovered(left, child, depth + 1, atLeast)
                    child.recycle()
                }
                return left
            }
            val left = if (direction.dx != 0) {
                if (cover.centerX > bounds.centerX) bounds.copy(right = cover.left) else bounds.copy(left = cover.right)
            } else {
                if (cover.centerY > bounds.centerY) bounds.copy(bottom = cover.top) else bounds.copy(top = cover.bottom)
            }
            return if (left.size >= atLeast) left else bounds
        }
    }

    /** How far from the edge end of [reach] these bounds start. */
    private fun HintBounds.gap(reach: HintBounds, direction: PointerDirection): Int = when (direction) {
        PointerDirection.UP -> top - reach.top
        PointerDirection.DOWN -> reach.bottom - bottom
        PointerDirection.LEFT -> left - reach.left
        PointerDirection.RIGHT -> reach.right - right
    }.coerceAtLeast(0)

    private fun HintBounds.meets(other: HintBounds) =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom

    /** Bounds of the innermost node at [point] that [matches]. Children drawn last are on top. */
    private fun boundsAt(
        node: ScreenNode,
        point: GesturePoint,
        depth: Int = 0,
        matches: (ScreenNode, HintBounds) -> Boolean,
    ): HintBounds? {
        val bounds = node.boundsInScreen()
        if (depth > MAX_DEPTH || !node.isVisibleToUser || !bounds.has(point)) return null
        for (i in node.childCount - 1 downTo 0) {
            val child = node.child(i) ?: continue
            val found = boundsAt(child, point, depth + 1, matches)
            child.recycle()
            if (found != null) return found
        }
        return bounds.takeIf { matches(node, it) }
    }

    private fun ScrollNode.scrolls(direction: PointerDirection): Boolean {
        val isHorizontal = orientation == ScrollOrientation.HORIZONTAL
        return when (direction) {
            PointerDirection.UP -> TallFocusScroll.scrollActionFor(this, VerticalDirection.UP) != null
            PointerDirection.DOWN -> TallFocusScroll.scrollActionFor(this, VerticalDirection.DOWN) != null
            PointerDirection.LEFT ->
                ScrollAction.LEFT in actions || isHorizontal && ScrollAction.BACKWARD in actions
            PointerDirection.RIGHT ->
                ScrollAction.RIGHT in actions || isHorizontal && ScrollAction.FORWARD in actions
        }
    }

    private fun HintBounds.has(point: GesturePoint) = point.x in left until right && point.y in top until bottom

    private val HintBounds.size: Int get() = (right - left) * (bottom - top)

    private const val MAX_DEPTH = 60
}
