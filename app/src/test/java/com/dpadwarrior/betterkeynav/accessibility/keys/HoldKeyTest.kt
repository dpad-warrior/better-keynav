package com.dpadwarrior.betterkeynav.accessibility.keys

import android.accessibilityservice.AccessibilityService
import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.HoldKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One key with two jobs: here # opens the gesture grid, and the pointer when held. */
class HoldKeyTest {

    private val pound = KeyEvent.KEYCODE_POUND
    private val h = Harness().apply {
        settings.gestureKeyCode = pound
        settings.pointerKeyCode = HoldKey.of(pound)
    }

    @Test
    fun `a press does one job, a hold the other`() {
        assertEquals(CONSUMED, h.press(pound))
        assertTrue(h.gestureOverlay.shown)
        assertFalse(h.pointerOverlay.shown)
        h.press(KeyEvent.KEYCODE_BACK)

        assertEquals(CONSUMED, h.hold(pound))
        assertTrue(h.pointerOverlay.shown)
        assertFalse(h.gestureOverlay.shown)
    }

    @Test
    fun `with the pointer open a hold closes it, a press swaps it for the grid`() {
        h.hold(pound)
        h.hold(pound)
        assertFalse(h.pointerOverlay.shown)

        h.hold(pound)
        assertEquals(CONSUMED, h.press(pound))
        assertFalse(h.pointerOverlay.shown)
        assertTrue(h.gestureOverlay.shown)
    }

    @Test
    fun `the pointer works while its key is still down`() {
        h.down(pound)
        h.timer.elapse()
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_DPAD_CENTER))
        assertEquals(1, h.screen.taps.size)

        assertEquals(true, h.up(pound))
        assertTrue(h.pointerOverlay.shown)
    }

    @Test
    fun `the grid still works held together with its keys`() {
        h.down(pound)
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_2))
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_8))
        h.timer.elapse()
        assertTrue(h.screen.gestures.isEmpty())

        assertEquals(true, h.up(pound))

        assertEquals(1, h.screen.gestures.size)
        assertFalse(h.pointerOverlay.shown)
    }

    @Test
    fun `the grid on a held key opens, runs and closes with that key`() {
        h.settings.gestureKeyCode = HoldKey.of(pound)
        h.settings.pointerKeyCode = null

        h.hold(pound)
        assertTrue(h.gestureOverlay.shown)
        h.press(KeyEvent.KEYCODE_5)
        assertEquals(CONSUMED, h.press(pound))
        assertEquals(1, h.screen.gestures.size)
        assertFalse(h.gestureOverlay.shown)

        h.settings.gestureKeepOpen = true
        h.hold(pound)
        h.press(pound)
        assertFalse(h.gestureOverlay.shown)
    }

    @Test
    fun `Quick Jump on a held key closes with that key`() {
        h.settings.gestureKeyCode = null
        h.settings.quickJumpKeyCode = HoldKey.of(pound)
        h.settings.pointerKeyCode = null

        assertEquals(CONSUMED, h.hold(pound))
        assertTrue(h.overlay.shown)
        assertEquals(CONSUMED, h.press(pound))
        assertFalse(h.overlay.shown)
    }

    @Test
    fun `system shortcuts can be held too`() {
        h.settings.openNotificationsKeyCode = HoldKey.of(KeyEvent.KEYCODE_0)
        h.hold(KeyEvent.KEYCODE_0)
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS), h.screen.globalActions)
    }

    @Test
    fun `with nothing on a press the app gets it, once`() {
        h.settings.gestureKeyCode = null

        assertEquals(CONSUMED, h.press(pound))
        assertEquals(listOf(pound), h.shizuku.keys)

        // Typed fast: the next key goes down before this one is up.
        h.down(pound)
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_5))
        assertEquals(true, h.up(pound))
        assertEquals(listOf(pound, pound), h.shizuku.keys)
    }

    @Test
    fun `while typing the key types, held or not`() {
        h.screen.imeVisible = true
        h.pipeline.onWindowsChanged()

        assertEquals(PASSED, h.press(pound))
        assertEquals(PASSED, h.hold(pound))
        assertFalse(h.pointerOverlay.shown)
    }

    @Test
    fun `other keys aren't delayed`() {
        assertEquals(PASSED, h.hold(KeyEvent.KEYCODE_STAR))
    }

    @Test
    fun `screen off or a call while it's down does neither job`() {
        for (interrupt in listOf<() -> Unit>(
            { h.pipeline.onScreenOff() },
            { h.screen.inPhoneCall = true; h.pipeline.onPhoneCallChanged() },
        )) {
            h.down(pound)
            interrupt()
            h.timer.elapse()
            assertEquals("the app never saw its DOWN", true, h.up(pound))
            assertFalse(h.pointerOverlay.shown || h.gestureOverlay.shown)
        }
    }

    @Test
    fun `an UP that never came doesn't spoil the next press`() {
        h.down(pound)
        h.timer.elapse()
        assertTrue(h.pointerOverlay.shown)

        h.press(pound)
        assertTrue(h.gestureOverlay.shown)
    }
}
