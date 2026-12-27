package com.dpadwarrior.betterkeynav.views.main.settings

import com.dpadwarrior.betterkeynav.accessibility.LockedGestureRoute
import com.dpadwarrior.betterkeynav.shizuku.ShizukuState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LockedGestureRowTest {

    private val withKey = SettingsState(tap = 1)

    @Test
    fun `with no gesture key the row is disabled and says why, whatever is stored`() {
        for (route in LockedGestureRoute.entries) {
            val row = lockedGestureRowState(SettingsState(lockedGestureRoute = route))

            assertEquals("Set a gesture key first", row.description)
            assertTrue(!row.enabled)
            assertNull(row.warning)
        }
    }

    @Test
    fun `a binding the swipe trigger leaves inactive doesn't count as a gesture key`() {
        val state = SettingsState(swipeModifierKey = 1)

        assertTrue(!lockedGestureRowState(state).enabled)
    }

    @Test
    fun `Pause lock says the lock lifts, with no warning even without Shizuku`() {
        for (shizuku in ShizukuState.entries) {
            val row = lockedGestureRowState(withKey.copy(lockedGestureRoute = LockedGestureRoute.PAUSE_LOCK, shizukuState = shizuku))

            assertEquals("The lock lifts for each gesture, which always runs in Quick form. A finger can get through then", row.description)
            assertTrue(row.enabled)
            assertNull(row.warning)
        }
    }

    private fun keepLock(shizuku: ShizukuState) =
        lockedGestureRowState(withKey.copy(lockedGestureRoute = LockedGestureRoute.SHIZUKU, shizukuState = shizuku))

    @Test
    fun `Keep lock says Shizuku is needed and the lock keeps blocking`() {
        for (shizuku in ShizukuState.entries) {
            val row = keepLock(shizuku)

            assertEquals("Needs Shizuku. The lock keeps blocking touches during gestures", row.description)
            assertTrue(row.enabled)
        }
    }

    @Test
    fun `Keep lock warns by Shizuku state, and not when it is ready`() {
        assertNull(keepLock(ShizukuState.READY).warning)
        assertEquals("Shizuku is starting. Gestures pause the lock until it's ready", keepLock(ShizukuState.CONNECTING).warning)
        assertEquals("Shizuku needs access. Gestures pause the lock until then", keepLock(ShizukuState.NEEDS_PERMISSION).warning)
        assertEquals(
            "Install and start Shizuku to keep the lock. Until then gestures pause it",
            keepLock(ShizukuState.UNAVAILABLE).warning
        )
    }

    @Test
    fun `the grant row shows only for Keep lock while Shizuku needs permission`() {
        for (shizuku in ShizukuState.entries) {
            assertEquals(shizuku == ShizukuState.NEEDS_PERMISSION, keepLock(shizuku).showGrant)
            val pause = withKey.copy(lockedGestureRoute = LockedGestureRoute.PAUSE_LOCK, shizukuState = shizuku)
            assertTrue(!lockedGestureRowState(pause).showGrant)
        }
    }

    @Test
    fun `the grant row is hidden while the choice row is disabled`() {
        val state = SettingsState(lockedGestureRoute = LockedGestureRoute.SHIZUKU, shizukuState = ShizukuState.NEEDS_PERMISSION)

        assertTrue(!lockedGestureRowState(state).showGrant)
    }
}
