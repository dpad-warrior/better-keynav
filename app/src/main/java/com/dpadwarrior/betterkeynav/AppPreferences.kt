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
import com.dpadwarrior.betterkeynav.accessibility.HoldKey
import com.dpadwarrior.betterkeynav.accessibility.OverlayColor
import com.dpadwarrior.betterkeynav.accessibility.OverlayStyle
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpHintStyle
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerAcceleration
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerSpeed
import java.io.StringReader
import java.util.Properties
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "app_prefs")

class AppPreferences(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.dataStore)

    // Every setting is declared through these, so a new one can't be left out of the backup.
    private val booleanKeys = mutableListOf<Preferences.Key<Boolean>>()
    private val intKeys = mutableListOf<Preferences.Key<Int>>()
    private val stringKeys = mutableListOf<Preferences.Key<String>>()
    private val stringSetKeys = mutableListOf<Preferences.Key<Set<String>>>()

    private fun booleanSetting(name: String) = booleanPreferencesKey(name).also { booleanKeys += it }
    private fun intSetting(name: String) = intPreferencesKey(name).also { intKeys += it }
    private fun stringSetting(name: String) = stringPreferencesKey(name).also { stringKeys += it }
    private fun stringSetSetting(name: String) = stringSetPreferencesKey(name).also { stringSetKeys += it }

    private val APP_ENABLED = booleanSetting("app_enabled")
    private val FOCUS_HIGHLIGHT_ENABLED = booleanSetting("focus_highlight_enabled")
    private val FOCUS_HIGHLIGHT_APP_FILTER_MODE = stringSetting("focus_highlight_app_filter_mode")
    private val FOCUS_HIGHLIGHT_APP_LIST = stringSetSetting("focus_highlight_app_list")
    private val DPAD_MODE_ENABLED = booleanSetting("dpad_mode_enabled")
    private val SCROLL_TALL_FOCUS_ENABLED = booleanSetting("scroll_tall_focus_enabled")
    private val JUMP_TO_FIRST_KEY_CODE = intSetting("jump_to_first_key_code")
    private val JUMP_TO_LAST_KEY_CODE = intSetting("jump_to_last_key_code")
    private val QUICK_JUMP_KEY_CODE = intSetting("quick_jump_key_code")
    private val QUICK_JUMP_HINT_STYLE = stringSetting("quick_jump_hint_style")
    // Replaces the old "click_mode_key_code" toggle binding, which is intentionally not migrated:
    // a toggle key (often a letter or STAR) makes a poor held modifier.
    private val CLICK_MODIFIER_KEY_CODE = intSetting("click_modifier_key_code")
    private val HINT_TAP_ACTION = stringSetting("hint_tap_action")
    private val HINT_HOLD_ACTION = stringSetting("hint_hold_action")
    private val OVERLAY_COLOR = stringSetting("overlay_color")
    private val OVERLAY_OPACITY = intSetting("overlay_opacity")
    private val SIMULATED_TAP_APP_FILTER_MODE = stringSetting("simulated_tap_app_filter_mode")
    private val SIMULATED_TAP_APP_LIST = stringSetSetting("simulated_tap_app_list")
    private val OK_KEY_CODE = intSetting("ok_key_code")
    private val OK_TOUCH_APP_FILTER_MODE = stringSetting("ok_touch_app_filter_mode")
    private val OK_TOUCH_APP_LIST = stringSetSetting("ok_touch_app_list")
    private val GESTURE_KEY_CODE = intSetting("gesture_key_code")
    private val GESTURE_KEEP_OPEN = booleanSetting("gesture_keep_open")
    private val POINTER_KEY_CODE = intSetting("pointer_key_code")
    private val POINTER_SPEED = stringSetting("pointer_speed")
    private val POINTER_ACCELERATION = stringSetting("pointer_acceleration")
    private val POINTER_EDGE_SCROLL = booleanSetting("pointer_edge_scroll")
    private val PAUSE_DURING_CALLS = booleanSetting("pause_during_calls")
    private val TOUCH_LOCK_KEY_CODE = intSetting("touch_lock_key_code")
    private val TOUCH_LOCK_APP_FILTER_MODE = stringSetting("touch_lock_app_filter_mode")
    private val TOUCH_LOCK_APP_LIST = stringSetSetting("touch_lock_app_list")
    private val DPAD_UP_KEY_CODE = intSetting("dpad_up_key_code")
    private val DPAD_DOWN_KEY_CODE = intSetting("dpad_down_key_code")
    private val DPAD_LEFT_KEY_CODE = intSetting("dpad_left_key_code")
    private val DPAD_RIGHT_KEY_CODE = intSetting("dpad_right_key_code")
    private val DPAD_SELECT_KEY_CODE = intSetting("dpad_select_key_code")
    private val OPEN_NOTIFICATIONS_KEY_CODE = intSetting("open_notifications_key_code")
    private val OPEN_QUICK_SETTINGS_KEY_CODE = intSetting("open_quick_settings_key_code")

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

    val pointerKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[POINTER_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val pointerSpeed: Flow<PointerSpeed> =
        dataStore.data.map { prefs ->
            PointerSpeed.entries.firstOrNull { it.name == prefs[POINTER_SPEED] } ?: PointerSpeed.NORMAL
        }

    val pointerAcceleration: Flow<PointerAcceleration> =
        dataStore.data.map { prefs ->
            PointerAcceleration.entries.firstOrNull { it.name == prefs[POINTER_ACCELERATION] }
                ?: PointerAcceleration.NORMAL
        }

    val pointerEdgeScroll: Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[POINTER_EDGE_SCROLL] ?: true }

    val isPausedDuringCalls: Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[PAUSE_DURING_CALLS] ?: true }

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

    suspend fun setPointerKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[POINTER_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setPointerSpeed(speed: PointerSpeed) {
        dataStore.edit { prefs -> prefs[POINTER_SPEED] = speed.name }
    }

    suspend fun setPointerAcceleration(acceleration: PointerAcceleration) {
        dataStore.edit { prefs -> prefs[POINTER_ACCELERATION] = acceleration.name }
    }

    suspend fun setPointerEdgeScroll(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[POINTER_EDGE_SCROLL] = enabled }
    }

    suspend fun setPausedDuringCalls(paused: Boolean) {
        dataStore.edit { prefs -> prefs[PAUSE_DURING_CALLS] = paused }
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

    /** Every setting that was ever changed, as the text of a backup file. */
    suspend fun export(): String {
        val prefs = dataStore.data.first()
        val lines = booleanKeys.mapNotNull { key -> prefs[key]?.let { "${key.name}=$it" } } +
            intKeys.mapNotNull { key -> prefs[key]?.let { "${key.name}=$it" } } +
            stringKeys.mapNotNull { key -> prefs[key]?.let { "${key.name}=$it" } } +
            stringSetKeys.mapNotNull { key -> prefs[key]?.let { "${key.name}=${it.sorted().joinToString(",")}" } }
        return (listOf("# DumbKeyNav settings", "$BACKUP_FORMAT=1") + lines.sorted())
            .joinToString("\n", postfix = "\n")
    }

    /**
     * Replaces every setting with those of a backup made by [export]; the ones it doesn't name go
     * back to their defaults. Returns false, changing nothing, if [text] isn't a backup.
     *
     * The file may come from someone else or have been edited, so what makes no sense is skipped.
     */
    suspend fun restore(text: String): Boolean {
        val values = parseBackup(text) ?: return false
        dataStore.edit { prefs ->
            prefs.clear()
            for (key in booleanKeys) values[key.name]?.toBooleanStrictOrNull()?.let { prefs[key] = it }
            for (key in intKeys) values[key.name]?.toIntOrNull()?.takeIf { isValid(key, it) }?.let { prefs[key] = it }
            for (key in stringKeys) values[key.name]?.takeIf { ENUM_NAME.matches(it) }?.let { prefs[key] = it }
            for (key in stringSetKeys) values[key.name]?.let { list ->
                prefs[key] = list.split(",").map { it.trim() }.filter { PACKAGE_NAME.matches(it) }.toSet()
            }
        }
        return true
    }

    // Back can't be bound in the app either: without it there'd be no way out of most screens.
    private fun isValid(key: Preferences.Key<Int>, value: Int): Boolean =
        if (key == OVERLAY_OPACITY) value in OverlayStyle.MIN_OPACITY..100
        else value == NO_BINDING || (value > 0 && HoldKey.keyCodeOf(value) != KeyEvent.KEYCODE_BACK &&
            (!HoldKey.isHold(value) || key in holdableKeys))

    /** Those a held key can be bound to, as KeyBindingTarget.canBeHeld says in the app. */
    private val holdableKeys = setOf(
        QUICK_JUMP_KEY_CODE, POINTER_KEY_CODE, GESTURE_KEY_CODE, JUMP_TO_FIRST_KEY_CODE,
        JUMP_TO_LAST_KEY_CODE, OPEN_NOTIFICATIONS_KEY_CODE, OPEN_QUICK_SETTINGS_KEY_CODE,
    )

    private fun parseBackup(text: String): Map<String, String>? {
        val lines = Properties()
        try {
            lines.load(StringReader(text.removePrefix("\uFEFF")))
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (lines.getProperty(BACKUP_FORMAT)?.trim()?.toIntOrNull() == null) return null
        return lines.stringPropertyNames().associateWith { lines.getProperty(it).trim() }
    }

    private companion object {
        const val BACKUP_FORMAT = "dumbkeynav_backup"
        val ENUM_NAME = Regex("[A-Z_]+")
        val PACKAGE_NAME = Regex("[A-Za-z0-9_.]+")
    }
}
