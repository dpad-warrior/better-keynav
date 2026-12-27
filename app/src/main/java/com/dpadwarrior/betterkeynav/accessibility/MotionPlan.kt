package com.dpadwarrior.betterkeynav.accessibility

import kotlin.math.hypot
import kotlin.math.roundToInt

/** The touch event actions a gesture is injected as. */
enum class MotionAction { DOWN, POINTER_DOWN, MOVE, POINTER_UP, UP, CANCEL }

/**
 * One touch event to inject [atMs] after the start of the segment it belongs to. [pointers] are
 * the fingers the event carries, finger id = index; [actionIndex] is the finger a POINTER_DOWN or
 * POINTER_UP is about.
 */
data class MotionFrame(
    val action: MotionAction,
    val actionIndex: Int,
    val pointers: List<GesturePoint>,
    val atMs: Long
)

/**
 * Turns the steps of a gesture ([GestureStep]) into the touch events that play it: the first
 * finger goes DOWN, the others POINTER_DOWN, MOVE events carry every finger along its path every
 * [TICK_MS], and the fingers lift last-first. Pure, so Android's MotionEvent isn't needed to check it.
 */
class MotionPlan {
    private var down = false
    private var fingers: List<GesturePoint> = emptyList()

    /** Whether any finger is down, so a CANCEL has something to cancel. */
    val isDown: Boolean get() = down

    /**
     * Frames for [move] played over [durationMs]. The first call puts the fingers down at the
     * start of their paths, at offset 0. With [lift] they come up at the end, at speed.
     */
    fun move(move: GestureStep.Move, durationMs: Long, lift: Boolean): List<MotionFrame> {
        val frames = mutableListOf<MotionFrame>()
        if (!down) {
            down = true
            val start = move.from
            frames += MotionFrame(MotionAction.DOWN, 0, start.take(1), 0)
            for (i in 1 until start.size) {
                frames += MotionFrame(MotionAction.POINTER_DOWN, i, start.take(i + 1), 0)
            }
            fingers = start
        }
        val ticks = maxOf(1L, (durationMs + TICK_MS - 1) / TICK_MS).toInt()
        for (tick in 1..ticks) {
            val fraction = tick.toFloat() / ticks
            fingers = move.paths.map { pointAlong(it, fraction) }
            frames += MotionFrame(MotionAction.MOVE, 0, fingers, durationMs * tick / ticks)
        }
        if (lift) frames += lift(durationMs)
        return frames
    }

    /** Frames for the fingers holding still for [holdMs], then lifting. */
    fun lift(at: List<GesturePoint>, holdMs: Long): List<MotionFrame> {
        fingers = at
        return lift(holdMs)
    }

    /** The CANCEL that ends a gesture that can't go on, or nothing if no finger is down. */
    fun cancel(): List<MotionFrame> {
        if (!down) return emptyList()
        down = false
        return listOf(MotionFrame(MotionAction.CANCEL, 0, fingers, 0))
    }

    private fun lift(atMs: Long): List<MotionFrame> {
        down = false
        val frames = mutableListOf<MotionFrame>()
        for (i in fingers.size - 1 downTo 1) {
            frames += MotionFrame(MotionAction.POINTER_UP, i, fingers.take(i + 1), atMs)
        }
        frames += MotionFrame(MotionAction.UP, 0, fingers.take(1), atMs)
        return frames
    }

    companion object {
        const val TICK_MS = 16L

        /** The point [fraction] of the way along [path] by length. */
        fun pointAlong(path: List<GesturePoint>, fraction: Float): GesturePoint {
            if (path.size == 1 || fraction >= 1f) return path.last()
            val lengths = path.zipWithNext { a, b -> hypot((b.x - a.x).toFloat(), (b.y - a.y).toFloat()) }
            val total = lengths.sum()
            if (total == 0f) return path.first()
            var remaining = fraction * total
            for (i in lengths.indices) {
                if (remaining <= lengths[i] || i == lengths.lastIndex) {
                    val t = if (lengths[i] == 0f) 0f else (remaining / lengths[i]).coerceIn(0f, 1f)
                    val a = path[i]
                    val b = path[i + 1]
                    return GesturePoint(
                        (a.x + (b.x - a.x) * t).roundToInt(),
                        (a.y + (b.y - a.y) * t).roundToInt()
                    )
                }
                remaining -= lengths[i]
            }
            return path.last()
        }
    }
}
