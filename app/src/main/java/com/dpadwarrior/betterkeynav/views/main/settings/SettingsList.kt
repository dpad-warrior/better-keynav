package com.dpadwarrior.betterkeynav.views.main.settings

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import com.dpadwarrior.betterkeynav.accessibility.AppFilterMode
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpHintStyle
import com.dpadwarrior.betterkeynav.shizuku.ShizukuState
import com.dpadwarrior.betterkeynav.views.BetterKeyNavTheme

/**
 * The settings sections, one D-pad focus stop per row. Rows below a paused master
 * switch are dimmed but stay editable.
 */
@Composable
fun SettingsList(
    state: SettingsState,
    stops: FocusStops,
    onAction: (SettingsAction) -> Unit
) {
    var editing by remember { mutableStateOf<KeyBindingTarget?>(null) }
    val onEdit: (KeyBindingTarget) -> Unit = { editing = it }
    val dimmed = !state.appEnabled

    // The grant row can vanish under focus (granted, or the choice flipped): focus moves to the row above.
    val showGrant = lockedGestureRowState(state).showGrant
    var grantShown by remember { mutableStateOf(showGrant) }
    LaunchedEffect(showGrant) {
        if (grantShown && !showGrant && stops.lastFocused == FocusStop.GRANT_SHIZUKU) {
            stops.request(FocusStop.LOCKED_GESTURE_ROUTE)
        }
        grantShown = showGrant
    }

    Column {
        SettingsSection(title = "Quick Jump") {
            row {
                KeyBindingRow(
                    target = KeyBindingTarget.QUICK_JUMP,
                    state = state,
                    stops = stops,
                    title = "Trigger key",
                    description = "Labels everything on screen; type a label to jump there",
                    onEdit = onEdit,
                    dimmed = dimmed
                )
            }
            row {
                SettingRow(
                    stop = FocusStop.HINT_STYLE,
                    stops = stops,
                    title = "Hint style",
                    description = "Numbers for T9 keypads, Letters for QWERTY keyboards",
                    onClick = { onAction(SettingsAction.SetHintStyle(state.quickJumpHintStyle.other)) },
                    dimmed = dimmed
                ) {
                    Text(
                        text = state.quickJumpHintStyle.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            row {
                KeyBindingRow(
                    target = KeyBindingTarget.CLICK_MODIFIER,
                    state = state,
                    stops = stops,
                    title = "Click modifier",
                    description = "Hold while typing a label to click it. Shift works best",
                    onEdit = onEdit,
                    dimmed = dimmed
                )
            }
        }

        SettingsSection(title = "Navigation") {
            row {
                KeyBindingRow(
                    target = KeyBindingTarget.JUMP_TO_FIRST,
                    state = state,
                    stops = stops,
                    title = "Jump to first",
                    description = "Moves focus to the first item on screen",
                    onEdit = onEdit,
                    dimmed = dimmed
                )
            }
            row {
                KeyBindingRow(
                    target = KeyBindingTarget.JUMP_TO_LAST,
                    state = state,
                    stops = stops,
                    title = "Jump to last",
                    description = "Moves focus to the last item on screen",
                    onEdit = onEdit,
                    dimmed = dimmed
                )
            }
            row {
                SettingRow(
                    stop = FocusStop.SCROLL_TALL_FOCUS,
                    stops = stops,
                    title = "Scroll through tall items",
                    description = "Up/Down reveal the rest of a tall item before moving on",
                    checked = state.scrollTallFocusEnabled,
                    onClick = { onAction(SettingsAction.SetScrollTallFocus(!state.scrollTallFocusEnabled)) },
                    dimmed = dimmed
                )
            }
            row {
                SettingRow(
                    stop = FocusStop.FOCUS_HIGHLIGHT,
                    stops = stops,
                    title = "Focus highlight",
                    description = "Draws a border around the focused item",
                    checked = state.focusHighlightEnabled,
                    onClick = { onAction(SettingsAction.SetFocusHighlight(!state.focusHighlightEnabled)) },
                    dimmed = dimmed
                )
            }
            row {
                LinkRow(
                    stop = FocusStop.FOCUS_HIGHLIGHT_APPS,
                    stops = stops,
                    title = "Focus highlight apps",
                    summary = appFilterSummary(state.focusHighlightAppFilterMode, state.focusHighlightAppList.size),
                    onClick = { onAction(SettingsAction.OpenAppFilter(AppFilterFeature.FOCUS_HIGHLIGHT)) },
                    dimmed = dimmed || !state.focusHighlightEnabled
                )
            }
        }

        SettingsSection(title = "Touch lock") {
            row {
                KeyBindingRow(
                    target = KeyBindingTarget.TOUCH_LOCK,
                    state = state,
                    stops = stops,
                    title = "Long-press key",
                    description = "Hold to lock or unlock the touchscreen. A tap works as usual",
                    onEdit = onEdit,
                    dimmed = dimmed
                )
            }
            row {
                LinkRow(
                    stop = FocusStop.TOUCH_LOCK_APPS,
                    stops = stops,
                    title = "Touch lock apps",
                    summary = appFilterSummary(state.touchLockAppFilterMode, state.touchLockAppList.size),
                    onClick = { onAction(SettingsAction.OpenAppFilter(AppFilterFeature.TOUCH_LOCK)) },
                    dimmed = dimmed
                )
            }
            val route = lockedGestureRowState(state)
            row {
                SettingRow(
                    stop = FocusStop.LOCKED_GESTURE_ROUTE,
                    stops = stops,
                    title = "Gesture keys while locked",
                    description = route.description,
                    warning = route.warning,
                    onClick = { onAction(SettingsAction.SetLockedGestureRoute(state.lockedGestureRoute.other)) },
                    dimmed = dimmed,
                    enabled = route.enabled
                ) {
                    Text(
                        text = state.lockedGestureRoute.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (route.showGrant) {
                row {
                    SettingRow(
                        stop = FocusStop.GRANT_SHIZUKU,
                        stops = stops,
                        title = "Grant Shizuku access",
                        description = "Lets gestures keep the lock on",
                        onClick = { onAction(SettingsAction.RequestShizukuPermission) },
                        dimmed = dimmed
                    ) {
                        Text("Grant", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        val gestures = gesturesSummary(state)
        SettingsSection(title = "Gestures") {
            row {
                SectionLinkRow(
                    stop = FocusStop.GESTURES,
                    stops = stops,
                    title = "Gestures",
                    description = "Swipe, tap, pinch and rotate keys for the focused item",
                    summary = gestures,
                    onClick = { onAction(SettingsAction.OpenGestures) },
                    dimmed = dimmed
                )
            }
        }

        val dpad = dpadSummary(state)
        SettingsSection(title = "D-pad remapping") {
            row {
                SectionLinkRow(
                    stop = FocusStop.DPAD_REMAPPING,
                    stops = stops,
                    title = "D-pad remapping",
                    description = "Turns QWERTY keys into D-pad keys. Needs Shizuku",
                    summary = dpad,
                    onClick = { onAction(SettingsAction.OpenDpadRemapping) },
                    dimmed = dimmed
                )
            }
        }

        SettingsSection(title = "System shortcuts") {
            row {
                KeyBindingRow(
                    target = KeyBindingTarget.OPEN_NOTIFICATIONS,
                    state = state,
                    stops = stops,
                    title = "Notification shade",
                    description = "Notifications, then quick settings, then closed",
                    onEdit = onEdit,
                    dimmed = dimmed
                )
            }
            row {
                KeyBindingRow(
                    target = KeyBindingTarget.DISMISS_HEADS_UP,
                    state = state,
                    stops = stops,
                    title = "Hide popup notification",
                    description = "Hides the popup notification and keeps it in the shade",
                    onEdit = onEdit,
                    dimmed = dimmed
                )
            }
            row {
                KeyBindingRow(
                    target = KeyBindingTarget.CLEAR_MODIFIER,
                    state = state,
                    stops = stops,
                    title = "Clear notification modifier",
                    description = if (state.dismissHeadsUp == null) {
                        "Set Hide popup notification first"
                    } else {
                        "Hold with Hide popup notification to clear the notification. Shift works best"
                    },
                    onEdit = onEdit,
                    dimmed = dimmed || state.dismissHeadsUp == null
                )
            }
        }
    }

    editing?.let { EditKeyBindingDialog(it, state, onAction) { editing = null } }
}

/** The key binding dialog for [target]; closes via [onDismiss] after a key is set. */
@Composable
fun EditKeyBindingDialog(
    target: KeyBindingTarget,
    state: SettingsState,
    onAction: (SettingsAction) -> Unit,
    onDismiss: () -> Unit
) {
    KeyBindingDialog(
        target = target,
        currentKeyCode = state.keyCodeFor(target),
        warningFor = { state.keyWarning(target, it) },
        onDismiss = onDismiss,
        onConfirm = { keyCode ->
            onAction(SettingsAction.SetKey(target, keyCode))
            onDismiss()
        }
    )
}

private val QuickJumpHintStyle.label: String
    get() = when (this) {
        QuickJumpHintStyle.NUMBERS -> "Numbers"
        QuickJumpHintStyle.LETTERS -> "Letters"
    }

private val QuickJumpHintStyle.other: QuickJumpHintStyle
    get() = when (this) {
        QuickJumpHintStyle.NUMBERS -> QuickJumpHintStyle.LETTERS
        QuickJumpHintStyle.LETTERS -> QuickJumpHintStyle.NUMBERS
    }

fun appFilterSummary(mode: AppFilterMode, count: Int): String = when {
    mode == AppFilterMode.ALL_EXCEPT_SELECTED && count == 0 -> "All apps"
    mode == AppFilterMode.ALL_EXCEPT_SELECTED -> "All apps except $count"
    count == 0 -> "No apps - select some"
    else -> "Only $count app${if (count == 1) "" else "s"}"
}

@Preview(showBackground = true, name = "Defaults")
@Composable
private fun SettingsListPreview() {
    BetterKeyNavTheme {
        SettingsList(state = SettingsState(), stops = remember { FocusStops() }, onAction = {})
    }
}

@Preview(showBackground = true, name = "With bindings and a conflict", heightDp = 1200)
@Composable
private fun SettingsListPreviewWithBindings() {
    BetterKeyNavTheme {
        val state = SettingsState(
            focusHighlightEnabled = true,
            quickJump = AndroidKeyEvent.KEYCODE_M,
            touchLockKeyCode = AndroidKeyEvent.KEYCODE_M,
            clickModifierKeyCode = AndroidKeyEvent.KEYCODE_ALT_LEFT,
            jumpToFirst = AndroidKeyEvent.KEYCODE_POUND,
            dpadUp = AndroidKeyEvent.KEYCODE_I,
            dpadDown = AndroidKeyEvent.KEYCODE_K,
            dpadLeft = AndroidKeyEvent.KEYCODE_J,
            dpadRight = AndroidKeyEvent.KEYCODE_L,
            dpadSelect = AndroidKeyEvent.KEYCODE_SPACE,
            shizukuState = ShizukuState.READY
        )
        SettingsList(
            state = state.copy(conflicts = KeyConflicts.find(state.activeKeyBindings)),
            stops = remember { FocusStops() },
            onAction = {}
        )
    }
}
