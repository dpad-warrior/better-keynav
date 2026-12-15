package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.HintAction
import com.dpadwarrior.betterkeynav.accessibility.HintHoldAction
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpHintStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Quick Jump on a QWERTY phone (Titan style): letter hints, IJKL/U remapped to the d-pad, and
 * Alt as the click modifier, with the tap and hold actions.
 */
class QwertyHintsTest {

    private val buttons = List(30, ::button)
    private val h = Harness(window(*buttons.toTypedArray())).bindDpad().apply {
        settings.quickJumpKeyCode = KeyEvent.KEYCODE_M
        settings.clickModifierKeyCode = KeyEvent.KEYCODE_ALT_LEFT
        settings.quickJumpHintStyle = QuickJumpHintStyle.LETTERS
    }

    private fun open() = assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_M))

    // Letters minus I, J, K, L, U (the d-pad): A-H, M, N, O, ...
    private val labels get() = h.overlay.labels.map { it.first }

    @Test
    fun `a tapped letter focuses, and no letter reaches the app`() {
        open()
        assertEquals(listOf("A", "B", "C"), labels.take(3))

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_B))

        assertTrue(buttons[1].focused)
        assertEquals(emptyList<Injected>(), h.shizuku.injected)
    }

    @Test
    fun `a held letter long-presses its item`() {
        buttons[2].isLongClickable = true
        open()

        assertEquals(CONSUMED, h.hold(KeyEvent.KEYCODE_C))

        assertEquals(1, buttons[2].longClicks)
    }

    @Test
    fun `Alt and a letter clicks`() {
        open()
        h.down(KeyEvent.KEYCODE_ALT_LEFT)
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_D))
        h.up(KeyEvent.KEYCODE_ALT_LEFT)

        assertEquals(1, buttons[3].clicks)
    }

    @Test
    fun `remapped L pages, and a held letter acts on the second page`() {
        // 21 letters per page, so A on page 2 is item 21.
        buttons[21].isLongClickable = true
        open()
        val perPage = labels.size

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_L))
        assertEquals(2, h.overlay.status?.page)
        assertEquals(CONSUMED, h.hold(KeyEvent.KEYCODE_A))

        assertEquals(21, perPage)
        assertEquals(1, buttons[21].longClicks)
        assertEquals(emptyList<Injected>(), h.shizuku.injected)
    }

    @Test
    fun `with taps set to click and holds to the opposite, a held letter focuses`() {
        h.settings.hintTapAction = HintAction.CLICK
        h.settings.hintHoldAction = HintHoldAction.OPPOSITE
        open()

        h.hold(KeyEvent.KEYCODE_E)

        assertTrue(buttons[4].focused)
        assertEquals(0, buttons[4].clicks)
    }

    @Test
    fun `a remapped d-pad key while a letter is down makes it a tap and isn't injected`() {
        open()
        h.down(KeyEvent.KEYCODE_A)

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_K))
        assertTrue(h.up(KeyEvent.KEYCODE_A))

        assertTrue(buttons[0].focused)
        assertFalse(h.overlay.shown)
        assertEquals(emptyList<Injected>(), h.shizuku.injected)
    }
}
