package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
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
}
