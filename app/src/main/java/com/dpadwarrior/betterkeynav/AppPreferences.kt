package com.dpadwarrior.betterkeynav

import android.content.Context
import android.view.KeyEvent
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dpadwarrior.betterkeynav.accessibility.AppFilterMode
import com.dpadwarrior.betterkeynav.accessibility.HintAction
import com.dpadwarrior.betterkeynav.accessibility.HintHoldAction
import com.dpadwarrior.betterkeynav.accessibility.OverlayColor
import com.dpadwarrior.betterkeynav.accessibility.OverlayStyle
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpHintStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "app_prefs")

class AppPreferences(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.dataStore)

    private val APP_ENABLED = booleanPreferencesKey("app_enabled")
    private val FOCUS_HIGHLIGHT_ENABLED = booleanPreferencesKey("focus_highlight_enabled")
    private val FOCUS_HIGHLIGHT_APP_FILTER_MODE = stringPreferencesKey("focus_highlight_app_filter_mode")
    private val FOCUS_HIGHLIGHT_APP_LIST = stringSetPreferencesKey("focus_highlight_app_list")
    private val DPAD_MODE_ENABLED = booleanPreferencesKey("dpad_mode_enabled")
    private val SCROLL_TALL_FOCUS_ENABLED = booleanPreferencesKey("scroll_tall_focus_enabled")
    private val JUMP_TO_FIRST_KEY_CODE = intPreferencesKey("jump_to_first_key_code")
    private val JUMP_TO_LAST_KEY_CODE = intPreferencesKey("jump_to_last_key_code")
    private val QUICK_JUMP_KEY_CODE = intPreferencesKey("quick_jump_key_code")
    private val QUICK_JUMP_HINT_STYLE = stringPreferencesKey("quick_jump_hint_style")
    // Replaces the old "click_mode_key_code" toggle binding, which is intentionally not migrated:
    // a toggle key (often a letter or STAR) makes a poor held modifier.
    private val CLICK_MODIFIER_KEY_CODE = intPreferencesKey("click_modifier_key_code")
    private val HINT_TAP_ACTION = stringPreferencesKey("hint_tap_action")
    private val HINT_HOLD_ACTION = stringPreferencesKey("hint_hold_action")
    private val OVERLAY_COLOR = stringPreferencesKey("overlay_color")
    private val OVERLAY_OPACITY = intPreferencesKey("overlay_opacity")
    private val SIMULATED_TAP_APP_FILTER_MODE = stringPreferencesKey("simulated_tap_app_filter_mode")
    private val SIMULATED_TAP_APP_LIST = stringSetPreferencesKey("simulated_tap_app_list")
    private val OK_KEY_CODE = intPreferencesKey("ok_key_code")
    private val OK_TOUCH_APP_FILTER_MODE = stringPreferencesKey("ok_touch_app_filter_mode")
    private val OK_TOUCH_APP_LIST = stringSetPreferencesKey("ok_touch_app_list")
    private val GESTURE_KEY_CODE = intPreferencesKey("gesture_key_code")
    private val GESTURE_KEEP_OPEN = booleanPreferencesKey("gesture_keep_open")
    private val TOUCH_LOCK_KEY_CODE = intPreferencesKey("touch_lock_key_code")
    private val TOUCH_LOCK_APP_FILTER_MODE = stringPreferencesKey("touch_lock_app_filter_mode")
    private val TOUCH_LOCK_APP_LIST = stringSetPreferencesKey("touch_lock_app_list")
    private val DPAD_UP_KEY_CODE = intPreferencesKey("dpad_up_key_code")
    private val DPAD_DOWN_KEY_CODE = intPreferencesKey("dpad_down_key_code")
    private val DPAD_LEFT_KEY_CODE = intPreferencesKey("dpad_left_key_code")
    private val DPAD_RIGHT_KEY_CODE = intPreferencesKey("dpad_right_key_code")
    private val DPAD_SELECT_KEY_CODE = intPreferencesKey("dpad_select_key_code")
    private val OPEN_NOTIFICATIONS_KEY_CODE = intPreferencesKey("open_notifications_key_code")
    private val OPEN_QUICK_SETTINGS_KEY_CODE = intPreferencesKey("open_quick_settings_key_code")

    private val NO_BINDING = -1

    val isAppEnabled: Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[APP_ENABLED] ?: true }

    val isFocusHighlightEnabled: Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[FOCUS_HIGHLIGHT_ENABLED] ?: false }

    val focusHighlightAppFilterMode: Flow<AppFilterMode> =
        dataStore.data.map { prefs ->
            prefs[FOCUS_HIGHLIGHT_APP_FILTER_MODE]?.let { stored ->
                AppFilterMode.entries.firstOrNull { it.name == stored }
            } ?: AppFilterMode.ALL_EXCEPT_SELECTED
        }

    val focusHighlightAppList: Flow<Set<String>> =
        dataStore.data.map { prefs -> prefs[FOCUS_HIGHLIGHT_APP_LIST] ?: emptySet() }

    val isDpadModeEnabled: Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[DPAD_MODE_ENABLED] ?: true }

    val isScrollTallFocusEnabled: Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[SCROLL_TALL_FOCUS_ENABLED] ?: true }

    val jumpToFirstKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[JUMP_TO_FIRST_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val jumpToLastKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[JUMP_TO_LAST_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val quickJumpKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[QUICK_JUMP_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val quickJumpHintStyle: Flow<QuickJumpHintStyle> =
        dataStore.data.map { prefs ->
            prefs[QUICK_JUMP_HINT_STYLE]?.let { stored ->
                QuickJumpHintStyle.entries.firstOrNull { it.name == stored }
            } ?: QuickJumpHintStyle.NUMBERS
        }

    // True once the user has picked a hint style (first-run dialog or settings). A fresh install
    // has nothing stored, which is what triggers the first-run hint style dialog.
    val isQuickJumpHintStyleSet: Flow<Boolean> =
        dataStore.data.map { prefs -> prefs.contains(QUICK_JUMP_HINT_STYLE) }

    val clickModifierKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[CLICK_MODIFIER_KEY_CODE]?.takeIf { it != NO_BINDING } }

    // Only focus or click: a long press is a hold action, never what a tap does.
    val hintTapAction: Flow<HintAction> =
        dataStore.data.map { prefs ->
            when (prefs[HINT_TAP_ACTION]) {
                HintAction.CLICK.name -> HintAction.CLICK
                else -> HintAction.FOCUS
            }
        }

    val hintHoldAction: Flow<HintHoldAction> =
        dataStore.data.map { prefs ->
            prefs[HINT_HOLD_ACTION]?.let { stored ->
                HintHoldAction.entries.firstOrNull { it.name == stored }
            } ?: HintHoldAction.LONG_PRESS
        }

    val overlayStyle: Flow<OverlayStyle> =
        dataStore.data.map { prefs ->
            OverlayStyle(
                color = prefs[OVERLAY_COLOR]?.let { stored ->
                    OverlayColor.entries.firstOrNull { it.name == stored }
                } ?: OverlayColor.THEME,
                opacityPercent = (prefs[OVERLAY_OPACITY] ?: 100).coerceIn(OverlayStyle.MIN_OPACITY, 100),
            )
        }

    // Off until the user picks apps: unlike the other filters, the default is "only selected".
    val simulatedTapAppFilterMode: Flow<AppFilterMode> =
        dataStore.data.map { prefs ->
            prefs[SIMULATED_TAP_APP_FILTER_MODE]?.let { stored ->
                AppFilterMode.entries.firstOrNull { it.name == stored }
            } ?: AppFilterMode.ONLY_SELECTED
        }

    val simulatedTapAppList: Flow<Set<String>> =
        dataStore.data.map { prefs -> prefs[SIMULATED_TAP_APP_LIST] ?: emptySet() }

    // The only key with a default: every D-pad has it, and it does nothing until apps are picked.
    val okKeyCode: Flow<Int?> =
        dataStore.data.map { prefs ->
            (prefs[OK_KEY_CODE] ?: KeyEvent.KEYCODE_DPAD_CENTER).takeIf { it != NO_BINDING }
        }

    val okTouchAppFilterMode: Flow<AppFilterMode> =
        dataStore.data.map { prefs ->
            prefs[OK_TOUCH_APP_FILTER_MODE]?.let { stored ->
                AppFilterMode.entries.firstOrNull { it.name == stored }
            } ?: AppFilterMode.ONLY_SELECTED
        }

    val okTouchAppList: Flow<Set<String>> =
        dataStore.data.map { prefs -> prefs[OK_TOUCH_APP_LIST] ?: emptySet() }

    val gestureKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[GESTURE_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val isGestureKeepOpen: Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[GESTURE_KEEP_OPEN] ?: false }

    val touchLockKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[TOUCH_LOCK_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val touchLockAppFilterMode: Flow<AppFilterMode> =
        dataStore.data.map { prefs ->
            prefs[TOUCH_LOCK_APP_FILTER_MODE]?.let { stored ->
                AppFilterMode.entries.firstOrNull { it.name == stored }
            } ?: AppFilterMode.ALL_EXCEPT_SELECTED
        }

    val touchLockAppList: Flow<Set<String>> =
        dataStore.data.map { prefs -> prefs[TOUCH_LOCK_APP_LIST] ?: emptySet() }

    val dpadUpKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[DPAD_UP_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val dpadDownKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[DPAD_DOWN_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val dpadLeftKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[DPAD_LEFT_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val dpadRightKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[DPAD_RIGHT_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val dpadSelectKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[DPAD_SELECT_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val openNotificationsKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[OPEN_NOTIFICATIONS_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val openQuickSettingsKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[OPEN_QUICK_SETTINGS_KEY_CODE]?.takeIf { it != NO_BINDING } }

    suspend fun setAppEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[APP_ENABLED] = enabled }
    }

    suspend fun setFocusHighlightEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[FOCUS_HIGHLIGHT_ENABLED] = enabled }
    }

    suspend fun setFocusHighlightAppFilterMode(mode: AppFilterMode) {
        dataStore.edit { prefs -> prefs[FOCUS_HIGHLIGHT_APP_FILTER_MODE] = mode.name }
    }

    suspend fun setFocusHighlightAppList(packages: Set<String>) {
        dataStore.edit { prefs -> prefs[FOCUS_HIGHLIGHT_APP_LIST] = packages }
    }

    suspend fun setDpadModeEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[DPAD_MODE_ENABLED] = enabled }
    }

    suspend fun setScrollTallFocusEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[SCROLL_TALL_FOCUS_ENABLED] = enabled }
    }

    suspend fun setJumpToFirstKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[JUMP_TO_FIRST_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setJumpToLastKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[JUMP_TO_LAST_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setQuickJumpKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[QUICK_JUMP_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setQuickJumpHintStyle(style: QuickJumpHintStyle) {
        dataStore.edit { prefs -> prefs[QUICK_JUMP_HINT_STYLE] = style.name }
    }

    suspend fun setClickModifierKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[CLICK_MODIFIER_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setHintTapAction(action: HintAction) {
        require(action != HintAction.LONG_CLICK) { "A tap only focuses or clicks" }
        dataStore.edit { prefs -> prefs[HINT_TAP_ACTION] = action.name }
    }

    suspend fun setHintHoldAction(action: HintHoldAction) {
        dataStore.edit { prefs -> prefs[HINT_HOLD_ACTION] = action.name }
    }

    suspend fun setOverlayColor(color: OverlayColor) {
        dataStore.edit { prefs -> prefs[OVERLAY_COLOR] = color.name }
    }

    suspend fun setOverlayOpacity(percent: Int) {
        dataStore.edit { prefs -> prefs[OVERLAY_OPACITY] = percent.coerceIn(OverlayStyle.MIN_OPACITY, 100) }
    }

    suspend fun setSimulatedTapAppFilterMode(mode: AppFilterMode) {
        dataStore.edit { prefs -> prefs[SIMULATED_TAP_APP_FILTER_MODE] = mode.name }
    }

    suspend fun setSimulatedTapAppList(packages: Set<String>) {
        dataStore.edit { prefs -> prefs[SIMULATED_TAP_APP_LIST] = packages }
    }

    suspend fun setOkKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[OK_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setOkTouchAppFilterMode(mode: AppFilterMode) {
        dataStore.edit { prefs -> prefs[OK_TOUCH_APP_FILTER_MODE] = mode.name }
    }

    suspend fun setOkTouchAppList(packages: Set<String>) {
        dataStore.edit { prefs -> prefs[OK_TOUCH_APP_LIST] = packages }
    }

    suspend fun setGestureKeepOpen(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[GESTURE_KEEP_OPEN] = enabled }
    }

    suspend fun setGestureKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[GESTURE_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setTouchLockKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[TOUCH_LOCK_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setTouchLockAppFilterMode(mode: AppFilterMode) {
        dataStore.edit { prefs -> prefs[TOUCH_LOCK_APP_FILTER_MODE] = mode.name }
    }

    suspend fun setTouchLockAppList(packages: Set<String>) {
        dataStore.edit { prefs -> prefs[TOUCH_LOCK_APP_LIST] = packages }
    }

    suspend fun setDpadUpKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[DPAD_UP_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setDpadDownKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[DPAD_DOWN_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setDpadLeftKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[DPAD_LEFT_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setDpadRightKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[DPAD_RIGHT_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setDpadSelectKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[DPAD_SELECT_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setOpenNotificationsKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[OPEN_NOTIFICATIONS_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setOpenQuickSettingsKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[OPEN_QUICK_SETTINGS_KEY_CODE] = keyCode ?: NO_BINDING }
    }
}
