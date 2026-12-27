package com.dpadwarrior.betterkeynav.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PinchGeometryTest {

    private val screenW = 1080
    private val screenH = 2000
    private val density = 1f // edge inset 32px, min radius 24px, max radius 200px

    private fun pinch(focused: GestureBounds) = PinchGeometry.computePinch(focused, screenW, screenH, density)

    @Test
    fun `a centred element pinches along the vertical axis when it has more room there`() {
        // The screen is 1080 wide and 2000 tall.
        val span = pinch(GestureBounds(0, 0, 1080, 2000))!!

        assertEquals(GesturePoint(540, 1000), span.centre)
        assertFalse(span.horizontal)
        assertEquals(24, span.minRadius)
        assertEquals(200, span.maxRadius)
    }

    @Test
    fun `it picks the horizontal axis when that has more room`() {
        // Centre (540, 100): 68px to the top safe edge, 508px to the sides.
        val span = pinch(GestureBounds(440, 50, 640, 150))!!

        assertTrue(span.horizontal)
        assertEquals(200, span.maxRadius)
    }

    @Test
    fun `the maximum radius is the room to the nearer safe edge when under the cap`() {
        // Centre (150, 150): 118px to the left safe edge, 118px to the top, far from the others.
        val span = pinch(GestureBounds(100, 100, 200, 200))!!

        assertEquals(118, span.maxRadius)
    }

    @Test
    fun `no pinch when there's no room beyond the minimum`() {
        // Centre (50, 50): 18px of room each way, less than the 24px minimum.
        assertNull(pinch(GestureBounds(0, 0, 100, 100)))
    }

    @Test
    fun `no pinch for an element off screen`() {
        assertNull(pinch(GestureBounds(0, 2100, 1080, 2300)))
    }

    @Test
    fun `an element on the screen edge is centred inside the safe area`() {
        val span = pinch(GestureBounds(-200, 900, 40, 1100))!!

        // Visible part is x 0..40, centre 20, kept at the 32px safe edge.
        assertEquals(32, span.centre.x)
    }

    @Test
    fun `pinch out grows from the minimum radius to the maximum`() {
        val span = PinchSpan(GesturePoint(500, 1000), horizontal = true, minRadius = 24, maxRadius = 200)

        assertEquals(listOf(GesturePoint(476, 1000), GesturePoint(524, 1000)), PinchGeometry.fingersAt(span, PinchDirection.OUT, 0f))
        assertEquals(listOf(GesturePoint(300, 1000), GesturePoint(700, 1000)), PinchGeometry.fingersAt(span, PinchDirection.OUT, 1f))
    }

    @Test
    fun `pinch in shrinks from the maximum radius to the minimum`() {
        val span = PinchSpan(GesturePoint(500, 1000), horizontal = false, minRadius = 24, maxRadius = 200)

        assertEquals(listOf(GesturePoint(500, 800), GesturePoint(500, 1200)), PinchGeometry.fingersAt(span, PinchDirection.IN, 0f))
        assertEquals(listOf(GesturePoint(500, 976), GesturePoint(500, 1024)), PinchGeometry.fingersAt(span, PinchDirection.IN, 1f))
    }

    @Test
    fun `fingers stay inside the safe area through the whole pinch`() {
        val span = pinch(GestureBounds(100, 100, 200, 200))!!
        val safe = SwipeGeometry.safeArea(screenW, screenH, density)

        for (direction in PinchDirection.entries) {
            for (i in 0..20) {
                for (p in PinchGeometry.fingersAt(span, direction, i / 20f)) {
                    assertTrue(p.x in safe.left..safe.right && p.y in safe.top..safe.bottom)
                }
            }
        }
    }
}

class RotateGeometryTest {

    private val screenW = 1080
    private val screenH = 2000
    private val density = 1f

    private fun circle(focused: GestureBounds) = RotateGeometry.computeRotate(focused, screenW, screenH, density)

    private val unit = RotateCircle(GesturePoint(500, 1000), 60)

    @Test
    fun `the radius is 120dp in the middle of the screen`() {
        assertEquals(RotateCircle(GesturePoint(540, 1000), 120), circle(GestureBounds(0, 0, 1080, 2000)))
    }

    @Test
    fun `the radius shrinks to fit the safe area`() {
        // Centre (150, 150): 118px to the edges.
        assertEquals(118, circle(GestureBounds(100, 100, 200, 200))!!.radius)
        // Centre (70, 500): 38px to the left safe edge.
        assertEquals(38, circle(GestureBounds(40, 450, 100, 550))!!.radius)
    }

    @Test
    fun `no rotation when the circle would be under the minimum`() {
        // Centre (50, 50): 18px of room.
        assertNull(circle(GestureBounds(0, 0, 100, 100)))
        assertNull(circle(GestureBounds(0, 2100, 1080, 2300)))
        assertNotNull(circle(GestureBounds(0, 0, 1080, 2000)))
    }

    @Test
    fun `the fingers start on the horizontal axis`() {
        for (direction in RotateDirection.entries) {
            assertEquals(
                listOf(GesturePoint(560, 1000), GesturePoint(440, 1000)),
                RotateGeometry.fingersAt(unit, direction, 0f)
            )
        }
    }

    @Test
    fun `clockwise turns the right finger down, as seen on screen`() {
        val fingers = RotateGeometry.fingersAt(unit, RotateDirection.CW, 90f)

        assertEquals(listOf(GesturePoint(500, 1060), GesturePoint(500, 940)), fingers)
    }

    @Test
    fun `counterclockwise turns the right finger up, as seen on screen`() {
        val fingers = RotateGeometry.fingersAt(unit, RotateDirection.CCW, 90f)

        assertEquals(listOf(GesturePoint(500, 940), GesturePoint(500, 1060)), fingers)
    }

    @Test
    fun `half a turn swaps the fingers`() {
        assertEquals(
            listOf(GesturePoint(440, 1000), GesturePoint(560, 1000)),
            RotateGeometry.fingersAt(unit, RotateDirection.CW, 180f)
        )
    }
}

class HeldGestureTest {

    // Two fingers 100px apart moving apart along x, 200px each over the whole gesture.
    private fun fingersAt(progress: Float) = listOf(
        GesturePoint((500 - 200 * progress).toInt(), 1000),
        GesturePoint((500 + 200 * progress).toInt(), 1000)
    )

    private fun HeldSteps.drain(): List<GestureStep> = generateSequence { next() }.toList()

    @Test
    fun `while held it moves every finger a step at a time`() {
        val gesture = HeldGesture(::fingersAt, stepProgress = 0.25f, minProgress = 0.1f)

        val first = gesture.next() as GestureStep.Move
        val second = gesture.next() as GestureStep.Move

        assertEquals(listOf(GesturePoint(500, 1000), GesturePoint(500, 1000)), first.from)
        assertEquals(listOf(GesturePoint(450, 1000), GesturePoint(550, 1000)), first.to)
        assertEquals(first.to, second.from)
        assertEquals(listOf(GesturePoint(400, 1000), GesturePoint(600, 1000)), second.to)
        assertFalse(gesture.isReleased)
    }

    @Test
    fun `release lifts where the fingers are`() {
        val gesture = HeldGesture(::fingersAt, stepProgress = 0.25f, minProgress = 0.1f)
        gesture.next()
        gesture.next()

        gesture.release()

        assertEquals(
            listOf(GestureStep.Lift(listOf(GesturePoint(400, 1000), GesturePoint(600, 1000)))),
            gesture.drain()
        )
    }

    @Test
    fun `a release before the minimum still goes that far`() {
        val gesture = HeldGesture(::fingersAt, stepProgress = 0.1f, minProgress = 0.25f)
        gesture.next()

        gesture.release()
        val steps = gesture.drain()

        assertEquals(3, steps.size)
        assertEquals(listOf(GesturePoint(450, 1000), GesturePoint(550, 1000)), (steps[1] as GestureStep.Move).to)
        assertEquals(GestureStep.Lift(listOf(GesturePoint(450, 1000), GesturePoint(550, 1000))), steps.last())
    }

    @Test
    fun `held past the end it stops at the end and lifts`() {
        val gesture = HeldGesture(::fingersAt, stepProgress = 0.4f, minProgress = 0.1f)

        val steps = gesture.drain()

        assertEquals(4, steps.size)
        assertEquals(listOf(GesturePoint(300, 1000), GesturePoint(700, 1000)), (steps[2] as GestureStep.Move).to)
        assertEquals(GestureStep.Lift(listOf(GesturePoint(300, 1000), GesturePoint(700, 1000))), steps.last())
        assertNull(gesture.next())
    }

    @Test
    fun `a minimum over the whole gesture is capped at the end`() {
        val gesture = HeldGesture(::fingersAt, stepProgress = 0.5f, minProgress = 5f)
        gesture.release()

        assertEquals(3, gesture.drain().size)
    }

    @Test
    fun `a released gesture with a step covering all of it is one move and a lift`() {
        val gesture = HeldGesture(::fingersAt, stepProgress = 1f, minProgress = 1f)
        gesture.release()

        val steps = gesture.drain()

        assertEquals(2, steps.size)
        assertEquals(listOf(GesturePoint(300, 1000), GesturePoint(700, 1000)), (steps[0] as GestureStep.Move).to)
    }

    @Test
    fun `a long step is cut into chords along the curve`() {
        // Fingers on a quarter circle of radius 100 around (0, 0).
        val arc = { p: Float ->
            val a = Math.toRadians(90.0 * p)
            listOf(GesturePoint((100 * Math.cos(a)).toInt(), (100 * Math.sin(a)).toInt()))
        }
        val gesture = HeldGesture(arc, stepProgress = 1f, minProgress = 1f, maxChordProgress = 0.25f)
        gesture.release()

        val move = gesture.next() as GestureStep.Move

        assertEquals(1, move.paths.size)
        assertEquals(5, move.paths[0].size)
        assertEquals(GesturePoint(100, 0), move.from[0])
        assertEquals(GesturePoint(0, 100), move.to[0])
    }

    @Test
    fun `a press holds still until released, then lifts`() {
        val at = GesturePoint(300, 400)
        val press = HeldPress(at)

        val nudged = GesturePoint(at.x + 1, at.y)

        // Each held step moves 1px across and back: a single-point stroke can't be continued.
        assertEquals(GestureStep.Move(listOf(listOf(at, nudged))), press.next())
        assertEquals(GestureStep.Move(listOf(listOf(nudged, at))), press.next())
        assertEquals(GestureStep.Move(listOf(listOf(at, nudged))), press.next())
        press.release()

        assertEquals(GestureStep.Lift(listOf(nudged)), press.next())
        assertNull(press.next())
    }
}

class HoldLimitTest {

    @Test
    fun `a gesture is let go once it has been held for the maximum`() {
        assertFalse(HoldLimit.expired(startedMs = 1_000, nowMs = 1_000 + HoldLimit.MAX_HOLD_MS - 1))
        assertTrue(HoldLimit.expired(startedMs = 1_000, nowMs = 1_000 + HoldLimit.MAX_HOLD_MS))
    }
}
