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
        val scroller = boundsAt(root, pointer.point) { node, _ -> node.toScrollNode().scrolls(direction) }
        if (scroller != null) return pointer.scrollPath(direction, scroller)

        // Maps, games and the like don't say that they scroll. They fill much of the screen,
        // unlike the rows and buttons a swipe would press.
        val path = pointer.scrollPath(direction)
        val screenSize = pointer.area.size
        val pressed = boundsAt(root, path.first()) { node, bounds ->
            (node.isClickable || node.isLongClickable) && bounds.has(path.last()) && bounds.size < screenSize / 2
        }
        return path.takeIf { pressed == null }
    }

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
