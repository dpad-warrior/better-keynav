package com.dpadwarrior.betterkeynav.accessibility

import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Direction the finger moves during a swipe. */
enum class SwipeDirection(val isVertical: Boolean) {
    UP(true),
    DOWN(true),
    LEFT(false),
    RIGHT(false)
}

/** Plain-int screen rectangle, so the gesture geometry stays free of Android framework types. */
data class GestureBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

data class SwipePath(val startX: Int, val startY: Int, val endX: Int, val endY: Int)

/** Pure geometry for swipes that start inside a focused element. */
object SwipeGeometry {
    /** Margin kept from every screen edge, to avoid the back / shade / home gesture zones. */
    const val SYSTEM_GESTURE_EDGE_DP = 32

    /** Share of the focused element's span the start is kept from its trailing edge. */
    private const val START_INSET_FRACTION = 0.15f

    /** The screen less [SYSTEM_GESTURE_EDGE_DP] on every side: where a gesture's fingers may go. */
    fun safeArea(screenW: Int, screenH: Int, density: Float): GestureBounds {
        val edge = (SYSTEM_GESTURE_EDGE_DP * density).toInt()
        return GestureBounds(edge, edge, screenW - edge, screenH - edge)
    }

    fun intersect(a: GestureBounds, b: GestureBounds): GestureBounds? {
        val r = GestureBounds(maxOf(a.left, b.left), maxOf(a.top, b.top), minOf(a.right, b.right), minOf(a.bottom, b.bottom))
        return r.takeIf { it.width > 0 && it.height > 0 }
    }

    /**
     * The longest swipe from [focused]: it starts inside the element's part of the screen, 15% of
     * its span in from the trailing edge (the bottom for an upward swipe) and centred across the
     * swipe, and runs to the far side of the screen, kept [SYSTEM_GESTURE_EDGE_DP] from every
     * edge. Null if the element is off screen or there's no room in that direction.
     */
    fun computeSwipe(
        focused: GestureBounds,
        screenW: Int,
        screenH: Int,
        direction: SwipeDirection,
        density: Float
    ): SwipePath? {
        val safe = safeArea(screenW, screenH, density)
        val start = intersect(focused, safe) ?: return null
        val inset = ((if (direction.isVertical) start.height else start.width) * START_INSET_FRACTION).toInt()
        val cx = (start.left + start.right) / 2
        val cy = (start.top + start.bottom) / 2
        val path = when (direction) {
            SwipeDirection.UP -> SwipePath(cx, start.bottom - inset, cx, safe.top)
            SwipeDirection.DOWN -> SwipePath(cx, start.top + inset, cx, safe.bottom)
            SwipeDirection.LEFT -> SwipePath(start.right - inset, cy, safe.left, cy)
            SwipeDirection.RIGHT -> SwipePath(start.left + inset, cy, safe.right, cy)
        }
        return path.takeIf { it.startX != it.endX || it.startY != it.endY }
    }
}

data class GesturePoint(val x: Int, val y: Int)

/** Pure geometry for taps on an element. */
object TapGeometry {
    /** The centre of the on-screen part of [bounds]. Null if none of it is on screen. */
    fun tapPoint(bounds: GestureBounds, screenW: Int, screenH: Int): GesturePoint? {
        val area = SwipeGeometry.intersect(bounds, GestureBounds(0, 0, screenW, screenH)) ?: return null
        return GesturePoint((area.left + area.right) / 2, (area.top + area.bottom) / 2)
    }
}

/** One segment of a held swipe, dispatched as a continued stroke. */
sealed interface SwipeStep {
    /** The finger moves from [from] to [to] and stays down. */
    data class Move(val from: GesturePoint, val to: GesturePoint) : SwipeStep

    /** The finger holds still at [at], then lifts, so the release carries no fling. */
    data class Lift(val at: GesturePoint) : SwipeStep
}

/**
 * A swipe that keeps moving along [path] while its key is held: each [next] advances the finger
 * by [stepPx] until [release] or the end of the path, then lifts. A short press still moves at
 * least [minDistancePx] (capped at the path length), so it can't read as a tap.
 */
class HeldSwipe(private val path: SwipePath, private val stepPx: Int, private val minDistancePx: Int) {
    private val length = maxOf(Math.abs(path.endX - path.startX), Math.abs(path.endY - path.startY))
    private var travelled = 0
    private var released = false
    private var lifted = false

    val isReleased: Boolean get() = released

    fun release() {
        released = true
    }

    /** The next segment to dispatch, or null once the finger has lifted. */
    fun next(): SwipeStep? {
        if (lifted) return null
        val limit = if (released) minOf(minDistancePx, length) else length
        if (travelled >= limit) {
            lifted = true
            return SwipeStep.Lift(pointAt(travelled))
        }
        val from = pointAt(travelled)
        travelled = minOf(travelled + stepPx, limit)
        return SwipeStep.Move(from, pointAt(travelled))
    }

    private fun pointAt(distance: Int): GesturePoint {
        if (length == 0) return GesturePoint(path.startX, path.startY)
        return GesturePoint(
            path.startX + (path.endX - path.startX) * distance / length,
            path.startY + (path.endY - path.startY) * distance / length
        )
    }
}

/** Which way a pinch moves the fingers. */
enum class PinchDirection { IN, OUT }

/** Which way a rotation turns the fingers, as seen on screen. */
enum class RotateDirection { CW, CCW }

/** Where a pinch happens: two fingers on opposite sides of [centre], [minRadius] to [maxRadius] away. */
data class PinchSpan(val centre: GesturePoint, val horizontal: Boolean, val minRadius: Int, val maxRadius: Int)

/** Pure geometry for two-finger pinches centred on an element. */
object PinchGeometry {
    const val MIN_RADIUS_DP = 24
    const val MAX_RADIUS_DP = 200

    /**
     * The pinch for [focused]: centred on the visible centre of the element (kept inside the safe
     * area), along whichever axis has more room to the safe edges. The fingers start
     * [MIN_RADIUS_DP] from the centre, or end there, and travel out to the room on that axis,
     * capped at [MAX_RADIUS_DP]. Null if the element is off screen or there's no room.
     */
    fun computePinch(focused: GestureBounds, screenW: Int, screenH: Int, density: Float): PinchSpan? {
        val safe = SwipeGeometry.safeArea(screenW, screenH, density)
        if (safe.width <= 0 || safe.height <= 0) return null
        val point = TapGeometry.tapPoint(focused, screenW, screenH) ?: return null
        val cx = point.x.coerceIn(safe.left, safe.right)
        val cy = point.y.coerceIn(safe.top, safe.bottom)
        val roomX = minOf(cx - safe.left, safe.right - cx)
        val roomY = minOf(cy - safe.top, safe.bottom - cy)
        val min = (MIN_RADIUS_DP * density).toInt()
        val max = minOf(maxOf(roomX, roomY), (MAX_RADIUS_DP * density).toInt())
        if (max <= min) return null
        return PinchSpan(GesturePoint(cx, cy), roomX >= roomY, min, max)
    }

    /** The two fingers when the pinch is [progress] (0 to 1) of the way through. */
    fun fingersAt(span: PinchSpan, direction: PinchDirection, progress: Float): List<GesturePoint> {
        val travelled = ((span.maxRadius - span.minRadius) * progress.coerceIn(0f, 1f)).roundToInt()
        val radius = when (direction) {
            PinchDirection.OUT -> span.minRadius + travelled
            PinchDirection.IN -> span.maxRadius - travelled
        }
        val (cx, cy) = span.centre
        return if (span.horizontal) {
            listOf(GesturePoint(cx - radius, cy), GesturePoint(cx + radius, cy))
        } else {
            listOf(GesturePoint(cx, cy - radius), GesturePoint(cx, cy + radius))
        }
    }
}

/** Where a rotation happens: two fingers on opposite sides of [centre], [radius] away. */
data class RotateCircle(val centre: GesturePoint, val radius: Int)

/** Pure geometry for two-finger rotations centred on an element. */
object RotateGeometry {
    const val RADIUS_DP = 120
    const val MIN_RADIUS_DP = 20

    /**
     * The rotation for [focused]: centred like a pinch, with [RADIUS_DP] reduced until the whole
     * circle fits in the safe area. Null if the element is off screen or the circle would be
     * under [MIN_RADIUS_DP].
     */
    fun computeRotate(focused: GestureBounds, screenW: Int, screenH: Int, density: Float): RotateCircle? {
        val safe = SwipeGeometry.safeArea(screenW, screenH, density)
        if (safe.width <= 0 || safe.height <= 0) return null
        val point = TapGeometry.tapPoint(focused, screenW, screenH) ?: return null
        val cx = point.x.coerceIn(safe.left, safe.right)
        val cy = point.y.coerceIn(safe.top, safe.bottom)
        val room = minOf(minOf(cx - safe.left, safe.right - cx), minOf(cy - safe.top, safe.bottom - cy))
        val radius = minOf((RADIUS_DP * density).toInt(), room)
        if (radius < (MIN_RADIUS_DP * density).toInt()) return null
        return RotateCircle(GesturePoint(cx, cy), radius)
    }

    /**
     * The two fingers after turning [degrees]. They start on the horizontal axis. Screen y points
     * down, so a growing angle turns clockwise as seen on screen.
     */
    fun fingersAt(circle: RotateCircle, direction: RotateDirection, degrees: Float): List<GesturePoint> {
        val signed = if (direction == RotateDirection.CW) degrees else -degrees
        val radians = Math.toRadians(signed.toDouble())
        val dx = (circle.radius * cos(radians)).roundToInt()
        val dy = (circle.radius * sin(radians)).roundToInt()
        val (cx, cy) = circle.centre
        return listOf(GesturePoint(cx + dx, cy + dy), GesturePoint(cx - dx, cy - dy))
    }
}

/** One segment of a held gesture, dispatched as continued strokes, one per finger. */
sealed interface GestureStep {
    /** Each finger follows its polyline in [paths] (one point list per finger) and stays down. */
    data class Move(val paths: List<List<GesturePoint>>) : GestureStep {
        val from: List<GesturePoint> get() = paths.map { it.first() }
        val to: List<GesturePoint> get() = paths.map { it.last() }
    }

    /** The fingers hold still at [at], then lift, so the release carries no fling. */
    data class Lift(val at: List<GesturePoint>) : GestureStep
}

/** How long a held gesture may stay down. */
object HoldLimit {
    /**
     * A held gesture is let go after this long, counted from its start. Its key's release ends it,
     * but if that release were ever lost the fingers would stay down and the D-pad stay blocked
     * (see KeyScreen.isGestureActive). No real press is this long.
     */
    const val MAX_HOLD_MS = 30_000L

    fun expired(startedMs: Long, nowMs: Long) = nowMs - startedMs >= MAX_HOLD_MS
}

/** Something that steps fingers along while its key is held, until [release] or its end. */
interface HeldSteps {
    val isReleased: Boolean

    fun release()

    /** The next segment to dispatch, or null once the fingers have lifted. */
    fun next(): GestureStep?
}

/** A finger held down in place until [release], then lifted. */
class HeldPress(private val at: GesturePoint) : HeldSteps {
    override var isReleased = false
        private set
    private var lifted = false
    // Android can't continue a stroke that's a single point (the continuation is cancelled and
    // the finger never lifts in the app), so each held step nudges the finger 1px across and
    // back, far below any touch slop.
    private val nudged = GesturePoint(at.x + 1, at.y)
    private var current = at

    override fun release() {
        isReleased = true
    }

    override fun next(): GestureStep? {
        if (lifted) return null
        if (isReleased) {
            lifted = true
            return GestureStep.Lift(listOf(current))
        }
        val from = current
        current = if (current == at) nudged else at
        return GestureStep.Move(listOf(listOf(from, current)))
    }
}

/**
 * A multi-finger gesture that keeps going while its key is held. [fingersAt] gives the fingers at
 * a progress from 0 to 1; each [next] advances [stepProgress] until [release] or the end, then
 * lifts. A short press still goes at least [minProgress] of the way, so it can't read as a tap.
 * A step longer than [maxChordProgress] is cut into straight pieces no longer than that, to follow a curve.
 */
class HeldGesture(
    private val fingersAt: (Float) -> List<GesturePoint>,
    private val stepProgress: Float,
    private val minProgress: Float,
    private val maxChordProgress: Float = 1f
) : HeldSteps {
    private var progress = 0f
    private var lifted = false
    override var isReleased = false
        private set

    override fun release() {
        isReleased = true
    }

    override fun next(): GestureStep? {
        if (lifted) return null
        val limit = if (isReleased) minOf(minProgress, 1f) else 1f
        if (progress >= limit) {
            lifted = true
            return GestureStep.Lift(fingersAt(progress))
        }
        val from = progress
        progress = minOf(progress + stepProgress, limit)
        val pieces = ceil((progress - from) / maxChordProgress).toInt().coerceAtLeast(1)
        val samples = (0..pieces).map { i ->
            fingersAt(if (i == pieces) progress else from + (progress - from) * i / pieces)
        }
        // Samples are per instant; the paths are per finger.
        return GestureStep.Move(samples.first().indices.map { f -> samples.map { it[f] } })
    }
}
