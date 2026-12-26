package com.dpadwarrior.betterkeynav.views.main.settings

import androidx.compose.runtime.Composable
import com.dpadwarrior.betterkeynav.shizuku.ShizukuState

/**
 * Whether [stop] is on its page right now. Remapping injects key events through Shizuku, so the
 * per-key rows only show once Shizuku is usable; until then a single status row says what's missing.
 */
fun SettingsState.shows(stop: FocusStop): Boolean = when (stop) {
    // Normally only visible for a moment while connecting. If it sticks, the key service isn't
    // starting and remapped keys do nothing - say so instead of leaving the user guessing.
    FocusStop.SHIZUKU_STATUS -> shizukuState != ShizukuState.READY
    FocusStop.DPAD_UP, FocusStop.DPAD_DOWN, FocusStop.DPAD_LEFT, FocusStop.DPAD_RIGHT, FocusStop.DPAD_SELECT ->
        shizukuState == ShizukuState.READY || shizukuState == ShizukuState.CONNECTING
    else -> true
}

@Composable
fun DpadModeRow(state: SettingsState, stops: FocusStops, onAction: (SettingsAction) -> Unit, dimmed: Boolean) {
    SettingRow(
        stop = FocusStop.DPAD_MODE,
        stops = stops,
        title = "Remap keys to D-pad",
        description = when (state.shizukuState) {
            ShizukuState.READY -> "Turns the keys below into D-pad keys. Off keeps them saved"
            ShizukuState.CONNECTING -> "Available once the Shizuku key service below is running"
            ShizukuState.NEEDS_PERMISSION -> "Unavailable until you grant Shizuku access below"
            ShizukuState.UNAVAILABLE -> "Unavailable until Shizuku is installed and running"
        },
        checked = state.dpadModeEnabled,
        onClick = { onAction(SettingsAction.SetDpadMode(!state.dpadModeEnabled)) },
        dimmed = dimmed,
        // The switch does nothing until Shizuku is ready.
        enabled = state.shizukuState == ShizukuState.READY
    )
}

@Composable
fun ShizukuStatusRow(state: SettingsState, stops: FocusStops, onAction: (SettingsAction) -> Unit, dimmed: Boolean) {
    val (title, description) = when (state.shizukuState) {
        ShizukuState.CONNECTING, ShizukuState.READY ->
            "Starting Shizuku key service…" to
                "Remapped keys do nothing until it runs. If this stays, restart Shizuku"
        ShizukuState.NEEDS_PERMISSION ->
            "Requires Shizuku" to "Press to grant DumbKeyNav access to Shizuku, for D-pad remapping"
        ShizukuState.UNAVAILABLE ->
            "Requires Shizuku" to
                "Install and start it, with wireless debugging or root"
    }
    SettingRow(
        stop = FocusStop.SHIZUKU_STATUS,
        stops = stops,
        title = title,
        description = description,
        onClick = {
            if (state.shizukuState == ShizukuState.NEEDS_PERMISSION) onAction(SettingsAction.RequestShizukuPermission)
        },
        dimmed = dimmed
    )
}

@Composable
fun DpadKeyRow(
    target: KeyBindingTarget,
    direction: String,
    state: SettingsState,
    stops: FocusStops,
    onEdit: (KeyBindingTarget) -> Unit,
    dimmed: Boolean
) {
    KeyBindingRow(
        target = target,
        state = state,
        stops = stops,
        title = "D-pad $direction",
        onEdit = onEdit,
        dimmed = dimmed || !state.dpadModeEnabled
    )
}
