package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.SwipeDirection
import com.dpadwarrior.betterkeynav.accessibility.SwipeMode
import com.dpadwarrior.betterkeynav.accessibility.SwipeTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeModifierTest {

    private val modifier = KeyEvent.KEYCODE_Z
    private val h = Harness().apply {
        settings.swipeTrigger = SwipeTrigger.MODIFIER
        settings.swipeModifierKeyCode = modifier
    }

    @Test
    fun `the modifier with a D-pad key swipes that way, and the app sees none of the press`() {
        assertFalse(h.down(modifier))

        assertTrue(h.down(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertTrue(h.screen.gestureHeld)
        assertTrue(h.repeat(KeyEvent.KEYCODE_DPAD_RIGHT, 1))
        assertTrue(h.repeat(KeyEvent.KEYCODE_DPAD_RIGHT, 2))
        assertTrue(h.up(KeyEvent.KEYCODE_DPAD_RIGHT))

        assertEquals(listOf(SwipeDirection.RIGHT), h.screen.swipes)
        assertEquals(listOf(SwipeMode.HOLD), h.screen.swipeModes)
        assertFalse(h.screen.gestureHeld)
        assertEquals(1, h.screen.gestureEnds)
    }

    @Test
    fun `each D-pad direction swipes that way, in the current swipe mode`() {
        h.settings.swipeMode = SwipeMode.QUICK
        h.down(modifier)

        for (key in listOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT
        )) assertEquals(CONSUMED, h.press(key))

        assertEquals(
            listOf(SwipeDirection.UP, SwipeDirection.DOWN, SwipeDirection.LEFT, SwipeDirection.RIGHT),
            h.screen.swipes
        )
        assertEquals(List(4) { SwipeMode.QUICK }, h.screen.swipeModes)
    }

    @Test
    fun `a D-pad press after the modifier is released behaves normally`() {
        h.down(modifier)
        h.down(KeyEvent.KEYCODE_DPAD_RIGHT)
        h.up(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertFalse(h.up(modifier))
        h.screen.finishGesture()

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_DPAD_RIGHT))

        assertEquals(listOf(SwipeDirection.RIGHT), h.screen.swipes)
    }

    @Test
    fun `a swipe held while the modifier is released ends on the D-pad key's release`() {
        h.down(modifier)
        h.down(KeyEvent.KEYCODE_DPAD_UP)
        h.up(modifier)

        assertTrue(h.repeat(KeyEvent.KEYCODE_DPAD_UP, 1))
        assertTrue(h.up(KeyEvent.KEYCODE_DPAD_UP))

        assertFalse(h.screen.gestureHeld)
        h.screen.finishGesture()
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_DPAD_UP))
    }

    @Test
    fun `a running gesture doesn't make the D-pad gate eat the key's next press`() {
        h.down(modifier)
        h.down(KeyEvent.KEYCODE_DPAD_RIGHT)
        h.up(modifier)
        h.screen.gestureActive = true
        assertTrue(h.repeat(KeyEvent.KEYCODE_DPAD_RIGHT, 1))
        h.up(KeyEvent.KEYCODE_DPAD_RIGHT)
        h.screen.gestureActive = false

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_DPAD_RIGHT))
    }

    @Test
    fun `a remapped D-pad key swipes too, without injecting a key`() {
        h.bindDpad()
        h.settings.dpadModeEnabled = true
        h.down(modifier)

        assertTrue(h.down(KeyEvent.KEYCODE_J))
        assertTrue(h.repeat(KeyEvent.KEYCODE_J, 1))
        assertTrue(h.up(KeyEvent.KEYCODE_J))
        h.up(modifier)

        assertEquals(listOf(SwipeDirection.LEFT), h.screen.swipes)
        assertFalse(h.screen.gestureHeld)
        assertEquals(emptyList<Injected>(), h.shizuku.injected)

        // Once the swipe is done, the same key remaps as usual and isn't left swallowed.
        h.screen.finishGesture()
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_J))
        assertEquals(1, h.screen.swipes.size)
        assertEquals(listOf(KeyEvent.KEYCODE_DPAD_LEFT), h.shizuku.keys)
    }

    @Test
    fun `D-pad Select is not a direction`() {
        h.down(modifier)

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_DPAD_CENTER))

        assertEquals(emptyList<SwipeDirection>(), h.screen.swipes)
    }

    @Test
    fun `without the modifier D-pad keys behave as before`() {
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_DPAD_RIGHT))

        h.bindDpad()
        h.settings.dpadModeEnabled = true
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_L))
        assertEquals(listOf(KeyEvent.KEYCODE_DPAD_RIGHT), h.shizuku.keys)
        assertEquals(emptyList<SwipeDirection>(), h.screen.swipes)
    }

    @Test
    fun `the modifier key passes through on its own`() {
        assertFalse(h.press(modifier).downConsumed)
        assertEquals(PASSED, h.press(modifier))
    }

    @Test
    fun `a key that can't start a swipe is still kept from moving focus`() {
        h.screen.canSwipe = false
        h.down(modifier)

        assertTrue(h.down(KeyEvent.KEYCODE_DPAD_DOWN))
        h.up(modifier)
        assertTrue(h.up(KeyEvent.KEYCODE_DPAD_DOWN))

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_DPAD_DOWN))
    }

    @Test
    fun `no swipe while the keyboard is up`() {
        h.screen.imeVisible = true
        h.down(modifier)

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_DPAD_RIGHT))

        assertEquals(emptyList<SwipeDirection>(), h.screen.swipes)
    }

    @Test
    fun `no swipe while touch lock is engaged`() {
        h.settings.touchLockKeyCode = KeyEvent.KEYCODE_SPACE
        h.hold(KeyEvent.KEYCODE_SPACE)
        assertTrue(h.blocker.blocking)
        h.down(modifier)

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_DPAD_RIGHT))

        assertEquals(emptyList<SwipeDirection>(), h.screen.swipes)
    }

    @Test
    fun `no swipe in Input Mode`() {
        h.screen.root = window(textField(0, text = "hi").apply { focused = true })
        h.press(KeyEvent.KEYCODE_ENTER)
        assertTrue(h.banner.shown)
        h.down(modifier)

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_DPAD_RIGHT))

        assertEquals(emptyList<SwipeDirection>(), h.screen.swipes)
    }

    @Test
    fun `no swipe in Quick Jump, where the D-pad pages the hints`() {
        h.settings.quickJumpKeyCode = KeyEvent.KEYCODE_M
        h.press(KeyEvent.KEYCODE_M)
        assertTrue(h.overlay.shown)
        h.down(modifier)

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_DPAD_RIGHT))

        assertEquals(emptyList<SwipeDirection>(), h.screen.swipes)
    }

    @Test
    fun `a swipe key bound to a D-pad code doesn't eat its next press`() {
        h.settings.swipeTrigger = SwipeTrigger.DEDICATED
        h.settings.swipeRightKeyCode = KeyEvent.KEYCODE_DPAD_RIGHT

        assertTrue(h.down(KeyEvent.KEYCODE_DPAD_RIGHT))
        h.screen.gestureActive = true
        assertTrue(h.repeat(KeyEvent.KEYCODE_DPAD_RIGHT, 1))
        assertTrue(h.repeat(KeyEvent.KEYCODE_DPAD_RIGHT, 2))
        assertTrue(h.up(KeyEvent.KEYCODE_DPAD_RIGHT))
        h.screen.gestureActive = false

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(listOf(SwipeDirection.RIGHT, SwipeDirection.RIGHT), h.screen.swipes)
    }

    @Test
    fun `the swipe keys do nothing under Modifier, though they stay bound`() {
        h.settings.swipeUpKeyCode = KeyEvent.KEYCODE_W
        h.settings.tapKeyCode = KeyEvent.KEYCODE_T

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_W))
        assertEquals(emptyList<SwipeDirection>(), h.screen.swipes)
        assertEquals(KeyEvent.KEYCODE_W, h.settings.swipeUpKeyCode)

        // Tap works in both.
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_T))
        assertEquals(1, h.screen.taps)
    }

    @Test
    fun `under Dedicated the modifier does nothing and D-pad keys move focus as usual`() {
        h.settings.swipeTrigger = SwipeTrigger.DEDICATED
        h.settings.swipeUpKeyCode = KeyEvent.KEYCODE_W

        assertFalse(h.down(modifier))
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(emptyList<SwipeDirection>(), h.screen.swipes)
        assertEquals(KeyEvent.KEYCODE_Z, h.settings.swipeModifierKeyCode)
        h.up(modifier)

        // The swipe keys work.
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_W))
        assertEquals(listOf(SwipeDirection.UP), h.screen.swipes)
    }

    @Test
    fun `Switch gesture mode works under both triggers`() {
        h.settings.swipeModeKeyCode = KeyEvent.KEYCODE_M
        for (trigger in SwipeTrigger.entries) {
            h.settings.swipeTrigger = trigger
            val before = h.settings.swipeMode

            h.hold(KeyEvent.KEYCODE_M)

            assertEquals(trigger.name, before.other, h.settings.swipeMode)
        }
    }

    @Test
    fun `one key as click and swipe modifier swipes outside Quick Jump and clicks inside it`() {
        val shared = KeyEvent.KEYCODE_ALT_LEFT
        val buttons = List(12, ::button)
        val jump = Harness(window(*buttons.toTypedArray())).apply {
            settings.swipeTrigger = SwipeTrigger.MODIFIER
            settings.swipeModifierKeyCode = shared
            settings.clickModifierKeyCode = shared
            settings.quickJumpKeyCode = KeyEvent.KEYCODE_M
        }

        // Outside Quick Jump the swipe modifier works.
        jump.down(shared)
        assertTrue(jump.down(KeyEvent.KEYCODE_DPAD_RIGHT))
        jump.up(KeyEvent.KEYCODE_DPAD_RIGHT)
        jump.up(shared)
        assertEquals(listOf(SwipeDirection.RIGHT), jump.screen.swipes)

        // Inside it the click modifier clicks and no swipe fires.
        assertEquals(CONSUMED, jump.press(KeyEvent.KEYCODE_M))
        assertTrue(jump.down(shared))
        assertEquals(true, jump.overlay.status?.clickMode)
        // The D-pad pages the hints (there and back) instead of swiping.
        assertEquals(CONSUMED, jump.press(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(CONSUMED, jump.press(KeyEvent.KEYCODE_DPAD_LEFT))
        assertEquals(CONSUMED, jump.press(KeyEvent.KEYCODE_1))
        jump.up(shared)

        assertEquals(1, buttons[1].clicks)
        assertEquals(listOf(SwipeDirection.RIGHT), jump.screen.swipes)
    }
}
