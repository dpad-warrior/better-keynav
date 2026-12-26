package com.dpadwarrior.betterkeynav.views.main.settings

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.dpadwarrior.betterkeynav.accessibility.SwipeTrigger

/**
 * The Gestures sub-screen, opened from its row in [SettingsList]. An untitled group holds the gesture mode
 * rows, then Swiping, Two-finger gestures and Tap groups follow. Each row is one focus stop.
 */
@Composable
fun GesturesScreen(
    state: SettingsState,
    onAction: (SettingsAction) -> Unit,
    onBack: () -> Unit
) {
    val stops = remember { FocusStops() }
    SubScreen(
        title = "Gestures",
        state = state,
        stops = stops,
        firstFocus = FocusStop.SWIPE_MODE,
        onAction = onAction,
        onBack = onBack
    ) { onEdit ->
        val dimmed = !state.appEnabled
        SettingsSection(title = null) {
            modeRows(state = state, stops = stops, onAction = onAction, onEdit = onEdit, dimmed = dimmed)
        }
        SettingsSection(title = "Swiping") {
            swipeRows(state = state, stops = stops, onAction = onAction, onEdit = onEdit, dimmed = dimmed)
        }
        SettingsSection(title = "Two-finger gestures") {
            PINCH_ROTATE_ROWS.forEach { (target, title, description) ->
                row {
                    KeyBindingRow(
                        target = target,
                        state = state,
                        stops = stops,
                        title = title,
                        description = description,
                        onEdit = onEdit,
                        dimmed = dimmed
                    )
                }
            }
        }
        SettingsSection(title = "Tap") {
            row {
                KeyBindingRow(
                    target = KeyBindingTarget.TAP,
                    state = state,
                    stops = stops,
                    title = "Tap",
                    description = "Taps the focused item; hold for a long press",
                    onEdit = onEdit,
                    dimmed = dimmed
                )
            }
        }
    }
}

/** Adds the Gesture mode row and the key that switches it. */
private fun SectionScope.modeRows(
    state: SettingsState,
    stops: FocusStops,
    onAction: (SettingsAction) -> Unit,
    onEdit: (KeyBindingTarget) -> Unit,
    dimmed: Boolean
) {
    row {
        SettingRow(
            stop = FocusStop.SWIPE_MODE,
            stops = stops,
            title = "Gesture mode",
            description = "Applies to motion gestures only",
            onClick = { onAction(SettingsAction.SetSwipeMode(state.swipeMode.other)) },
            dimmed = dimmed
        ) {
            Text(
                text = state.swipeMode.label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
    row {
        KeyBindingRow(
            target = KeyBindingTarget.SWIPE_MODE,
            state = state,
            stops = stops,
            title = "Switch gesture mode",
            description = "Long-press to switch between Hold and Quick",
            onEdit = onEdit,
            dimmed = dimmed
        )
    }
    row {
        SettingRow(
            stop = FocusStop.SHOW_GESTURE_CUE,
            stops = stops,
            title = "Show touch dots",
            description = "Shows where simulated fingers touch",
            checked = state.showGestureCue,
            onClick = { onAction(SettingsAction.SetShowGestureCue(!state.showGestureCue)) },
            dimmed = dimmed
        )
    }
}

/**
 * Adds the Swiping rows: "Swipe with" first (its description says how to swipe, and it stays the first row
 * so focus on it survives a flip), then the rows that follow the trigger: the four direction keys for
 * DEDICATED, the swipe modifier for MODIFIER. The bindings of the other trigger stay saved.
 */
private fun SectionScope.swipeRows(
    state: SettingsState,
    stops: FocusStops,
    onAction: (SettingsAction) -> Unit,
    onEdit: (KeyBindingTarget) -> Unit,
    dimmed: Boolean
) {
    row {
        SettingRow(
            stop = FocusStop.SWIPE_TRIGGER,
            stops = stops,
            title = "Swipe with",
            description = when (state.swipeTrigger) {
                SwipeTrigger.DEDICATED -> "One key for each direction"
                SwipeTrigger.MODIFIER -> state.swipeModifierKey
                    ?.let { "Hold ${KeyNames.of(it)} and press a D-pad key to swipe" }
                    ?: "Set a swipe modifier below"
            },
            onClick = { onAction(SettingsAction.SetSwipeTrigger(state.swipeTrigger.other)) },
            dimmed = dimmed
        ) {
            Text(
                text = state.swipeTrigger.label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
    when (state.swipeTrigger) {
        SwipeTrigger.DEDICATED -> SWIPE_ROWS.forEach { (target, direction) ->
            row {
                KeyBindingRow(
                    target = target,
                    state = state,
                    stops = stops,
                    title = "Swipe $direction",
                    description = "Finger moves $direction from the focused item",
                    onEdit = onEdit,
                    dimmed = dimmed
                )
            }
        }
        SwipeTrigger.MODIFIER -> row {
            KeyBindingRow(
                target = KeyBindingTarget.SWIPE_MODIFIER,
                state = state,
                stops = stops,
                title = "Swipe modifier",
                description = "Hold it and press a D-pad key to swipe that way",
                onEdit = onEdit,
                dimmed = dimmed
            )
        }
    }
}

private val SWIPE_ROWS = listOf(
    KeyBindingTarget.SWIPE_UP to "up",
    KeyBindingTarget.SWIPE_DOWN to "down",
    KeyBindingTarget.SWIPE_LEFT to "left",
    KeyBindingTarget.SWIPE_RIGHT to "right"
)

private val PINCH_ROTATE_ROWS = listOf(
    Triple(
        KeyBindingTarget.PINCH_OUT,
        "Pinch out",
        "Two fingers spread from the centre of the focused item (zoom in)"
    ),
    Triple(
        KeyBindingTarget.PINCH_IN,
        "Pinch in",
        "Two fingers close toward the centre of the focused item (zoom out)"
    ),
    Triple(
        KeyBindingTarget.ROTATE_CW,
        "Rotate clockwise",
        "Two fingers turn clockwise around the centre of the focused item"
    ),
    Triple(
        KeyBindingTarget.ROTATE_CCW,
        "Rotate counterclockwise",
        "Two fingers turn counterclockwise around the centre of the focused item"
    )
)
