package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

class TouchLockTest {

    private val lockKey = KeyEvent.KEYCODE_SPACE
    private val h = Harness().apply { settings.touchLockKeyCode = lockKey }

    private fun lock() {
        assertEquals(CONSUMED, h.hold(lockKey))
        assertTrue(h.blocker.blocking)
    }

    private fun switchTo(packageName: String) {
        h.screen.root = window(button(0), packageName = packageName)
        h.pipeline.onWindowStateChanged()
    }

    @Test
    fun `holding the key locks and unlocks, and the app sees neither press`() {
        lock()

        assertEquals(CONSUMED, h.hold(lockKey))

        assertFalse(h.blocker.blocking)
        assertEquals(emptyList<Injected>(), h.shizuku.injected)
    }

    @Test
    fun `without the input filter a shield blocks touch, and comes down on unlock`() {
        h.blocker.hasInputFilter = false

        lock()
        assertTrue(h.blocker.shieldUp)
        h.hold(lockKey)

        assertFalse(h.blocker.blocking)
    }

    @Test
    fun `a short press is passed on to the app, or dropped without Shizuku`() {
        assertEquals(CONSUMED, h.press(lockKey))
        assertEquals(listOf(lockKey), h.shizuku.keys)

        h.shizuku.stopServer()
        assertEquals(CONSUMED, h.press(lockKey))

        assertEquals(listOf(lockKey), h.shizuku.keys)
        assertFalse(h.blocker.blocking)
    }

    @Test
    fun `a short press does the key's other binding instead`() {
        h.settings.quickJumpKeyCode = lockKey

        assertEquals(CONSUMED, h.press(lockKey))
        assertTrue(h.overlay.shown)
        assertEquals(CONSUMED, h.press(lockKey))

        assertFalse(h.overlay.shown)
        assertEquals(emptyList<Injected>(), h.shizuku.injected)
    }

    @Test
    fun `in Input Mode the key types and cannot lock`() {
        h.screen.root = window(textField(0).apply { focused = true })
        h.screen.imeVisible = true
        h.pipeline.onWindowsChanged()

        assertEquals(PASSED, h.hold(lockKey))

        assertFalse(h.blocker.blocking)
    }

    @Test
    fun `the lock pauses in excluded apps and ignores System UI`() {
        h.settings.touchLockAppList = setOf("com.example.excluded")
        switchTo(APP)
        lock()

        switchTo(SYSTEM_UI)
        assertTrue(h.blocker.blocking)
        switchTo("com.example.excluded")
        assertFalse(h.blocker.blocking)
        switchTo(APP)
        assertTrue(h.blocker.blocking)
    }

    @Test
    fun `excluding the current app releases touch`() {
        lock()

        h.settings.touchLockAppList = setOf(APP)
        h.pipeline.onTouchLockFilterChanged()

        assertFalse(h.blocker.blocking)
    }

    @Test
    fun `rebinding the key or removing the service never leaves touch locked`() {
        lock()
        h.settings.touchLockKeyCode = KeyEvent.KEYCODE_Z
        h.pipeline.onTouchLockKeyRebound()
        assertFalse(h.blocker.blocking)

        h.settings.touchLockKeyCode = lockKey
        h.blocker.hasInputFilter = false
        lock()
        h.pipeline.destroy()
        assertFalse(h.blocker.blocking)
    }

    @Test
    fun `a rebind while the key is held cancels the long press`() {
        h.down(lockKey)

        h.pipeline.onTouchLockKeyRebound()
        h.timer.elapse()

        assertFalse(h.blocker.blocking)
    }

    // Seen on an Android 16 emulator: turning the lock on or off re-registers the input filter while
    // the key is still down, so the key's UP never reaches the pipeline. Holds then work only every
    // other time: lock, nothing, unlock.
    @Ignore("Bug: after a toggle whose UP never arrives, the next hold is ignored")
    @Test
    fun `a hold after a toggle whose UP was lost still toggles back`() {
        h.down(lockKey)
        h.timer.elapse()
        assertTrue(h.blocker.blocking)

        h.hold(lockKey)

        assertFalse(h.blocker.blocking)
    }
}
