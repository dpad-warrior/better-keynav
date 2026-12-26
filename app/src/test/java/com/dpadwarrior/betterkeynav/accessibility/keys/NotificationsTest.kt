package com.dpadwarrior.betterkeynav.accessibility.keys

import android.accessibilityservice.AccessibilityService
import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationsTest {

    private val notifications = AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
    private val quickSettings = AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS

    private val row = FakeNode("row", bounds = row(0)).apply { dismissible = true }

    private fun harness(headsUp: FakeNode? = row) = Harness().bindEverything().apply { screen.headsUp = headsUp }

    @Test
    fun `notification shortcuts work in apps and System UI`() {
        for (packageName in listOf(APP, SYSTEM_UI)) {
            val h = Harness(window(button(0), packageName = packageName)).bindEverything()

            assertTrue(h.down(KeyEvent.KEYCODE_N))

            assertEquals(listOf(notifications), h.screen.globalActions)
        }
    }

    @Test
    fun `the app sees nothing of a notification shortcut`() {
        val h = harness()

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_D))
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_N))
    }

    @Test
    fun `the notifications key cycles notifications, quick settings, closed`() {
        val h = harness()

        h.press(KeyEvent.KEYCODE_N)
        h.press(KeyEvent.KEYCODE_N)
        assertEquals(listOf(notifications, quickSettings), h.screen.globalActions)
        assertEquals(0, h.screen.shadeClosings)

        h.press(KeyEvent.KEYCODE_N)
        assertEquals(1, h.screen.shadeClosings)
        assertEquals(false, h.screen.shadeOpen)

        h.press(KeyEvent.KEYCODE_N)
        assertEquals(listOf(notifications, quickSettings, notifications), h.screen.globalActions)
    }

    @Test
    fun `a shade the user pulled down goes to quick settings, then closes`() {
        val h = harness()
        h.screen.shadeOpen = true

        h.press(KeyEvent.KEYCODE_N)
        assertEquals(listOf(quickSettings), h.screen.globalActions)

        h.press(KeyEvent.KEYCODE_N)
        assertEquals(1, h.screen.shadeClosings)
    }

    @Test
    fun `the cycle starts over once the shade is seen closed`() {
        val h = harness()
        h.press(KeyEvent.KEYCODE_N)
        h.press(KeyEvent.KEYCODE_N)

        // The user swipes it away, then pulls it down by hand.
        h.screen.shadeOpen = false
        h.press(KeyEvent.KEYCODE_N)
        h.screen.shadeOpen = true
        h.press(KeyEvent.KEYCODE_N)

        assertEquals(listOf(notifications, quickSettings, notifications, quickSettings), h.screen.globalActions)
        assertEquals(0, h.screen.shadeClosings)
    }

    @Test
    fun `the dismiss key hides the heads-up and keeps the notification`() {
        val h = harness()

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_D))

        assertEquals(listOf(row), h.screen.hiddenHeadsUps)
        assertEquals(0, row.dismissals)
    }

    @Test
    fun `the dismiss key works in System UI`() {
        val h = Harness(window(button(0), packageName = SYSTEM_UI)).bindEverything()
        h.screen.headsUp = row

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_D))
        assertEquals(listOf(row), h.screen.hiddenHeadsUps)
    }

    @Test
    fun `with the clear modifier held the notification is cleared`() {
        val h = harness()

        h.down(KeyEvent.KEYCODE_SHIFT_LEFT)
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_D))
        h.up(KeyEvent.KEYCODE_SHIFT_LEFT)

        assertEquals(1, row.dismissals)
        assertEquals(emptyList<Any>(), h.screen.hiddenHeadsUps)
        assertEquals(emptyList<String>(), h.toast.messages)

        // Released, the key only hides the popup again.
        h.press(KeyEvent.KEYCODE_D)
        assertEquals(1, row.dismissals)
        assertEquals(listOf(row), h.screen.hiddenHeadsUps)
    }

    @Test
    fun `a notification that can't be cleared is hidden instead, with a toast`() {
        row.dismissible = false
        val h = harness()

        h.down(KeyEvent.KEYCODE_SHIFT_LEFT)
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_D))

        assertEquals(0, row.dismissals)
        assertEquals(listOf(row), h.screen.hiddenHeadsUps)
        assertEquals(1, h.toast.messages.size)
    }

    @Test
    fun `the modifier key itself is an ordinary key`() {
        val h = harness()

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_SHIFT_LEFT))
    }

    @Test
    fun `with no heads-up showing the dismiss key goes to the app`() {
        val h = harness(headsUp = null)

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_D))
        assertEquals(emptyList<Any>(), h.screen.hiddenHeadsUps)
    }

    @Test
    fun `with the shade open the dismiss key goes to the app`() {
        val h = harness()
        h.screen.shadeOpen = true

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_D))
        assertEquals(emptyList<Any>(), h.screen.hiddenHeadsUps)
    }

    @Test
    fun `the keys go to the app while the keyboard is showing`() {
        val h = harness()
        h.screen.imeVisible = true

        for (key in listOf(KeyEvent.KEYCODE_N, KeyEvent.KEYCODE_D)) assertEquals(PASSED, h.press(key))

        assertEquals(emptyList<Int>(), h.screen.globalActions)
        assertEquals(emptyList<Any>(), h.screen.hiddenHeadsUps)
    }

    @Test
    fun `the keys go to the app while the app is off or a binding is being set`() {
        val h = harness()
        h.settings.appEnabled = false
        for (key in listOf(KeyEvent.KEYCODE_N, KeyEvent.KEYCODE_D)) assertEquals(PASSED, h.press(key))

        h.settings.appEnabled = true
        h.capturingKey = true
        for (key in listOf(KeyEvent.KEYCODE_N, KeyEvent.KEYCODE_D)) assertEquals(PASSED, h.press(key))

        assertEquals(emptyList<Int>(), h.screen.globalActions)
        assertEquals(emptyList<Any>(), h.screen.hiddenHeadsUps)
    }

    @Test
    fun `a System UI text field keeps its keys`() {
        val field = textField(0).apply { focused = true }
        val h = Harness(window(field, packageName = SYSTEM_UI)).bindEverything()
        h.screen.headsUp = row

        for (key in listOf(KeyEvent.KEYCODE_N, KeyEvent.KEYCODE_D)) assertEquals(PASSED, h.press(key))
        assertEquals(emptyList<Int>(), h.screen.globalActions)
    }

    @Test
    fun `the clear modifier on the same key as the hide key only hides`() {
        val h = harness()
        h.settings.clearModifierKeyCode = KeyEvent.KEYCODE_D

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_D))
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_D))

        assertEquals(listOf(row, row), h.screen.hiddenHeadsUps)
        assertEquals(0, row.dismissals)
    }

    @Test
    fun `the cycle key while Quick Jump is open is taken by Quick Jump`() {
        val h = Harness(window(button(0), button(1))).bindEverything()
        h.press(KeyEvent.KEYCODE_M)

        h.press(KeyEvent.KEYCODE_N)

        assertEquals(emptyList<Int>(), h.screen.globalActions)
        assertEquals(0, h.screen.shadeClosings)
    }

    @Test
    fun `the cycle key while Input Mode is on types`() {
        val h = Harness(window(textField(0).apply { focused = true })).bindEverything()
        h.press(KeyEvent.KEYCODE_ENTER)
        assertTrue(h.banner.shown)

        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_N))
        assertEquals(emptyList<Int>(), h.screen.globalActions)
    }

    @Test
    fun `the cycle key while Touch Lock is engaged opens the shade`() {
        val h = harness()
        h.hold(KeyEvent.KEYCODE_SPACE)
        assertTrue(h.blocker.blocking)

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_N))
        assertEquals(listOf(notifications), h.screen.globalActions)
    }

    @Test
    fun `a Quick Jump opened between a shortcut key's DOWN and UP does not swallow a later press`() {
        val h = Harness(window(button(0), button(1))).bindEverything()
        h.screen.headsUp = null

        assertTrue(h.down(KeyEvent.KEYCODE_N))
        h.press(KeyEvent.KEYCODE_M)
        assertTrue(h.up(KeyEvent.KEYCODE_N))
        h.press(KeyEvent.KEYCODE_BACK)
        assertEquals(false, h.overlay.shown)

        // The next press of the key is its own, and the app sees what it should of it.
        h.screen.imeVisible = true
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_N))
    }

    @Test
    fun `a shortcut UP lost to Quick Jump does not swallow the UP of a later press`() {
        val h = Harness(window(button(0), button(1))).bindEverything()

        h.down(KeyEvent.KEYCODE_N)
        h.press(KeyEvent.KEYCODE_M)
        h.press(KeyEvent.KEYCODE_BACK)
        assertEquals(false, h.overlay.shown)

        // N's UP never arrived. A later press with the keyboard up goes to the app whole.
        h.screen.imeVisible = true
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_N))
    }

    @Test
    fun `a failed global action keeps the step and the next press retries it`() {
        val h = harness()

        h.screen.globalActionsSucceed = false
        h.press(KeyEvent.KEYCODE_N)
        h.screen.globalActionsSucceed = true
        h.press(KeyEvent.KEYCODE_N)
        assertEquals(listOf(notifications, notifications), h.screen.globalActions)

        // Quick settings fails from the notifications step: still on it, so it's tried again.
        h.screen.globalActionsSucceed = false
        h.press(KeyEvent.KEYCODE_N)
        h.screen.globalActionsSucceed = true
        h.press(KeyEvent.KEYCODE_N)
        assertEquals(listOf(notifications, notifications, quickSettings, quickSettings), h.screen.globalActions)
    }

    @Test
    fun `a failed close keeps the step and the next press retries it`() {
        val h = harness()
        h.press(KeyEvent.KEYCODE_N)
        h.press(KeyEvent.KEYCODE_N)

        h.screen.closeShadeSucceeds = false
        h.press(KeyEvent.KEYCODE_N)
        h.screen.closeShadeSucceeds = true
        h.press(KeyEvent.KEYCODE_N)

        assertEquals(2, h.screen.shadeClosings)
        assertEquals(listOf(notifications, quickSettings), h.screen.globalActions)
    }

    @Test
    fun `a shortcut UP is swallowed after the app is turned off mid-press`() {
        val h = harness()

        assertTrue(h.down(KeyEvent.KEYCODE_N))
        h.settings.appEnabled = false
        assertTrue(h.up(KeyEvent.KEYCODE_N))

        // The next press is the app's own.
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_N))
    }

    @Test
    fun `a shortcut UP is swallowed after key capture starts mid-press`() {
        val h = harness()

        assertTrue(h.down(KeyEvent.KEYCODE_D))
        h.capturingKey = true
        assertTrue(h.up(KeyEvent.KEYCODE_D))
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_D))
    }

    @Test
    fun `a windows change with the shade closed resets the cycle`() {
        val h = harness()
        h.press(KeyEvent.KEYCODE_N)
        h.press(KeyEvent.KEYCODE_N)

        // Closed by hand: the pipeline is told, then the user pulls it down again.
        h.screen.shadeOpen = false
        h.pipeline.onWindowsChanged()
        h.screen.shadeOpen = true
        h.press(KeyEvent.KEYCODE_N)

        assertEquals(listOf(notifications, quickSettings, quickSettings), h.screen.globalActions)
        assertEquals(0, h.screen.shadeClosings)
    }

    @Test
    fun `a windows change with the shade open keeps the cycle`() {
        val h = harness()
        h.press(KeyEvent.KEYCODE_N)
        h.press(KeyEvent.KEYCODE_N)

        h.pipeline.onWindowsChanged()
        h.press(KeyEvent.KEYCODE_N)

        assertEquals(1, h.screen.shadeClosings)
    }

    @Test
    fun `a clear modifier in the same family as the hide key only hides`() {
        val h = harness()
        h.settings.clearModifierKeyCode = KeyEvent.KEYCODE_SHIFT_LEFT
        h.settings.dismissHeadsUpKeyCode = KeyEvent.KEYCODE_SHIFT_RIGHT

        // Like a keyboard, the key's own DOWN carries the family's meta state.
        val down = h.pipeline.onKeyEvent(
            FakeKey(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SHIFT_RIGHT, KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_RIGHT_ON),
        )
        assertTrue(down)

        assertEquals(listOf(row), h.screen.hiddenHeadsUps)
        assertEquals(0, row.dismissals)
    }

    @Test
    fun `the hide key during a gesture neither swipes nor clears, and its UP is swallowed`() {
        val h = harness()
        h.screen.gestureActive = true

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_D))

        assertEquals(emptyList<Any>(), h.screen.hiddenHeadsUps)
        assertEquals(0, row.dismissals)
    }
}
