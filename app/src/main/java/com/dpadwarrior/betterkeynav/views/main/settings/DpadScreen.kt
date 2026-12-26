package com.dpadwarrior.betterkeynav.views.main.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/** The D-pad remapping sub-screen, opened from its row in [SettingsList]. */
@Composable
fun DpadScreen(
    state: SettingsState,
    onAction: (SettingsAction) -> Unit,
    onBack: () -> Unit
) {
    val stops = remember { FocusStops() }
    // Read once: the first focus shouldn't jump when Shizuku connects or the switch is flipped.
    val firstFocus = remember { dpadFirstFocus(state.shizukuState, state.dpadModeEnabled) }
    SubScreen(
        title = "D-pad remapping",
        state = state,
        stops = stops,
        firstFocus = firstFocus,
        fallbackFocus = FocusStop.DPAD_MODE,
        onAction = onAction,
        onBack = onBack
    ) { onEdit ->
        SettingsSection(title = null) {
            dpadRows(state = state, stops = stops, onAction = onAction, onEdit = onEdit, dimmed = !state.appEnabled)
        }
    }
}
