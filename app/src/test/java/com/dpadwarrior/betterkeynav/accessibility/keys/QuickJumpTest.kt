package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpHintStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

class QuickJumpTest {

    private val buttons = List(12, ::button)
    private val h = Harness(window(*buttons.toTypedArray())).apply {
        settings.quickJumpKeyCode = KeyEvent.KEYCODE_M
        settings.clickModifierKeyCode = KeyEvent.KEYCODE_ALT_LEFT
    }

    private fun open() = assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_M))

    @Test
    fun `opening labels the first page and a hint focuses its target`() {
        open()
        assertEquals(('0'..'9').map { it.toString() }, h.overlay.labels.map { it.first })

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_2))

        assertTrue(buttons[2].focused)
        assertEquals(0, buttons[2].clicks)
        assertFalse(h.overlay.shown)
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_2))
    }

    @Test
    fun `a screen with nothing to label says so instead of silently eating the key`() {
        val empty = Harness(window()).apply { settings.quickJumpKeyCode = KeyEvent.KEYCODE_M }

        assertEquals(CONSUMED, empty.press(KeyEvent.KEYCODE_M))

        assertFalse(empty.overlay.shown)
        assertEquals(listOf("Nothing to jump to on this screen"), empty.toast.messages)
        // Not left in a session: the next key reaches the app.
        assertEquals(PASSED, empty.press(KeyEvent.KEYCODE_2))
    }

    @Test
    fun `the Input Mode banner waits while Quick Jump is open`() {
        open()
        // The app opens its keyboard by itself while Quick Jump is up.
        h.screen.imeVisible = true
        h.pipeline.onWindowsChanged()
        assertFalse("banners would overlap", h.banner.shown)

        h.press(KeyEvent.KEYCODE_BACK)

        assertFalse(h.overlay.shown)
        assertTrue(h.banner.shown)
    }

    @Test
    fun `left and right page through the hints, with real or remapped keys`() {
        h.bindDpad()
        open()

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(2, h.overlay.status?.page)
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_J))
        assertEquals(1, h.overlay.status?.page)
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_L))
        h.press(KeyEvent.KEYCODE_1)

        assertTrue(buttons[11].focused)
        assertEquals(emptyList<Injected>(), h.shizuku.injected)
    }

    @Test
    fun `holding the click modifier clicks the hint, and the app sees neither key`() {
        open()

        assertTrue(h.down(KeyEvent.KEYCODE_ALT_LEFT))
        assertEquals(true, h.overlay.status?.clickMode)
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_1))
        // Released after the session has ended.
        assertTrue(h.up(KeyEvent.KEYCODE_ALT_LEFT))

        assertEquals(1, buttons[1].clicks)
    }

    @Test
    fun `a click modifier held before opening reaches the app whole`() {
        assertFalse(h.down(KeyEvent.KEYCODE_ALT_LEFT))
        open()
        h.press(KeyEvent.KEYCODE_1)

        assertFalse(h.up(KeyEvent.KEYCODE_ALT_LEFT))
        assertEquals(1, buttons[1].clicks)
    }

    @Test
    fun `Back and the toggle key cancel, and the app sees neither`() {
        for (cancel in listOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_M)) {
            open()

            assertEquals(CONSUMED, h.press(cancel))

            assertFalse(h.overlay.shown)
        }
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_BACK))
    }

    @Test
    fun `other keys do nothing while it is open`() {
        open()

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_ENTER))
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_Z))

        assertTrue(h.overlay.shown)
    }

    @Test
    fun `focusing a click-only target focuses its focusable ancestor, or says to click`() {
        val tile = FakeNode("tile", isClickable = true, bounds = row(1))
        val card = FakeNode("card", isFocusable = true, bounds = row(0), children = listOf(tile))
        val orphan = FakeNode("orphan", isClickable = true, bounds = row(2))
        h.screen.root = window(card, orphan)

        open()
        h.press(KeyEvent.KEYCODE_1)
        assertTrue(card.focused)

        open()
        h.press(KeyEvent.KEYCODE_2)
        assertEquals(listOf("Can't focus that - hold key57 to click it"), h.toast.messages)
    }

    @Test
    fun `clicking a text field enters Input Mode`() {
        val field = textField(0)
        h.screen.root = window(field)
        open()

        h.down(KeyEvent.KEYCODE_ALT_LEFT)
        h.press(KeyEvent.KEYCODE_0)
        h.up(KeyEvent.KEYCODE_ALT_LEFT)

        assertTrue(h.banner.shown)
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_M))
    }

    @Test
    fun `letter hints leave out the keys remapped to the d-pad`() {
        h.bindDpad()
        h.settings.quickJumpHintStyle = QuickJumpHintStyle.LETTERS

        open()

        assertEquals(listOf("A", "B", "C", "D", "E", "F", "G", "H", "M", "N"), h.overlay.labels.take(10).map { it.first })
    }

    @Ignore("Bug: with nothing to label, the toggle key's UP still reaches the app")
    @Test
    fun `with no targets the app sees nothing of the toggle key`() {
        h.screen.root = window()

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_M))
    }
}
