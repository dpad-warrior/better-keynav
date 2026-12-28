package com.dpadwarrior.betterkeynav.accessibility.pointer

import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePoint
import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds
import kotlin.math.sqrt

enum class PointerDirection(val dx: Int, val dy: Int) {
    UP(0, -1), DOWN(0, 1), LEFT(-1, 0), RIGHT(1, 0);

    val opposite: PointerDirection
        get() = when (this) {
            UP -> DOWN
            DOWN -> UP
            LEFT -> RIGHT
            RIGHT -> LEFT
        }
}

/**
 * Where the on-screen pointer is and how it moves: a short press nudges it, holding a direction
 * moves it slowly at first and then faster. Speeds are in screens, not pixels, so it feels the
 * same on any phone. Framework-free, so it runs in plain JVM tests.
 */
class PointerMotion(area: HintBounds) {

    var area = area
        private set
    private var x = area.centerX.toFloat()
    private var y = area.centerY.toFloat()
    private val held = linkedSetOf<PointerDirection>()
    private var heldMs = 0L

    val point: GesturePoint get() = GesturePoint(x.toInt(), y.toInt())
    val isMoving: Boolean get() = held.isNotEmpty()

    private val side: Int get() = minOf(area.right - area.left, area.bottom - area.top)

    /** The held directions that push against an edge, where the arrow can't follow. */
    val pushedEdges: List<PointerDirection>
        get() = held.filter { isAtEdge(it) && it.opposite !in held }

    fun isAtEdge(direction: PointerDirection): Boolean = when (direction) {
        PointerDirection.UP -> y <= area.top
        PointerDirection.DOWN -> y >= area.bottom - 1f
        PointerDirection.LEFT -> x <= area.left
        PointerDirection.RIGHT -> x >= area.right - 1f
    }

    /** The screen may have been turned since the last move. */
    fun moveInto(area: HintBounds) {
        this.area = area
        move(0f, 0f)
    }

    fun press(direction: PointerDirection) {
        if (held.isEmpty()) heldMs = 0
        held += direction
        move(direction.dx * side * NUDGE, direction.dy * side * NUDGE)
    }

    fun release(direction: PointerDirection) {
        held -= direction
    }

    fun stop() = held.clear()

    /** Moves for [elapsedMs] more. Returns false once there's nowhere left to go. */
    fun step(elapsedMs: Long, speed: PointerSpeed, acceleration: PointerAcceleration): Boolean {
        val dx = held.sumOf { it.dx }
        val dy = held.sumOf { it.dy }
        if (dx == 0 && dy == 0) return held.isNotEmpty()
        heldMs += elapsedMs
        val ramp = ((heldMs - SLOW_MS).toFloat() / acceleration.rampMs).coerceIn(0f, 1f)
        val screensPerSecond =
            speed.factor * (acceleration.slowest + (acceleration.fastest - acceleration.slowest) * ramp)
        // Diagonals shouldn't be faster.
        val distance = side * screensPerSecond * elapsedMs / 1_000 / sqrt((dx * dx + dy * dy).toFloat())
        return move(dx * distance, dy * distance)
    }

    private fun move(dx: Float, dy: Float): Boolean {
        val fromX = x
        val fromY = y
        x = (x + dx).coerceIn(area.left.toFloat(), area.right - 1f)
        y = (y + dy).coerceIn(area.top.toFloat(), area.bottom - 1f)
        return x != fromX || y != fromY
    }

    /**
     * The finger's path to scroll towards [direction] around the pointer: it moves the other way,
     * as on a touchscreen. It stays [within] what scrolls, or the finger would land on something
     * else, and off the screen's edges, where a swipe means something else.
     */
    fun scrollPath(direction: PointerDirection, within: HintBounds = area): List<GesturePoint> {
        val columns = inner(within.left, within.right, area.left, area.right)
        val rows = inner(within.top, within.bottom, area.top, area.bottom)
        return if (direction.dx != 0) {
            val fixed = y.toInt().coerceIn(rows)
            along(x, columns, direction.dx).map { GesturePoint(it, fixed) }
        } else {
            val fixed = x.toInt().coerceIn(columns)
            along(y, rows, direction.dy).map { GesturePoint(fixed, it) }
        }
    }

    private fun inner(low: Int, high: Int, screenLow: Int, screenHigh: Int): IntRange {
        val margin = side / 10
        val inner = maxOf(low, screenLow + margin)..minOf(high - 1, screenHigh - margin)
        // Something thin along the edge has no part away from it.
        return if (inner.isEmpty()) low..high - 1 else inner
    }

    private fun along(position: Float, range: IntRange, sign: Int): List<Int> {
        val half = minOf(side * SCROLL / 2, (range.last - range.first) * 0.45f)
        val center = position.coerceIn(range.first + half, range.last - half)
        return listOf((center + sign * half).toInt(), (center - sign * half).toInt())
    }

    private companion object {
        // Of the screen's shorter side.
        const val NUDGE = 0.01f
        const val SCROLL = 0.5f

        // How long a held direction stays slow before it speeds up.
        const val SLOW_MS = 200L
    }
}
