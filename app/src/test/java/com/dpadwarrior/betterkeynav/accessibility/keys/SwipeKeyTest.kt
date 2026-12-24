package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.SwipeDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeKeyTest {

    private val up = KeyEvent.KEYCODE_W
    private val down = KeyEvent.KEYCODE_S
    private val left = KeyEvent.KEYCODE_A
    private val right = KeyEvent.KEYCODE_D
    private val h = Harness().apply {
        settings.swipeUpKeyCode = up
        settings.swipeDownKeyCode = down
        settings.swipeLeftKeyCode = left
        settings.swipeRightKeyCode = right
    }

    @Test
    fun `each key swipes in its direction and the app sees nothing of the press`() {
        assertEquals(CONSUMED, h.press(up))
        assertEquals(CONSUMED, h.press(down))
        assertEquals(CONSUMED, h.press(left))
        assertEquals(CONSUMED, h.press(right))

        assertEquals(
            listOf(SwipeDirection.UP, SwipeDirection.DOWN, SwipeDirection.LEFT, SwipeDirection.RIGHT),
            h.screen.swipes
        )
    }

    @Test
    fun `a held key swipes once, and its repeats and release are consumed`() {
        assertTrue(h.down(up))
        assertTrue(h.repeat(up, 1))
        assertTrue(h.repeat(up, 2))
        assertTrue(h.up(up))

        assertEquals(listOf(SwipeDirection.UP), h.screen.swipes)
    }

    @Test
    fun `an unbound key does nothing`() {
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_X))
        assertEquals(emptyList<SwipeDirection>(), h.screen.swipes)
    }

    @Test
    fun `no swipe while the keyboard is up`() {
        h.screen.imeVisible = true

        assertEquals(PASSED, h.press(up))

        assertEquals(emptyList<SwipeDirection>(), h.screen.swipes)
    }

    @Test
    fun `no swipe while touch lock is engaged`() {
        h.settings.touchLockKeyCode = KeyEvent.KEYCODE_SPACE
        h.hold(KeyEvent.KEYCODE_SPACE)
        assertTrue(h.blocker.blocking)

        assertEquals(PASSED, h.press(up))

        assertEquals(emptyList<SwipeDirection>(), h.screen.swipes)
    }

    @Test
    fun `no swipe in Input Mode`() {
        h.screen.root = window(textField(0, text = "hi").apply { focused = true })
        h.press(KeyEvent.KEYCODE_ENTER)
        assertTrue(h.banner.shown)

        assertEquals(PASSED, h.press(up))

        assertEquals(emptyList<SwipeDirection>(), h.screen.swipes)
    }

    @Test
    fun `no swipe during Quick Jump`() {
        h.settings.quickJumpKeyCode = KeyEvent.KEYCODE_M
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_M))

        h.press(up)

        assertEquals(emptyList<SwipeDirection>(), h.screen.swipes)
    }
}
