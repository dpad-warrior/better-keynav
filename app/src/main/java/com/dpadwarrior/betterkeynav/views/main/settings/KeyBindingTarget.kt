package com.dpadwarrior.betterkeynav.views.main.settings

/** Every action a hardware key can be bound to, in the order the settings list shows them. */
enum class KeyBindingTarget(val label: String) {
    QUICK_JUMP("Quick Jump"),
    CLICK_MODIFIER("Click modifier"),
    JUMP_TO_FIRST("Jump to first"),
    JUMP_TO_LAST("Jump to last"),
    TOUCH_LOCK("Touch lock"),
    SWIPE_MODE("Switch gesture mode"),
    SWIPE_MODIFIER("Swipe modifier"),
    TAP("Tap"),
    SWIPE_UP("Swipe up"),
    SWIPE_DOWN("Swipe down"),
    SWIPE_LEFT("Swipe left"),
    SWIPE_RIGHT("Swipe right"),
    PINCH_OUT("Pinch out"),
    PINCH_IN("Pinch in"),
    ROTATE_CW("Rotate clockwise"),
    ROTATE_CCW("Rotate counterclockwise"),
    DPAD_UP("D-pad Up"),
    DPAD_DOWN("D-pad Down"),
    DPAD_LEFT("D-pad Left"),
    DPAD_RIGHT("D-pad Right"),
    DPAD_SELECT("D-pad Select"),
    OPEN_NOTIFICATIONS("Notification shade"),
    OPEN_QUICK_SETTINGS("Open quick settings"),
    DISMISS_HEADS_UP("Hide popup notification"),
    CLEAR_MODIFIER("Clear notification modifier")
}

/** The features that can be scoped to some apps on an app filter screen. */
enum class AppFilterFeature(val title: String) {
    FOCUS_HIGHLIGHT("Focus highlight apps"),
    TOUCH_LOCK("Touch lock apps")
}
