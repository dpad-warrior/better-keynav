package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.PinchDirection
import com.dpadwarrior.betterkeynav.accessibility.RotateDirection
import com.dpadwarrior.betterkeynav.accessibility.SwipeMode
import com.dpadwarrior.betterkeynav.accessibility.SwipeTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinchRotateKeyTest {

    private val pinchOut = KeyEvent.KEYCODE_O
    private val pinchIn = KeyEvent.KEYCODE_I
    private val rotateCw = KeyEvent.KEYCODE_E
    private val rotateCcw = KeyEvent.KEYCODE_Q
    private val h = Harness().apply {
        settings.pinchOutKeyCode = pinchOut
        settings.pinchInKeyCode = pinchIn
        settings.rotateCwKeyCode = rotateCw
        settings.rotateCcwKeyCode = rotateCcw
    }

    private val gesturesStarted get() = h.screen.pinches.size + h.screen.rotates.size

    @Test
    fun `each key starts its own gesture and the app sees nothing of the press`() {
        assertEquals(CONSUMED, h.press(pinchOut))
        assertEquals(CONSUMED, h.press(pinchIn))
        assertEquals(CONSUMED, h.press(rotateCw))
        assertEquals(CONSUMED, h.press(rotateCcw))

        assertEquals(listOf(PinchDirection.OUT, PinchDirection.IN), h.screen.pinches.map { it.first })
        assertEquals(listOf(RotateDirection.CW, RotateDirection.CCW), h.screen.rotates.map { it.first })
        assertEquals(4, h.screen.gestureEnds)
    }

    @Test
    fun `a held key keeps one gesture going until it's released`() {
        assertTrue(h.down(rotateCw))
        assertTrue(h.screen.gestureHeld)
        assertTrue(h.repeat(rotateCw, 1))
        assertTrue(h.repeat(rotateCw, 2))
        assertEquals(1, gesturesStarted)
        assertTrue(h.screen.gestureHeld)

        assertTrue(h.up(rotateCw))

        assertFalse(h.screen.gestureHeld)
        assertEquals(1, h.screen.gestureEnds)
    }

    @Test
    fun `they use the swipe mode from settings`() {
        h.press(pinchOut)
        h.settings.swipeMode = SwipeMode.QUICK
        h.press(rotateCcw)

        assertEquals(listOf(PinchDirection.OUT to SwipeMode.HOLD), h.screen.pinches)
        assertEquals(listOf(RotateDirection.CCW to SwipeMode.QUICK), h.screen.rotates)
    }

    @Test
    fun `they work under both swipe triggers`() {
        for (trigger in SwipeTrigger.entries) {
            h.settings.swipeTrigger = trigger
            assertEquals(trigger.name, CONSUMED, h.press(pinchIn))
        }

        assertEquals(2, h.screen.pinches.size)
    }

    @Test
    fun `releasing the key ends the gesture even if the keyboard came up while it was held`() {
        h.down(pinchOut)
        h.screen.imeVisible = true

        assertTrue(h.up(pinchOut))

        assertFalse(h.screen.gestureHeld)
    }

    @Test
    fun `no gesture while the keyboard is up`() {
        h.screen.imeVisible = true

        assertEquals(PASSED, h.press(pinchOut))

        assertEquals(0, gesturesStarted)
    }

    @Test
    fun `no gesture while touch lock is engaged`() {
        h.settings.touchLockKeyCode = KeyEvent.KEYCODE_SPACE
        h.hold(KeyEvent.KEYCODE_SPACE)
        assertTrue(h.blocker.blocking)

        assertEquals(PASSED, h.press(rotateCw))

        assertEquals(0, gesturesStarted)
    }

    @Test
    fun `no gesture in Input Mode`() {
        h.screen.root = window(textField(0, text = "hi").apply { focused = true })
        h.press(KeyEvent.KEYCODE_ENTER)
        assertTrue(h.banner.shown)

        assertEquals(PASSED, h.press(pinchIn))

        assertEquals(0, gesturesStarted)
    }

    @Test
    fun `no gesture during Quick Jump`() {
        h.settings.quickJumpKeyCode = KeyEvent.KEYCODE_M
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_M))

        h.press(pinchOut)

        assertEquals(0, gesturesStarted)
    }

    @Test
    fun `a gesture key that's also a D-pad key doesn't make the gate eat its next UP`() {
        h.settings.rotateCwKeyCode = KeyEvent.KEYCODE_DPAD_DOWN

        h.screen.gestureActive = false
        assertTrue(h.down(KeyEvent.KEYCODE_DPAD_DOWN))
        // The gesture is running now, as it is for real, and the key repeats.
        h.screen.gestureActive = true
        assertTrue(h.repeat(KeyEvent.KEYCODE_DPAD_DOWN, 1))
        assertTrue(h.repeat(KeyEvent.KEYCODE_DPAD_DOWN, 2))
        assertTrue(h.up(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(1, h.screen.gestureEnds)

        h.screen.gestureActive = false
        assertTrue(h.down(KeyEvent.KEYCODE_DPAD_DOWN))
        assertTrue(h.up(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(2, h.screen.rotates.size)
        assertEquals(2, h.screen.gestureEnds)
    }
}
