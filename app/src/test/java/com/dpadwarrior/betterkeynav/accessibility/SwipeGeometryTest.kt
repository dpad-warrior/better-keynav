package com.dpadwarrior.betterkeynav.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeGeometryTest {

    private val screenW = 1080
    private val screenH = 2000
    private val density = 1f // edge inset = 32px

    private fun swipe(bounds: SwipeBounds, direction: SwipeDirection) =
        SwipeGeometry.computeSwipe(bounds, screenW, screenH, direction, density)

    private val box = SwipeBounds(100, 200, 900, 1200)

    @Test
    fun `swipe up moves bottom to top inside bounds on the centre line`() {
        val p = swipe(box, SwipeDirection.UP)!!
        assertEquals(500, p.startX)
        assertEquals(500, p.endX)
        assertTrue(p.startY > p.endY)
        assertTrue(p.startY < box.bottom && p.endY > box.top)
        // 15% of 1000 = 150
        assertEquals(1050, p.startY)
        assertEquals(350, p.endY)
    }

    @Test
    fun `swipe down moves top to bottom`() {
        val p = swipe(box, SwipeDirection.DOWN)!!
        assertEquals(350, p.startY)
        assertEquals(1050, p.endY)
        assertEquals(p.startX, p.endX)
    }

    @Test
    fun `swipe left moves right to left on the centre line`() {
        val p = swipe(box, SwipeDirection.LEFT)!!
        // 15% of 800 = 120
        assertEquals(780, p.startX)
        assertEquals(220, p.endX)
        assertEquals(700, p.startY)
        assertEquals(700, p.endY)
    }

    @Test
    fun `swipe right moves left to right`() {
        val p = swipe(box, SwipeDirection.RIGHT)!!
        assertEquals(220, p.startX)
        assertEquals(780, p.endX)
        assertEquals(p.startY, p.endY)
    }

    @Test
    fun `bounds larger than the screen are clipped to it`() {
        val p = swipe(SwipeBounds(-500, -500, 5000, 5000), SwipeDirection.DOWN)!!
        assertTrue(p.startY >= 0 && p.endY <= screenH)
        assertTrue(p.startX in 0..screenW)
        assertEquals(1080 / 2, p.startX)
    }

    @Test
    fun `swipe stays inside the system gesture edge inset`() {
        val full = SwipeBounds(0, 0, screenW, screenH)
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
        val full = SwipeBounds(0, 0, screenW, screenH)
        val p = SwipeGeometry.computeSwipe(full, screenW, screenH, SwipeDirection.RIGHT, 3f)!!
        // Safe width 1080 - 192 = 888, 15% = 133 -> start at 96 + 133
        assertEquals(96 + 133, p.startX)
        assertEquals(984 - 133, p.endX)
    }

    @Test
    fun `bounds fully inside the edge inset have no swipe`() {
        assertNull(swipe(SwipeBounds(0, 0, 20, 20), SwipeDirection.UP))
    }

    @Test
    fun `bounds off screen have no swipe`() {
        assertNull(swipe(SwipeBounds(2000, 3000, 2500, 3500), SwipeDirection.LEFT))
    }

    @Test
    fun `empty bounds have no swipe`() {
        assertNull(swipe(SwipeBounds(300, 300, 300, 300), SwipeDirection.DOWN))
    }

    @Test
    fun `clipped span measures along the swipe axis after clipping`() {
        val b = SwipeBounds(-100, 1500, 500, 2600)
        assertEquals(500, SwipeGeometry.clippedSpan(b, screenW, screenH, SwipeDirection.UP))
        assertEquals(500, SwipeGeometry.clippedSpan(b, screenW, screenH, SwipeDirection.LEFT))
        assertEquals(0, SwipeGeometry.clippedSpan(SwipeBounds(0, 3000, 10, 3100), screenW, screenH, SwipeDirection.UP))
        assertNotNull(swipe(b, SwipeDirection.UP))
    }
}
