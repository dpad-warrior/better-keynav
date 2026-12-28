package com.dpadwarrior.betterkeynav.views.main.settings

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dpadwarrior.betterkeynav.BetterKeyNav
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpHintStyle
import java.io.IOException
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
        prefs.openQuickSettingsKeyCode
    ) { notifications, quickSettings -> GlobalActionKeyCodes(notifications, quickSettings) }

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
    }.combine(prefs.hintTapAction) { state, action ->
        state.copy(hintTapAction = action)
    }.combine(prefs.hintHoldAction) { state, action ->
        state.copy(hintHoldAction = action)
    }.combine(prefs.overlayStyle) { state, style ->
        state.copy(overlayStyle = style)
    }.combine(prefs.simulatedTapAppFilterMode) { state, mode ->
        state.copy(simulatedTapAppFilterMode = mode)
    }.combine(prefs.simulatedTapAppList) { state, packages ->
        state.copy(simulatedTapAppList = packages)
    }.combine(prefs.okKeyCode) { state, okKeyCode ->
        state.copy(okKeyCode = okKeyCode)
    }.combine(prefs.okTouchAppFilterMode) { state, mode ->
        state.copy(okTouchAppFilterMode = mode)
    }.combine(prefs.okTouchAppList) { state, packages ->
        state.copy(okTouchAppList = packages)
    }.combine(prefs.gestureKeyCode) { state, gestureKeyCode ->
        state.copy(gestureKeyCode = gestureKeyCode)
    }.combine(prefs.isGestureKeepOpen) { state, gestureKeepOpen ->
        state.copy(gestureKeepOpen = gestureKeepOpen)
    }.combine(prefs.pointerKeyCode) { state, pointerKeyCode ->
        state.copy(pointerKeyCode = pointerKeyCode)
    }.combine(prefs.pointerSpeed) { state, speed ->
        state.copy(pointerSpeed = speed)
    }.combine(prefs.pointerAcceleration) { state, acceleration ->
        state.copy(pointerAcceleration = acceleration)
    }.combine(prefs.pointerEdgeScroll) { state, enabled ->
        state.copy(pointerEdgeScroll = enabled)
    }.combine(prefs.isPausedDuringCalls) { state, pauseDuringCalls ->
        state.copy(pauseDuringCalls = pauseDuringCalls)
    }.combine(prefs.touchLockKeyCode) { state, touchLockKeyCode ->
        state.copy(touchLockKeyCode = touchLockKeyCode)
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
            openQuickSettings = codes.openQuickSettings
        )
    }.combine(shizukuKeyInjector.state) { state, shizukuState ->
        state.copy(shizukuState = shizukuState)
    }.map { state ->
        state.copy(conflicts = KeyConflicts.find(state.keyBindings))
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
            is SettingsAction.SetPauseDuringCalls -> launch { prefs.setPausedDuringCalls(action.enabled) }
            is SettingsAction.SetGestureKeepOpen -> launch { prefs.setGestureKeepOpen(action.enabled) }
            is SettingsAction.SetScrollTallFocus -> launch { prefs.setScrollTallFocusEnabled(action.enabled) }
            is SettingsAction.SetDpadMode -> launch { prefs.setDpadModeEnabled(action.enabled) }
            is SettingsAction.SetHintStyle -> setQuickJumpHintStyle(action.style)
            is SettingsAction.SetHintTapAction -> launch { prefs.setHintTapAction(action.action) }
            is SettingsAction.SetHintHoldAction -> launch { prefs.setHintHoldAction(action.action) }
            is SettingsAction.SetPointerSpeed -> launch { prefs.setPointerSpeed(action.speed) }
            is SettingsAction.SetPointerAcceleration -> launch { prefs.setPointerAcceleration(action.acceleration) }
            is SettingsAction.SetPointerEdgeScroll -> launch { prefs.setPointerEdgeScroll(action.enabled) }
            is SettingsAction.SetOverlayColor -> launch { prefs.setOverlayColor(action.color) }
            is SettingsAction.SetOverlayOpacity -> launch { prefs.setOverlayOpacity(action.percent) }
            is SettingsAction.SetKey -> launch { bindKey(action.target, action.keyCode) }
            is SettingsAction.SetAppFilterMode -> launch {
                when (action.feature) {
                    AppFilterFeature.FOCUS_HIGHLIGHT -> prefs.setFocusHighlightAppFilterMode(action.mode)
                    AppFilterFeature.TOUCH_LOCK -> prefs.setTouchLockAppFilterMode(action.mode)
                    AppFilterFeature.SIMULATED_TAP -> prefs.setSimulatedTapAppFilterMode(action.mode)
                    AppFilterFeature.OK_TOUCH -> prefs.setOkTouchAppFilterMode(action.mode)
                }
            }
            is SettingsAction.SetAppFilterApps -> launch {
                when (action.feature) {
                    AppFilterFeature.FOCUS_HIGHLIGHT -> prefs.setFocusHighlightAppList(action.packages)
                    AppFilterFeature.TOUCH_LOCK -> prefs.setTouchLockAppList(action.packages)
                    AppFilterFeature.SIMULATED_TAP -> prefs.setSimulatedTapAppList(action.packages)
                    AppFilterFeature.OK_TOUCH -> prefs.setOkTouchAppList(action.packages)
                }
            }
            SettingsAction.RequestShizukuPermission -> shizukuKeyInjector.requestPermission()
            // Navigation - handled by the activity, never forwarded here.
            is SettingsAction.OpenPage,
            is SettingsAction.OpenAppFilter,
            SettingsAction.OpenAccessibilitySettings,
            SettingsAction.OpenAppInfo,
            SettingsAction.SaveBackup,
            SettingsAction.RestoreBackup -> Unit
        }
    }

    /** Writes every setting to [file]. Returns whether it worked. */
    suspend fun saveBackup(file: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val text = prefs.export()
            val output = getApplication<Application>().contentResolver.openOutputStream(file, "wt")
            output?.use { it.write(text.toByteArray()) } != null
        } catch (e: IOException) {
            Log.w("BetterKeyNav", "Couldn't save the backup", e)
            false
        } catch (e: SecurityException) {
            Log.w("BetterKeyNav", "Couldn't save the backup", e)
            false
        }
    }

    /** Replaces every setting with the ones in [file]. Returns whether it was a backup. */
    suspend fun restoreBackup(file: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val input = getApplication<Application>().contentResolver.openInputStream(file)
            // The picker lists every file: stop early if this one is far too big for a backup.
            val bytes = input?.use { stream ->
                val buffer = ByteArray(MAX_BACKUP_BYTES + 1)
                var size = 0
                while (size < buffer.size) {
                    val read = stream.read(buffer, size, buffer.size - size)
                    if (read < 0) break
                    size += read
                }
                buffer.copyOf(size)
            }
            bytes != null && bytes.size <= MAX_BACKUP_BYTES && prefs.restore(String(bytes))
        } catch (e: IOException) {
            Log.w("BetterKeyNav", "Couldn't read the backup", e)
            false
        } catch (e: SecurityException) {
            Log.w("BetterKeyNav", "Couldn't read the backup", e)
            false
        }
    }

    fun setQuickJumpHintStyle(style: QuickJumpHintStyle) {
        launch { prefs.setQuickJumpHintStyle(style) }
    }

    /**
     * One key, one action: binding a key that another action already uses unbinds it there
     * (the binding dialog warns about this before the user confirms).
     */
    private suspend fun bindKey(target: KeyBindingTarget, keyCode: Int?) {
        if (keyCode != null) {
            KeyConflicts.ownersOf(keyCode, uiState.value.keyBindings, except = target)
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
            KeyBindingTarget.OK -> prefs.setOkKeyCode(keyCode)
            KeyBindingTarget.TOUCH_LOCK -> prefs.setTouchLockKeyCode(keyCode)
            KeyBindingTarget.GESTURE -> prefs.setGestureKeyCode(keyCode)
            KeyBindingTarget.POINTER -> prefs.setPointerKeyCode(keyCode)
            KeyBindingTarget.DPAD_UP -> prefs.setDpadUpKeyCode(keyCode)
            KeyBindingTarget.DPAD_DOWN -> prefs.setDpadDownKeyCode(keyCode)
            KeyBindingTarget.DPAD_LEFT -> prefs.setDpadLeftKeyCode(keyCode)
            KeyBindingTarget.DPAD_RIGHT -> prefs.setDpadRightKeyCode(keyCode)
            KeyBindingTarget.DPAD_SELECT -> prefs.setDpadSelectKeyCode(keyCode)
            KeyBindingTarget.OPEN_NOTIFICATIONS -> prefs.setOpenNotificationsKeyCode(keyCode)
            KeyBindingTarget.OPEN_QUICK_SETTINGS -> prefs.setOpenQuickSettingsKeyCode(keyCode)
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

private const val MAX_BACKUP_BYTES = 256 * 1024

private data class GlobalActionKeyCodes(
    val openNotifications: Int?,
    val openQuickSettings: Int?
)

private data class DpadKeyCodes(
    val up: Int?,
    val down: Int?,
    val left: Int?,
    val right: Int?,
    val select: Int?
)
