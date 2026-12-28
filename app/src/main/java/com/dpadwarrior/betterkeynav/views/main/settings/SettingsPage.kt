package com.dpadwarrior.betterkeynav.views.main.settings

import androidx.annotation.DrawableRes
import com.dpadwarrior.betterkeynav.R

/** Some rows of a page, under a [title] unless they are what the page is about. */
class PageSection(val title: String?, vararg stops: FocusStop) {
    val stops: List<FocusStop> = stops.toList()
}

/**
 * The settings, split into pages that open from the main screen, and which rows each one has.
 * [SettingsPageRow] draws them, so a row exists exactly when it's listed here or in [HomeGroup].
 */
enum class SettingsPage(
    val title: String,
    /** What it's for, in the main screen's row: short enough for one line next to a key. */
    val summary: String,
    @DrawableRes val icon: Int,
    /** Its row on the main screen. */
    val homeStop: FocusStop,
    /** The key that starts the feature, shown on the main screen. */
    val key: KeyBindingTarget?,
    /** How to use it, on top of the page. */
    val intro: String?,
    vararg sections: PageSection,
) {
    QUICK_JUMP(
        "Quick Jump", "Type a label to go there",
        R.drawable.ic_quick_jump, FocusStop.PAGE_QUICK_JUMP, KeyBindingTarget.QUICK_JUMP,
        "Press the key and everything on screen gets a label. Type a label to go there.",
        PageSection(null, FocusStop.QUICK_JUMP_KEY, FocusStop.HINT_STYLE),
        PageSection(
            "When you type a label",
            FocusStop.HINT_TAP_ACTION, FocusStop.HINT_HOLD_ACTION, FocusStop.CLICK_MODIFIER,
            FocusStop.SIMULATED_TAP_APPS,
        ),
    ),
    POINTER(
        "Pointer", "Mouse arrow on the D-pad",
        R.drawable.ic_pointer, FocusStop.PAGE_POINTER, KeyBindingTarget.POINTER,
        "The key shows and hides the arrow. The D-pad moves it, OK taps, and 2, 4, 6 and 8 scroll.",
        PageSection(
            null,
            FocusStop.POINTER_KEY, FocusStop.POINTER_SPEED, FocusStop.POINTER_ACCELERATION,
            FocusStop.POINTER_EDGE_SCROLL,
        ),
    ),
    GESTURES(
        "Gesture grid", "Swipes from the keypad",
        R.drawable.ic_grid, FocusStop.PAGE_GESTURES, KeyBindingTarget.GESTURE,
        "The screen becomes a grid like your keypad. Press the key, type a path like 8 5 2, then OK to " +
            "swipe. Up and down zoom, left and right twirl.",
        PageSection(null, FocusStop.GESTURE_KEY, FocusStop.GESTURE_KEEP_OPEN),
    ),
    TOUCH_LOCK(
        "Touch lock", "Blocks the touchscreen",
        R.drawable.ic_lock, FocusStop.PAGE_TOUCH_LOCK, KeyBindingTarget.TOUCH_LOCK,
        "Hold the key to lock the touchscreen, and hold it again to unlock it.",
        PageSection(null, FocusStop.TOUCH_LOCK_KEY, FocusStop.TOUCH_LOCK_APPS),
    ),
    SHORTCUTS(
        "Shortcuts", "Notifications, first item and more",
        R.drawable.ic_shortcut, FocusStop.PAGE_SHORTCUTS, null,
        "Give a key to the ones you want. They work in any app.",
        PageSection(
            null,
            FocusStop.OPEN_NOTIFICATIONS, FocusStop.OPEN_QUICK_SETTINGS,
            FocusStop.JUMP_TO_FIRST, FocusStop.JUMP_TO_LAST,
        ),
    ),
    OK_AND_ARROWS(
        "OK and arrows", "Fixes for apps that ignore them",
        R.drawable.ic_dpad, FocusStop.PAGE_OK_AND_ARROWS, null,
        null,
        PageSection("OK", FocusStop.OK_TOUCH_APPS, FocusStop.OK_KEY),
        PageSection("Arrows", FocusStop.SCROLL_TALL_FOCUS),
    ),
    DPAD(
        "D-pad remapping", "For keyboards without arrows",
        R.drawable.ic_keyboard, FocusStop.PAGE_DPAD, null,
        "Turns keys of your choice into arrows and OK, except while you type. Needs the Shizuku app.",
        PageSection(
            null,
            FocusStop.DPAD_MODE, FocusStop.SHIZUKU_STATUS, FocusStop.DPAD_UP, FocusStop.DPAD_DOWN,
            FocusStop.DPAD_LEFT, FocusStop.DPAD_RIGHT, FocusStop.DPAD_SELECT,
        ),
    ),
    APPEARANCE(
        "Appearance", "Focus highlight, label color and opacity",
        R.drawable.ic_palette, FocusStop.PAGE_APPEARANCE, null,
        null,
        PageSection("Focus highlight", FocusStop.FOCUS_HIGHLIGHT, FocusStop.FOCUS_HIGHLIGHT_APPS),
        PageSection("Labels and banners", FocusStop.OVERLAY_COLOR, FocusStop.OVERLAY_OPACITY),
    ),
    BACKUP(
        "Backup and about", "Save or restore your settings",
        R.drawable.ic_save, FocusStop.PAGE_BACKUP, null,
        null,
        PageSection("Backup", FocusStop.SAVE_BACKUP, FocusStop.RESTORE_BACKUP),
        PageSection("About", FocusStop.VERSION),
    );

    val sections: List<PageSection> = sections.toList()
    val stops: List<FocusStop> get() = sections.flatMap { it.stops }

    /** Whether one of its keys is also bound to something else. */
    fun hasConflict(state: SettingsState): Boolean = state.conflicts.keys.any { it.stop in stops }
}

/** The main screen's rows: pages, and settings too simple to need one. */
enum class HomeGroup(val title: String, vararg stops: FocusStop) {
    /** Each one starts with its key. */
    FEATURES(
        "Features",
        FocusStop.PAGE_QUICK_JUMP, FocusStop.PAGE_POINTER, FocusStop.PAGE_GESTURES, FocusStop.PAGE_TOUCH_LOCK,
    ),
    KEYS("Keys", FocusStop.PAGE_SHORTCUTS, FocusStop.PAGE_OK_AND_ARROWS, FocusStop.PAGE_DPAD),
    GENERAL("General", FocusStop.PAGE_APPEARANCE, FocusStop.PAUSE_DURING_CALLS, FocusStop.PAGE_BACKUP);

    val stops: List<FocusStop> = stops.toList()
}
