package com.dpadwarrior.betterkeynav.views.main.settings

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class KeyNamesTest {

    private fun name(keyCode: Int, raw: String = "KEYCODE_UNUSED") = KeyNames.of(keyCode) { raw }

    @Test
    fun `letters and digits are the bare character`() {
        assertEquals("A", name(KeyEvent.KEYCODE_A))
        assertEquals("M", name(KeyEvent.KEYCODE_M))
        assertEquals("Z", name(KeyEvent.KEYCODE_Z))
        assertEquals("0", name(KeyEvent.KEYCODE_0))
        assertEquals("9", name(KeyEvent.KEYCODE_9))
        assertEquals("Num 5", name(KeyEvent.KEYCODE_NUMPAD_5))
    }

    @Test
    fun `left modifiers drop the side, right ones keep it`() {
        assertEquals("Alt", name(KeyEvent.KEYCODE_ALT_LEFT))
        assertEquals("Shift", name(KeyEvent.KEYCODE_SHIFT_LEFT))
        assertEquals("Right Shift", name(KeyEvent.KEYCODE_SHIFT_RIGHT))
        assertEquals("Fn", name(KeyEvent.KEYCODE_FUNCTION))
    }

    @Test
    fun `named keys and symbols`() {
        assertEquals("Space", name(KeyEvent.KEYCODE_SPACE))
        assertEquals("Backspace", name(KeyEvent.KEYCODE_DEL))
        assertEquals("#", name(KeyEvent.KEYCODE_POUND))
        assertEquals("*", name(KeyEvent.KEYCODE_STAR))
        assertEquals("OK", name(KeyEvent.KEYCODE_DPAD_CENTER))
    }

    @Test
    fun `other keys fall back to a sentence-cased raw name`() {
        assertEquals("Media play pause", name(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, "KEYCODE_MEDIA_PLAY_PAUSE"))
        assertEquals("Key 300", name(300, "300"))
    }

    @Test
    fun `a held key says so`() {
        assertEquals("Hold #", KeyNames.of(com.dpadwarrior.betterkeynav.accessibility.HoldKey.of(KeyEvent.KEYCODE_POUND)))
    }
}
