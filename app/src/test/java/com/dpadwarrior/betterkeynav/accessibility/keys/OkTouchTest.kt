package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.AppFilterMode
import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The OK key touching the focused item for real, in the apps picked for it. */
class OkTouchTest {

    private val ok = KeyEvent.KEYCODE_DPAD_CENTER
    private val buttons = List(3, ::button)
    private val h = Harness(window(*buttons.toTypedArray())).apply {
        settings.okTouchAppList = setOf(APP)
        screen.gestureArea = HintBounds(0, 0, 1000, 2000)
    }

    private val noTaps = emptyList<Pair<HintBounds, Boolean>>()

    /** What Android does to the focus when a touch lands. */
    private fun clearFocus() = buttons.forEach { it.focused = false }

    @Test
    fun `OK taps the focused item, and the app sees nothing of the key`() {
        buttons[1].focus()

        assertEquals(CONSUMED, h.press(ok))

        assertEquals(listOf(row(1) to false), h.screen.taps)
        assertEquals(0, buttons[1].clicks)
    }

    @Test
    fun `holding OK long-presses once`() {
        buttons[1].focus()

        assertEquals(CONSUMED, h.hold(ok))

        assertEquals(listOf(row(1) to true), h.screen.taps)
    }

    @Test
    fun `other apps get the normal key`() {
        h.settings.okTouchAppList = setOf("org.telegram.messenger")
        buttons[1].focus()

        assertEquals(PASSED, h.press(ok))
        assertEquals(noTaps, h.screen.taps)
    }

    @Test
    fun `with nothing focused the key goes to the app`() {
        assertEquals(PASSED, h.press(ok))
        assertEquals(noTaps, h.screen.taps)
    }

    @Test
    fun `the item gets its focus back, so OK works again right away`() {
        h.screen.onTap = ::clearFocus
        buttons[1].focus()

        h.press(ok)
        assertTrue(buttons[1].focused)
        h.press(ok)

        assertEquals(listOf(row(1) to false, row(1) to false), h.screen.taps)
    }

    @Test
    fun `focus stays where the touch moved it`() {
        h.screen.onTap = { buttons[2].focus() }
        buttons[1].focus()

        h.press(ok)

        assertTrue(buttons[2].focused)
    }

    @Test
    fun `a touch that opens another window leaves the old one alone`() {
        h.screen.onTap = {
            clearFocus()
            h.screen.root = window(button(0))
        }
        buttons[1].focus()

        h.press(ok)

        assertFalse(buttons[1].focused)
    }

    @Test
    fun `in a list that keeps the focus, OK taps the selected row`() {
        val rows = List(3) { FakeNode("row$it", isClickable = true, bounds = row(it)) }
        val list = FakeNode("list", isFocusable = true, isClickable = true, children = rows)
        list.isCollection = true
        h.screen.root = window(list)
        list.focus()

        assertEquals("no row selected", PASSED, h.press(ok))
        rows[2].isSelected = true
        assertEquals(CONSUMED, h.press(ok))

        assertEquals(listOf(row(2) to false), h.screen.taps)
    }

    @Test
    fun `an item partly off screen is tapped where it shows`() {
        h.screen.gestureArea = HintBounds(0, 0, 500, 250)
        buttons[2].focus()

        h.press(ok)

        assertEquals(listOf(HintBounds(0, 200, 500, 250) to false), h.screen.taps)
    }

    @Test
    fun `another OK key can be chosen, and none turns it off`() {
        buttons[1].focus()
        h.settings.okKeyCode = KeyEvent.KEYCODE_ENTER
        assertEquals(PASSED, h.press(ok))
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_ENTER))

        h.settings.okKeyCode = null
        assertEquals(PASSED, h.press(ok))
        assertEquals(1, h.screen.taps.size)
    }

    @Test
    fun `a key remapped to Select counts as OK, with nothing injected`() {
        h.bindDpad()
        buttons[1].focus()

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_U))

        assertEquals(listOf(row(1) to false), h.screen.taps)
        assertEquals(emptyList<Injected>(), h.shizuku.injected)
    }

    @Test
    fun `System UI is never touched, even with every app picked`() {
        val key = button(0)
        h.screen.root = window(key, packageName = SYSTEM_UI)
        h.settings.okTouchAppFilterMode = AppFilterMode.ALL_EXCEPT_SELECTED
        key.focus()

        assertEquals(PASSED, h.press(ok))
        assertEquals(noTaps, h.screen.taps)
    }

    @Test
    fun `under Touch Lock OK is the normal key`() {
        h.settings.touchLockKeyCode = KeyEvent.KEYCODE_SPACE
        h.hold(KeyEvent.KEYCODE_SPACE)
        buttons[1].focus()

        assertEquals(PASSED, h.press(ok))
        assertEquals(noTaps, h.screen.taps)
    }

    @Test
    fun `on a text field OK still starts typing`() {
        val field = textField(0)
        h.screen.root = window(field)
        field.focus()

        h.press(ok)

        assertTrue(h.banner.shown)
        assertEquals(noTaps, h.screen.taps)
    }

    @Test
    fun `the screen changing while OK is down drops the touch but not the UP`() {
        buttons[1].focus()
        assertTrue(h.down(ok))
        h.screen.root = window(button(0), packageName = SYSTEM_UI)

        assertTrue(h.up(ok))

        assertEquals(noTaps, h.screen.taps)
    }

    @Test
    fun `the screen turning off or another key cancels a held OK`() {
        buttons[1].focus()
        h.down(ok)
        h.pipeline.onScreenOff()
        h.timer.elapse()
        assertTrue(h.up(ok))

        h.down(ok)
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_BACK))
        h.timer.elapse()
        assertTrue(h.up(ok))

        assertEquals(noTaps, h.screen.taps)
    }

    @Test
    fun `a touch that can't be dispatched falls back to a click`() {
        h.screen.tapsDispatch = false
        buttons[1].focus()

        h.press(ok)

        assertEquals(1, buttons[1].clicks)
    }
}
