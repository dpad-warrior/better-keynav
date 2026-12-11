package com.dpadwarrior.betterkeynav.views.main.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.dpadwarrior.betterkeynav.shizuku.ShizukuState

/**
 * Adds the D-pad remapping rows to a section. Remapping injects key events through Shizuku, so
 * the per-key rows only show once Shizuku is usable; until then a single status row says what's
 * missing.
 */
fun SectionScope.dpadRows(
    state: SettingsState,
    stops: FocusStops,
    onAction: (SettingsAction) -> Unit,
    onEdit: (KeyBindingTarget) -> Unit,
    dimmed: Boolean
) {
    // Remapping injects keys through Shizuku, so the switch does nothing until it's ready.
    val shizukuReady = state.shizukuState == ShizukuState.READY
    row {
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
            enabled = shizukuReady
        )
    }
    when (state.shizukuState) {
        ShizukuState.CONNECTING -> {
            // Normally only visible for a moment. If it sticks, the key service isn't starting
            // and remapped keys do nothing - say so instead of leaving the user guessing.
            row {
                SettingRow(
                    stop = FocusStop.SHIZUKU_STATUS,
                    stops = stops,
                    title = "Starting Shizuku key service…",
                    description = "Remapped keys do nothing until it runs. If this stays, restart Shizuku",
                    onClick = {},
                    dimmed = dimmed
                )
            }
            dpadKeyRows(state, stops, onEdit, dimmed || !state.dpadModeEnabled)
        }
        ShizukuState.READY -> dpadKeyRows(state, stops, onEdit, dimmed || !state.dpadModeEnabled)
        ShizukuState.NEEDS_PERMISSION -> row {
            SettingRow(
                stop = FocusStop.SHIZUKU_STATUS,
                stops = stops,
                title = "Requires Shizuku",
                description = "Grant BetterKeyNav access to Shizuku to enable D-pad remapping",
                onClick = { onAction(SettingsAction.RequestShizukuPermission) },
                dimmed = dimmed
            ) {
                Text("Grant", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
        ShizukuState.UNAVAILABLE -> row {
            SettingRow(
                stop = FocusStop.SHIZUKU_STATUS,
                stops = stops,
                title = "Requires Shizuku",
                description = "Install and start Shizuku (via wireless debugging or root) to enable " +
                    "D-pad remapping",
                onClick = {},
                dimmed = dimmed
            )
        }
    }
}

private fun SectionScope.dpadKeyRows(
    state: SettingsState,
    stops: FocusStops,
    onEdit: (KeyBindingTarget) -> Unit,
    dimmed: Boolean
) {
    DPAD_ROWS.forEach { (target, direction) ->
        row {
            KeyBindingRow(
                target = target,
                state = state,
                stops = stops,
                title = "D-pad $direction",
                description = "Acts as D-pad $direction, except while typing",
                onEdit = onEdit,
                dimmed = dimmed
            )
        }
    }
}

private val DPAD_ROWS = listOf(
    KeyBindingTarget.DPAD_UP to "Up",
    KeyBindingTarget.DPAD_DOWN to "Down",
    KeyBindingTarget.DPAD_LEFT to "Left",
    KeyBindingTarget.DPAD_RIGHT to "Right",
    KeyBindingTarget.DPAD_SELECT to "Select"
)
