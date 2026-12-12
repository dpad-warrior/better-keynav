package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.AppFilterMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Quick Jump clicking with a real touch in the apps picked for it. */
class SimulatedTapTest {

    private val buttons = List(3, ::button)
    private val h = Harness(window(*buttons.toTypedArray())).apply {
        settings.quickJumpKeyCode = KeyEvent.KEYCODE_M
        settings.clickModifierKeyCode = KeyEvent.KEYCODE_ALT_LEFT
        settings.simulatedTapAppList = setOf(APP)
    }

    private fun clickHint(keyCode: Int) {
        h.press(KeyEvent.KEYCODE_M)
        h.down(KeyEvent.KEYCODE_ALT_LEFT)
        assertEquals(CONSUMED, h.press(keyCode))
        h.up(KeyEvent.KEYCODE_ALT_LEFT)
    }

    @Test
    fun `in a picked app a click is a real tap on the item instead`() {
        clickHint(KeyEvent.KEYCODE_1)

        assertEquals(listOf(row(1) to false), h.screen.taps)
        assertEquals(0, buttons[1].clicks)
    }

    @Test
    fun `holding a hint long-presses with a real touch`() {
        h.press(KeyEvent.KEYCODE_M)

        assertEquals(CONSUMED, h.hold(KeyEvent.KEYCODE_2))

        assertEquals(listOf(row(2) to true), h.screen.taps)
        assertEquals(0, buttons[2].longClicks)
    }

    @Test
    fun `focusing never touches the screen`() {
        h.press(KeyEvent.KEYCODE_M)
        h.press(KeyEvent.KEYCODE_1)

        assertTrue(buttons[1].focused)
        assertEquals(emptyList<Any>(), h.screen.taps)
    }

    @Test
    fun `apps not picked keep the accessibility click`() {
        h.settings.simulatedTapAppList = setOf("org.telegram.messenger")

        clickHint(KeyEvent.KEYCODE_1)

        assertEquals(emptyList<Any>(), h.screen.taps)
        assertEquals(1, buttons[1].clicks)
    }

    @Test
    fun `System UI is never touched, even with every app picked`() {
        val keys = List(3, ::button)
        val h = Harness(window(*keys.toTypedArray(), packageName = SYSTEM_UI)).apply {
            settings.quickJumpKeyCode = KeyEvent.KEYCODE_M
            settings.clickModifierKeyCode = KeyEvent.KEYCODE_ALT_LEFT
            settings.simulatedTapAppFilterMode = AppFilterMode.ALL_EXCEPT_SELECTED
        }
        h.press(KeyEvent.KEYCODE_M)
        h.down(KeyEvent.KEYCODE_ALT_LEFT)
        h.press(KeyEvent.KEYCODE_1)

        assertEquals(emptyList<Any>(), h.screen.taps)
        assertEquals(1, keys[1].clicks)
    }

    @Test
    fun `under Touch Lock the click stays an accessibility click`() {
        h.settings.touchLockKeyCode = KeyEvent.KEYCODE_SPACE
        h.hold(KeyEvent.KEYCODE_SPACE)
        assertTrue(h.blocker.blocking)

        clickHint(KeyEvent.KEYCODE_1)

        assertEquals(emptyList<Any>(), h.screen.taps)
        assertEquals(1, buttons[1].clicks)
    }

    @Test
    fun `a touch that can't be dispatched falls back to the accessibility click`() {
        h.screen.tapsDispatch = false

        clickHint(KeyEvent.KEYCODE_1)

        assertEquals(1, buttons[1].clicks)
    }
}
