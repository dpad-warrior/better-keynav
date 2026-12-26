package com.dpadwarrior.betterkeynav.accessibility

/** How a swipe key moves the finger. */
enum class SwipeMode(val label: String) {
    /** One fixed, quick swipe per press. */
    QUICK("Quick"),

    /** The finger keeps moving while the key is held, so the hold sets the distance. */
    HOLD("Hold");

    val other: SwipeMode
        get() = when (this) {
            QUICK -> HOLD
            HOLD -> QUICK
        }
}
