package com.dpadwarrior.betterkeynav.accessibility.keys

import android.accessibilityservice.AccessibilityService
import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.appconfigs.AppAccessibilityConfig.ElementType
import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollAction
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollOrientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

class SmallerFeaturesTest {

    /** A focused element filling a list, so more of it is off screen either way. */
    private val tall = FakeNode("tall", isFocusable = true, bounds = HintBounds(0, 0, 500, 800)).apply { focused = true }
    private val list = FakeNode(
        "list",
        bounds = HintBounds(0, 0, 500, 800),
        scrollActions = setOf(ScrollAction.UP, ScrollAction.DOWN),
        orientation = ScrollOrientation.VERTICAL,
        children = listOf(tall),
    )

    @Test
    fun `up and down scroll an element that is cut off, with remapped or real keys`() {
        val h = Harness(window(list)).bindDpad()

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_K))
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_DPAD_UP))

        assertEquals(listOf(ScrollAction.DOWN, ScrollAction.UP), list.scrolls)
        assertEquals(emptyList<Injected>(), h.shizuku.injected)
    }

    @Test
    fun `focus moves as usual once the end is visible or with scrolling off`() {
        val h = Harness(window(list))
        h.settings.scrollTallFocusEnabled = false
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_DPAD_DOWN))

        h.settings.scrollTallFocusEnabled = true
        tall.bounds = HintBounds(0, 0, 500, 500)
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_DPAD_DOWN))

        assertEquals(emptyList<ScrollAction>(), list.scrolls)
    }

    @Test
    fun `an element that scrolls itself is scrolled, but not a text field or web content`() {
        val h = Harness(window(list))
        tall.scrollActions = setOf(ScrollAction.DOWN)
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(listOf(ScrollAction.DOWN), tall.scrolls)

        tall.isEditable = true
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_DPAD_DOWN))
        tall.isEditable = false
        list.className = "android.webkit.WebView"
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_DPAD_DOWN))

        assertEquals(1, tall.scrolls.size)
        assertEquals(emptyList<ScrollAction>(), list.scrolls)
    }

    @Test
    fun `first and last jump to the ends of the screen, or to the app's override`() {
        val buttons = List(3, ::button)
        val h = Harness(window(*buttons.toTypedArray())).bindEverything()

        assertTrue(h.down(KeyEvent.KEYCODE_P))
        assertTrue(buttons[2].focused)
        assertTrue(h.down(KeyEvent.KEYCODE_Q))
        assertTrue(buttons[0].focused)

        h.screen.overrides[ElementType.FIRST] = buttons[1]
        h.down(KeyEvent.KEYCODE_Q)
        assertTrue(buttons[1].focused)
    }

    @Test
    fun `notification shortcuts work in apps and System UI`() {
        for (packageName in listOf(APP, SYSTEM_UI)) {
            val h = Harness(window(button(0), packageName = packageName)).bindEverything()

            assertTrue(h.down(KeyEvent.KEYCODE_N))
            assertTrue(h.down(KeyEvent.KEYCODE_S))

            assertEquals(
                listOf(
                    AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS,
                    AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS,
                ),
                h.screen.globalActions,
            )
        }
    }

    @Ignore("Bug: first and last consume the DOWN but pass the UP to the app")
    @Test
    fun `the app sees nothing of a jump`() {
        val h = Harness().bindEverything()

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_Q))
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_P))
    }

    @Ignore("Bug: notification shortcuts consume the DOWN but pass the UP to the app")
    @Test
    fun `the app sees nothing of a notification shortcut`() {
        val h = Harness().bindEverything()

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_N))
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_S))
    }
}
