package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

class InputModeTest {

    private val field = textField(0, text = "hello").apply { focused = true }
    private val other = button(1)
    private val h = Harness(window(field, other)).bindEverything()

    private fun assertTyping() {
        assertTrue(h.banner.shown)
        for (key in listOf(KeyEvent.KEYCODE_K, KeyEvent.KEYCODE_M, KeyEvent.KEYCODE_N, KeyEvent.KEYCODE_Q)) {
            assertEquals("key $key", PASSED, h.press(key))
        }
        assertEquals(emptyList<Injected>(), h.shizuku.injected)
    }

    @Test
    fun `a focused field is not being edited until Enter or Select`() {
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_I))
        assertFalse(h.banner.shown)

        for (select in listOf(KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_U)) {
            h.pipeline.onAppDisabled() // back to "focused, not editing"
            assertTrue(h.down(select))
            h.up(select)
            assertTrue(h.banner.shown)
        }
        assertEquals(3, field.clicks)
    }

    @Test
    fun `in Input Mode keys type, and Back leaves it and still reaches the app`() {
        h.down(KeyEvent.KEYCODE_ENTER)
        h.up(KeyEvent.KEYCODE_ENTER)
        assertTyping()

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_BACK))

        assertFalse(h.banner.shown)
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_I))
    }

    @Test
    fun `focus leaving the field ends it`() {
        h.down(KeyEvent.KEYCODE_ENTER)
        h.up(KeyEvent.KEYCODE_ENTER)

        other.focus()

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_K))
        assertFalse(h.banner.shown)
    }

    @Test
    fun `the keyboard opening starts it and the keyboard closing ends it`() {
        h.screen.imeVisible = true
        h.pipeline.onWindowsChanged()
        assertTyping()

        h.screen.imeVisible = false
        h.pipeline.onWindowsChanged()

        assertFalse(h.banner.shown)
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_I))
    }

    @Ignore("Bug: entering Input Mode consumes the DOWN but passes the UP to the app")
    @Test
    fun `the app sees nothing of the press that enters it`() {
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_ENTER))
    }

    @Ignore("Bug: if focus reaches the field between DOWN and UP, only the UP is consumed")
    @Test
    fun `a press that moves focus into a field reaches the app whole`() {
        other.focus()
        assertFalse(h.down(KeyEvent.KEYCODE_ENTER))

        field.focus()

        assertFalse(h.up(KeyEvent.KEYCODE_ENTER))
    }
}
