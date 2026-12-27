package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.GestureRoute
import com.dpadwarrior.betterkeynav.accessibility.KeyPipeline
import com.dpadwarrior.betterkeynav.accessibility.LockedGestureRoute
import com.dpadwarrior.betterkeynav.accessibility.SwipeDirection
import com.dpadwarrior.betterkeynav.accessibility.SwipeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockedGestureTest {

    private val lockKey = KeyEvent.KEYCODE_SPACE
    private val tap = KeyEvent.KEYCODE_T
    private val up = KeyEvent.KEYCODE_W
    private val modeKey = KeyEvent.KEYCODE_V
    private val excluded = "com.example.excluded"
    private val fallbackToast = "Keep lock needs Shizuku. Gestures pause the lock for now"

    private val h = Harness().apply {
        settings.touchLockKeyCode = lockKey
        settings.tapKeyCode = tap
        settings.swipeUpKeyCode = up
        settings.swipeModeKeyCode = modeKey
    }

    private fun lock() {
        h.hold(lockKey)
        assertTrue(h.blocker.blocking)
    }

    private fun switchTo(packageName: String) {
        h.screen.root = window(button(0), packageName = packageName)
        h.pipeline.onWindowStateChanged()
    }

    // A pause that never cleared would leave the lock unable to come back.
    private fun assertLockWorksAgain() {
        assertTrue(h.blocker.blocking)
        h.hold(lockKey)
        assertFalse(h.blocker.blocking)
        lock()
    }

    private val fallbackToasts get() = h.toast.messages.count { it == fallbackToast }

    @Test
    fun `without the lock a gesture goes the normal way and never pauses anything`() {
        h.down(tap)

        assertEquals(listOf(GestureRoute.NORMAL), h.screen.routes)
        assertFalse(h.blocker.blocking)
        h.up(tap)
        h.screen.finishGesture()
        assertFalse(h.blocker.blocking)
    }

    @Test
    fun `Pause lock lifts the lock for the gesture and puts it back when it completes`() {
        lock()

        assertTrue(h.down(tap))
        h.settle()

        assertEquals(listOf(GestureRoute.PAUSE_LOCK), h.screen.routes)
        assertFalse(h.blocker.blocking)
        h.up(tap)
        assertFalse(h.blocker.blocking)
        h.screen.finishGesture()
        assertTrue(h.blocker.blocking)
    }

    @Test
    fun `the shield comes back too when there's no input filter`() {
        h.blocker.hasInputFilter = false
        lock()

        h.down(up)
        h.settle()
        assertFalse(h.blocker.shieldUp)
        h.up(up)
        h.screen.finishGesture()

        assertTrue(h.blocker.shieldUp)
    }

    @Test
    fun `cancelling the gestures puts the lock back once the lift ends`() {
        lock()
        h.down(tap)
        h.settle()
        assertFalse(h.blocker.blocking)

        h.screen.cancelGestures()

        // The gesture is still lifting.
        assertFalse(h.screen.gestureHeld)
        assertFalse(h.blocker.blocking)
        h.screen.finishGesture()
        assertTrue(h.blocker.blocking)
        assertLockWorksAgain()
    }

    @Test
    fun `a gesture that fails to start leaves the lock up, whatever kind it is`() {
        h.settings.pinchInKeyCode = KeyEvent.KEYCODE_G
        h.settings.rotateCwKeyCode = KeyEvent.KEYCODE_H
        lock()
        h.screen.canStart = false

        for (key in listOf(up, tap, KeyEvent.KEYCODE_G, KeyEvent.KEYCODE_H)) {
            assertEquals("key $key", CONSUMED, h.press(key))
            h.settle()
            assertTrue("key $key", h.blocker.blocking)
        }
        assertEquals(emptyList<GestureRoute>(), h.screen.routes)
    }

    @Test
    fun `the lock stays down while a queued gesture is still to run`() {
        lock()
        h.down(tap)
        h.settle()

        // Idle is reported while the next gesture is still queued.
        h.screen.onGesturesIdle()
        assertFalse(h.blocker.blocking)

        h.screen.finishGesture()
        assertTrue(h.blocker.blocking)
    }

    @Test
    fun `unlocking during a gesture leaves the lock off when it ends`() {
        lock()
        h.down(tap)

        h.hold(lockKey)
        assertFalse(h.blocker.blocking)
        h.up(tap)
        h.screen.finishGesture()

        assertFalse(h.blocker.blocking)
    }

    @Test
    fun `locking again during a gesture puts it up only once the gesture ends`() {
        lock()
        h.down(tap)
        h.settle()
        h.hold(lockKey)

        h.hold(lockKey)
        assertFalse(h.blocker.blocking)
        h.up(tap)
        h.screen.finishGesture()

        assertTrue(h.blocker.blocking)
    }

    @Test
    fun `turning the app off never leaves touch unlocked-by-pause or locked`() {
        lock()
        h.down(tap)

        h.settings.appEnabled = false
        h.pipeline.onAppDisabled()

        // The lock is off, and the gesture is still lifting.
        assertFalse(h.blocker.blocking)
        assertTrue(h.up(tap))
        assertFalse(h.blocker.blocking)
        h.screen.finishGesture()
        assertFalse(h.blocker.blocking)

        h.settings.appEnabled = true
        lock()
        assertLockWorksAgain()
    }

    @Test
    fun `the screen turning off cancels the gesture and puts the lock back once it lifts`() {
        lock()
        h.down(tap)
        h.settle()
        assertFalse(h.blocker.blocking)

        h.pipeline.onScreenOff()

        assertEquals(1, h.screen.gestureCancels)
        assertFalse(h.screen.gestureHeld)
        assertFalse(h.blocker.blocking)
        h.screen.finishGesture()
        assertTrue(h.blocker.blocking)
        assertEquals(1, h.screen.taps)
        assertTrue(h.up(tap))
        assertLockWorksAgain()
    }

    @Test
    fun `an app that is excluded by the time the gesture ends leaves the lock off`() {
        h.settings.touchLockAppList = setOf(excluded)
        switchTo(APP)
        lock()
        h.down(tap)
        h.settle()
        assertFalse(h.blocker.blocking)

        switchTo(excluded)
        h.up(tap)
        assertFalse(h.blocker.blocking)
        h.screen.finishGesture()

        assertFalse(h.blocker.blocking)
        switchTo(APP)
        assertTrue(h.blocker.blocking)
    }

    @Test
    fun `an app that is included by the time the gesture ends gets the lock`() {
        h.settings.touchLockAppList = setOf(excluded)
        switchTo(excluded)
        h.hold(lockKey)
        assertFalse(h.blocker.blocking)
        h.down(tap)
        assertFalse(h.blocker.blocking)

        switchTo(APP)
        // Not yet: blocking now would capture and cancel the running gesture's touches.
        assertFalse(h.blocker.blocking)
        h.up(tap)
        h.screen.finishGesture()

        assertTrue(h.blocker.blocking)
    }

    @Test
    fun `with Shizuku ready the lock is never paused and the gesture is injected`() {
        h.settings.lockedGestureRoute = LockedGestureRoute.SHIZUKU
        lock()

        h.down(tap)
        assertTrue(h.blocker.blocking)
        h.up(tap)
        h.screen.finishGesture()

        assertTrue(h.blocker.blocking)
        assertEquals(listOf(GestureRoute.SHIZUKU_INJECT), h.screen.routes)
        assertEquals(0, fallbackToasts)
    }

    @Test
    fun `with Shizuku not ready the gesture pauses the lock, and says so once per lock`() {
        h.settings.lockedGestureRoute = LockedGestureRoute.SHIZUKU
        h.shizuku.stopServer()
        lock()

        h.press(up)
        h.settle()
        assertFalse(h.blocker.blocking)
        h.screen.finishGesture()
        assertTrue(h.blocker.blocking)
        h.press(tap)
        h.settle()
        h.screen.finishGesture()

        assertEquals(listOf(GestureRoute.PAUSE_LOCK, GestureRoute.PAUSE_LOCK), h.screen.routes)
        assertEquals(1, fallbackToasts)

        h.hold(lockKey)
        lock()
        h.press(up)

        assertEquals(2, fallbackToasts)
    }

    @Test
    fun `Pause lock never toasts about Shizuku`() {
        h.shizuku.stopServer()
        lock()

        h.press(up)

        assertEquals(0, fallbackToasts)
    }

    @Test
    fun `the swipe modifier works while locked`() {
        h.settings.swipeTrigger = com.dpadwarrior.betterkeynav.accessibility.SwipeTrigger.MODIFIER
        h.settings.swipeModifierKeyCode = KeyEvent.KEYCODE_Z
        lock()
        h.down(KeyEvent.KEYCODE_Z)

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_DPAD_LEFT))
        h.settle()

        assertEquals(listOf(SwipeDirection.LEFT), h.screen.swipes)
        assertEquals(listOf(GestureRoute.PAUSE_LOCK), h.screen.routes)
    }

    @Test
    fun `holding the swipe mode key switches the mode while locked`() {
        lock()

        assertEquals(CONSUMED, h.hold(modeKey))

        assertEquals(SwipeMode.QUICK, h.settings.swipeMode)
        assertTrue(h.blocker.blocking)
    }

    @Test
    fun `a gesture waits for the pause to settle before it starts`() {
        lock()

        assertTrue(h.down(tap))

        assertFalse(h.blocker.blocking)
        h.delays.advance(KeyPipeline.PAUSE_SETTLE_MS - 1)
        assertEquals(emptyList<GestureRoute>(), h.screen.routes)
        h.delays.advance(1)
        assertEquals(listOf(GestureRoute.PAUSE_LOCK), h.screen.routes)
        assertEquals(1, h.screen.taps)
    }

    @Test
    fun `a gesture started without the lock on doesn't wait`() {
        h.down(tap)

        assertEquals(listOf(GestureRoute.NORMAL), h.screen.routes)
    }

    @Test
    fun `a gesture waiting counts as active, so a D-pad key is ignored`() {
        lock()
        h.down(tap)

        assertTrue(h.down(KeyEvent.KEYCODE_DPAD_DOWN))

        assertEquals(emptyList<Int>(), h.screen.globalActions)
    }

    @Test
    fun `the key coming up during the wait releases the gesture as soon as it starts`() {
        lock()
        h.down(up)

        assertTrue(h.up(up))
        assertEquals(0, h.screen.gestureEnds)
        h.settle()

        assertEquals(listOf(SwipeDirection.UP), h.screen.swipes)
        assertEquals(1, h.screen.gestureEnds)
        assertFalse(h.blocker.blocking)
        h.screen.finishGesture()
        assertLockWorksAgain()
    }

    @Test
    fun `a second gesture key during the wait doesn't start another gesture`() {
        lock()
        h.down(tap)

        assertTrue(h.down(up))
        h.settle()

        assertEquals(1, h.screen.routes.size)
        assertEquals(emptyList<SwipeDirection>(), h.screen.swipes)
    }

    @Test
    fun `cancelling during the wait starts nothing and puts the lock back`() {
        lock()
        h.down(tap)

        h.pipeline.onScreenOff()

        assertTrue(h.blocker.blocking)
        h.settle()
        assertEquals(emptyList<GestureRoute>(), h.screen.routes)
        assertTrue(h.up(tap))
        assertLockWorksAgain()
    }

    @Test
    fun `turning the app off during the wait starts nothing and leaves the lock off`() {
        lock()
        h.down(tap)

        h.settings.appEnabled = false
        h.pipeline.onAppDisabled()
        h.settle()

        assertEquals(emptyList<GestureRoute>(), h.screen.routes)
        assertFalse(h.blocker.blocking)
    }

    @Test
    fun `a gesture cancelled soon after it started is retried once, after another wait`() {
        lock()
        h.down(tap)
        h.settle()
        h.delays.advance(100)

        h.screen.systemCancelGesture()

        // Still paused, and nothing runs until the wait is over.
        assertFalse(h.blocker.blocking)
        assertEquals(1, h.screen.taps)
        h.delays.advance(KeyPipeline.PAUSE_SETTLE_MS - 1)
        assertEquals(1, h.screen.taps)
        h.delays.advance(1)
        assertEquals(2, h.screen.taps)
        assertEquals(listOf(GestureRoute.PAUSE_LOCK, GestureRoute.PAUSE_LOCK), h.screen.routes)
        assertFalse(h.blocker.blocking)
    }

    @Test
    fun `a retried gesture isn't retried again, and the lock comes back`() {
        lock()
        h.down(tap)
        h.settle()
        h.screen.systemCancelGesture()
        h.settle()
        assertEquals(2, h.screen.taps)

        h.screen.systemCancelGesture()
        h.settle()

        assertEquals(2, h.screen.taps)
        assertTrue(h.blocker.blocking)
        assertTrue(h.up(tap))
        assertLockWorksAgain()
    }

    @Test
    fun `a gesture cancelled long after it started isn't retried`() {
        lock()
        h.down(tap)
        h.settle()
        h.delays.advance(400)

        h.screen.systemCancelGesture()
        h.settle()

        assertEquals(1, h.screen.taps)
        assertTrue(h.blocker.blocking)
    }

    @Test
    fun `a retry runs released if the key came up before the cancel`() {
        lock()
        h.down(up)
        h.settle()
        h.up(up)
        assertEquals(1, h.screen.gestureEnds)

        h.screen.systemCancelGesture()
        h.settle()

        assertEquals(2, h.screen.swipes.size)
        assertEquals(2, h.screen.gestureEnds)
    }

    @Test
    fun `cancelling during the retry's wait drops it and puts the lock back`() {
        lock()
        h.down(tap)
        h.settle()
        h.screen.systemCancelGesture()

        h.pipeline.onScreenOff()
        h.settle()

        assertEquals(1, h.screen.taps)
        assertTrue(h.blocker.blocking)
    }

    @Test
    fun `a gesture that can't start after the wait leaves the lock up`() {
        lock()
        h.screen.canStart = false

        h.down(tap)
        assertFalse(h.blocker.blocking)
        h.settle()

        assertTrue(h.blocker.blocking)
        assertTrue(h.up(tap))
        assertLockWorksAgain()
    }

    @Test
    fun `under Pause lock a tap key taps and releases without waiting for its UP`() {
        lock()

        assertTrue(h.down(tap))
        h.settle()

        assertEquals(1, h.screen.taps)
        assertEquals(1, h.screen.gestureEnds)
        assertFalse(h.screen.gestureHeld)
        // The UP never arrived: the gesture still ends and the lock comes back.
        h.screen.finishGesture()
        assertLockWorksAgain()
    }

    @Test
    fun `under Pause lock a swipe is Quick even with the swipe mode on Hold, and needs no UP`() {
        h.settings.swipeMode = SwipeMode.HOLD
        lock()

        h.down(up)
        h.settle()

        assertEquals(listOf(SwipeMode.QUICK), h.screen.swipeModes)
        assertEquals(1, h.screen.gestureEnds)
        h.screen.finishGesture()
        assertLockWorksAgain()
    }

    @Test
    fun `under Pause lock pinch and rotate are Quick even with the swipe mode on Hold`() {
        h.settings.swipeMode = SwipeMode.HOLD
        h.settings.pinchInKeyCode = KeyEvent.KEYCODE_G
        h.settings.rotateCwKeyCode = KeyEvent.KEYCODE_H
        lock()

        h.press(KeyEvent.KEYCODE_G)
        h.settle()
        h.screen.finishGesture()
        h.press(KeyEvent.KEYCODE_H)
        h.settle()

        assertEquals(listOf(SwipeMode.QUICK), h.screen.pinches.map { it.second })
        assertEquals(listOf(SwipeMode.QUICK), h.screen.rotates.map { it.second })
    }

    @Test
    fun `the swipe modifier under Pause lock swipes Quick even with the swipe mode on Hold`() {
        h.settings.swipeTrigger = com.dpadwarrior.betterkeynav.accessibility.SwipeTrigger.MODIFIER
        h.settings.swipeModifierKeyCode = KeyEvent.KEYCODE_Z
        h.settings.swipeMode = SwipeMode.HOLD
        lock()
        h.down(KeyEvent.KEYCODE_Z)

        h.down(KeyEvent.KEYCODE_DPAD_LEFT)
        h.settle()

        assertEquals(listOf(SwipeMode.QUICK), h.screen.swipeModes)
        assertEquals(1, h.screen.gestureEnds)
    }

    @Test
    fun `under Pause lock the key's repeats and UP are consumed, whenever they come`() {
        lock()
        h.down(tap)

        assertTrue(h.repeat(tap, 1))
        h.settle()
        assertTrue(h.repeat(tap, 2))
        assertTrue(h.up(tap))
        // The UP was consumed once; the next one isn't expected.
        assertFalse(h.up(tap))
    }

    @Test
    fun `a Pause lock tap whose UP never came doesn't swallow the key's next UP`() {
        lock()
        h.down(tap)
        h.settle()
        h.screen.finishGesture()
        // The UP went to the app during the filter rebuild and never reached the service.

        h.screen.imeVisible = true
        assertEquals(PASSED, h.press(tap))
    }

    @Test
    fun `a retried Pause lock gesture runs Quick too`() {
        h.settings.swipeMode = SwipeMode.HOLD
        lock()
        h.down(up)
        h.settle()
        h.screen.systemCancelGesture()
        h.settle()

        assertEquals(listOf(SwipeMode.QUICK, SwipeMode.QUICK), h.screen.swipeModes)
        assertEquals(2, h.screen.gestureEnds)
    }

    @Test
    fun `Keep lock with Shizuku ready still holds the gesture and honors Hold`() {
        h.settings.lockedGestureRoute = LockedGestureRoute.SHIZUKU
        h.settings.swipeMode = SwipeMode.HOLD
        lock()

        h.down(up)
        assertEquals(listOf(SwipeMode.HOLD), h.screen.swipeModes)
        assertTrue(h.screen.gestureHeld)
        assertEquals(0, h.screen.gestureEnds)
        h.up(up)

        assertFalse(h.screen.gestureHeld)
        assertEquals(1, h.screen.gestureEnds)
    }

    @Test
    fun `Keep lock without Shizuku falls back to a Quick gesture`() {
        h.settings.lockedGestureRoute = LockedGestureRoute.SHIZUKU
        h.settings.swipeMode = SwipeMode.HOLD
        h.shizuku.stopServer()
        lock()

        h.down(up)
        h.settle()

        assertEquals(listOf(SwipeMode.QUICK), h.screen.swipeModes)
        assertEquals(1, h.screen.gestureEnds)
    }

    @Test
    fun `without the lock a gesture still holds and honors Hold`() {
        h.settings.swipeMode = SwipeMode.HOLD

        h.down(up)

        assertEquals(listOf(SwipeMode.HOLD), h.screen.swipeModes)
        assertTrue(h.screen.gestureHeld)
        assertEquals(0, h.screen.gestureEnds)
    }
}
