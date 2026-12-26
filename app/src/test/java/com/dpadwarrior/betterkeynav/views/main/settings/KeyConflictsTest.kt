package com.dpadwarrior.betterkeynav.views.main.settings

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.HoldKey
import com.dpadwarrior.betterkeynav.shizuku.ShizukuState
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

    @Test
    fun `pressing and holding a key are two keys`() {
        val pound = KeyEvent.KEYCODE_POUND
        val both = mapOf(KeyBindingTarget.GESTURE to pound, KeyBindingTarget.POINTER to HoldKey.of(pound))
        assertEquals(emptyMap<KeyBindingTarget, KeyBindingTarget>(), KeyConflicts.find(both))

        val twice = mapOf(KeyBindingTarget.QUICK_JUMP to HoldKey.of(pound), KeyBindingTarget.POINTER to HoldKey.of(pound))
        assertEquals(KeyBindingTarget.POINTER, KeyConflicts.find(twice)[KeyBindingTarget.QUICK_JUMP])
    }

    @Test
    fun `a hold clashes with keys that are held for their own job`() {
        val key = KeyEvent.KEYCODE_CALL
        for (target in KeyBindingTarget.entries.filter { !it.canBeHeld }) {
            assertEquals(
                listOf(target),
                KeyConflicts.ownersOf(HoldKey.of(key), mapOf(target to key), except = KeyBindingTarget.POINTER),
            )
            assertEquals(
                listOf(KeyBindingTarget.POINTER),
                KeyConflicts.ownersOf(key, mapOf(KeyBindingTarget.POINTER to HoldKey.of(key)), except = target),
            )
        }
    }

    @Test
    fun `binding a hold warns when nothing could give the press back to the app`() {
        val held = HoldKey.of(KeyEvent.KEYCODE_POUND)
        val state = SettingsState(shizukuState = ShizukuState.UNAVAILABLE)
        assertTrue(state.keyWarning(KeyBindingTarget.POINTER, held)!!.contains("Shizuku"))
        assertNull(state.copy(gestureKeyCode = KeyEvent.KEYCODE_POUND).keyWarning(KeyBindingTarget.POINTER, held))
        assertNull(state.copy(shizukuState = ShizukuState.READY).keyWarning(KeyBindingTarget.POINTER, held))
    }
}
