package com.dpadwarrior.betterkeynav.accessibility.gestures

import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A point on screen, in pixels. */
data class GesturePoint(val x: Int, val y: Int)

/** What the finger does, in screen coordinates. Timing is up to whoever performs it. */
sealed class GesturePlan {
    data class Tap(val point: GesturePoint) : GesturePlan()
    data class LongPress(val point: GesturePoint) : GesturePlan()
    data class DoubleTap(val point: GesturePoint) : GesturePlan()

    /**
     * A finger drawn through [points]: a quick flick, or a slow drag with [slow]. [steady] is in
     * between, for swipes that follow each other: flicks would add up to a wild fling.
     */
    data class Swipe(
        val points: List<GesturePoint>,
        val slow: Boolean,
        val steady: Boolean = false,
    ) : GesturePlan()

    /**
     * Two fingers moving at once, each along its own path: apart to zoom in ([zoom] > 0),
     * together to zoom out (< 0), around their center clockwise to twirl right ([turn] > 0) or
     * counterclockwise to twirl left (< 0). Both can happen in one gesture. [zoom] and [turn]
     * count the key presses that made it, for the status.
     */
    data class TwoFinger(
        val first: List<GesturePoint>,
        val second: List<GesturePoint>,
        val zoom: Int,
        val turn: Int,
    ) : GesturePlan()
}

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
     * Two fingers around [center], on opposite ends of a diagonal through it.
     *
     * Zooming ([zoom] presses, capped at [MAX_ZOOM_STEPS]): the fingers start close together and
     * end a sixth of the area's shorter side further out per press, or the reverse to zoom out.
     * Twirling ([turn] presses, capped at [MAX_TURN_STEPS]): they turn [TURN_DEGREES] a press
     * around the center, clockwise for positive [turn], a sixth of that side out from it.
     * Every point is kept off the area's edge.
     */
    fun twoFinger(center: GesturePoint, zoom: Int, turn: Int): GesturePlan.TwoFinger {
        val unit = minOf(area.right - area.left, area.bottom - area.top)
        val margin = unit / 16
        // Offsets along each axis of the diagonal; the radius is that times √2.
        val near = margin
        val far = near + unit / 6 * abs(zoom).coerceIn(1, MAX_ZOOM_STEPS)
        val (fromOffset, toOffset) = when {
            zoom > 0 -> near to far
            zoom < 0 -> far to near
            else -> unit / 6 to unit / 6
        }
        val turnSteps = turn.coerceIn(-MAX_TURN_STEPS, MAX_TURN_STEPS)
        val sweep = Math.toRadians(TURN_DEGREES * turnSteps.toDouble())
        // A straight line needs two points; an arc, one every 15 degrees.
        val segments = maxOf(1, abs(TURN_DEGREES * turnSteps) / 15)

        fun finger(startAngle: Double) = (0..segments).map { i ->
            val t = i.toDouble() / segments
            val radius = (fromOffset + (toOffset - fromOffset) * t) * sqrt(2.0)
            // Screen y grows downwards, so a growing angle turns clockwise.
            val angle = startAngle + sweep * t
            GesturePoint(
                x = (center.x + (radius * cos(angle)).roundToInt()).coerceIn(area.left + margin, area.right - margin),
                y = (center.y + (radius * sin(angle)).roundToInt()).coerceIn(area.top + margin, area.bottom - margin),
            )
        }

        return GesturePlan.TwoFinger(
            first = finger(Math.toRadians(225.0)),
            second = finger(Math.toRadians(45.0)),
            zoom = zoom.coerceIn(-MAX_ZOOM_STEPS, MAX_ZOOM_STEPS),
            turn = turnSteps,
        )
    }

    /** The middle of the area, where two fingers go when no cell was picked first. */
    val middle: GesturePoint
        get() = GesturePoint((area.left + area.right) / 2, (area.top + area.bottom) / 2)

    companion object {
        const val COLUMNS = 3
        const val ROWS = 4

        /** The grid's keys, row by row. */
        const val KEYS = "123456789*0#"

        const val MAX_ZOOM_STEPS = 3
        const val MAX_TURN_STEPS = 4
        const val TURN_DEGREES = 45
    }
}

/**
 * The keys typed in one gesture session, and the gesture they make:
 *
 * - one cell: a tap there, or a long press if its key was held;
 * - the same cell twice and nothing else: a double tap;
 * - more cells: a swipe through their centers. A held last key makes it a slow drag instead of
 *   a flick;
 * - zoom or twirl presses: two fingers around the last cell (the middle with no cell), zooming by
 *   the zoom-in presses minus the zoom-out ones and turning by the right presses minus the left
 *   ones. Presses that cancel out are left out.
 */
class GestureRecorder {

    private sealed class Step {
        data class Cell(val key: Char) : Step()
        data class Zoom(val zoomIn: Boolean) : Step()
        data class Turn(val clockwise: Boolean) : Step()
    }

    private val steps = mutableListOf<Step>()
    private var lastHeld = false

    val isEmpty: Boolean get() = steps.isEmpty()

    fun addCell(key: Char) {
        require(key in GestureGrid.KEYS) { "Not a grid key: $key" }
        steps += Step.Cell(key)
        lastHeld = false
    }

    fun addZoom(zoomIn: Boolean) {
        steps += Step.Zoom(zoomIn)
        lastHeld = false
    }

    fun addTurn(clockwise: Boolean) {
        steps += Step.Turn(clockwise)
        lastHeld = false
    }

    /** The last key typed was held past the long-press timeout. */
    fun markLastHeld() {
        if (steps.isNotEmpty()) lastHeld = true
    }

    /** The cell centers typed so far, in order, without repeats in a row. */
    fun points(grid: GestureGrid): List<GesturePoint> {
        val points = mutableListOf<GesturePoint>()
        for (step in steps) {
            if (step !is Step.Cell) continue
            val next = grid.center(step.key)
            if (points.lastOrNull() != next) points += next
        }
        return points
    }

    /** The gesture the keys make, or null when nothing was typed. */
    fun plan(grid: GestureGrid): GesturePlan? {
        val zoom = steps.filterIsInstance<Step.Zoom>().sumOf { if (it.zoomIn) 1 else -1 }
        val turn = steps.filterIsInstance<Step.Turn>().sumOf { if (it.clockwise) 1 else -1 }
        if (zoom != 0 || turn != 0) {
            val center = points(grid).lastOrNull() ?: grid.middle
            return grid.twoFinger(center, zoom, turn)
        }
        val cells = steps.filterIsInstance<Step.Cell>()
        if (cells.isEmpty()) return null
        if (cells.size == 2 && cells[0] == cells[1] && !lastHeld) {
            return GesturePlan.DoubleTap(grid.center(cells[0].key))
        }
        val points = points(grid)
        if (points.size == 1) {
            return if (lastHeld) GesturePlan.LongPress(points[0]) else GesturePlan.Tap(points[0])
        }
        return GesturePlan.Swipe(points, slow = lastHeld)
    }
}
