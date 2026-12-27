package com.dpadwarrior.betterkeynav

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dpadwarrior.betterkeynav.accessibility.AppFilterMode
import com.dpadwarrior.betterkeynav.accessibility.LockedGestureRoute
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpHintStyle
import com.dpadwarrior.betterkeynav.accessibility.SwipeMode
import com.dpadwarrior.betterkeynav.accessibility.SwipeTrigger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "app_prefs",
    produceMigrations = { listOf(RemoveOpenQuickSettingsBinding) },
)

// Deletes the stored binding of the removed "Open quick settings" key, which would otherwise stay orphaned.
internal object RemoveOpenQuickSettingsBinding : DataMigration<Preferences> {
    private val OPEN_QUICK_SETTINGS_KEY_CODE = intPreferencesKey("open_quick_settings_key_code")

    override suspend fun shouldMigrate(currentData: Preferences): Boolean =
        OPEN_QUICK_SETTINGS_KEY_CODE in currentData

    override suspend fun migrate(currentData: Preferences): Preferences =
        currentData.toMutablePreferences().apply { remove(OPEN_QUICK_SETTINGS_KEY_CODE) }.toPreferences()

    override suspend fun cleanUp() = Unit
}

class AppPreferences(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.dataStore)

    private val APP_ENABLED = booleanPreferencesKey("app_enabled")
    private val FOCUS_HIGHLIGHT_ENABLED = booleanPreferencesKey("focus_highlight_enabled")
    private val SHOW_GESTURE_CUE = booleanPreferencesKey("show_gesture_cue")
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
    private val TOUCH_LOCK_KEY_CODE = intPreferencesKey("touch_lock_key_code")
    private val TOUCH_LOCK_APP_FILTER_MODE = stringPreferencesKey("touch_lock_app_filter_mode")
    private val TOUCH_LOCK_APP_LIST = stringSetPreferencesKey("touch_lock_app_list")
    private val LOCKED_GESTURE_ROUTE = stringPreferencesKey("locked_gesture_route")
    private val SWIPE_MODE = stringPreferencesKey("swipe_mode")
    private val SWIPE_TRIGGER = stringPreferencesKey("swipe_trigger")
    private val SWIPE_MODE_KEY_CODE = intPreferencesKey("swipe_mode_key_code")
    private val SWIPE_MODIFIER_KEY_CODE = intPreferencesKey("swipe_modifier_key_code")
    private val TAP_KEY_CODE = intPreferencesKey("tap_key_code")
    private val SWIPE_UP_KEY_CODE = intPreferencesKey("swipe_up_key_code")
    private val SWIPE_DOWN_KEY_CODE = intPreferencesKey("swipe_down_key_code")
    private val SWIPE_LEFT_KEY_CODE = intPreferencesKey("swipe_left_key_code")
    private val SWIPE_RIGHT_KEY_CODE = intPreferencesKey("swipe_right_key_code")
    private val PINCH_OUT_KEY_CODE = intPreferencesKey("pinch_out_key_code")
    private val PINCH_IN_KEY_CODE = intPreferencesKey("pinch_in_key_code")
    private val ROTATE_CW_KEY_CODE = intPreferencesKey("rotate_cw_key_code")
    private val ROTATE_CCW_KEY_CODE = intPreferencesKey("rotate_ccw_key_code")
    private val DPAD_UP_KEY_CODE = intPreferencesKey("dpad_up_key_code")
    private val DPAD_DOWN_KEY_CODE = intPreferencesKey("dpad_down_key_code")
    private val DPAD_LEFT_KEY_CODE = intPreferencesKey("dpad_left_key_code")
    private val DPAD_RIGHT_KEY_CODE = intPreferencesKey("dpad_right_key_code")
    private val DPAD_SELECT_KEY_CODE = intPreferencesKey("dpad_select_key_code")
    private val OPEN_NOTIFICATIONS_KEY_CODE = intPreferencesKey("open_notifications_key_code")
    private val DISMISS_HEADS_UP_KEY_CODE = intPreferencesKey("dismiss_heads_up_key_code")
    private val CLEAR_MODIFIER_KEY_CODE = intPreferencesKey("clear_modifier_key_code")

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

    val touchLockKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[TOUCH_LOCK_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val lockedGestureRoute: Flow<LockedGestureRoute> =
        dataStore.data.map { prefs ->
            prefs[LOCKED_GESTURE_ROUTE]?.let { stored -> LockedGestureRoute.entries.firstOrNull { it.name == stored } }
                ?: LockedGestureRoute.PAUSE_LOCK
        }

    val swipeMode: Flow<SwipeMode> =
        dataStore.data.map { prefs ->
            prefs[SWIPE_MODE]?.let { stored -> SwipeMode.entries.firstOrNull { it.name == stored } }
                ?: SwipeMode.HOLD
        }

    val showGestureCue: Flow<Boolean> =
        dataStore.data.map { prefs -> prefs[SHOW_GESTURE_CUE] ?: true }

    val swipeTrigger: Flow<SwipeTrigger> =
        dataStore.data.map { prefs ->
            prefs[SWIPE_TRIGGER]?.let { stored -> SwipeTrigger.entries.firstOrNull { it.name == stored } }
                ?: SwipeTrigger.DEDICATED
        }

    val swipeModeKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[SWIPE_MODE_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val swipeModifierKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[SWIPE_MODIFIER_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val tapKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[TAP_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val swipeUpKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[SWIPE_UP_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val swipeDownKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[SWIPE_DOWN_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val swipeLeftKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[SWIPE_LEFT_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val swipeRightKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[SWIPE_RIGHT_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val pinchOutKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[PINCH_OUT_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val pinchInKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[PINCH_IN_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val rotateCwKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[ROTATE_CW_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val rotateCcwKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[ROTATE_CCW_KEY_CODE]?.takeIf { it != NO_BINDING } }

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

    val dismissHeadsUpKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[DISMISS_HEADS_UP_KEY_CODE]?.takeIf { it != NO_BINDING } }

    val clearModifierKeyCode: Flow<Int?> =
        dataStore.data.map { prefs -> prefs[CLEAR_MODIFIER_KEY_CODE]?.takeIf { it != NO_BINDING } }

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

    suspend fun setTouchLockKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[TOUCH_LOCK_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setLockedGestureRoute(route: LockedGestureRoute) {
        dataStore.edit { prefs -> prefs[LOCKED_GESTURE_ROUTE] = route.name }
    }

    suspend fun setSwipeMode(mode: SwipeMode) {
        dataStore.edit { prefs -> prefs[SWIPE_MODE] = mode.name }
    }

    suspend fun setShowGestureCue(show: Boolean) {
        dataStore.edit { prefs -> prefs[SHOW_GESTURE_CUE] = show }
    }

    suspend fun setSwipeTrigger(trigger: SwipeTrigger) {
        dataStore.edit { prefs -> prefs[SWIPE_TRIGGER] = trigger.name }
    }

    suspend fun setSwipeModeKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[SWIPE_MODE_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setSwipeModifierKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[SWIPE_MODIFIER_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setTapKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[TAP_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setSwipeUpKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[SWIPE_UP_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setSwipeDownKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[SWIPE_DOWN_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setSwipeLeftKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[SWIPE_LEFT_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setSwipeRightKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[SWIPE_RIGHT_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setPinchOutKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[PINCH_OUT_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setPinchInKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[PINCH_IN_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setRotateCwKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[ROTATE_CW_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setRotateCcwKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[ROTATE_CCW_KEY_CODE] = keyCode ?: NO_BINDING }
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

    suspend fun setDismissHeadsUpKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[DISMISS_HEADS_UP_KEY_CODE] = keyCode ?: NO_BINDING }
    }

    suspend fun setClearModifierKeyCode(keyCode: Int?) {
        dataStore.edit { prefs -> prefs[CLEAR_MODIFIER_KEY_CODE] = keyCode ?: NO_BINDING }
    }
}
