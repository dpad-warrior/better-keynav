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
    DPAD_UP("D-pad Up"),
    DPAD_DOWN("D-pad Down"),
    DPAD_LEFT("D-pad Left"),
    DPAD_RIGHT("D-pad Right"),
    DPAD_SELECT("D-pad Select"),
    OPEN_NOTIFICATIONS("Open notifications"),
    OPEN_QUICK_SETTINGS("Open quick settings")
}

/** The features that can be scoped to some apps on an app filter screen. */
enum class AppFilterFeature(val title: String) {
    FOCUS_HIGHLIGHT("Focus highlight apps"),
    TOUCH_LOCK("Touch lock apps"),
    SIMULATED_TAP("Real touch apps"),
    OK_TOUCH("OK touch apps")
}
