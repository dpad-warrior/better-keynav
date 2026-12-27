package com.dpadwarrior.betterkeynav.views.main.settings

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester

/** Every D-pad focus stop, on the main screen or a sub-screen, that code moves focus to. */
enum class FocusStop {
    SETUP_APP_INFO,
    SETUP_ACCESSIBILITY,
    MASTER_SWITCH,
    QUICK_JUMP_KEY,
    HINT_STYLE,
    CLICK_MODIFIER,
    JUMP_TO_FIRST,
    JUMP_TO_LAST,
    SCROLL_TALL_FOCUS,
    FOCUS_HIGHLIGHT,
    FOCUS_HIGHLIGHT_APPS,
    TOUCH_LOCK_KEY,
    TOUCH_LOCK_APPS,
    LOCKED_GESTURE_ROUTE,
    GRANT_SHIZUKU,
    GESTURES,
    SWIPE_TRIGGER,
    SWIPE_MODE,
    SWIPE_MODE_KEY,
    SHOW_GESTURE_CUE,
    SWIPE_MODIFIER,
    TAP,
    SWIPE_UP,
    SWIPE_DOWN,
    SWIPE_LEFT,
    SWIPE_RIGHT,
    PINCH_OUT,
    PINCH_IN,
    ROTATE_CW,
    ROTATE_CCW,
    DPAD_REMAPPING,
    DPAD_MODE,
    SHIZUKU_STATUS,
    DPAD_UP,
    DPAD_DOWN,
    DPAD_LEFT,
    DPAD_RIGHT,
    DPAD_SELECT,
    OPEN_NOTIFICATIONS,
    DISMISS_HEADS_UP,
    CLEAR_MODIFIER
}

/**
 * Focus requesters and the last focused stop for a screen. Owned by the activity rather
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
}
