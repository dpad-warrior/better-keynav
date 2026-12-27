package com.dpadwarrior.betterkeynav.views.main.settings

import com.dpadwarrior.betterkeynav.shizuku.ShizukuState

/**
 * What a section's row on the main screen shows: [state] at the trailing edge, and [conflict]
 * (null when none) as a warning under the description, so a clash inside the sub-screen stays
 * visible from the top level.
 */
data class SectionSummary(val state: String, val conflict: String?)

internal val GESTURE_TARGETS = listOf(
    KeyBindingTarget.SWIPE_MODE,
    KeyBindingTarget.SWIPE_MODIFIER,
    KeyBindingTarget.TAP,
    KeyBindingTarget.SWIPE_UP,
    KeyBindingTarget.SWIPE_DOWN,
    KeyBindingTarget.SWIPE_LEFT,
    KeyBindingTarget.SWIPE_RIGHT,
    KeyBindingTarget.PINCH_OUT,
    KeyBindingTarget.PINCH_IN,
    KeyBindingTarget.ROTATE_CW,
    KeyBindingTarget.ROTATE_CCW
)

private val DPAD_TARGETS = listOf(
    KeyBindingTarget.DPAD_UP,
    KeyBindingTarget.DPAD_DOWN,
    KeyBindingTarget.DPAD_LEFT,
    KeyBindingTarget.DPAD_RIGHT,
    KeyBindingTarget.DPAD_SELECT
)

fun gesturesSummary(state: SettingsState): SectionSummary {
    val active = state.activeKeyBindings
    val bound = GESTURE_TARGETS.count { active[it] != null }
    return SectionSummary(
        state = if (bound == 0) "Not set" else "${keyCount(bound)} · ${state.swipeMode.label}",
        conflict = conflictText(state.conflicts.keys.count { it in GESTURE_TARGETS })
    )
}

/**
 * Shizuku not being ready wins over the remapping switch: remapping can't run, whatever the
 * switch says. The key rows are only shown with Shizuku connecting or ready, so only then can a
 * conflict be seen and fixed in the sub-screen.
 */
fun dpadSummary(state: SettingsState): SectionSummary {
    val keysShown = state.shizukuState == ShizukuState.READY || state.shizukuState == ShizukuState.CONNECTING
    val bound = DPAD_TARGETS.count { state.keyCodeFor(it) != null }
    return SectionSummary(
        state = when {
            state.shizukuState != ShizukuState.READY -> "Needs Shizuku"
            state.dpadModeEnabled -> "On · ${keyCount(bound)}"
            else -> "Off"
        },
        conflict = if (keysShown) conflictText(state.conflicts.keys.count { it in DPAD_TARGETS }) else null
    )
}

/**
 * Where focus starts in the D-pad sub-screen: the Shizuku setup row while Shizuku isn't ready,
 * else the first key row when remapping is on. Never the switch while it's on, where one stray
 * Select would turn remapping off.
 */
fun dpadFirstFocus(shizukuState: ShizukuState, dpadModeEnabled: Boolean): FocusStop = when {
    shizukuState != ShizukuState.READY -> FocusStop.SHIZUKU_STATUS
    dpadModeEnabled -> FocusStop.DPAD_UP
    else -> FocusStop.DPAD_MODE
}

private fun keyCount(count: Int) = "$count key${if (count == 1) "" else "s"}"

private fun conflictText(count: Int): String? = when (count) {
    0 -> null
    1 -> "1 conflict"
    else -> "$count conflicts"
}
