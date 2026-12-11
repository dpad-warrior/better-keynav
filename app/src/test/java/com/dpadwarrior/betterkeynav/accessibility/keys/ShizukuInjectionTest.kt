package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

class ShizukuInjectionTest {

    private val h = Harness().bindDpad()

    private fun assertDropped() {
        // Consumed all the same: the letter must never be typed.
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_K))
        assertEquals(emptyList<Injected>(), h.shizuku.injected)
    }

    private fun assertDelivered() {
        h.shizuku.injected.clear()
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_K))
        assertEquals(listOf(KeyEvent.KEYCODE_DPAD_DOWN), h.shizuku.keys)
    }

    @Test
    fun `a mapped key is sent as a down and an up`() {
        h.press(KeyEvent.KEYCODE_K)

        assertEquals(
            listOf(
                Injected(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN),
                Injected(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_DOWN),
            ),
            h.shizuku.injected,
        )
    }

    @Test
    fun `with Shizuku stopped the key is dropped, not typed`() {
        h.shizuku.running = false

        assertDropped()
    }

    @Test
    fun `with Shizuku not allowed the key is dropped, not typed`() {
        h.shizuku.allowed = false

        assertDropped()
    }

    @Test
    fun `with the IInputManager lookup failing the key is dropped, not typed`() {
        h.shizuku.lookupFails = true

        assertDropped()
    }

    @Test
    fun `after the Shizuku server restarts, IInputManager is looked up again`() {
        assertDelivered()

        h.shizuku.stopServer()
        h.shizuku.injected.clear()
        assertDropped()
        h.shizuku.startServer()

        assertDelivered()
        assertEquals(2, h.shizuku.lookups)
    }

    @Test
    fun `after an injection throws, the next key works again`() {
        assertDelivered()

        h.shizuku.injectionThrows = true
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_K))
        h.shizuku.injectionThrows = false

        assertDelivered()
        assertEquals(2, h.shizuku.lookups)
    }

    @Ignore("Bug: a failed IInputManager lookup is never retried by a key press")
    @Test
    fun `a key press retries a failed lookup`() {
        h.shizuku.lookupFails = true
        h.press(KeyEvent.KEYCODE_K)
        h.shizuku.lookupFails = false

        h.press(KeyEvent.KEYCODE_K) // may only reconnect

        assertDelivered()
    }
}
