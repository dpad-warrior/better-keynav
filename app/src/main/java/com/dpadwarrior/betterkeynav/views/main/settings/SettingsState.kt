package com.dpadwarrior.betterkeynav.views.main.settings

import com.dpadwarrior.betterkeynav.accessibility.AppFilterMode
import com.dpadwarrior.betterkeynav.accessibility.LockedGestureRoute
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpHintStyle
import com.dpadwarrior.betterkeynav.accessibility.SwipeMode
import com.dpadwarrior.betterkeynav.accessibility.SwipeTrigger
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
    val touchLockKeyCode: Int? = null,
    val touchLockAppFilterMode: AppFilterMode = AppFilterMode.ALL_EXCEPT_SELECTED,
    val touchLockAppList: Set<String> = emptySet(),
    val lockedGestureRoute: LockedGestureRoute = LockedGestureRoute.PAUSE_LOCK,
    val swipeMode: SwipeMode = SwipeMode.HOLD,
    val showGestureCue: Boolean = true,
    val swipeTrigger: SwipeTrigger = SwipeTrigger.DEDICATED,
    val swipeModeKey: Int? = null,
    val swipeModifierKey: Int? = null,
    val tap: Int? = null,
    val swipeUp: Int? = null,
    val swipeDown: Int? = null,
    val swipeLeft: Int? = null,
    val swipeRight: Int? = null,
    val pinchOut: Int? = null,
    val pinchIn: Int? = null,
    val rotateCw: Int? = null,
    val rotateCcw: Int? = null,
    val dpadUp: Int? = null,
    val dpadDown: Int? = null,
    val dpadLeft: Int? = null,
    val dpadRight: Int? = null,
    val dpadSelect: Int? = null,
    val openNotifications: Int? = null,
    val dismissHeadsUp: Int? = null,
    val clearModifierKeyCode: Int? = null,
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
            KeyBindingTarget.TOUCH_LOCK to touchLockKeyCode,
            KeyBindingTarget.SWIPE_MODE to swipeModeKey,
            KeyBindingTarget.SWIPE_MODIFIER to swipeModifierKey,
            KeyBindingTarget.TAP to tap,
            KeyBindingTarget.SWIPE_UP to swipeUp,
            KeyBindingTarget.SWIPE_DOWN to swipeDown,
            KeyBindingTarget.SWIPE_LEFT to swipeLeft,
            KeyBindingTarget.SWIPE_RIGHT to swipeRight,
            KeyBindingTarget.PINCH_OUT to pinchOut,
            KeyBindingTarget.PINCH_IN to pinchIn,
            KeyBindingTarget.ROTATE_CW to rotateCw,
            KeyBindingTarget.ROTATE_CCW to rotateCcw,
            KeyBindingTarget.DPAD_UP to dpadUp,
            KeyBindingTarget.DPAD_DOWN to dpadDown,
            KeyBindingTarget.DPAD_LEFT to dpadLeft,
            KeyBindingTarget.DPAD_RIGHT to dpadRight,
            KeyBindingTarget.DPAD_SELECT to dpadSelect,
            KeyBindingTarget.OPEN_NOTIFICATIONS to openNotifications,
            KeyBindingTarget.DISMISS_HEADS_UP to dismissHeadsUp,
            KeyBindingTarget.CLEAR_MODIFIER to clearModifierKeyCode
        )

    /**
     * [keyBindings] without the ones the current [swipeTrigger] leaves inactive: those stay
     * saved but clash with nothing - see [KeyConflicts.activeBindings].
     */
    val activeKeyBindings: Map<KeyBindingTarget, Int?>
        get() = KeyConflicts.activeBindings(keyBindings, swipeTrigger)

    /**
     * The targets binding [keyCode] to [target] must unbind: unlike the displayed conflicts, this
     * also counts hidden bindings, which would clash once the swipe trigger is switched back.
     */
    fun keyOwners(target: KeyBindingTarget, keyCode: Int): List<KeyBindingTarget> =
        KeyConflicts.ownersOf(keyCode, keyBindings, except = target)

    fun keyCodeFor(target: KeyBindingTarget): Int? = keyBindings[target]

    fun appFilterMode(feature: AppFilterFeature): AppFilterMode = when (feature) {
        AppFilterFeature.FOCUS_HIGHLIGHT -> focusHighlightAppFilterMode
        AppFilterFeature.TOUCH_LOCK -> touchLockAppFilterMode
    }

    fun appFilterApps(feature: AppFilterFeature): Set<String> = when (feature) {
        AppFilterFeature.FOCUS_HIGHLIGHT -> focusHighlightAppList
        AppFilterFeature.TOUCH_LOCK -> touchLockAppList
    }
}
