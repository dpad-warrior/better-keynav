package com.dpadwarrior.betterkeynav.views.main.settings

import android.view.KeyEvent
import org.junit.Assert.assertEquals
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
    fun `the gesture key clashes with touch lock, which is held too`() {
        val bindings = mapOf(
            KeyBindingTarget.GESTURE to android.view.KeyEvent.KEYCODE_CALL,
            KeyBindingTarget.TOUCH_LOCK to android.view.KeyEvent.KEYCODE_CALL,
            KeyBindingTarget.QUICK_JUMP to android.view.KeyEvent.KEYCODE_POUND,
        )

        assertEquals(
            listOf(KeyBindingTarget.TOUCH_LOCK),
            KeyConflicts.ownersOf(android.view.KeyEvent.KEYCODE_CALL, bindings, except = KeyBindingTarget.GESTURE),
        )
        assertEquals(
            listOf(KeyBindingTarget.GESTURE),
            KeyConflicts.ownersOf(android.view.KeyEvent.KEYCODE_CALL, bindings, except = KeyBindingTarget.TOUCH_LOCK),
        )
    }
}
