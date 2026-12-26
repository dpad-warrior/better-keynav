package com.dpadwarrior.betterkeynav.accessibility

/** What triggers a swipe: a key of its own per direction, or a modifier held with a D-pad key. */
enum class SwipeTrigger(val label: String) {
    /** The four swipe keys; the swipe modifier does nothing. */
    DEDICATED("Direction keys"),

    /** The swipe modifier plus a D-pad key; the four swipe keys do nothing. */
    MODIFIER("Modifier + D-pad");

    val other: SwipeTrigger
        get() = when (this) {
            DEDICATED -> MODIFIER
            MODIFIER -> DEDICATED
        }
}
