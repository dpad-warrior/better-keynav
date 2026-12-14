package com.dpadwarrior.betterkeynav.accessibility.gestures

import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds

/** A point on screen, in pixels. */
data class GesturePoint(val x: Int, val y: Int)

/** What the finger does, in screen coordinates. Timing is up to whoever performs it. */
sealed class GesturePlan {
    data class Tap(val point: GesturePoint) : GesturePlan()
    data class LongPress(val point: GesturePoint) : GesturePlan()
    data class DoubleTap(val point: GesturePoint) : GesturePlan()

    /** A finger drawn through [points]: a quick flick, or a slow drag with [slow]. */
    data class Swipe(val points: List<GesturePoint>, val slow: Boolean) : GesturePlan()
}

/** Where an arrow key moves the finger. Up means the finger goes up the screen. */
enum class GestureDirection { UP, DOWN, LEFT, RIGHT }

/**
 * The 3×4 gesture grid, laid out like a phone keypad over [area]:
 *
 * ```
 *  1 | 2 | 3
 *  4 | 5 | 6
 *  7 | 8 | 9
 *  * | 0 | #
 * ```
 *
 * Kept framework-free so it runs in plain JVM tests.
 */
class GestureGrid(val area: HintBounds) {

    val cellWidth: Int get() = (area.right - area.left) / COLUMNS
    val cellHeight: Int get() = (area.bottom - area.top) / ROWS

    /** The center of the cell for [key] (one of [KEYS]). */
    fun center(key: Char): GesturePoint {
        val index = KEYS.indexOf(key)
        require(index >= 0) { "Not a grid key: $key" }
        val column = index % COLUMNS
        val row = index / COLUMNS
        return GesturePoint(
            x = area.left + cellWidth * column + cellWidth / 2,
            y = area.top + cellHeight * row + cellHeight / 2,
        )
    }

    /**
     * Where an arrow from [from] takes the finger: a third of the area's height (up/down) or width
     * (left/right) that way, kept off the area's outer edge. That margin matters: a swipe that
     * reaches the top of the screen can pull down the notification shade instead.
     */
    fun move(from: GesturePoint, direction: GestureDirection): GesturePoint {
        val width = area.right - area.left
        val height = area.bottom - area.top
        val marginX = width / EDGE_MARGIN_DIVISOR
        val marginY = height / EDGE_MARGIN_DIVISOR
        val moved = when (direction) {
            GestureDirection.UP -> from.copy(y = from.y - height / 3)
            GestureDirection.DOWN -> from.copy(y = from.y + height / 3)
            GestureDirection.LEFT -> from.copy(x = from.x - width / 3)
            GestureDirection.RIGHT -> from.copy(x = from.x + width / 3)
        }
        return GesturePoint(
            x = moved.x.coerceIn(area.left + marginX, area.right - marginX),
            y = moved.y.coerceIn(area.top + marginY, area.bottom - marginY),
        )
    }

    /** The middle of the area, where an arrow starts when no cell was picked first. */
    val middle: GesturePoint
        get() = GesturePoint((area.left + area.right) / 2, (area.top + area.bottom) / 2)

    companion object {
        const val COLUMNS = 3
        const val ROWS = 4

        /** The grid's keys, row by row. */
        const val KEYS = "123456789*0#"

        private const val EDGE_MARGIN_DIVISOR = 16
    }
}

/**
 * The keys typed in one gesture session, and the gesture they make:
 *
 * - one cell: a tap there, or a long press if its key was held;
 * - the same cell twice and nothing else: a double tap;
 * - anything longer: a swipe through the cell centers, an arrow adding a step that way from the
 *   last point. A held last key makes it a slow drag instead of a flick.
 */
class GestureRecorder {

    private sealed class Step {
        data class Cell(val key: Char) : Step()
        data class Arrow(val direction: GestureDirection) : Step()
    }

    private val steps = mutableListOf<Step>()
    private var lastHeld = false

    val isEmpty: Boolean get() = steps.isEmpty()

    fun addCell(key: Char) {
        require(key in GestureGrid.KEYS) { "Not a grid key: $key" }
        steps += Step.Cell(key)
        lastHeld = false
    }

    fun addArrow(direction: GestureDirection) {
        steps += Step.Arrow(direction)
        lastHeld = false
    }

    /** The last key typed was held past the long-press timeout. */
    fun markLastHeld() {
        if (steps.isNotEmpty()) lastHeld = true
    }

    /** The finger's path so far, for drawing; empty before the first key. */
    fun points(grid: GestureGrid): List<GesturePoint> {
        val points = mutableListOf<GesturePoint>()
        for (step in steps) {
            val next = when (step) {
                is Step.Cell -> grid.center(step.key)
                is Step.Arrow -> grid.move(points.lastOrNull() ?: grid.middle, step.direction)
            }
            // An arrow can start from the middle with no cell typed first.
            if (points.isEmpty() && step is Step.Arrow) points += grid.middle
            if (points.lastOrNull() != next) points += next
        }
        return points
    }

    /** The gesture the keys make, or null when nothing was typed. */
    fun plan(grid: GestureGrid): GesturePlan? {
        if (steps.isEmpty()) return null
        val cells = steps.filterIsInstance<Step.Cell>()
        if (steps.size == 2 && cells.size == 2 && cells[0] == cells[1] && !lastHeld) {
            return GesturePlan.DoubleTap(grid.center(cells[0].key))
        }
        val points = points(grid)
        if (points.size == 1) {
            return if (lastHeld) GesturePlan.LongPress(points[0]) else GesturePlan.Tap(points[0])
        }
        return GesturePlan.Swipe(points, slow = lastHeld)
    }
}
