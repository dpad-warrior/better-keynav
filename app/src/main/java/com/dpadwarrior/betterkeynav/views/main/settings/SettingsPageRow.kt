package com.dpadwarrior.betterkeynav.views.main.settings

import androidx.compose.runtime.Composable
import com.dpadwarrior.betterkeynav.BuildConfig
import com.dpadwarrior.betterkeynav.R
import com.dpadwarrior.betterkeynav.accessibility.AppFilterMode
import com.dpadwarrior.betterkeynav.accessibility.HintAction
import com.dpadwarrior.betterkeynav.accessibility.HintHoldAction
import com.dpadwarrior.betterkeynav.accessibility.OverlayColor
import com.dpadwarrior.betterkeynav.accessibility.OverlayStyle
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpHintStyle
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerAcceleration
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerSpeed

/** The setting at [stop], for the [SettingsPage] or [HomeGroup] that lists it. */
@Composable
fun SettingsPageRow(
    stop: FocusStop,
    state: SettingsState,
    stops: FocusStops,
    onAction: (SettingsAction) -> Unit,
    onEdit: (KeyBindingTarget) -> Unit
) {
    // Rows below a paused master switch are dimmed but stay editable.
    val dimmed = !state.appEnabled
    when (stop) {
        FocusStop.QUICK_JUMP_KEY -> KeyBindingRow(
            target = KeyBindingTarget.QUICK_JUMP,
            state = state,
            stops = stops,
            title = "Quick Jump key",
            onEdit = onEdit,
            dimmed = dimmed
        )

        FocusStop.HINT_STYLE -> ChoiceRow(
            stop = FocusStop.HINT_STYLE,
            stops = stops,
            title = "Label style",
            description = "Numbers for phone keypads, letters for QWERTY keyboards",
            options = QuickJumpHintStyle.entries,
            selected = state.quickJumpHintStyle,
            label = { it.label },
            onSelect = { onAction(SettingsAction.SetHintStyle(it)) },
            dimmed = dimmed
        )

        FocusStop.CLICK_MODIFIER -> KeyBindingRow(
            target = KeyBindingTarget.CLICK_MODIFIER,
            state = state,
            stops = stops,
            title = "Click modifier",
            description = "Hold it with a label to " +
                "${if (state.hintTapAction == HintAction.CLICK) "focus" else "click"} instead",
            onEdit = onEdit,
            dimmed = dimmed
        )

        FocusStop.HINT_TAP_ACTION -> ChoiceRow(
            stop = FocusStop.HINT_TAP_ACTION,
            stops = stops,
            title = "Press a label",
            description = "What typing a label does to its item",
            options = listOf(HintAction.FOCUS, HintAction.CLICK),
            selected = state.hintTapAction,
            label = { it.label },
            onSelect = { onAction(SettingsAction.SetHintTapAction(it)) },
            dimmed = dimmed
        )

        FocusStop.HINT_HOLD_ACTION -> ChoiceRow(
            stop = FocusStop.HINT_HOLD_ACTION,
            stops = stops,
            title = "Hold a label",
            description = "What holding a label's key does to its item",
            options = HintHoldAction.entries,
            selected = state.hintHoldAction,
            label = { it.label },
            onSelect = { onAction(SettingsAction.SetHintHoldAction(it)) },
            dimmed = dimmed
        )

        FocusStop.SIMULATED_TAP_APPS -> LinkRow(
            stop = FocusStop.SIMULATED_TAP_APPS,
            stops = stops,
            title = "Real touch apps",
            value = appFilterSummary(state.simulatedTapAppFilterMode, state.simulatedTapAppList.size),
            description = "For apps that ignore Quick Jump's clicks",
            onClick = { onAction(SettingsAction.OpenAppFilter(AppFilterFeature.SIMULATED_TAP)) },
            dimmed = dimmed
        )

        FocusStop.OVERLAY_COLOR -> ChoiceRow(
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

        FocusStop.OVERLAY_OPACITY -> ChoiceRow(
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

        FocusStop.POINTER_KEY -> KeyBindingRow(
            target = KeyBindingTarget.POINTER,
            state = state,
            stops = stops,
            title = "Pointer key",
            onEdit = onEdit,
            dimmed = dimmed
        )

        FocusStop.POINTER_SPEED -> ChoiceRow(
            stop = FocusStop.POINTER_SPEED,
            stops = stops,
            title = "Speed",
            description = "How fast the arrow moves",
            options = PointerSpeed.entries,
            selected = state.pointerSpeed,
            label = { it.label },
            onSelect = { onAction(SettingsAction.SetPointerSpeed(it)) },
            dimmed = dimmed
        )

        FocusStop.POINTER_ACCELERATION -> ChoiceRow(
            stop = FocusStop.POINTER_ACCELERATION,
            stops = stops,
            title = "Acceleration",
            description = "How much the arrow speeds up while you hold a direction. Off keeps it steady",
            options = PointerAcceleration.entries,
            selected = state.pointerAcceleration,
            label = { it.label },
            onSelect = { onAction(SettingsAction.SetPointerAcceleration(it)) },
            dimmed = dimmed
        )

        FocusStop.POINTER_EDGE_SCROLL -> SettingRow(
            stop = FocusStop.POINTER_EDGE_SCROLL,
            stops = stops,
            title = "Scroll at the edges",
            description = "Push the arrow against an edge of the screen to scroll that way",
            checked = state.pointerEdgeScroll,
            onClick = { onAction(SettingsAction.SetPointerEdgeScroll(!state.pointerEdgeScroll)) },
            dimmed = dimmed
        )

        FocusStop.GESTURE_KEY -> KeyBindingRow(
            target = KeyBindingTarget.GESTURE,
            state = state,
            stops = stops,
            title = "Gesture grid key",
            onEdit = onEdit,
            dimmed = dimmed
        )

        FocusStop.GESTURE_KEEP_OPEN -> SettingRow(
            stop = FocusStop.GESTURE_KEEP_OPEN,
            stops = stops,
            title = "Keep grid open",
            description = "OK repeats the gesture, and the grid key closes the grid",
            checked = state.gestureKeepOpen,
            onClick = { onAction(SettingsAction.SetGestureKeepOpen(!state.gestureKeepOpen)) },
            dimmed = dimmed
        )

        FocusStop.FOCUS_HIGHLIGHT -> SettingRow(
            stop = FocusStop.FOCUS_HIGHLIGHT,
            stops = stops,
            title = "Focus highlight",
            description = "A border around the selected item, for phones that hide it",
            checked = state.focusHighlightEnabled,
            onClick = { onAction(SettingsAction.SetFocusHighlight(!state.focusHighlightEnabled)) },
            dimmed = dimmed
        )

        FocusStop.FOCUS_HIGHLIGHT_APPS -> LinkRow(
            stop = FocusStop.FOCUS_HIGHLIGHT_APPS,
            stops = stops,
            title = "Focus highlight apps",
            value = appFilterSummary(state.focusHighlightAppFilterMode, state.focusHighlightAppList.size),
            onClick = { onAction(SettingsAction.OpenAppFilter(AppFilterFeature.FOCUS_HIGHLIGHT)) },
            dimmed = dimmed || !state.focusHighlightEnabled
        )

        FocusStop.JUMP_TO_FIRST -> KeyBindingRow(
            target = KeyBindingTarget.JUMP_TO_FIRST,
            state = state,
            stops = stops,
            title = "Jump to first item",
            onEdit = onEdit,
            dimmed = dimmed
        )

        FocusStop.JUMP_TO_LAST -> KeyBindingRow(
            target = KeyBindingTarget.JUMP_TO_LAST,
            state = state,
            stops = stops,
            title = "Jump to last item",
            onEdit = onEdit,
            dimmed = dimmed
        )

        FocusStop.SCROLL_TALL_FOCUS -> SettingRow(
            stop = FocusStop.SCROLL_TALL_FOCUS,
            stops = stops,
            title = "Scroll through tall items",
            description = "Up and down show the rest of an item before leaving it",
            checked = state.scrollTallFocusEnabled,
            onClick = { onAction(SettingsAction.SetScrollTallFocus(!state.scrollTallFocusEnabled)) },
            dimmed = dimmed
        )

        FocusStop.OK_TOUCH_APPS -> LinkRow(
            stop = FocusStop.OK_TOUCH_APPS,
            stops = stops,
            title = "OK touch apps",
            value = appFilterSummary(state.okTouchAppFilterMode, state.okTouchAppList.size),
            description = "For apps that ignore OK: it touches the selected item for real",
            onClick = { onAction(SettingsAction.OpenAppFilter(AppFilterFeature.OK_TOUCH)) },
            dimmed = dimmed
        )

        FocusStop.OK_KEY -> KeyBindingRow(
            target = KeyBindingTarget.OK,
            state = state,
            stops = stops,
            title = "OK key",
            description = "Change it only if your phone uses another key",
            onEdit = onEdit,
            dimmed = dimmed
        )

        FocusStop.TOUCH_LOCK_KEY -> KeyBindingRow(
            target = KeyBindingTarget.TOUCH_LOCK,
            state = state,
            stops = stops,
            title = "Touch lock key",
            onEdit = onEdit,
            dimmed = dimmed
        )

        FocusStop.TOUCH_LOCK_APPS -> LinkRow(
            stop = FocusStop.TOUCH_LOCK_APPS,
            stops = stops,
            title = "Touch lock apps",
            value = appFilterSummary(state.touchLockAppFilterMode, state.touchLockAppList.size),
            onClick = { onAction(SettingsAction.OpenAppFilter(AppFilterFeature.TOUCH_LOCK)) },
            dimmed = dimmed
        )

        FocusStop.DPAD_MODE -> DpadModeRow(state, stops, onAction, dimmed)
        FocusStop.SHIZUKU_STATUS -> ShizukuStatusRow(state, stops, onAction, dimmed)
        FocusStop.DPAD_UP -> DpadKeyRow(KeyBindingTarget.DPAD_UP, "Up", state, stops, onEdit, dimmed)
        FocusStop.DPAD_DOWN -> DpadKeyRow(KeyBindingTarget.DPAD_DOWN, "Down", state, stops, onEdit, dimmed)
        FocusStop.DPAD_LEFT -> DpadKeyRow(KeyBindingTarget.DPAD_LEFT, "Left", state, stops, onEdit, dimmed)
        FocusStop.DPAD_RIGHT -> DpadKeyRow(KeyBindingTarget.DPAD_RIGHT, "Right", state, stops, onEdit, dimmed)
        FocusStop.DPAD_SELECT -> DpadKeyRow(KeyBindingTarget.DPAD_SELECT, "OK", state, stops, onEdit, dimmed)
        FocusStop.OPEN_NOTIFICATIONS -> KeyBindingRow(
            target = KeyBindingTarget.OPEN_NOTIFICATIONS,
            state = state,
            stops = stops,
            title = "Open notifications",
            onEdit = onEdit,
            dimmed = dimmed
        )

        FocusStop.OPEN_QUICK_SETTINGS -> KeyBindingRow(
            target = KeyBindingTarget.OPEN_QUICK_SETTINGS,
            state = state,
            stops = stops,
            title = "Open quick settings",
            onEdit = onEdit,
            dimmed = dimmed
        )

        FocusStop.PAUSE_DURING_CALLS -> SettingRow(
            stop = FocusStop.PAUSE_DURING_CALLS,
            stops = stops,
            icon = R.drawable.ic_call,
            title = "Pause during calls",
            description = "So * and # reach the call",
            checked = state.pauseDuringCalls,
            onClick = { onAction(SettingsAction.SetPauseDuringCalls(!state.pauseDuringCalls)) },
            dimmed = dimmed
        )

        FocusStop.SAVE_BACKUP -> SettingRow(
            stop = FocusStop.SAVE_BACKUP,
            stops = stops,
            title = "Save settings",
            description = "To a file",
            onClick = { onAction(SettingsAction.SaveBackup) }
        )

        FocusStop.RESTORE_BACKUP -> SettingRow(
            stop = FocusStop.RESTORE_BACKUP,
            stops = stops,
            title = "Restore settings",
            description = "From a file, replacing the current ones",
            onClick = { onAction(SettingsAction.RestoreBackup) }
        )

        FocusStop.VERSION -> SettingRow(
            stop = FocusStop.VERSION,
            stops = stops,
            title = "Version",
            value = BuildConfig.VERSION_NAME,
            onClick = {}
        )

        // Not settings: the setup card, the switch on top and the links to the pages.
        FocusStop.SETUP_APP_INFO, FocusStop.SETUP_ACCESSIBILITY, FocusStop.MASTER_SWITCH,
        FocusStop.PAGE_QUICK_JUMP, FocusStop.PAGE_POINTER, FocusStop.PAGE_GESTURES,
        FocusStop.PAGE_TOUCH_LOCK, FocusStop.PAGE_SHORTCUTS, FocusStop.PAGE_OK_AND_ARROWS,
        FocusStop.PAGE_DPAD, FocusStop.PAGE_APPEARANCE, FocusStop.PAGE_BACKUP -> Unit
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
        HintHoldAction.OFF -> "Same as a press"
        HintHoldAction.LONG_PRESS -> "Long-press"
        HintHoldAction.OPPOSITE -> "Opposite of a press"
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

private val PointerSpeed.label: String
    get() = when (this) {
        PointerSpeed.VERY_SLOW -> "Very slow"
        PointerSpeed.SLOW -> "Slow"
        PointerSpeed.NORMAL -> "Normal"
        PointerSpeed.FAST -> "Fast"
        PointerSpeed.VERY_FAST -> "Very fast"
    }

private val PointerAcceleration.label: String
    get() = when (this) {
        PointerAcceleration.OFF -> "Off"
        PointerAcceleration.LOW -> "Low"
        PointerAcceleration.NORMAL -> "Normal"
        PointerAcceleration.HIGH -> "High"
    }

private fun appFilterSummary(mode: AppFilterMode, count: Int): String = when {
    mode == AppFilterMode.ALL_EXCEPT_SELECTED && count == 0 -> "All apps"
    mode == AppFilterMode.ALL_EXCEPT_SELECTED -> "All apps except $count"
    count == 0 -> "No apps - select some"
    else -> "Only $count app${if (count == 1) "" else "s"}"
}
