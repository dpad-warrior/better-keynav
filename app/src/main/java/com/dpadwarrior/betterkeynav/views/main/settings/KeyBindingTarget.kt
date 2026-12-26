package com.dpadwarrior.betterkeynav.views.main.settings

/** Every action a hardware key can be bound to, in the order the settings list shows them. */
enum class KeyBindingTarget(val label: String) {
    QUICK_JUMP("Quick Jump"),
    CLICK_MODIFIER("Click modifier"),
    JUMP_TO_FIRST("Jump to first"),
    JUMP_TO_LAST("Jump to last"),
    OK("OK key"),
    TOUCH_LOCK("Touch lock"),
    GESTURE("Gesture grid"),
    POINTER("Pointer"),
    DPAD_UP("D-pad Up"),
    DPAD_DOWN("D-pad Down"),
    DPAD_LEFT("D-pad Left"),
    DPAD_RIGHT("D-pad Right"),
    DPAD_SELECT("D-pad OK"),
    OPEN_NOTIFICATIONS("Open notifications"),
    OPEN_QUICK_SETTINGS("Open quick settings");

    /**
     * Whether holding a key can be bound to it, leaving a press of that key for something else.
     * Not for keys that are held for their own job: arrows, OK, the modifier and Touch lock.
     */
    val canBeHeld: Boolean
        get() = when (this) {
            QUICK_JUMP, POINTER, GESTURE, JUMP_TO_FIRST, JUMP_TO_LAST, OPEN_NOTIFICATIONS, OPEN_QUICK_SETTINGS -> true
            CLICK_MODIFIER, OK, TOUCH_LOCK, DPAD_UP, DPAD_DOWN, DPAD_LEFT, DPAD_RIGHT, DPAD_SELECT -> false
        }
}

/** The features that can be scoped to some apps on an app filter screen. */
enum class AppFilterFeature(val title: String) {
    FOCUS_HIGHLIGHT("Focus highlight apps"),
    TOUCH_LOCK("Touch lock apps"),
    SIMULATED_TAP("Real touch apps"),
    OK_TOUCH("OK touch apps")
}
