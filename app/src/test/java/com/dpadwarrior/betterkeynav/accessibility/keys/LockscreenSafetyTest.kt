package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.GestureRoute
import com.dpadwarrior.betterkeynav.accessibility.SwipeDirection
import com.dpadwarrior.betterkeynav.accessibility.SwipeTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockscreenSafetyTest {

    private fun passwordField() = textField(0).apply { focused = true }

    @Test
    fun `while a System UI text field is focused, every key passes through`() {
        val h = Harness(window(passwordField(), button(1), packageName = SYSTEM_UI)).bindEverything()

        h.assertEverythingPassesThrough()
    }

    @Test
    fun `while a System UI text field is focused, the swipe modifier with a D-pad key starts no swipe`() {
        val h = Harness(window(passwordField(), button(1), packageName = SYSTEM_UI)).bindEverything()
        h.settings.swipeTrigger = SwipeTrigger.MODIFIER
        h.settings.swipeModifierKeyCode = KeyEvent.KEYCODE_Z

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_Z))
        assertFalse(h.down(KeyEvent.KEYCODE_Z))
        for (key in listOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT
        )) assertEquals("key $key", PASSED, h.press(key))
        h.up(KeyEvent.KEYCODE_Z)

        assertEquals(emptyList<SwipeDirection>(), h.screen.swipes)
        assertFalse(h.screen.gestureHeld)
        assertEquals(emptyList<Injected>(), h.shizuku.injected)
    }

    @Test
    fun `System UI without a focused text field gets Quick Jump and the d-pad, but not jumps`() {
        val h = Harness(window(button(0), button(1), packageName = SYSTEM_UI)).bindEverything()

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_K))
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_Q))
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_P))
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_M))
        assertTrue(h.overlay.shown)
        assertEquals(listOf(KeyEvent.KEYCODE_DPAD_DOWN), h.shizuku.keys)
    }

    private fun lockWithPasswordField(h: Harness) {
        h.screen.root = window(passwordField(), packageName = SYSTEM_UI)
    }

    @Test
    fun `a System UI text field taking focus while touch lock is engaged gets every key, and starts no gesture`() {
        val h = Harness().bindEverything()
        h.hold(KeyEvent.KEYCODE_SPACE)
        assertTrue(h.blocker.blocking)
        lockWithPasswordField(h)
        h.pipeline.onWindowStateChanged()
        // Touch lock stays on over System UI; pressing the lock key itself would only unlock it.
        h.settings.touchLockKeyCode = null

        h.assertEverythingPassesThrough(expectBlocking = true)

        assertEquals(emptyList<GestureRoute>(), h.screen.routes)
    }

    @Test
    fun `a System UI text field taking focus during Quick Jump gets the keys`() {
        val h = Harness().bindEverything()
        h.press(KeyEvent.KEYCODE_M)

        lockWithPasswordField(h)

        // Including the click modifier, which Quick Jump would otherwise keep.
        for (key in listOf(KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_BACK)) {
            assertEquals("key $key", PASSED, h.press(key))
        }
        assertFalse(h.overlay.shown)
    }

    @Test
    fun `keys Quick Jump already held are released to nobody once a password field takes over`() {
        val h = Harness().bindEverything()
        assertTrue(h.down(KeyEvent.KEYCODE_M))
        assertTrue(h.down(KeyEvent.KEYCODE_ALT_LEFT))
        assertTrue(h.down(KeyEvent.KEYCODE_Z))

        lockWithPasswordField(h)

        assertTrue(h.up(KeyEvent.KEYCODE_Z))
        assertTrue(h.up(KeyEvent.KEYCODE_ALT_LEFT))
        assertTrue(h.up(KeyEvent.KEYCODE_M))
        assertFalse(h.overlay.shown)
    }

    @Test
    fun `the screen turning off closes Quick Jump`() {
        val h = Harness().bindEverything()
        h.press(KeyEvent.KEYCODE_M)

        h.pipeline.onScreenOff()

        assertFalse(h.overlay.shown)
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_1))
    }

    @Test
    fun `keys held when the screen turns off still work normally afterwards`() {
        val h = Harness().bindEverything()
        assertTrue(h.down(KeyEvent.KEYCODE_M))
        assertTrue(h.down(KeyEvent.KEYCODE_ALT_LEFT))
        assertTrue(h.down(KeyEvent.KEYCODE_Z))

        h.pipeline.onScreenOff()

        assertTrue(h.up(KeyEvent.KEYCODE_ALT_LEFT))
        assertTrue(h.up(KeyEvent.KEYCODE_M))
        // Z's UP never arrived; its next press is a whole one for the app.
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_Z))
    }
}
