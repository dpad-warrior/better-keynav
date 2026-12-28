package com.dpadwarrior.betterkeynav.views.main.settings

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.AppFilterMode
import com.dpadwarrior.betterkeynav.accessibility.HintAction
import com.dpadwarrior.betterkeynav.accessibility.HintHoldAction
import com.dpadwarrior.betterkeynav.accessibility.OverlayStyle
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpHintStyle
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerAcceleration
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerSpeed
import com.dpadwarrior.betterkeynav.shizuku.ShizukuState

data class SettingsState(
    val appEnabled: Boolean = true,
    val focusHighlightEnabled: Boolean = false,
    val focusHighlightAppFilterMode: AppFilterMode = AppFilterMode.ALL_EXCEPT_SELECTED,
    val focusHighlightAppList: Set<String> = emptySet(),
    val dpadModeEnabled: Boolean = true,
    val scrollTallFocusEnabled: Boolean = true,
    val jumpToFirst: Int? = null,
    val jumpToLast: Int? = null,
    val quickJump: Int? = null,
    val quickJumpHintStyle: QuickJumpHintStyle = QuickJumpHintStyle.NUMBERS,
    val clickModifierKeyCode: Int? = null,
    val hintTapAction: HintAction = HintAction.FOCUS,
    val hintHoldAction: HintHoldAction = HintHoldAction.LONG_PRESS,
    val overlayStyle: OverlayStyle = OverlayStyle(),
    val simulatedTapAppFilterMode: AppFilterMode = AppFilterMode.ONLY_SELECTED,
    val simulatedTapAppList: Set<String> = emptySet(),
    val okKeyCode: Int? = KeyEvent.KEYCODE_DPAD_CENTER,
    val okTouchAppFilterMode: AppFilterMode = AppFilterMode.ONLY_SELECTED,
    val okTouchAppList: Set<String> = emptySet(),
    val touchLockKeyCode: Int? = null,
    val gestureKeyCode: Int? = null,
    val gestureKeepOpen: Boolean = false,
    val pointerKeyCode: Int? = null,
    val pointerSpeed: PointerSpeed = PointerSpeed.NORMAL,
    val pointerAcceleration: PointerAcceleration = PointerAcceleration.NORMAL,
    val pointerEdgeScroll: Boolean = true,
    val pauseDuringCalls: Boolean = true,
    val touchLockAppFilterMode: AppFilterMode = AppFilterMode.ALL_EXCEPT_SELECTED,
    val touchLockAppList: Set<String> = emptySet(),
    val dpadUp: Int? = null,
    val dpadDown: Int? = null,
    val dpadLeft: Int? = null,
    val dpadRight: Int? = null,
    val dpadSelect: Int? = null,
    val openNotifications: Int? = null,
    val openQuickSettings: Int? = null,
    val shizukuState: ShizukuState = ShizukuState.UNAVAILABLE,
    /** Each action whose key is also bound to another, mapped to that other - see [KeyConflicts]. */
    val conflicts: Map<KeyBindingTarget, KeyBindingTarget> = emptyMap()
) {
    val keyBindings: Map<KeyBindingTarget, Int?>
        get() = mapOf(
            KeyBindingTarget.QUICK_JUMP to quickJump,
            KeyBindingTarget.CLICK_MODIFIER to clickModifierKeyCode,
            KeyBindingTarget.JUMP_TO_FIRST to jumpToFirst,
            KeyBindingTarget.JUMP_TO_LAST to jumpToLast,
            KeyBindingTarget.OK to okKeyCode,
            KeyBindingTarget.TOUCH_LOCK to touchLockKeyCode,
            KeyBindingTarget.GESTURE to gestureKeyCode,
            KeyBindingTarget.POINTER to pointerKeyCode,
            KeyBindingTarget.DPAD_UP to dpadUp,
            KeyBindingTarget.DPAD_DOWN to dpadDown,
            KeyBindingTarget.DPAD_LEFT to dpadLeft,
            KeyBindingTarget.DPAD_RIGHT to dpadRight,
            KeyBindingTarget.DPAD_SELECT to dpadSelect,
            KeyBindingTarget.OPEN_NOTIFICATIONS to openNotifications,
            KeyBindingTarget.OPEN_QUICK_SETTINGS to openQuickSettings
        )

    fun keyCodeFor(target: KeyBindingTarget): Int? = keyBindings[target]

    fun appFilterMode(feature: AppFilterFeature): AppFilterMode = when (feature) {
        AppFilterFeature.FOCUS_HIGHLIGHT -> focusHighlightAppFilterMode
        AppFilterFeature.TOUCH_LOCK -> touchLockAppFilterMode
        AppFilterFeature.SIMULATED_TAP -> simulatedTapAppFilterMode
        AppFilterFeature.OK_TOUCH -> okTouchAppFilterMode
    }

    fun appFilterApps(feature: AppFilterFeature): Set<String> = when (feature) {
        AppFilterFeature.FOCUS_HIGHLIGHT -> focusHighlightAppList
        AppFilterFeature.TOUCH_LOCK -> touchLockAppList
        AppFilterFeature.SIMULATED_TAP -> simulatedTapAppList
        AppFilterFeature.OK_TOUCH -> okTouchAppList
    }
}
