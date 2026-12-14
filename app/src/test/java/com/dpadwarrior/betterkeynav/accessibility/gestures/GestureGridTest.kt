package com.dpadwarrior.betterkeynav.accessibility.gestures

import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GestureGridTest {

    // A Qin F21 sized screen: cells are 160 x 160.
    private val grid = GestureGrid(HintBounds(0, 0, 480, 640))

    private fun record(vararg keys: Any, heldLast: Boolean = false) = GestureRecorder().apply {
        for (key in keys) when (key) {
            is Char -> addCell(key)
            is GestureDirection -> addArrow(key)
        }
        if (heldLast) markLastHeld()
    }

    @Test
    fun `cells are laid out like a phone keypad`() {
        assertEquals(GesturePoint(80, 80), grid.center('1'))
        assertEquals(GesturePoint(240, 240), grid.center('5'))
        assertEquals(GesturePoint(400, 400), grid.center('9'))
        assertEquals(GesturePoint(80, 560), grid.center('*'))
        assertEquals(GesturePoint(240, 560), grid.center('0'))
        assertEquals(GesturePoint(400, 560), grid.center('#'))
    }

    @Test
    fun `the grid follows its area, not the whole screen`() {
        val split = GestureGrid(HintBounds(0, 320, 480, 640))

        assertEquals(GesturePoint(240, 360), split.center('2'))
    }

    @Test
    fun `nothing typed is no gesture`() {
        assertNull(GestureRecorder().plan(grid))
    }

    @Test
    fun `one key taps its cell, and holding it long-presses`() {
        assertEquals(GesturePlan.Tap(GesturePoint(240, 240)), record('5').plan(grid))
        assertEquals(GesturePlan.LongPress(GesturePoint(240, 240)), record('5', heldLast = true).plan(grid))
    }

    @Test
    fun `the same key twice is a double tap`() {
        assertEquals(GesturePlan.DoubleTap(GesturePoint(400, 80)), record('3', '3').plan(grid))
    }

    @Test
    fun `8 5 2 flicks the finger up the middle`() {
        assertEquals(
            GesturePlan.Swipe(
                listOf(GesturePoint(240, 400), GesturePoint(240, 240), GesturePoint(240, 80)),
                slow = false,
            ),
            record('8', '5', '2').plan(grid),
        )
    }

    @Test
    fun `holding the last key makes the swipe a slow drag`() {
        val plan = record('4', '6', heldLast = true).plan(grid) as GesturePlan.Swipe

        assertEquals(true, plan.slow)
    }

    @Test
    fun `an arrow moves the finger a third of the screen that way`() {
        assertEquals(
            GesturePlan.Swipe(listOf(GesturePoint(240, 400), GesturePoint(240, 187)), slow = false),
            record('8', GestureDirection.UP).plan(grid),
        )
        assertEquals(
            GesturePlan.Swipe(listOf(GesturePoint(80, 240), GesturePoint(240, 240)), slow = false),
            record('4', GestureDirection.RIGHT).plan(grid),
        )
    }

    @Test
    fun `an arrow never takes the finger to the screen edge`() {
        val plan = record('2', GestureDirection.UP).plan(grid) as GesturePlan.Swipe

        // A sixteenth of the height in from the top, so the shade isn't pulled.
        assertEquals(GesturePoint(240, 40), plan.points.last())
    }

    @Test
    fun `an arrow with no key first starts from the middle`() {
        assertEquals(
            GesturePlan.Swipe(listOf(GesturePoint(240, 320), GesturePoint(400, 320)), slow = false),
            record(GestureDirection.RIGHT).plan(grid),
        )
    }

    @Test
    fun `repeating a key inside a longer path adds no point`() {
        val plan = record('8', '8', '2').plan(grid) as GesturePlan.Swipe

        assertEquals(listOf(GesturePoint(240, 400), GesturePoint(240, 80)), plan.points)
    }
}
