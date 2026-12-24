package com.dpadwarrior.betterkeynav.views.main.settings

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import com.dpadwarrior.betterkeynav.BuildConfig
import com.dpadwarrior.betterkeynav.accessibility.AppFilterMode
import com.dpadwarrior.betterkeynav.accessibility.HintAction
import com.dpadwarrior.betterkeynav.accessibility.HintHoldAction
import com.dpadwarrior.betterkeynav.accessibility.OverlayColor
import com.dpadwarrior.betterkeynav.accessibility.OverlayStyle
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
                ChoiceRow(
                    stop = FocusStop.HINT_STYLE,
                    stops = stops,
                    title = "Hint style",
                    description = "Numbers for T9 keypads, Letters for QWERTY keyboards",
                    options = QuickJumpHintStyle.entries,
                    selected = state.quickJumpHintStyle,
                    label = { it.label },
                    onSelect = { onAction(SettingsAction.SetHintStyle(it)) },
                    dimmed = dimmed
                )
            }
            row {
                KeyBindingRow(
                    target = KeyBindingTarget.CLICK_MODIFIER,
                    state = state,
                    stops = stops,
                    title = "Click modifier",
                    description = "Hold while typing a label to " +
                        "${if (state.hintTapAction == HintAction.CLICK) "focus" else "click"} it instead. " +
                        "Shift works best",
                    onEdit = onEdit,
                    dimmed = dimmed
                )
            }
            row {
                ChoiceRow(
                    stop = FocusStop.HINT_TAP_ACTION,
                    stops = stops,
                    title = "Tap a label",
                    description = "What a quick press on a label does",
                    options = listOf(HintAction.FOCUS, HintAction.CLICK),
                    selected = state.hintTapAction,
                    label = { it.label },
                    onSelect = { onAction(SettingsAction.SetHintTapAction(it)) },
                    dimmed = dimmed
                )
            }
            row {
                ChoiceRow(
                    stop = FocusStop.HINT_HOLD_ACTION,
                    stops = stops,
                    title = "Hold a label",
                    description = "What holding the key on a label does",
                    options = HintHoldAction.entries,
                    selected = state.hintHoldAction,
                    label = { it.label },
                    onSelect = { onAction(SettingsAction.SetHintHoldAction(it)) },
                    dimmed = dimmed
                )
            }
            row {
                LinkRow(
                    stop = FocusStop.SIMULATED_TAP_APPS,
                    stops = stops,
                    title = "Real touch apps",
                    summary = "Click and long-press with a real touch, for apps that ignore " +
                        "them. ${appFilterSummary(state.simulatedTapAppFilterMode, state.simulatedTapAppList.size)}",
                    onClick = { onAction(SettingsAction.OpenAppFilter(AppFilterFeature.SIMULATED_TAP)) },
                    dimmed = dimmed
                )
            }
        }

        SettingsSection(title = "Labels and banners") {
            row {
                ChoiceRow(
                    stop = FocusStop.OVERLAY_COLOR,
                    stops = stops,
                    title = "Color",
                    description = "Quick Jump labels and the banners at the top",
                    options = OverlayColor.entries,
                    selected = state.overlayStyle.color,
                    label = { it.label },
                    onSelect = { onAction(SettingsAction.SetOverlayColor(it)) },
                    dimmed = dimmed
                )
            }
            row {
                ChoiceRow(
                    stop = FocusStop.OVERLAY_OPACITY,
                    stops = stops,
                    title = "Opacity",
                    description = "Lower lets the app show through. Text stays solid",
                    options = OverlayStyle.OPACITY_STEPS,
                    selected = state.overlayStyle.opacityPercent,
                    label = { "$it%" },
                    onSelect = { onAction(SettingsAction.SetOverlayOpacity(it)) },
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

        SettingsSection(title = "OK button") {
            row {
                LinkRow(
                    stop = FocusStop.OK_TOUCH_APPS,
                    stops = stops,
                    title = "OK touch apps",
                    summary = "OK touches the focused item for real, for apps that ignore it. Hold for a " +
                        "long press. ${appFilterSummary(state.okTouchAppFilterMode, state.okTouchAppList.size)}",
                    onClick = { onAction(SettingsAction.OpenAppFilter(AppFilterFeature.OK_TOUCH)) },
                    dimmed = dimmed
                )
            }
            row {
                KeyBindingRow(
                    target = KeyBindingTarget.OK,
                    state = state,
                    stops = stops,
                    title = "OK key",
                    description = "Change it only if your phone's OK key isn't the usual D-pad center",
                    onEdit = onEdit,
                    dimmed = dimmed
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
        }

        SettingsSection(title = "Gestures") {
            row {
                KeyBindingRow(
                    target = KeyBindingTarget.GESTURE,
                    state = state,
                    stops = stops,
                    title = "Gesture grid key",
                    description = "Hold it and type keys on the 1–# grid, let go to swipe or tap there. " +
                        "Up/down zoom, left/right twirl. Or tap it, type, and press OK. The key loses its usual job",
                    onEdit = onEdit,
                    dimmed = dimmed
                )
            }
            row {
                SettingRow(
                    stop = FocusStop.GESTURE_KEEP_OPEN,
                    stops = stops,
                    title = "Keep grid open",
                    description = "OK repeats the same gesture until you type another. Only the grid key closes the grid",
                    checked = state.gestureKeepOpen,
                    onClick = { onAction(SettingsAction.SetGestureKeepOpen(!state.gestureKeepOpen)) },
                    dimmed = dimmed
                )
            }
        }

        SettingsSection(title = "D-pad remapping") {
            dpadRows(state = state, stops = stops, onAction = onAction, onEdit = onEdit, dimmed = dimmed)
        }

        SettingsSection(title = "System shortcuts") {
            row {
                KeyBindingRow(
                    target = KeyBindingTarget.OPEN_NOTIFICATIONS,
                    state = state,
                    stops = stops,
                    title = "Open notifications",
                    description = "Pulls down the notification shade from anywhere",
                    onEdit = onEdit,
                    dimmed = dimmed
                )
            }
            row {
                KeyBindingRow(
                    target = KeyBindingTarget.OPEN_QUICK_SETTINGS,
                    state = state,
                    stops = stops,
                    title = "Open quick settings",
                    description = "Opens quick settings from anywhere",
                    onEdit = onEdit,
                    dimmed = dimmed
                )
            }
        }

        SettingsSection(title = "About") {
            row {
                SettingRow(
                    stop = FocusStop.VERSION,
                    stops = stops,
                    title = "Version",
                    description = BuildConfig.VERSION_NAME,
                    onClick = {}
                )
            }
        }
    }

    editing?.let { target ->
        KeyBindingDialog(
            target = target,
            currentKeyCode = state.keyCodeFor(target),
            warningFor = { state.keyWarning(target, it) },
            onDismiss = { editing = null },
            onConfirm = { keyCode ->
                onAction(SettingsAction.SetKey(target, keyCode))
                editing = null
            }
        )
    }
}

private val HintAction.label: String
    get() = when (this) {
        HintAction.FOCUS -> "Focus"
        HintAction.CLICK -> "Click"
        HintAction.LONG_CLICK -> "Long-press"
    }

private val HintHoldAction.label: String
    get() = when (this) {
        HintHoldAction.OFF -> "Off"
        HintHoldAction.LONG_PRESS -> "Long-press"
        HintHoldAction.OPPOSITE -> "Opposite"
    }

private val OverlayColor.label: String
    get() = when (this) {
        OverlayColor.THEME -> "Theme"
        else -> name.lowercase().replaceFirstChar { it.uppercase() }
    }

private val QuickJumpHintStyle.label: String
    get() = when (this) {
        QuickJumpHintStyle.NUMBERS -> "Numbers"
        QuickJumpHintStyle.LETTERS -> "Letters"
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
            state = state.copy(conflicts = KeyConflicts.find(state.keyBindings)),
            stops = remember { FocusStops() },
            onAction = {}
        )
    }
}
