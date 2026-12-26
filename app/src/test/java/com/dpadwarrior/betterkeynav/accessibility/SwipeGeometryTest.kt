package com.dpadwarrior.betterkeynav.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeGeometryTest {

    private val screenW = 1080
    private val screenH = 2000
    private val density = 1f // edge inset = 32px

    private fun swipe(focused: GestureBounds, direction: SwipeDirection) =
        SwipeGeometry.computeSwipe(focused, screenW, screenH, direction, density)

    // A 100px-tall, 800px-wide row.
    private val row = GestureBounds(100, 1000, 900, 1100)

    @Test
    fun `swipe up starts near the bottom of the row and runs to the top of the screen`() {
        // 15% of the row's 100 = 15; the safe top is 32
        assertEquals(SwipePath(500, 1085, 500, 32), swipe(row, SwipeDirection.UP))
    }

    @Test
    fun `swipe down starts near the top of the row and runs to the bottom of the screen`() {
        assertEquals(SwipePath(500, 1015, 500, 1968), swipe(row, SwipeDirection.DOWN))
    }

    @Test
    fun `swipe left starts near the row's right side, at its height`() {
        // 15% of the row's 800 = 120
        assertEquals(SwipePath(780, 1050, 32, 1050), swipe(row, SwipeDirection.LEFT))
    }

    @Test
    fun `swipe right starts near the row's left side`() {
        assertEquals(SwipePath(220, 1050, 1048, 1050), swipe(row, SwipeDirection.RIGHT))
    }

    @Test
    fun `an element partly off screen starts inside its visible part`() {
        val p = swipe(GestureBounds(0, 1800, 1080, 2400), SwipeDirection.UP)!!
        // Visible part 1800..1968 (168 tall), 15% = 25
        assertEquals(SwipePath(540, 1943, 540, 32), p)
    }

    @Test
    fun `swipe stays inside the system gesture edge inset`() {
        val full = GestureBounds(0, 0, screenW, screenH)
        for (direction in SwipeDirection.entries) {
            val p = swipe(full, direction)!!
            for ((x, y) in listOf(p.startX to p.startY, p.endX to p.endY)) {
                assertTrue(x in 32..(screenW - 32))
                assertTrue(y in 32..(screenH - 32))
            }
        }
    }

    @Test
    fun `edge inset scales with density`() {
        val p = SwipeGeometry.computeSwipe(row, screenW, screenH, SwipeDirection.RIGHT, 3f)!!
        assertEquals(984, p.endX)
    }

    @Test
    fun `an element inside the edge inset has no swipe`() {
        assertNull(swipe(GestureBounds(0, 0, 20, 20), SwipeDirection.UP))
    }

    @Test
    fun `an element off screen has no swipe`() {
        assertNull(swipe(GestureBounds(2000, 3000, 2500, 3500), SwipeDirection.LEFT))
    }

    @Test
    fun `empty bounds have no swipe`() {
        assertNull(swipe(GestureBounds(300, 300, 300, 300), SwipeDirection.DOWN))
    }
}

class HeldSwipeTest {

    // Straight up, 1000px long.
    private val path = SwipePath(500, 1500, 500, 500)

    private fun HeldSwipe.drain(): List<SwipeStep> = generateSequence { next() }.toList()

    @Test
    fun `while held it moves a step at a time along the path`() {
        val swipe = HeldSwipe(path, stepPx = 100, minDistancePx = 50)

        assertEquals(SwipeStep.Move(GesturePoint(500, 1500), GesturePoint(500, 1400)), swipe.next())
        assertEquals(SwipeStep.Move(GesturePoint(500, 1400), GesturePoint(500, 1300)), swipe.next())
    }

    @Test
    fun `release lifts where the finger is`() {
        val swipe = HeldSwipe(path, stepPx = 100, minDistancePx = 50)
        swipe.next()
        swipe.next()

        swipe.release()

        assertEquals(listOf(SwipeStep.Lift(GesturePoint(500, 1300))), swipe.drain())
    }

    @Test
    fun `a release before the minimum distance still moves that far`() {
        val swipe = HeldSwipe(path, stepPx = 30, minDistancePx = 80)
        swipe.next()

        swipe.release()

        assertEquals(
            listOf(
                SwipeStep.Move(GesturePoint(500, 1470), GesturePoint(500, 1440)),
                SwipeStep.Move(GesturePoint(500, 1440), GesturePoint(500, 1420)),
                SwipeStep.Lift(GesturePoint(500, 1420))
            ),
            swipe.drain()
        )
    }

    @Test
    fun `held past the end it stops at the end and lifts`() {
        val swipe = HeldSwipe(path, stepPx = 400, minDistancePx = 50)

        val steps = swipe.drain()

        assertEquals(SwipeStep.Move(GesturePoint(500, 700), GesturePoint(500, 500)), steps[2])
        assertEquals(SwipeStep.Lift(GesturePoint(500, 500)), steps.last())
        assertEquals(4, steps.size)
        assertNull(swipe.next())
    }
}
