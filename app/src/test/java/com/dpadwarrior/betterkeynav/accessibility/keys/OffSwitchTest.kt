package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.SwipeDirection
import com.dpadwarrior.betterkeynav.accessibility.SwipeTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

class OffSwitchTest {

    @Test
    fun `with the app disabled, every key passes through`() {
        val h = Harness().bindEverything()
        h.settings.appEnabled = false

        h.assertEverythingPassesThrough()
    }

    @Test
    fun `with the app disabled, the swipe modifier with a D-pad key starts no swipe`() {
        val h = Harness().bindEverything()
        h.settings.swipeTrigger = SwipeTrigger.MODIFIER
        h.settings.swipeModifierKeyCode = KeyEvent.KEYCODE_Z
        h.settings.appEnabled = false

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
    fun `while a key binding is being captured, every key passes through`() {
        val h = Harness().bindEverything()
        h.capturingKey = true

        h.assertEverythingPassesThrough()
    }

    @Test
    fun `disabling the app closes Quick Jump, Input Mode and Touch Lock`() {
        val field = textField(0).apply { focused = true }
        val h = Harness(window(field, button(1))).bindEverything()
        h.hold(KeyEvent.KEYCODE_SPACE)
        h.press(KeyEvent.KEYCODE_M)
        assertTrue(h.overlay.shown && h.blocker.blocking)

        h.settings.appEnabled = false
        h.pipeline.onAppDisabled()

        assertFalse(h.overlay.shown)
        assertFalse(h.blocker.blocking)

        h.settings.appEnabled = true
        h.down(KeyEvent.KEYCODE_ENTER)
        assertTrue(h.banner.shown)
        h.pipeline.onAppDisabled()
        assertFalse(h.banner.shown)
    }

    @Test
    fun `turning the app off cancels the gesture, and the held key's UP is still consumed`() {
        val h = Harness().bindEverything()
        assertTrue(h.down(KeyEvent.KEYCODE_T))
        assertTrue(h.screen.gestureHeld)

        h.settings.appEnabled = false
        h.pipeline.onAppDisabled()

        assertEquals(1, h.screen.gestureCancels)
        assertFalse(h.screen.gestureHeld)
        assertTrue(h.up(KeyEvent.KEYCODE_T))
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_T))
    }
}
