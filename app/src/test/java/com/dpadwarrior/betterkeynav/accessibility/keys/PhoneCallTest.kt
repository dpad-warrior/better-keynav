package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneCallTest {

    private val star = KeyEvent.KEYCODE_STAR
    private val pound = KeyEvent.KEYCODE_POUND
    private val lockKey = KeyEvent.KEYCODE_SPACE
    private val h = Harness().bindEverything().apply {
        settings.quickJumpKeyCode = star
        settings.gestureKeyCode = pound
    }

    private fun startCall() {
        h.screen.inPhoneCall = true
        h.pipeline.onPhoneCallChanged()
    }

    private fun endCall() {
        h.screen.inPhoneCall = false
        h.pipeline.onPhoneCallChanged()
    }

    @Test
    fun `during a call every key reaches the phone, and has its job back afterwards`() {
        startCall()
        for (key in listOf(star, pound, KeyEvent.KEYCODE_5)) assertEquals(PASSED, h.press(key))
        h.assertEverythingPassesThrough()
        assertFalse(h.gestureOverlay.shown)

        endCall()
        assertEquals(CONSUMED, h.press(star))
        assertTrue(h.overlay.shown)
    }

    @Test
    fun `a call is noticed on the key press itself, without any notice`() {
        h.screen.inPhoneCall = true

        assertEquals(PASSED, h.press(pound))
        assertFalse(h.gestureOverlay.shown)
    }

    @Test
    fun `a call closes Quick Jump and the gesture grid`() {
        h.press(star)
        assertTrue(h.overlay.shown)
        startCall()
        assertFalse(h.overlay.shown)
        endCall()

        h.press(pound)
        assertTrue(h.gestureOverlay.shown)
        startCall()
        assertFalse(h.gestureOverlay.shown)
    }

    @Test
    fun `touch lock steps aside for the call and comes back`() {
        h.hold(lockKey)
        assertTrue(h.blocker.blocking)

        startCall()
        assertFalse(h.blocker.blocking)
        endCall()

        assertTrue(h.blocker.blocking)
    }

    @Test
    fun `holding the touch lock key as a call starts doesn't lock`() {
        h.down(lockKey)
        startCall()
        h.timer.elapse()
        h.up(lockKey)
        endCall()

        assertFalse(h.blocker.blocking)
    }

    @Test
    fun `a press that starts on one side of the call ends there too`() {
        // Picking "Answer" with a label: the call starts before the key is let go.
        assertTrue(h.down(star))
        startCall()
        assertTrue("its DOWN was ours", h.up(star))

        // Ending the call with a remapped key: the phone saw the DOWN, so it gets the UP.
        assertFalse(h.down(KeyEvent.KEYCODE_I))
        endCall()
        assertFalse("its DOWN was the phone's", h.up(KeyEvent.KEYCODE_I))
    }

    @Test
    fun `turned off, keys keep their jobs during a call`() {
        h.settings.pauseDuringCalls = false
        h.hold(lockKey)
        startCall()

        assertTrue(h.blocker.blocking)
        assertEquals(CONSUMED, h.press(star))
        assertTrue(h.overlay.shown)
    }

    @Test
    fun `changing the setting during a call works at once`() {
        startCall()
        h.settings.pauseDuringCalls = false
        h.pipeline.onPhoneCallChanged()
        assertEquals(CONSUMED, h.press(star))
        assertTrue(h.overlay.shown)

        h.settings.pauseDuringCalls = true
        h.pipeline.onPhoneCallChanged()
        assertFalse(h.overlay.shown)
        assertEquals(PASSED, h.press(star))
    }

    @Test
    fun `with the app off, a call changes nothing`() {
        h.settings.appEnabled = false
        startCall()
        endCall()
        h.assertEverythingPassesThrough()
    }
}
