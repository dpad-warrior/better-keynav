package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.SwipeDirection
import com.dpadwarrior.betterkeynav.accessibility.SwipeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GestureKeyTest {

    private val tap = KeyEvent.KEYCODE_T
    private val mode = KeyEvent.KEYCODE_M
    private val up = KeyEvent.KEYCODE_W
    private val h = Harness().apply {
        settings.tapKeyCode = tap
        settings.swipeModeKeyCode = mode
        settings.swipeUpKeyCode = up
    }

    @Test
    fun `the tap key holds a press from its DOWN to its UP and the app sees nothing of it`() {
        assertTrue(h.down(tap))
        assertTrue(h.screen.gestureHeld)
        assertTrue(h.repeat(tap, 1))
        assertTrue(h.repeat(tap, 2))
        assertTrue(h.screen.gestureHeld)
        assertEquals(1, h.screen.taps)
        assertTrue(h.up(tap))
        assertFalse(h.screen.gestureHeld)
        assertEquals(1, h.screen.gestureEnds)

        assertEquals(CONSUMED, h.press(tap))
        assertEquals(2, h.screen.taps)
        assertEquals(2, h.screen.gestureEnds)
    }

    @Test
    fun `no tap while the keyboard is up`() {
        h.screen.imeVisible = true

        assertEquals(PASSED, h.press(tap))

        assertEquals(0, h.screen.taps)
    }

    @Test
    fun `no tap while touch lock is engaged`() {
        h.settings.touchLockKeyCode = KeyEvent.KEYCODE_SPACE
        h.hold(KeyEvent.KEYCODE_SPACE)
        assertTrue(h.blocker.blocking)

        assertEquals(PASSED, h.press(tap))

        assertEquals(0, h.screen.taps)
    }

    @Test
    fun `no tap in Input Mode`() {
        h.screen.root = window(textField(0, text = "hi").apply { focused = true })
        h.press(KeyEvent.KEYCODE_ENTER)
        assertTrue(h.banner.shown)

        assertEquals(PASSED, h.press(tap))

        assertEquals(0, h.screen.taps)
    }

    @Test
    fun `holding the swipe mode key flips the mode and says which, once per press`() {
        assertEquals(SwipeMode.HOLD, h.settings.swipeMode)

        assertEquals(CONSUMED, h.hold(mode))
        assertEquals(SwipeMode.QUICK, h.settings.swipeMode)
        assertEquals(listOf("Gesture mode: Quick"), h.toast.messages)

        assertEquals(CONSUMED, h.hold(mode))
        assertEquals(SwipeMode.HOLD, h.settings.swipeMode)
        assertEquals(listOf("Gesture mode: Quick", "Gesture mode: Hold"), h.toast.messages)
        assertEquals(emptyList<Int>(), h.shizuku.keys)
    }

    @Test
    fun `a short press of the swipe mode key doesn't switch, and goes on to the app`() {
        assertEquals(CONSUMED, h.press(mode))

        assertEquals(SwipeMode.HOLD, h.settings.swipeMode)
        assertEquals(emptyList<String>(), h.toast.messages)
        assertEquals(listOf(mode), h.shizuku.keys)
    }

    @Test
    fun `a short press of the swipe mode key does the key's other binding instead`() {
        h.settings.jumpToFirstKeyCode = mode
        val first = button(0)
        h.screen.root = window(first, button(1))

        assertEquals(CONSUMED, h.press(mode))

        assertTrue(first.focused)
        assertEquals(emptyList<Int>(), h.shizuku.keys)
        assertEquals(SwipeMode.HOLD, h.settings.swipeMode)
    }

    @Test
    fun `the next swipe uses the mode just switched to`() {
        h.hold(mode)
        h.press(up)

        assertEquals(listOf(SwipeDirection.UP), h.screen.swipes)
        assertEquals(listOf(SwipeMode.QUICK), h.screen.swipeModes)
    }

    @Test
    fun `holding the swipe mode key in Quick Jump leaves the mode alone and the click modifier working`() {
        val buttons = List(3, ::button)
        h.screen.root = window(*buttons.toTypedArray())
        h.settings.swipeModeKeyCode = KeyEvent.KEYCODE_ALT_LEFT
        h.settings.clickModifierKeyCode = KeyEvent.KEYCODE_ALT_LEFT
        h.settings.quickJumpKeyCode = KeyEvent.KEYCODE_Z
        h.press(KeyEvent.KEYCODE_Z)
        assertTrue(h.overlay.shown)

        assertTrue(h.down(KeyEvent.KEYCODE_ALT_LEFT))
        h.timer.elapse()
        assertEquals(true, h.overlay.status?.clickMode)
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_1))
        assertTrue(h.up(KeyEvent.KEYCODE_ALT_LEFT))

        assertEquals(1, buttons[1].clicks)
        assertEquals(SwipeMode.HOLD, h.settings.swipeMode)
        assertEquals(emptyList<String>(), h.toast.messages)
    }

    @Test
    fun `Quick Jump opening while the swipe mode key is held leaves the mode alone`() {
        h.screen.root = window(*List(3, ::button).toTypedArray())
        h.settings.swipeModeKeyCode = KeyEvent.KEYCODE_ALT_LEFT
        h.settings.clickModifierKeyCode = KeyEvent.KEYCODE_ALT_LEFT
        h.settings.quickJumpKeyCode = KeyEvent.KEYCODE_Z

        h.down(KeyEvent.KEYCODE_ALT_LEFT)
        h.press(KeyEvent.KEYCODE_Z)
        assertTrue(h.overlay.shown)
        h.timer.elapse()
        h.up(KeyEvent.KEYCODE_ALT_LEFT)

        assertEquals(SwipeMode.HOLD, h.settings.swipeMode)
        assertEquals(emptyList<String>(), h.toast.messages)
    }

    @Test
    fun `the swipe mode key is left alone in Input Mode`() {
        h.screen.root = window(textField(0, text = "hi").apply { focused = true })
        h.press(KeyEvent.KEYCODE_ENTER)
        assertTrue(h.banner.shown)

        assertEquals(PASSED, h.hold(mode))

        assertEquals(SwipeMode.HOLD, h.settings.swipeMode)
    }

    @Test
    fun `the swipe mode key does nothing while the keyboard is up`() {
        h.screen.imeVisible = true

        assertEquals(PASSED, h.hold(mode))

        assertEquals(SwipeMode.HOLD, h.settings.swipeMode)
        assertEquals(emptyList<String>(), h.toast.messages)
    }

    @Test
    fun `a gesture key pressed while the keyboard is up has its UP and repeats passed to the app`() {
        h.screen.imeVisible = true
        assertFalse(h.down(tap))

        h.screen.imeVisible = false
        assertFalse(h.repeat(tap, 1))
        assertFalse(h.up(tap))

        assertEquals(0, h.screen.taps)
    }

    @Test
    fun `a gesture key that can't start still has its DOWN, repeats and UP consumed`() {
        h.screen.canSwipe = false

        assertTrue(h.down(up))
        assertTrue(h.repeat(up, 1))
        assertTrue(h.up(up))

        // One-shot: the next press isn't swallowed.
        h.screen.canSwipe = true
        assertEquals(CONSUMED, h.press(up))
        assertEquals(listOf(SwipeDirection.UP), h.screen.swipes)
    }

    @Test
    fun `the UP of a swipe mode key held while Quick Jump opened is consumed, with no mode change`() {
        h.settings.quickJumpKeyCode = KeyEvent.KEYCODE_Z
        assertTrue(h.down(mode))
        h.press(KeyEvent.KEYCODE_Z)
        assertTrue(h.overlay.shown)
        h.timer.elapse()

        assertTrue(h.up(mode))

        assertEquals(SwipeMode.HOLD, h.settings.swipeMode)
        assertEquals(emptyList<String>(), h.toast.messages)
        assertEquals(emptyList<Int>(), h.shizuku.keys)
    }
}
