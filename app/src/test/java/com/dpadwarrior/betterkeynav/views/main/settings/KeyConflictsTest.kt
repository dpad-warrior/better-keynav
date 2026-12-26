package com.dpadwarrior.betterkeynav.views.main.settings

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.SwipeTrigger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyConflictsTest {

    @Test
    fun `no conflicts when every key is distinct or unbound`() {
        val bindings = mapOf(
            KeyBindingTarget.QUICK_JUMP to KeyEvent.KEYCODE_M,
            KeyBindingTarget.TOUCH_LOCK to KeyEvent.KEYCODE_L,
            KeyBindingTarget.JUMP_TO_FIRST to null,
            KeyBindingTarget.JUMP_TO_LAST to null
        )
        assertEquals(emptyMap<KeyBindingTarget, KeyBindingTarget>(), KeyConflicts.find(bindings))
    }

    @Test
    fun `two actions on one key point at each other`() {
        val bindings = mapOf(
            KeyBindingTarget.QUICK_JUMP to KeyEvent.KEYCODE_M,
            KeyBindingTarget.JUMP_TO_FIRST to KeyEvent.KEYCODE_M
        )
        assertEquals(
            mapOf(
                KeyBindingTarget.QUICK_JUMP to KeyBindingTarget.JUMP_TO_FIRST,
                KeyBindingTarget.JUMP_TO_FIRST to KeyBindingTarget.QUICK_JUMP
            ),
            KeyConflicts.find(bindings)
        )
    }

    @Test
    fun `touch lock may share a key with another action`() {
        val bindings = mapOf(
            KeyBindingTarget.QUICK_JUMP to KeyEvent.KEYCODE_M,
            KeyBindingTarget.TOUCH_LOCK to KeyEvent.KEYCODE_M
        )
        assertEquals(emptyMap<KeyBindingTarget, KeyBindingTarget>(), KeyConflicts.find(bindings))
        assertEquals(
            emptyList<KeyBindingTarget>(),
            KeyConflicts.ownersOf(KeyEvent.KEYCODE_M, bindings, except = KeyBindingTarget.QUICK_JUMP)
        )
        assertEquals(
            emptyList<KeyBindingTarget>(),
            KeyConflicts.ownersOf(KeyEvent.KEYCODE_M, bindings, except = KeyBindingTarget.TOUCH_LOCK)
        )
    }

    @Test
    fun `switch swipe mode may share a key with the click modifier or Quick Jump`() {
        for (other in listOf(KeyBindingTarget.CLICK_MODIFIER, KeyBindingTarget.QUICK_JUMP)) {
            val bindings = mapOf(
                KeyBindingTarget.SWIPE_MODE to KeyEvent.KEYCODE_M,
                other to KeyEvent.KEYCODE_M
            )
            assertEquals(emptyMap<KeyBindingTarget, KeyBindingTarget>(), KeyConflicts.find(bindings))
            assertEquals(
                emptyList<KeyBindingTarget>(),
                KeyConflicts.ownersOf(KeyEvent.KEYCODE_M, bindings, except = other)
            )
            assertEquals(
                emptyList<KeyBindingTarget>(),
                KeyConflicts.ownersOf(KeyEvent.KEYCODE_M, bindings, except = KeyBindingTarget.SWIPE_MODE)
            )
        }
    }

    @Test
    fun `switch swipe mode and touch lock clash with each other`() {
        val bindings = mapOf(
            KeyBindingTarget.SWIPE_MODE to KeyEvent.KEYCODE_M,
            KeyBindingTarget.TOUCH_LOCK to KeyEvent.KEYCODE_M
        )
        assertEquals(
            mapOf(
                KeyBindingTarget.TOUCH_LOCK to KeyBindingTarget.SWIPE_MODE,
                KeyBindingTarget.SWIPE_MODE to KeyBindingTarget.TOUCH_LOCK
            ),
            KeyConflicts.find(bindings)
        )
        assertEquals(
            listOf(KeyBindingTarget.TOUCH_LOCK),
            KeyConflicts.ownersOf(KeyEvent.KEYCODE_M, bindings, except = KeyBindingTarget.SWIPE_MODE)
        )
        assertEquals(
            listOf(KeyBindingTarget.SWIPE_MODE),
            KeyConflicts.ownersOf(KeyEvent.KEYCODE_M, bindings, except = KeyBindingTarget.TOUCH_LOCK)
        )
    }

    @Test
    fun `touch lock on a shared key doesn't hide a clash between two other actions`() {
        val bindings = mapOf(
            KeyBindingTarget.QUICK_JUMP to KeyEvent.KEYCODE_M,
            KeyBindingTarget.TOUCH_LOCK to KeyEvent.KEYCODE_M,
            KeyBindingTarget.OPEN_NOTIFICATIONS to KeyEvent.KEYCODE_M
        )
        assertEquals(
            mapOf(
                KeyBindingTarget.QUICK_JUMP to KeyBindingTarget.OPEN_NOTIFICATIONS,
                KeyBindingTarget.OPEN_NOTIFICATIONS to KeyBindingTarget.QUICK_JUMP
            ),
            KeyConflicts.find(bindings)
        )
    }

    @Test
    fun `a swipe key clashes with another binding on the same key`() {
        val bindings = mapOf(
            KeyBindingTarget.SWIPE_UP to KeyEvent.KEYCODE_W,
            KeyBindingTarget.JUMP_TO_FIRST to KeyEvent.KEYCODE_W,
            KeyBindingTarget.SWIPE_DOWN to KeyEvent.KEYCODE_S
        )
        assertEquals(
            mapOf(
                KeyBindingTarget.JUMP_TO_FIRST to KeyBindingTarget.SWIPE_UP,
                KeyBindingTarget.SWIPE_UP to KeyBindingTarget.JUMP_TO_FIRST
            ),
            KeyConflicts.find(bindings)
        )
    }

    @Test
    fun `three actions on one key each point at the first other one`() {
        val bindings = mapOf(
            KeyBindingTarget.QUICK_JUMP to KeyEvent.KEYCODE_SPACE,
            KeyBindingTarget.DPAD_SELECT to KeyEvent.KEYCODE_SPACE,
            KeyBindingTarget.OPEN_NOTIFICATIONS to KeyEvent.KEYCODE_SPACE
        )
        val conflicts = KeyConflicts.find(bindings)
        assertEquals(KeyBindingTarget.DPAD_SELECT, conflicts[KeyBindingTarget.QUICK_JUMP])
        assertEquals(KeyBindingTarget.QUICK_JUMP, conflicts[KeyBindingTarget.DPAD_SELECT])
        assertEquals(KeyBindingTarget.QUICK_JUMP, conflicts[KeyBindingTarget.OPEN_NOTIFICATIONS])
    }

    @Test
    fun `the clear modifier conflicts with a key bound elsewhere`() {
        val bindings = mapOf(
            KeyBindingTarget.CLEAR_MODIFIER to KeyEvent.KEYCODE_SHIFT_LEFT,
            KeyBindingTarget.QUICK_JUMP to KeyEvent.KEYCODE_SHIFT_LEFT,
            KeyBindingTarget.DISMISS_HEADS_UP to KeyEvent.KEYCODE_H
        )
        assertEquals(
            mapOf(
                KeyBindingTarget.QUICK_JUMP to KeyBindingTarget.CLEAR_MODIFIER,
                KeyBindingTarget.CLEAR_MODIFIER to KeyBindingTarget.QUICK_JUMP
            ),
            KeyConflicts.find(bindings)
        )
    }

    @Test
    fun `the click modifier and the clear modifier may share a key`() {
        val bindings = mapOf(
            KeyBindingTarget.CLICK_MODIFIER to KeyEvent.KEYCODE_SHIFT_LEFT,
            KeyBindingTarget.CLEAR_MODIFIER to KeyEvent.KEYCODE_SHIFT_LEFT
        )
        assertEquals(emptyMap<KeyBindingTarget, KeyBindingTarget>(), KeyConflicts.find(bindings))
        assertEquals(
            emptyList<KeyBindingTarget>(),
            KeyConflicts.ownersOf(KeyEvent.KEYCODE_SHIFT_LEFT, bindings, except = KeyBindingTarget.CLEAR_MODIFIER)
        )
    }

    @Test
    fun `the heads-up key conflicts with the clear modifier`() {
        val bindings = mapOf(
            KeyBindingTarget.DISMISS_HEADS_UP to KeyEvent.KEYCODE_H,
            KeyBindingTarget.CLEAR_MODIFIER to KeyEvent.KEYCODE_H
        )
        assertEquals(
            listOf(KeyBindingTarget.CLEAR_MODIFIER),
            KeyConflicts.ownersOf(KeyEvent.KEYCODE_H, bindings, except = KeyBindingTarget.DISMISS_HEADS_UP)
        )
    }

    @Test
    fun `ownersOf skips the action being bound`() {
        val bindings = mapOf(
            KeyBindingTarget.QUICK_JUMP to KeyEvent.KEYCODE_M,
            KeyBindingTarget.DPAD_DOWN to KeyEvent.KEYCODE_M
        )
        assertEquals(
            listOf(KeyBindingTarget.DPAD_DOWN),
            KeyConflicts.ownersOf(KeyEvent.KEYCODE_M, bindings, except = KeyBindingTarget.QUICK_JUMP)
        )
        assertEquals(
            emptyList<KeyBindingTarget>(),
            KeyConflicts.ownersOf(KeyEvent.KEYCODE_Q, bindings, except = KeyBindingTarget.QUICK_JUMP)
        )
    }

    @Test
    fun `settings state exposes every binding to the check`() {
        val state = SettingsState(quickJump = KeyEvent.KEYCODE_M, dpadDown = KeyEvent.KEYCODE_M)
        assertEquals(KeyBindingTarget.entries.toSet(), state.keyBindings.keys)
        assertEquals(KeyBindingTarget.DPAD_DOWN, KeyConflicts.find(state.keyBindings)[KeyBindingTarget.QUICK_JUMP])
    }

    @Test
    fun `the click and swipe modifiers may share a key`() {
        val bindings = mapOf(
            KeyBindingTarget.CLICK_MODIFIER to KeyEvent.KEYCODE_SHIFT_LEFT,
            KeyBindingTarget.SWIPE_MODIFIER to KeyEvent.KEYCODE_SHIFT_LEFT
        )
        assertEquals(emptyMap<KeyBindingTarget, KeyBindingTarget>(), KeyConflicts.find(bindings))
        assertEquals(
            emptyList<KeyBindingTarget>(),
            KeyConflicts.ownersOf(KeyEvent.KEYCODE_SHIFT_LEFT, bindings, except = KeyBindingTarget.CLICK_MODIFIER)
        )
        assertEquals(
            emptyList<KeyBindingTarget>(),
            KeyConflicts.ownersOf(KeyEvent.KEYCODE_SHIFT_LEFT, bindings, except = KeyBindingTarget.SWIPE_MODIFIER)
        )
    }

    @Test
    fun `either modifier still clashes with any other binding on its key`() {
        for (modifier in listOf(KeyBindingTarget.CLICK_MODIFIER, KeyBindingTarget.SWIPE_MODIFIER)) {
            val bindings = mapOf(
                KeyBindingTarget.CLICK_MODIFIER to KeyEvent.KEYCODE_SHIFT_LEFT,
                KeyBindingTarget.SWIPE_MODIFIER to KeyEvent.KEYCODE_SHIFT_LEFT,
                KeyBindingTarget.TAP to KeyEvent.KEYCODE_SHIFT_LEFT
            )
            assertEquals(
                listOf(KeyBindingTarget.TAP),
                KeyConflicts.ownersOf(KeyEvent.KEYCODE_SHIFT_LEFT, bindings, except = modifier)
            )
            assertEquals(
                listOf(KeyBindingTarget.CLICK_MODIFIER, KeyBindingTarget.SWIPE_MODIFIER),
                KeyConflicts.ownersOf(KeyEvent.KEYCODE_SHIFT_LEFT, bindings, except = KeyBindingTarget.TAP)
            )
        }
    }

    @Test
    fun `the swipe keys are inactive under Modifier and clash with nothing`() {
        val state = SettingsState(
            swipeUp = KeyEvent.KEYCODE_W,
            quickJump = KeyEvent.KEYCODE_W,
            swipeTrigger = SwipeTrigger.MODIFIER
        )
        // Still saved, and still shown.
        assertEquals(KeyEvent.KEYCODE_W, state.keyCodeFor(KeyBindingTarget.SWIPE_UP))
        assertEquals(emptyMap<KeyBindingTarget, KeyBindingTarget>(), KeyConflicts.find(state.activeKeyBindings))
        assertEquals(
            emptyList<KeyBindingTarget>(),
            KeyConflicts.ownersOf(KeyEvent.KEYCODE_W, state.activeKeyBindings, except = KeyBindingTarget.QUICK_JUMP)
        )
        assertEquals(KeyBindingTarget.SWIPE_UP, KeyConflicts.find(state.copy(swipeTrigger = SwipeTrigger.DEDICATED).activeKeyBindings)[KeyBindingTarget.QUICK_JUMP])
    }

    @Test
    fun `the swipe modifier is inactive under Dedicated and clashes with nothing`() {
        val state = SettingsState(
            swipeModifierKey = KeyEvent.KEYCODE_Z,
            tap = KeyEvent.KEYCODE_Z,
            swipeTrigger = SwipeTrigger.DEDICATED
        )
        assertEquals(KeyEvent.KEYCODE_Z, state.keyCodeFor(KeyBindingTarget.SWIPE_MODIFIER))
        assertEquals(emptyMap<KeyBindingTarget, KeyBindingTarget>(), KeyConflicts.find(state.activeKeyBindings))
        assertEquals(
            emptyList<KeyBindingTarget>(),
            KeyConflicts.ownersOf(KeyEvent.KEYCODE_Z, state.activeKeyBindings, except = KeyBindingTarget.TAP)
        )
        assertEquals(
            KeyBindingTarget.SWIPE_MODIFIER,
            KeyConflicts.find(state.copy(swipeTrigger = SwipeTrigger.MODIFIER).activeKeyBindings)[KeyBindingTarget.TAP]
        )
    }

    @Test
    fun `Tap and Switch gesture mode stay active under both triggers`() {
        for (trigger in SwipeTrigger.entries) {
            val state = SettingsState(tap = KeyEvent.KEYCODE_T, quickJump = KeyEvent.KEYCODE_T, swipeTrigger = trigger)
            assertEquals(trigger.name, KeyBindingTarget.QUICK_JUMP, KeyConflicts.find(state.activeKeyBindings)[KeyBindingTarget.TAP])
        }
    }

    @Test
    fun `pinch and rotate stay active under both triggers`() {
        for (trigger in SwipeTrigger.entries) {
            val state = SettingsState(
                pinchOut = KeyEvent.KEYCODE_P,
                rotateCcw = KeyEvent.KEYCODE_P,
                tap = KeyEvent.KEYCODE_R,
                rotateCw = KeyEvent.KEYCODE_R,
                swipeTrigger = trigger
            )
            val conflicts = KeyConflicts.find(state.activeKeyBindings)
            assertEquals(trigger.name, KeyBindingTarget.ROTATE_CCW, conflicts[KeyBindingTarget.PINCH_OUT])
            assertEquals(trigger.name, KeyBindingTarget.PINCH_OUT, conflicts[KeyBindingTarget.ROTATE_CCW])
            assertEquals(trigger.name, KeyBindingTarget.ROTATE_CW, conflicts[KeyBindingTarget.TAP])
        }
    }

    @Test
    fun `binding a key also takes it from a hidden swipe key`() {
        val state = SettingsState(swipeUp = KeyEvent.KEYCODE_W, swipeTrigger = SwipeTrigger.MODIFIER)
        assertEquals(
            listOf(KeyBindingTarget.SWIPE_UP),
            state.keyOwners(KeyBindingTarget.JUMP_TO_FIRST, KeyEvent.KEYCODE_W)
        )
        val warning = state.keyWarning(KeyBindingTarget.JUMP_TO_FIRST, KeyEvent.KEYCODE_W)!!
        assertTrue(warning, warning.contains(KeyBindingTarget.SWIPE_UP.label) && warning.contains("hidden"))
        // The displayed conflicts still ignore it.
        assertEquals(emptyMap<KeyBindingTarget, KeyBindingTarget>(), KeyConflicts.find(state.activeKeyBindings))
    }

    @Test
    fun `binding a key also takes it from a hidden swipe modifier`() {
        val state = SettingsState(swipeModifierKey = KeyEvent.KEYCODE_Z, swipeTrigger = SwipeTrigger.DEDICATED)
        assertEquals(listOf(KeyBindingTarget.SWIPE_MODIFIER), state.keyOwners(KeyBindingTarget.TAP, KeyEvent.KEYCODE_Z))
        val warning = state.keyWarning(KeyBindingTarget.TAP, KeyEvent.KEYCODE_Z)!!
        assertTrue(warning, warning.contains(KeyBindingTarget.SWIPE_MODIFIER.label) && warning.contains("hidden"))
    }

    @Test
    fun `an active owner is warned about without the hidden note`() {
        val state = SettingsState(quickJump = KeyEvent.KEYCODE_M, swipeTrigger = SwipeTrigger.MODIFIER)
        assertEquals(
            "Already used by ${KeyBindingTarget.QUICK_JUMP.label}. Set will remove it there.",
            state.keyWarning(KeyBindingTarget.JUMP_TO_FIRST, KeyEvent.KEYCODE_M)
        )
        assertNull(state.keyWarning(KeyBindingTarget.JUMP_TO_FIRST, KeyEvent.KEYCODE_N))
    }

    @Test
    fun `hidden owners keep the modifier sharing and long-press exceptions`() {
        val modifiers = SettingsState(clickModifierKeyCode = KeyEvent.KEYCODE_Z, swipeModifierKey = KeyEvent.KEYCODE_Z, swipeTrigger = SwipeTrigger.DEDICATED)
        assertEquals(emptyList<KeyBindingTarget>(), modifiers.keyOwners(KeyBindingTarget.CLICK_MODIFIER, KeyEvent.KEYCODE_Z))
        val longPress = SettingsState(swipeUp = KeyEvent.KEYCODE_W, swipeTrigger = SwipeTrigger.MODIFIER)
        assertEquals(emptyList<KeyBindingTarget>(), longPress.keyOwners(KeyBindingTarget.TOUCH_LOCK, KeyEvent.KEYCODE_W))
        assertNull(longPress.keyWarning(KeyBindingTarget.SWIPE_MODE, KeyEvent.KEYCODE_W))
    }
}
