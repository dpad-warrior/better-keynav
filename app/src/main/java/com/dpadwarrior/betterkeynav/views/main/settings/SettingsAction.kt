package com.dpadwarrior.betterkeynav.views.main.settings

import com.dpadwarrior.betterkeynav.accessibility.AppFilterMode
import com.dpadwarrior.betterkeynav.accessibility.LockedGestureRoute
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpHintStyle
import com.dpadwarrior.betterkeynav.accessibility.SwipeMode
import com.dpadwarrior.betterkeynav.accessibility.SwipeTrigger

/**
 * Everything the settings UI can ask for. Preference changes are handled by
 * [SettingsViewModel.onAction]; the navigation ones ([OpenAppFilter], [OpenGestures],
 * [OpenDpadRemapping], [OpenAccessibilitySettings],
 * [OpenAppInfo]) by the activity.
 */
sealed class SettingsAction {
    data class SetAppEnabled(val enabled: Boolean) : SettingsAction()
    data class SetFocusHighlight(val enabled: Boolean) : SettingsAction()
    data class SetScrollTallFocus(val enabled: Boolean) : SettingsAction()
    data class SetDpadMode(val enabled: Boolean) : SettingsAction()
    data class SetHintStyle(val style: QuickJumpHintStyle) : SettingsAction()
    data class SetLockedGestureRoute(val route: LockedGestureRoute) : SettingsAction()
    data class SetSwipeMode(val mode: SwipeMode) : SettingsAction()
    data class SetShowGestureCue(val show: Boolean) : SettingsAction()
    data class SetSwipeTrigger(val trigger: SwipeTrigger) : SettingsAction()

    /** Binds [keyCode] to [target], or unbinds it when null. */
    data class SetKey(val target: KeyBindingTarget, val keyCode: Int?) : SettingsAction()

    data class SetAppFilterMode(val feature: AppFilterFeature, val mode: AppFilterMode) : SettingsAction()
    data class SetAppFilterApps(val feature: AppFilterFeature, val packages: Set<String>) : SettingsAction()
    data object RequestShizukuPermission : SettingsAction()

    data class OpenAppFilter(val feature: AppFilterFeature) : SettingsAction()
    data object OpenGestures : SettingsAction()
    data object OpenDpadRemapping : SettingsAction()
    data object OpenAccessibilitySettings : SettingsAction()
    data object OpenAppInfo : SettingsAction()
}
