package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

class LockscreenSafetyTest {

    private fun passwordField() = textField(0).apply { focused = true }

    @Test
    fun `while a System UI text field is focused, every key passes through`() {
        val h = Harness(window(passwordField(), button(1), packageName = SYSTEM_UI)).bindEverything()

        h.assertEverythingPassesThrough()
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

    @Ignore("Bug: an open Quick Jump keeps the keys when a System UI text field takes focus")
    @Test
    fun `a System UI text field taking focus during Quick Jump gets the keys`() {
        val h = Harness().bindEverything()
        h.press(KeyEvent.KEYCODE_M)

        h.screen.root = window(passwordField(), packageName = SYSTEM_UI)

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_1))
    }
}
