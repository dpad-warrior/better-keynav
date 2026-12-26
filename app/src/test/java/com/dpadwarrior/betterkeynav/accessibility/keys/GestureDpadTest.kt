package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollAction
import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollOrientation
import org.junit.Assert.assertEquals
import org.junit.Test

class GestureDpadTest {

    private val tall = FakeNode("tall", isFocusable = true, bounds = HintBounds(0, 0, 500, 800)).apply { focused = true }
    private val list = FakeNode(
        "list",
        bounds = HintBounds(0, 0, 500, 800),
        scrollActions = setOf(ScrollAction.UP, ScrollAction.DOWN),
        orientation = ScrollOrientation.VERTICAL,
        children = listOf(tall),
    )
    private val h = Harness(window(list)).bindDpad()

    @Test
    fun `real d-pad keys are swallowed while a gesture is active`() {
        h.screen.gestureActive = true

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_DPAD_DOWN))

        assertEquals(emptyList<ScrollAction>(), list.scrolls)
        assertEquals(0, h.screen.settles)
    }

    @Test
    fun `remapped d-pad keys inject nothing while a gesture is active`() {
        h.screen.gestureActive = true

        for (key in listOf(KeyEvent.KEYCODE_I, KeyEvent.KEYCODE_K, KeyEvent.KEYCODE_J, KeyEvent.KEYCODE_L, KeyEvent.KEYCODE_U)) {
            assertEquals(CONSUMED, h.press(key))
        }

        assertEquals(emptyList<Injected>(), h.shizuku.injected)
        assertEquals(emptyList<ScrollAction>(), list.scrolls)
    }

    @Test
    fun `the UP is swallowed even when the gesture ends between DOWN and UP`() {
        h.screen.gestureActive = true
        assertEquals(true, h.down(KeyEvent.KEYCODE_DPAD_DOWN))

        h.screen.gestureActive = false
        assertEquals(true, h.up(KeyEvent.KEYCODE_DPAD_DOWN))

        // The swallow is one-shot: the next press behaves normally.
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(listOf(ScrollAction.DOWN), list.scrolls)
    }

    @Test
    fun `an idle d-pad press settles the gesture once, then behaves as before`() {
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(1, h.screen.settles)
        assertEquals(listOf(ScrollAction.DOWN), list.scrolls)

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_K))
        assertEquals(2, h.screen.settles)
    }

    @Test
    fun `other keys are unaffected`() {
        h.screen.gestureActive = true

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_A))
        assertEquals(0, h.screen.settles)
    }

    @Test
    fun `an UP whose DOWN reached the app before the gesture passes through`() {
        assertEquals(false, h.down(KeyEvent.KEYCODE_DPAD_CENTER))

        h.screen.gestureActive = true
        assertEquals(false, h.up(KeyEvent.KEYCODE_DPAD_CENTER))
    }

    @Test
    fun `overlapping d-pad presses during a gesture each have their UP swallowed`() {
        h.screen.gestureActive = true
        assertEquals(true, h.down(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(true, h.down(KeyEvent.KEYCODE_DPAD_UP))

        h.screen.gestureActive = false
        assertEquals(true, h.up(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(true, h.up(KeyEvent.KEYCODE_DPAD_UP))

        // Both were one-shot: the next presses behave normally.
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(listOf(ScrollAction.DOWN), list.scrolls)
    }
}
