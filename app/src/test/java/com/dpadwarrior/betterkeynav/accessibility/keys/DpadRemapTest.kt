package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

class DpadRemapTest {

    private val h = Harness().bindDpad()

    @Test
    fun `mapped keys become d-pad presses and never type their letter`() {
        val expected = mapOf(
            KeyEvent.KEYCODE_I to KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_K to KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_J to KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_L to KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_U to KeyEvent.KEYCODE_DPAD_CENTER,
        )

        for (key in expected.keys) assertEquals(CONSUMED, h.press(key))

        assertEquals(expected.values.toList(), h.shizuku.keys)
    }

    @Test
    fun `unmapped keys, and all keys with remapping off, pass through`() {
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_A))

        h.settings.dpadModeEnabled = false

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_K))
        assertEquals(emptyList<Injected>(), h.shizuku.injected)
    }

    @Test
    fun `at either end of a text field, left and right move to the neighbouring element`() {
        val before = button(0)
        val field = textField(1, text = "hello").apply { focused = true }
        val after = button(2)
        h.screen.root = window(before, field, after)

        field.cursorAt(2)
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_L))
        assertEquals(listOf(KeyEvent.KEYCODE_DPAD_RIGHT), h.shizuku.keys)

        field.cursorAt(5)
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_L))
        assertTrue(after.focused)

        field.focus()
        field.cursorAt(0)
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_J))
        assertTrue(before.focused)
        assertEquals(1, h.shizuku.keys.size)
    }

    @Ignore("Bug: at the end of a field that isn't focusable, right jumps to the first element")
    @Test
    fun `right at the end of an unfocusable field does not jump to the first element`() {
        val first = button(0)
        val field = textField(1, text = "hi").apply { focused = true; isFocusable = false }
        h.screen.root = window(first, field, button(2))

        h.press(KeyEvent.KEYCODE_L)

        assertEquals(0, first.focusRequests)
    }

    @Ignore("Bug: a mapped key's UP is swallowed even when its DOWN reached the app")
    @Test
    fun `a key typed into a field is released there even if Input Mode ends first`() {
        h.screen.imeVisible = true
        assertFalse(h.down(KeyEvent.KEYCODE_K))

        h.screen.imeVisible = false
        h.pipeline.onWindowsChanged()

        assertFalse(h.up(KeyEvent.KEYCODE_K))
    }
}
