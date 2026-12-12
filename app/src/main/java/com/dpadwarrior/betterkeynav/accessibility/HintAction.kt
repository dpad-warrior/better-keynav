package com.dpadwarrior.betterkeynav.accessibility

/** What picking a Quick Jump hint does to its target. */
enum class HintAction {
    FOCUS,
    CLICK,
    LONG_CLICK;

    /** Focus and click swap; what the click modifier does to the tap action. */
    val opposite: HintAction
        get() = when (this) {
            FOCUS -> CLICK
            CLICK -> FOCUS
            LONG_CLICK -> LONG_CLICK
        }
}

/** What holding a hint key past the long-press timeout does. */
enum class HintHoldAction {
    /** Holding does the same as a tap, acted on at once (on the key's DOWN). */
    OFF,

    /** Long-presses the target, like a long touch on it. */
    LONG_PRESS,

    /** Does the opposite of a tap: focus when a tap clicks, click when a tap focuses. */
    OPPOSITE,
}
