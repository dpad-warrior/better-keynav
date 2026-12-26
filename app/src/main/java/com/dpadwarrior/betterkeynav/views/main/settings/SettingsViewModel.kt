package com.dpadwarrior.betterkeynav.views.main.settings

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dpadwarrior.betterkeynav.BetterKeyNav
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpHintStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = (application as BetterKeyNav).preferences
    private val shizukuKeyInjector = (application as BetterKeyNav).shizukuKeyInjector

    private val dpadKeyCodes = combine(
        prefs.dpadUpKeyCode,
        prefs.dpadDownKeyCode,
        prefs.dpadLeftKeyCode,
        prefs.dpadRightKeyCode,
        prefs.dpadSelectKeyCode
    ) { up, down, left, right, select -> DpadKeyCodes(up, down, left, right, select) }

    private val globalActionKeyCodes = combine(
        prefs.openNotificationsKeyCode,
        prefs.openQuickSettingsKeyCode,
        prefs.dismissHeadsUpKeyCode,
        prefs.clearModifierKeyCode
    ) { notifications, quickSettings, dismissHeadsUp, clearModifier ->
        GlobalActionKeyCodes(notifications, quickSettings, dismissHeadsUp, clearModifier)
    }

    val uiState = combine(
        prefs.isAppEnabled,
        prefs.jumpToFirstKeyCode,
        prefs.jumpToLastKeyCode
    ) { appEnabled, jumpToFirst, jumpToLast ->
        SettingsState(appEnabled, jumpToFirst = jumpToFirst, jumpToLast = jumpToLast)
    }.combine(prefs.quickJumpKeyCode) { state, quickJump ->
        state.copy(quickJump = quickJump)
    }.combine(prefs.quickJumpHintStyle) { state, quickJumpHintStyle ->
        state.copy(quickJumpHintStyle = quickJumpHintStyle)
    }.combine(prefs.clickModifierKeyCode) { state, clickModifierKeyCode ->
        state.copy(clickModifierKeyCode = clickModifierKeyCode)
    }.combine(prefs.touchLockKeyCode) { state, touchLockKeyCode ->
        state.copy(touchLockKeyCode = touchLockKeyCode)
    }.combine(prefs.swipeMode) { state, swipeMode ->
        state.copy(swipeMode = swipeMode)
    }.combine(prefs.showGestureCue) { state, showGestureCue ->
        state.copy(showGestureCue = showGestureCue)
    }.combine(prefs.swipeTrigger) { state, swipeTrigger ->
        state.copy(swipeTrigger = swipeTrigger)
    }.combine(prefs.swipeModeKeyCode) { state, swipeModeKey ->
        state.copy(swipeModeKey = swipeModeKey)
    }.combine(prefs.swipeModifierKeyCode) { state, swipeModifierKey ->
        state.copy(swipeModifierKey = swipeModifierKey)
    }.combine(prefs.tapKeyCode) { state, tap ->
        state.copy(tap = tap)
    }.combine(prefs.swipeUpKeyCode) { state, swipeUp ->
        state.copy(swipeUp = swipeUp)
    }.combine(prefs.swipeDownKeyCode) { state, swipeDown ->
        state.copy(swipeDown = swipeDown)
    }.combine(prefs.swipeLeftKeyCode) { state, swipeLeft ->
        state.copy(swipeLeft = swipeLeft)
    }.combine(prefs.swipeRightKeyCode) { state, swipeRight ->
        state.copy(swipeRight = swipeRight)
    }.combine(prefs.pinchOutKeyCode) { state, pinchOut ->
        state.copy(pinchOut = pinchOut)
    }.combine(prefs.pinchInKeyCode) { state, pinchIn ->
        state.copy(pinchIn = pinchIn)
    }.combine(prefs.rotateCwKeyCode) { state, rotateCw ->
        state.copy(rotateCw = rotateCw)
    }.combine(prefs.rotateCcwKeyCode) { state, rotateCcw ->
        state.copy(rotateCcw = rotateCcw)
    }.combine(prefs.touchLockAppFilterMode) { state, mode ->
        state.copy(touchLockAppFilterMode = mode)
    }.combine(prefs.touchLockAppList) { state, packages ->
        state.copy(touchLockAppList = packages)
    }.combine(prefs.isFocusHighlightEnabled) { state, focusHighlightEnabled ->
        state.copy(focusHighlightEnabled = focusHighlightEnabled)
    }.combine(prefs.focusHighlightAppFilterMode) { state, mode ->
        state.copy(focusHighlightAppFilterMode = mode)
    }.combine(prefs.focusHighlightAppList) { state, packages ->
        state.copy(focusHighlightAppList = packages)
    }.combine(prefs.isDpadModeEnabled) { state, dpadModeEnabled ->
        state.copy(dpadModeEnabled = dpadModeEnabled)
    }.combine(prefs.isScrollTallFocusEnabled) { state, scrollTallFocusEnabled ->
        state.copy(scrollTallFocusEnabled = scrollTallFocusEnabled)
    }.combine(dpadKeyCodes) { state, codes ->
        state.copy(
            dpadUp = codes.up,
            dpadDown = codes.down,
            dpadLeft = codes.left,
            dpadRight = codes.right,
            dpadSelect = codes.select
        )
    }.combine(globalActionKeyCodes) { state, codes ->
        state.copy(
            openNotifications = codes.openNotifications,
            openQuickSettings = codes.openQuickSettings,
            dismissHeadsUp = codes.dismissHeadsUp,
            clearModifierKeyCode = codes.clearModifier
        )
    }.combine(shizukuKeyInjector.state) { state, shizukuState ->
        state.copy(shizukuState = shizukuState)
    }.map { state ->
        state.copy(conflicts = KeyConflicts.find(state.activeKeyBindings))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsState())

    /**
     * Whether to show the first-run hint style dialog: true when no hint style has ever been
     * stored. Starts as null while DataStore loads, so the dialog never flashes on launch for
     * users who already picked a style.
     */
    val showHintStyleOnboarding: StateFlow<Boolean?> = prefs.isQuickJumpHintStyleSet
        .map { isSet -> !isSet }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SetAppEnabled -> launch { prefs.setAppEnabled(action.enabled) }
            is SettingsAction.SetFocusHighlight -> launch { prefs.setFocusHighlightEnabled(action.enabled) }
            is SettingsAction.SetScrollTallFocus -> launch { prefs.setScrollTallFocusEnabled(action.enabled) }
            is SettingsAction.SetDpadMode -> launch { prefs.setDpadModeEnabled(action.enabled) }
            is SettingsAction.SetHintStyle -> setQuickJumpHintStyle(action.style)
            is SettingsAction.SetSwipeMode -> launch { prefs.setSwipeMode(action.mode) }
            is SettingsAction.SetShowGestureCue -> launch { prefs.setShowGestureCue(action.show) }
            is SettingsAction.SetSwipeTrigger -> launch { prefs.setSwipeTrigger(action.trigger) }
            is SettingsAction.SetKey -> launch { bindKey(action.target, action.keyCode) }
            is SettingsAction.SetAppFilterMode -> launch {
                when (action.feature) {
                    AppFilterFeature.FOCUS_HIGHLIGHT -> prefs.setFocusHighlightAppFilterMode(action.mode)
                    AppFilterFeature.TOUCH_LOCK -> prefs.setTouchLockAppFilterMode(action.mode)
                }
            }
            is SettingsAction.SetAppFilterApps -> launch {
                when (action.feature) {
                    AppFilterFeature.FOCUS_HIGHLIGHT -> prefs.setFocusHighlightAppList(action.packages)
                    AppFilterFeature.TOUCH_LOCK -> prefs.setTouchLockAppList(action.packages)
                }
            }
            SettingsAction.RequestShizukuPermission -> shizukuKeyInjector.requestPermission()
            // Navigation - handled by the activity, never forwarded here.
            is SettingsAction.OpenAppFilter,
            SettingsAction.OpenGestures,
            SettingsAction.OpenDpadRemapping,
            SettingsAction.OpenAccessibilitySettings,
            SettingsAction.OpenAppInfo -> Unit
        }
    }

    fun setQuickJumpHintStyle(style: QuickJumpHintStyle) {
        launch { prefs.setQuickJumpHintStyle(style) }
    }

    /**
     * One key, one action: binding a key that another action already uses unbinds it there
     * (the binding dialog warns about this before the user confirms). Hidden bindings count too,
     * so a clash can't reappear when the swipe trigger changes.
     */
    private suspend fun bindKey(target: KeyBindingTarget, keyCode: Int?) {
        if (keyCode != null) {
            uiState.value.keyOwners(target, keyCode)
                .forEach { setKeyCode(it, null) }
        }
        setKeyCode(target, keyCode)
    }

    private suspend fun setKeyCode(target: KeyBindingTarget, keyCode: Int?) {
        when (target) {
            KeyBindingTarget.QUICK_JUMP -> prefs.setQuickJumpKeyCode(keyCode)
            KeyBindingTarget.CLICK_MODIFIER -> prefs.setClickModifierKeyCode(keyCode)
            KeyBindingTarget.JUMP_TO_FIRST -> prefs.setJumpToFirstKeyCode(keyCode)
            KeyBindingTarget.JUMP_TO_LAST -> prefs.setJumpToLastKeyCode(keyCode)
            KeyBindingTarget.TOUCH_LOCK -> prefs.setTouchLockKeyCode(keyCode)
            KeyBindingTarget.SWIPE_MODE -> prefs.setSwipeModeKeyCode(keyCode)
            KeyBindingTarget.SWIPE_MODIFIER -> prefs.setSwipeModifierKeyCode(keyCode)
            KeyBindingTarget.TAP -> prefs.setTapKeyCode(keyCode)
            KeyBindingTarget.SWIPE_UP -> prefs.setSwipeUpKeyCode(keyCode)
            KeyBindingTarget.SWIPE_DOWN -> prefs.setSwipeDownKeyCode(keyCode)
            KeyBindingTarget.SWIPE_LEFT -> prefs.setSwipeLeftKeyCode(keyCode)
            KeyBindingTarget.SWIPE_RIGHT -> prefs.setSwipeRightKeyCode(keyCode)
            KeyBindingTarget.PINCH_OUT -> prefs.setPinchOutKeyCode(keyCode)
            KeyBindingTarget.PINCH_IN -> prefs.setPinchInKeyCode(keyCode)
            KeyBindingTarget.ROTATE_CW -> prefs.setRotateCwKeyCode(keyCode)
            KeyBindingTarget.ROTATE_CCW -> prefs.setRotateCcwKeyCode(keyCode)
            KeyBindingTarget.DPAD_UP -> prefs.setDpadUpKeyCode(keyCode)
            KeyBindingTarget.DPAD_DOWN -> prefs.setDpadDownKeyCode(keyCode)
            KeyBindingTarget.DPAD_LEFT -> prefs.setDpadLeftKeyCode(keyCode)
            KeyBindingTarget.DPAD_RIGHT -> prefs.setDpadRightKeyCode(keyCode)
            KeyBindingTarget.DPAD_SELECT -> prefs.setDpadSelectKeyCode(keyCode)
            KeyBindingTarget.OPEN_NOTIFICATIONS -> prefs.setOpenNotificationsKeyCode(keyCode)
            KeyBindingTarget.OPEN_QUICK_SETTINGS -> prefs.setOpenQuickSettingsKeyCode(keyCode)
            KeyBindingTarget.DISMISS_HEADS_UP -> prefs.setDismissHeadsUpKeyCode(keyCode)
            KeyBindingTarget.CLEAR_MODIFIER -> prefs.setClearModifierKeyCode(keyCode)
        }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    suspend fun loadInstalledApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val packageManager = getApplication<Application>().packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        packageManager.queryIntentActivities(launcherIntent, 0)
            .distinctBy { it.activityInfo.packageName }
            .map { resolveInfo ->
                InstalledApp(
                    packageName = resolveInfo.activityInfo.packageName,
                    label = resolveInfo.loadLabel(packageManager).toString(),
                    icon = resolveInfo.loadIcon(packageManager)
                )
            }
            .sortedBy { it.label.lowercase() }
    }
}

private data class GlobalActionKeyCodes(
    val openNotifications: Int?,
    val openQuickSettings: Int?,
    val dismissHeadsUp: Int?,
    val clearModifier: Int?
)

private data class DpadKeyCodes(
    val up: Int?,
    val down: Int?,
    val left: Int?,
    val right: Int?,
    val select: Int?
)
