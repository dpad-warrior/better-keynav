package com.dpadwarrior.betterkeynav.views.main.settings

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester

/** Every D-pad focus stop on the settings screens that code moves focus to. */
enum class FocusStop {
    SETUP_APP_INFO,
    SETUP_ACCESSIBILITY,
    MASTER_SWITCH,

    // The main screen's rows that open a page.
    PAGE_QUICK_JUMP,
    PAGE_POINTER,
    PAGE_GESTURES,
    PAGE_TOUCH_LOCK,
    PAGE_SHORTCUTS,
    PAGE_OK_AND_ARROWS,
    PAGE_DPAD,
    PAGE_APPEARANCE,
    PAGE_BACKUP,

    // The settings, in the order of [HomeGroup] and [SettingsPage].
    QUICK_JUMP_KEY,
    HINT_STYLE,
    CLICK_MODIFIER,
    HINT_TAP_ACTION,
    HINT_HOLD_ACTION,
    SIMULATED_TAP_APPS,
    POINTER_KEY,
    POINTER_SPEED,
    POINTER_ACCELERATION,
    POINTER_EDGE_SCROLL,
    OVERLAY_COLOR,
    OVERLAY_OPACITY,
    JUMP_TO_FIRST,
    JUMP_TO_LAST,
    SCROLL_TALL_FOCUS,
    FOCUS_HIGHLIGHT,
    FOCUS_HIGHLIGHT_APPS,
    OK_TOUCH_APPS,
    OK_KEY,
    TOUCH_LOCK_KEY,
    TOUCH_LOCK_APPS,
    GESTURE_KEY,
    GESTURE_KEEP_OPEN,
    DPAD_MODE,
    SHIZUKU_STATUS,
    DPAD_UP,
    DPAD_DOWN,
    DPAD_LEFT,
    DPAD_RIGHT,
    DPAD_SELECT,
    OPEN_NOTIFICATIONS,
    OPEN_QUICK_SETTINGS,
    PAUSE_DURING_CALLS,
    SAVE_BACKUP,
    RESTORE_BACKUP,
    VERSION
}

/**
 * Focus requesters and the last focused stop for the settings screens. Owned by the activity rather
 * than the screen, so it outlives a trip to a sub-screen and focus can be put back on the row
 * the user left from.
 */
@Stable
class FocusStops {
    private val requesters = FocusStop.entries.associateWith { FocusRequester() }

    /** The last stop that had focus - where focus goes back to after a sub-screen. */
    var lastFocused: FocusStop? by mutableStateOf(null)
        private set

    fun requester(stop: FocusStop): FocusRequester = requesters.getValue(stop)

    fun onFocusChanged(stop: FocusStop, isFocused: Boolean) {
        if (isFocused) lastFocused = stop
    }

    /**
     * Moves focus to [stop]. Returns false if it isn't on screen right now (e.g. a D-pad row
     * while Shizuku is missing), so callers can fall back.
     */
    fun request(stop: FocusStop): Boolean =
        try {
            requester(stop).requestFocus()
        } catch (_: IllegalStateException) {
            false
        }

    /** Moves focus to the first of [candidates] that can take it. */
    fun requestFirst(candidates: List<FocusStop>): Boolean = candidates.any(::request)
}
