package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.SwipeTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Every kind of gesture key stays out of the way where it would clash with typing or hints. The
// System UI text field case is in LockscreenSafetyTest.
class GestureExclusionTest {

    private val dedicatedKeys = listOf(
        KeyEvent.KEYCODE_T,
        KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_R, KeyEvent.KEYCODE_Y,
        KeyEvent.KEYCODE_F, KeyEvent.KEYCODE_G,
        KeyEvent.KEYCODE_H, KeyEvent.KEYCODE_B,
    )
    private val dpadKeys = listOf(
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
    )
    private val modifier = KeyEvent.KEYCODE_Z

    private fun dedicated() = Harness().bindEverything()

    private fun modified() = Harness().bindEverything().apply {
        settings.swipeTrigger = SwipeTrigger.MODIFIER
        settings.swipeModifierKeyCode = modifier
    }

    private fun Harness.gesturesStarted() =
        screen.swipes.size + screen.pinches.size + screen.rotates.size + screen.taps + screen.routes.size

    private fun Harness.enterInputMode() {
        screen.root = window(textField(0, text = "hi").apply { focused = true })
        press(KeyEvent.KEYCODE_ENTER)
        assertTrue(banner.shown)
    }

    private fun Harness.openQuickJump() {
        press(KeyEvent.KEYCODE_M)
        assertTrue(overlay.shown)
    }

    /** No gesture key starts anything, and [dpad] is what a D-pad key does after the modifier. */
    private fun check(setUp: Harness.() -> Unit, keys: Press?, dpad: Press) {
        val d = dedicated().apply(setUp)
        for (key in dedicatedKeys) {
            val result = d.press(key)
            if (keys != null) assertEquals("key $key", keys, result)
        }
        assertEquals(0, d.gesturesStarted())
        assertEquals(false, d.screen.gestureHeld)

        val m = modified().apply(setUp)
        m.down(modifier)
        for (key in dpadKeys) assertEquals("key $key", dpad, m.press(key))
        m.up(modifier)
        assertEquals(0, m.gesturesStarted())
        assertEquals(false, m.screen.gestureHeld)
    }

    @Test
    fun `no gesture while the keyboard is up`() =
        check({ screen.imeVisible = true }, keys = PASSED, dpad = PASSED)

    @Test
    fun `no gesture in Input Mode`() =
        check({ enterInputMode() }, keys = PASSED, dpad = PASSED)

    // Quick Jump has its own use for the keys, and the D-pad pages the hints.
    @Test
    fun `no gesture during Quick Jump`() =
        check({ openQuickJump() }, keys = null, dpad = CONSUMED)
}
