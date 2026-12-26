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
}
