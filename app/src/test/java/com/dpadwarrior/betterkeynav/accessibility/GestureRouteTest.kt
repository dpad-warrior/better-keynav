package com.dpadwarrior.betterkeynav.accessibility

import com.dpadwarrior.betterkeynav.accessibility.GestureRoute.NORMAL
import com.dpadwarrior.betterkeynav.accessibility.GestureRoute.PAUSE_LOCK
import com.dpadwarrior.betterkeynav.accessibility.GestureRoute.SHIZUKU_INJECT
import org.junit.Assert.assertEquals
import org.junit.Test

class GestureRouteTest {

    @Test
    fun `without the lock a gesture is dispatched as usual, whatever the setting`() {
        for (setting in LockedGestureRoute.entries) {
            for (ready in listOf(true, false)) {
                assertEquals(NORMAL, GestureRoute.decide(locked = false, setting, ready))
            }
        }
    }

    @Test
    fun `locked, Pause lock pauses the lock even when Shizuku is ready`() {
        assertEquals(PAUSE_LOCK, GestureRoute.decide(true, LockedGestureRoute.PAUSE_LOCK, injectorReady = true))
        assertEquals(PAUSE_LOCK, GestureRoute.decide(true, LockedGestureRoute.PAUSE_LOCK, injectorReady = false))
    }

    @Test
    fun `locked, Shizuku injects when ready and falls back to pausing when not`() {
        assertEquals(SHIZUKU_INJECT, GestureRoute.decide(true, LockedGestureRoute.SHIZUKU, injectorReady = true))
        assertEquals(PAUSE_LOCK, GestureRoute.decide(true, LockedGestureRoute.SHIZUKU, injectorReady = false))
    }

    @Test
    fun `the choice flips between its two values`() {
        assertEquals(LockedGestureRoute.SHIZUKU, LockedGestureRoute.PAUSE_LOCK.other)
        assertEquals(LockedGestureRoute.PAUSE_LOCK, LockedGestureRoute.SHIZUKU.other)
    }
}
