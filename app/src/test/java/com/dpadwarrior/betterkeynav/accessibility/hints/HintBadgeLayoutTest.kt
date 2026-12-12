package com.dpadwarrior.betterkeynav.accessibility.hints

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HintBadgeLayoutTest {

    private fun badge(left: Float, top: Float) = BadgeRect(left, top, width = 20f, height = 20f)

    private fun place(vararg badges: BadgeRect, screenWidth: Float = 480f) =
        HintBadgeLayout.place(badges.toList(), screenWidth, screenHeight = 640f, gap = 2f)

    @Test
    fun `badges that don't touch stay where their targets are`() {
        val wanted = listOf(badge(0f, 0f), badge(100f, 0f), badge(0f, 100f))

        assertEquals(wanted, place(*wanted.toTypedArray()))
    }

    @Test
    fun `badges sharing a corner line up side by side, in label order`() {
        val placed = place(badge(10f, 50f), badge(10f, 50f), badge(12f, 52f))

        assertEquals(listOf(10f, 32f, 54f), placed.map { it.left })
        assertNoOverlaps(placed)
    }

    @Test
    fun `with no room on the right a badge drops below instead`() {
        val placed = place(badge(450f, 50f), badge(450f, 50f), screenWidth = 480f)

        assertEquals(450f, placed[1].left)
        assertEquals(72f, placed[1].top)
        assertNoOverlaps(placed)
    }

    @Test
    fun `badges are kept inside the screen`() {
        val placed = place(badge(-30f, -5f), badge(470f, 630f))

        assertEquals(BadgeRect(0f, 0f, 20f, 20f), placed[0])
        assertEquals(BadgeRect(460f, 620f, 20f, 20f), placed[1])
    }

    @Test
    fun `a crowded corner never ends with two badges on top of each other`() {
        val placed = place(*Array(26) { badge(5f, 5f) })

        assertNoOverlaps(placed)
    }

    private fun assertNoOverlaps(placed: List<BadgeRect>) {
        for (i in placed.indices) for (j in i + 1 until placed.size) {
            assertFalse("badges $i and $j overlap", placed[i].intersects(placed[j]))
        }
        assertTrue(placed.isNotEmpty())
    }
}
