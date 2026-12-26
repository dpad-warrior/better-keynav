package com.dpadwarrior.betterkeynav.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TapGeometryTest {

    private val screenW = 1080
    private val screenH = 2000

    private fun tap(bounds: GestureBounds) = TapGeometry.tapPoint(bounds, screenW, screenH)

    @Test
    fun `taps the centre of an element fully on screen`() {
        assertEquals(GesturePoint(500, 700), tap(GestureBounds(100, 200, 900, 1200)))
    }

    @Test
    fun `taps the centre of the visible part of an element cut off by the screen edge`() {
        assertEquals(GesturePoint(540, 1800), tap(GestureBounds(0, 1600, 1080, 2400)))
    }

    @Test
    fun `no tap for an element entirely off screen`() {
        assertNull(tap(GestureBounds(0, 2100, 1080, 2300)))
    }
}
