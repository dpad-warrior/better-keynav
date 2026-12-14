package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePlan
import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The 3×4 gesture grid: hold the gesture key and type, or tap it, type and confirm. */
class GestureModeTest {

    private val gestureKey = KeyEvent.KEYCODE_CALL
    private val h = Harness().apply { settings.gestureKeyCode = gestureKey }

    private val p5 = GesturePoint(240, 240)
    private val upTheMiddle = GesturePlan.Swipe(
        listOf(GesturePoint(240, 400), GesturePoint(240, 240), GesturePoint(240, 80)),
        slow = false,
    )

    @Test
    fun `hold, type 8 5 2 and let go to swipe up, and the app sees none of the keys`() {
        assertTrue(h.down(gestureKey))
        assertTrue(h.gestureOverlay.shown)
        for (key in listOf(KeyEvent.KEYCODE_8, KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_2)) {
            assertEquals(CONSUMED, h.press(key))
        }
        assertEquals("Gesture: swipe", h.gestureOverlay.lines.first())
        assertTrue(h.up(gestureKey))

        assertEquals(listOf<GesturePlan>(upTheMiddle), h.screen.gestures)
        assertFalse(h.gestureOverlay.shown)
    }

    @Test
    fun `one key taps its cell, and holding it long-presses`() {
        h.down(gestureKey)
        h.press(KeyEvent.KEYCODE_5)
        h.up(gestureKey)
        h.down(gestureKey)
        h.hold(KeyEvent.KEYCODE_5)
        h.up(gestureKey)

        assertEquals(listOf(GesturePlan.Tap(p5), GesturePlan.LongPress(p5)), h.screen.gestures)
    }

    @Test
    fun `a key then right twirls clockwise around its cell, and left the other way`() {
        h.down(gestureKey)
        h.press(KeyEvent.KEYCODE_5)
        h.press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("Gesture: twirl right", h.gestureOverlay.lines.first())
        h.up(gestureKey)
        h.down(gestureKey)
        h.press(KeyEvent.KEYCODE_5)
        h.press(KeyEvent.KEYCODE_DPAD_LEFT)
        h.press(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals("Gesture: twirl left ×2", h.gestureOverlay.lines.first())
        h.up(gestureKey)

        val turns = h.screen.gestures.map { (it as GesturePlan.TwoFinger).turn }
        assertEquals(listOf(1, -2), turns)
    }

    @Test
    fun `zoom and twirl together make one gesture`() {
        h.down(gestureKey)
        h.press(KeyEvent.KEYCODE_5)
        h.press(KeyEvent.KEYCODE_DPAD_UP)
        h.press(KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("Gesture: zoom in + twirl right", h.gestureOverlay.lines.first())
        h.up(gestureKey)

        val plan = h.screen.gestures.single() as GesturePlan.TwoFinger
        assertEquals(1, plan.zoom)
        assertEquals(1, plan.turn)
    }

    @Test
    fun `a key then up pinches open around its cell`() {
        h.down(gestureKey)
        h.press(KeyEvent.KEYCODE_5)
        h.press(KeyEvent.KEYCODE_DPAD_UP)
        assertEquals("Gesture: zoom in", h.gestureOverlay.lines.first())
        assertTrue(h.gestureOverlay.path.isEmpty())
        h.up(gestureKey)

        assertEquals(
            listOf<GesturePlan>(
                GesturePlan.TwoFinger(
                    first = listOf(GesturePoint(210, 210), GesturePoint(130, 130)),
                    second = listOf(GesturePoint(270, 270), GesturePoint(350, 350)),
                    zoom = 1,
                    turn = 0,
                )
            ),
            h.screen.gestures,
        )
    }

    @Test
    fun `down pinches closed, from the middle with no key first`() {
        h.press(gestureKey)
        h.press(KeyEvent.KEYCODE_DPAD_DOWN)
        h.press(KeyEvent.KEYCODE_DPAD_CENTER)

        val pinch = h.screen.gestures.single() as GesturePlan.TwoFinger
        assertEquals(-1, pinch.zoom)
        assertEquals(listOf(GesturePoint(130, 210), GesturePoint(210, 290)), pinch.first)
    }

    @Test
    fun `each press zooms further, and up then down cancel out`() {
        h.down(gestureKey)
        h.press(KeyEvent.KEYCODE_5)
        h.press(KeyEvent.KEYCODE_DPAD_UP)
        h.press(KeyEvent.KEYCODE_DPAD_UP)
        assertEquals("Gesture: zoom in ×2", h.gestureOverlay.lines.first())
        h.press(KeyEvent.KEYCODE_DPAD_DOWN)
        h.press(KeyEvent.KEYCODE_DPAD_DOWN)
        h.up(gestureKey)

        assertEquals(listOf<GesturePlan>(GesturePlan.Tap(p5)), h.screen.gestures)
    }

    @Test
    fun `star, 0 and pound are the bottom row`() {
        h.down(gestureKey)
        h.press(KeyEvent.KEYCODE_STAR)
        h.press(KeyEvent.KEYCODE_0)
        h.press(KeyEvent.KEYCODE_POUND)
        h.up(gestureKey)

        val swipe = h.screen.gestures.single() as GesturePlan.Swipe
        assertEquals(listOf(80, 240, 400), swipe.points.map { it.x })
        assertEquals(setOf(560), swipe.points.map { it.y }.toSet())
    }

    @Test
    fun `a tap on the gesture key keeps the grid open until OK`() {
        assertEquals(CONSUMED, h.press(gestureKey))
        assertTrue(h.gestureOverlay.shown)

        h.press(KeyEvent.KEYCODE_4)
        h.press(KeyEvent.KEYCODE_6)
        assertTrue(h.screen.gestures.isEmpty())
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_DPAD_CENTER))

        assertEquals(1, h.screen.gestures.size)
        assertFalse(h.gestureOverlay.shown)
    }

    @Test
    fun `with the grid open, the gesture key confirms too`() {
        h.press(gestureKey)
        h.press(KeyEvent.KEYCODE_3)
        h.press(KeyEvent.KEYCODE_3)

        assertEquals(CONSUMED, h.press(gestureKey))

        assertEquals(listOf<GesturePlan>(GesturePlan.DoubleTap(GesturePoint(400, 80))), h.screen.gestures)
    }

    @Test
    fun `Back cancels, and its press doesn't reach the app`() {
        h.down(gestureKey)
        h.press(KeyEvent.KEYCODE_5)

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_BACK))
        assertTrue(h.up(gestureKey))

        assertTrue(h.screen.gestures.isEmpty())
        assertFalse(h.gestureOverlay.shown)
    }

    @Test
    fun `confirming with nothing typed just closes the grid`() {
        h.press(gestureKey)
        h.press(KeyEvent.KEYCODE_ENTER)

        assertTrue(h.screen.gestures.isEmpty())
        assertFalse(h.gestureOverlay.shown)
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_5))
    }

    @Test
    fun `the screen turning off closes the grid without a gesture`() {
        h.down(gestureKey)
        h.press(KeyEvent.KEYCODE_5)

        h.pipeline.onScreenOff()
        assertTrue("its UP is still swallowed", h.up(gestureKey))

        assertTrue(h.screen.gestures.isEmpty())
        assertFalse(h.gestureOverlay.shown)
    }

    @Test
    fun `never over System UI`() {
        val h = Harness(window(button(0), packageName = SYSTEM_UI)).apply { settings.gestureKeyCode = gestureKey }

        assertEquals(PASSED, h.press(gestureKey))

        assertFalse(h.gestureOverlay.shown)
    }

    @Test
    fun `not while typing in Input Mode`() {
        val h = Harness(window(textField(0))).apply { settings.gestureKeyCode = gestureKey }
        h.screen.imeVisible = true
        h.pipeline.onWindowsChanged()

        assertEquals(PASSED, h.press(gestureKey))
        assertFalse(h.gestureOverlay.shown)
    }

    @Test
    fun `not under Touch Lock, which says why`() {
        h.settings.touchLockKeyCode = KeyEvent.KEYCODE_SPACE
        h.hold(KeyEvent.KEYCODE_SPACE)

        assertEquals(CONSUMED, h.press(gestureKey))

        assertFalse(h.gestureOverlay.shown)
        assertEquals("Gestures are off while touch is locked", h.toast.messages.last())
    }

    @Test
    fun `remapped d-pad keys are arrows in the grid and inject nothing`() {
        h.bindDpad()
        h.down(gestureKey)
        h.press(KeyEvent.KEYCODE_5)
        h.press(KeyEvent.KEYCODE_L)
        h.up(gestureKey)

        assertEquals(1, (h.screen.gestures.single() as GesturePlan.TwoFinger).turn)
        assertEquals(emptyList<Injected>(), h.shizuku.injected)
    }

    @Test
    fun `the touch lock key is just ignored inside the grid`() {
        h.settings.touchLockKeyCode = KeyEvent.KEYCODE_SPACE
        h.down(gestureKey)

        assertEquals(CONSUMED, h.hold(KeyEvent.KEYCODE_SPACE))
        h.up(gestureKey)

        assertFalse(h.blocker.blocking)
    }
}
