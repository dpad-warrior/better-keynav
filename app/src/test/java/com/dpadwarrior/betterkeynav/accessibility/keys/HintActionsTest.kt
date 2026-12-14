package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.HintAction
import com.dpadwarrior.betterkeynav.accessibility.HintHoldAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What tapping and holding a Quick Jump hint key do, and how the click modifier swaps them. */
class HintActionsTest {

    private val buttons = List(3, ::button)
    private val h = Harness(window(*buttons.toTypedArray())).apply {
        settings.quickJumpKeyCode = KeyEvent.KEYCODE_M
        settings.clickModifierKeyCode = KeyEvent.KEYCODE_ALT_LEFT
    }

    private fun open() = assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_M))

    @Test
    fun `a tap focuses when the key comes up, and the app sees none of it`() {
        open()

        assertTrue(h.down(KeyEvent.KEYCODE_1))
        assertFalse("nothing happens until we know it's a tap", buttons[1].focused)
        assertTrue(h.up(KeyEvent.KEYCODE_1))

        assertTrue(buttons[1].focused)
        assertEquals(0, buttons[1].clicks)
        assertFalse(h.overlay.shown)
    }

    @Test
    fun `holding a hint long-presses it, and its late UP is swallowed`() {
        buttons[2].isLongClickable = true
        open()

        assertEquals(CONSUMED, h.hold(KeyEvent.KEYCODE_2))

        assertEquals(1, buttons[2].longClicks)
        assertFalse(buttons[2].focused)
        assertEquals(0, buttons[2].clicks)
        assertFalse(h.overlay.shown)
    }

    @Test
    fun `a long press goes to the nearest long-clickable ancestor of the labeled item`() {
        val text = FakeNode("text", isClickable = true, bounds = row(0))
        val bubble = FakeNode("bubble", isLongClickable = true, bounds = row(0), children = listOf(text))
        val h = Harness(window(bubble)).apply { settings.quickJumpKeyCode = KeyEvent.KEYCODE_M }
        h.press(KeyEvent.KEYCODE_M)

        h.hold(KeyEvent.KEYCODE_0)

        assertEquals(1, bubble.longClicks)
        assertEquals(0, text.longClicks)
    }

    @Test
    fun `an item nothing can long-press says so`() {
        open()

        h.hold(KeyEvent.KEYCODE_0)

        assertEquals(listOf("Can't long-press that"), h.toast.messages)
    }

    @Test
    fun `with taps set to click, the modifier focuses instead`() {
        h.settings.hintTapAction = HintAction.CLICK
        open()
        assertEquals(true, h.overlay.status?.clickMode)

        h.down(KeyEvent.KEYCODE_ALT_LEFT)
        assertEquals(false, h.overlay.status?.clickMode)
        h.press(KeyEvent.KEYCODE_1)
        h.up(KeyEvent.KEYCODE_ALT_LEFT)

        assertTrue(buttons[1].focused)
        assertEquals(0, buttons[1].clicks)

        open()
        h.press(KeyEvent.KEYCODE_2)
        assertEquals(1, buttons[2].clicks)
    }

    @Test
    fun `tap to click and hold to focus`() {
        h.settings.hintTapAction = HintAction.CLICK
        h.settings.hintHoldAction = HintHoldAction.OPPOSITE
        open()
        h.press(KeyEvent.KEYCODE_0)
        assertEquals(1, buttons[0].clicks)

        open()
        h.hold(KeyEvent.KEYCODE_1)
        assertTrue(buttons[1].focused)
        assertEquals(0, buttons[1].clicks)
    }

    @Test
    fun `with holding off a hint acts as soon as its key goes down`() {
        h.settings.hintHoldAction = HintHoldAction.OFF
        open()

        assertTrue(h.down(KeyEvent.KEYCODE_1))
        assertTrue(buttons[1].focused)
        assertTrue(h.up(KeyEvent.KEYCODE_1))
    }

    @Test
    fun `the action is fixed when the hint key goes down`() {
        open()
        h.down(KeyEvent.KEYCODE_ALT_LEFT)
        h.down(KeyEvent.KEYCODE_1)
        // Modifier let go first.
        h.up(KeyEvent.KEYCODE_ALT_LEFT)
        h.up(KeyEvent.KEYCODE_1)

        assertEquals(1, buttons[1].clicks)
    }

    @Test
    fun `Back while a hint key is down cancels without acting`() {
        buttons[1].isLongClickable = true
        open()
        h.down(KeyEvent.KEYCODE_1)

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_BACK))
        h.timer.elapse()
        assertTrue(h.up(KeyEvent.KEYCODE_1))

        assertFalse(h.overlay.shown)
        assertFalse(buttons[1].focused)
        assertEquals(0, buttons[1].longClicks)
    }

    @Test
    fun `a second key while a hint key is down makes it a tap, and the app sees neither`() {
        open()
        assertTrue(h.down(KeyEvent.KEYCODE_1))

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_2))
        assertTrue(h.up(KeyEvent.KEYCODE_1))

        assertTrue(buttons[1].focused)
        assertFalse(buttons[2].focused)
    }

    @Test
    fun `the screen turning off while a hint key is down does nothing to it`() {
        buttons[1].isLongClickable = true
        open()
        h.down(KeyEvent.KEYCODE_1)

        h.pipeline.onScreenOff()
        h.timer.elapse()

        assertEquals(0, buttons[1].longClicks)
        assertTrue(h.up(KeyEvent.KEYCODE_1))
    }
}
