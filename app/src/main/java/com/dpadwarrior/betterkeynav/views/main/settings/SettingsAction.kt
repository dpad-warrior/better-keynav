package com.dpadwarrior.betterkeynav.views.main.settings

import com.dpadwarrior.betterkeynav.accessibility.AppFilterMode
import com.dpadwarrior.betterkeynav.accessibility.HintAction
import com.dpadwarrior.betterkeynav.accessibility.HintHoldAction
import com.dpadwarrior.betterkeynav.accessibility.OverlayColor
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpHintStyle
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerAcceleration
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerSpeed

/**
 * Everything the settings UI can ask for. Preference changes are handled by
 * [SettingsViewModel.onAction]; the ones that open another screen ([OpenPage], [OpenAppFilter],
 * [OpenAccessibilitySettings], [OpenAppInfo], and the file picker's [SaveBackup] and
 * [RestoreBackup]) by the activity.
 */
sealed class SettingsAction {
    data class SetAppEnabled(val enabled: Boolean) : SettingsAction()
    data class SetFocusHighlight(val enabled: Boolean) : SettingsAction()
    data class SetPauseDuringCalls(val enabled: Boolean) : SettingsAction()
    data class SetGestureKeepOpen(val enabled: Boolean) : SettingsAction()
    data class SetScrollTallFocus(val enabled: Boolean) : SettingsAction()
    data class SetDpadMode(val enabled: Boolean) : SettingsAction()
    data class SetHintStyle(val style: QuickJumpHintStyle) : SettingsAction()
    data class SetHintTapAction(val action: HintAction) : SettingsAction()
    data class SetHintHoldAction(val action: HintHoldAction) : SettingsAction()
    data class SetPointerSpeed(val speed: PointerSpeed) : SettingsAction()
    data class SetPointerAcceleration(val acceleration: PointerAcceleration) : SettingsAction()
    data class SetPointerEdgeScroll(val enabled: Boolean) : SettingsAction()
    data class SetOverlayColor(val color: OverlayColor) : SettingsAction()
    data class SetOverlayOpacity(val percent: Int) : SettingsAction()

    /** Binds [keyCode] to [target], or unbinds it when null. */
    data class SetKey(val target: KeyBindingTarget, val keyCode: Int?) : SettingsAction()

    data class SetAppFilterMode(val feature: AppFilterFeature, val mode: AppFilterMode) : SettingsAction()
    data class SetAppFilterApps(val feature: AppFilterFeature, val packages: Set<String>) : SettingsAction()
    data object RequestShizukuPermission : SettingsAction()

    data class OpenPage(val page: SettingsPage) : SettingsAction()
    data class OpenAppFilter(val feature: AppFilterFeature) : SettingsAction()
    data object OpenAccessibilitySettings : SettingsAction()
    data object OpenAppInfo : SettingsAction()
    data object SaveBackup : SettingsAction()
    data object RestoreBackup : SettingsAction()
}
