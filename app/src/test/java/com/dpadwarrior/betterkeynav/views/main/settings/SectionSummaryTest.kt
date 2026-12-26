package com.dpadwarrior.betterkeynav.views.main.settings

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.SwipeMode
import com.dpadwarrior.betterkeynav.accessibility.SwipeTrigger
import com.dpadwarrior.betterkeynav.shizuku.ShizukuState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SectionSummaryTest {

    private fun withConflicts(state: SettingsState) = state.copy(conflicts = KeyConflicts.find(state.activeKeyBindings))

    @Test
    fun `gestures say Not set with no key bound`() {
        assertEquals(SectionSummary("Not set", null), gesturesSummary(SettingsState()))
    }

    @Test
    fun `gestures count bound keys and name the swipe mode`() {
        val one = SettingsState(swipeUp = KeyEvent.KEYCODE_W, swipeMode = SwipeMode.HOLD)
        assertEquals("1 key · Hold", gesturesSummary(one).state)
        val four = one.copy(
            swipeDown = KeyEvent.KEYCODE_S,
            swipeLeft = KeyEvent.KEYCODE_A,
            swipeRight = KeyEvent.KEYCODE_D,
            swipeMode = SwipeMode.QUICK
        )
        assertEquals("4 keys · Quick", gesturesSummary(four).state)
    }

    @Test
    fun `gestures count only the bindings the swipe trigger leaves active`() {
        val state = SettingsState(
            swipeUp = KeyEvent.KEYCODE_W,
            swipeDown = KeyEvent.KEYCODE_S,
            swipeModifierKey = KeyEvent.KEYCODE_Z,
            tap = KeyEvent.KEYCODE_T,
            swipeModeKey = KeyEvent.KEYCODE_M
        )
        assertEquals("4 keys · Hold", gesturesSummary(state.copy(swipeTrigger = SwipeTrigger.DEDICATED)).state)
        assertEquals("3 keys · Hold", gesturesSummary(state.copy(swipeTrigger = SwipeTrigger.MODIFIER)).state)
        val onlyHidden = SettingsState(swipeUp = KeyEvent.KEYCODE_W, swipeTrigger = SwipeTrigger.MODIFIER)
        assertEquals("Not set", gesturesSummary(onlyHidden).state)
    }

    @Test
    fun `gestures count pinch and rotate keys under either trigger`() {
        val state = SettingsState(
            pinchOut = KeyEvent.KEYCODE_P,
            pinchIn = KeyEvent.KEYCODE_O,
            rotateCw = KeyEvent.KEYCODE_E,
            rotateCcw = KeyEvent.KEYCODE_Q
        )
        for (trigger in SwipeTrigger.entries) {
            assertEquals("4 keys · Hold", gesturesSummary(state.copy(swipeTrigger = trigger)).state)
        }
        val clash = withConflicts(state.copy(rotateCw = KeyEvent.KEYCODE_P))
        assertEquals("2 conflicts", gesturesSummary(clash).conflict)
    }

    @Test
    fun `gestures ignore a conflict on a binding the swipe trigger leaves inactive`() {
        val clash = SettingsState(swipeUp = KeyEvent.KEYCODE_W, quickJump = KeyEvent.KEYCODE_W)
        assertEquals("1 conflict", gesturesSummary(withConflicts(clash)).conflict)
        assertNull(gesturesSummary(withConflicts(clash.copy(swipeTrigger = SwipeTrigger.MODIFIER))).conflict)
    }

    @Test
    fun `gestures count their own conflicts`() {
        val state = withConflicts(
            SettingsState(swipeUp = KeyEvent.KEYCODE_W, swipeDown = KeyEvent.KEYCODE_W)
        )
        assertEquals("2 conflicts", gesturesSummary(state).conflict)
        val oneSided = withConflicts(SettingsState(swipeUp = KeyEvent.KEYCODE_W, quickJump = KeyEvent.KEYCODE_W))
        assertEquals("1 conflict", gesturesSummary(oneSided).conflict)
    }

    @Test
    fun `gestures ignore conflicts between other actions`() {
        val state = withConflicts(SettingsState(quickJump = KeyEvent.KEYCODE_M, jumpToFirst = KeyEvent.KEYCODE_M))
        assertNull(gesturesSummary(state).conflict)
    }

    @Test
    fun `dpad needs Shizuku unless it is ready, whatever the switch says`() {
        for (shizuku in ShizukuState.entries - ShizukuState.READY) {
            for (on in listOf(true, false)) {
                val state = SettingsState(shizukuState = shizuku, dpadModeEnabled = on, dpadUp = KeyEvent.KEYCODE_I)
                assertEquals("Needs Shizuku", dpadSummary(state).state)
            }
        }
    }

    @Test
    fun `dpad says Off or On with the key count once Shizuku is ready`() {
        val off = SettingsState(shizukuState = ShizukuState.READY, dpadModeEnabled = false)
        assertEquals("Off", dpadSummary(off).state)
        val on = off.copy(dpadModeEnabled = true, dpadUp = KeyEvent.KEYCODE_I)
        assertEquals("On · 1 key", dpadSummary(on).state)
        val all = on.copy(
            dpadDown = KeyEvent.KEYCODE_K,
            dpadLeft = KeyEvent.KEYCODE_J,
            dpadRight = KeyEvent.KEYCODE_L,
            dpadSelect = KeyEvent.KEYCODE_SPACE
        )
        assertEquals("On · 5 keys", dpadSummary(all).state)
        assertEquals("On · 0 keys", dpadSummary(on.copy(dpadUp = null)).state)
    }

    @Test
    fun `dpad counts its own conflicts when the key rows are shown`() {
        val clash = SettingsState(dpadUp = KeyEvent.KEYCODE_I, dpadDown = KeyEvent.KEYCODE_I)
        for (shizuku in listOf(ShizukuState.READY, ShizukuState.CONNECTING)) {
            for (on in listOf(true, false)) {
                val state = withConflicts(clash.copy(shizukuState = shizuku, dpadModeEnabled = on))
                assertEquals("2 conflicts", dpadSummary(state).conflict)
            }
        }
        val one = withConflicts(
            SettingsState(shizukuState = ShizukuState.READY, dpadUp = KeyEvent.KEYCODE_I, quickJump = KeyEvent.KEYCODE_I)
        )
        assertEquals("1 conflict", dpadSummary(one).conflict)
    }

    @Test
    fun `dpad hides conflicts it can't show a way to fix`() {
        for (shizuku in listOf(ShizukuState.NEEDS_PERMISSION, ShizukuState.UNAVAILABLE)) {
            val state = withConflicts(clashingDpad(shizuku))
            assertNull(dpadSummary(state).conflict)
        }
    }

    @Test
    fun `dpad ignores gesture conflicts`() {
        val state = withConflicts(
            SettingsState(shizukuState = ShizukuState.READY, swipeUp = KeyEvent.KEYCODE_W, swipeDown = KeyEvent.KEYCODE_W)
        )
        assertNull(dpadSummary(state).conflict)
    }

    private fun clashingDpad(shizuku: ShizukuState) =
        SettingsState(shizukuState = shizuku, dpadUp = KeyEvent.KEYCODE_I, dpadDown = KeyEvent.KEYCODE_I)

    @Test
    fun `dpad first focus is the Shizuku row unless Shizuku is ready`() {
        for (shizuku in ShizukuState.entries - ShizukuState.READY) {
            for (on in listOf(true, false)) {
                assertEquals(FocusStop.SHIZUKU_STATUS, dpadFirstFocus(shizuku, on))
            }
        }
    }

    @Test
    fun `dpad first focus when ready is the Up key if remapping is on, else the switch`() {
        assertEquals(FocusStop.DPAD_UP, dpadFirstFocus(ShizukuState.READY, true))
        assertEquals(FocusStop.DPAD_MODE, dpadFirstFocus(ShizukuState.READY, false))
    }
}
