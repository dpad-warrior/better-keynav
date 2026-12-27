package com.dpadwarrior.betterkeynav.views.main.settings

import com.dpadwarrior.betterkeynav.accessibility.LockedGestureRoute
import com.dpadwarrior.betterkeynav.shizuku.ShizukuState

/** What the "Gesture keys while locked" row shows, from the settings and Shizuku's state. */
data class LockedGestureRowState(
    val description: String,
    /** Under the description, in the error color: the choice can't do what it says right now. */
    val warning: String? = null,
    val enabled: Boolean = true,
    /** Whether the "Grant Shizuku access" row shows under this one. */
    val showGrant: Boolean = false
)

private const val KEEP_LOCK_DESCRIPTION = "Needs Shizuku. The lock keeps blocking touches during gestures"

/**
 * Without a gesture key bound the row is disabled (it keeps showing the stored choice). Keep lock
 * can be chosen while Shizuku isn't ready: gestures pause the lock until it is, and the warning
 * says so. Only a missing permission gets the grant row.
 */
fun lockedGestureRowState(state: SettingsState): LockedGestureRowState = when {
    GESTURE_TARGETS.none { state.activeKeyBindings[it] != null } ->
        LockedGestureRowState("Set a gesture key first", enabled = false)
    state.lockedGestureRoute == LockedGestureRoute.PAUSE_LOCK ->
        LockedGestureRowState("The lock lifts for each gesture, which always runs in Quick form. A finger can get through then")
    else -> when (state.shizukuState) {
        ShizukuState.READY -> LockedGestureRowState(KEEP_LOCK_DESCRIPTION)
        ShizukuState.CONNECTING -> LockedGestureRowState(
            KEEP_LOCK_DESCRIPTION,
            warning = "Shizuku is starting. Gestures pause the lock until it's ready"
        )
        ShizukuState.NEEDS_PERMISSION -> LockedGestureRowState(
            KEEP_LOCK_DESCRIPTION,
            warning = "Shizuku needs access. Gestures pause the lock until then",
            showGrant = true
        )
        else -> LockedGestureRowState(
            KEEP_LOCK_DESCRIPTION,
            warning = "Install and start Shizuku to keep the lock. Until then gestures pause it"
        )
    }
}
