package com.dpadwarrior.betterkeynav.accessibility

import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds
import com.dpadwarrior.betterkeynav.accessibility.keys.FakeNode
import com.dpadwarrior.betterkeynav.accessibility.keys.button
import com.dpadwarrior.betterkeynav.accessibility.keys.window
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class FocusRestoreTest {

    private val row0 = button(0)
    private val row1 = button(1)
    private val list = FakeNode(
        "list", isFocusable = true, bounds = HintBounds(0, 0, 500, 300), children = listOf(row0, row1)
    )
    private val root = window(list)

    @Test
    fun `picks the row at the point over the list holding it`() {
        assertSame(row1, FocusRestore.focusableAt(root, 250, 150))
    }

    @Test
    fun `falls back to the list where no row is`() {
        assertSame(list, FocusRestore.focusableAt(root, 250, 250))
    }

    @Test
    fun `nothing outside every focusable`() {
        assertNull(FocusRestore.focusableAt(root, 700, 700))
    }

    private val listBounds = GestureBounds(0, 243, 1076, 1200)
    private val rowBounds = GestureBounds(0, 429, 1076, 600)
    private val otherRow = GestureBounds(0, 600, 1076, 771)

    @Test
    fun `restored row wins over the list that contains it`() {
        assertEquals(rowBounds, FocusRestore.gestureTarget(listBounds, rowBounds))
    }

    @Test
    fun `restored row stands in when nothing is reported`() {
        assertEquals(rowBounds, FocusRestore.gestureTarget(null, rowBounds))
    }

    @Test
    fun `a different focused row wins over the restored one`() {
        assertEquals(otherRow, FocusRestore.gestureTarget(otherRow, rowBounds))
    }

    @Test
    fun `focus already on the restored row stays`() {
        assertEquals(rowBounds, FocusRestore.gestureTarget(rowBounds, rowBounds))
    }

    @Test
    fun `without a restore the focused bounds are used`() {
        assertEquals(listBounds, FocusRestore.gestureTarget(listBounds, null))
        assertNull(FocusRestore.gestureTarget(null, null))
    }
}
