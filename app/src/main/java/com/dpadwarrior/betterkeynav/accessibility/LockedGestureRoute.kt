package com.dpadwarrior.betterkeynav.accessibility

/** How gesture keys get past Touch lock. */
enum class LockedGestureRoute(val label: String) {
    /** The lock lifts for the length of each gesture. */
    PAUSE_LOCK("Pause lock"),

    /** Gestures are injected through Shizuku, which the lock doesn't block. */
    SHIZUKU("Keep lock");

    val other: LockedGestureRoute
        get() = when (this) {
            PAUSE_LOCK -> SHIZUKU
            SHIZUKU -> PAUSE_LOCK
        }
}

/** How one gesture is delivered. */
enum class GestureRoute {
    /** Dispatched through the accessibility service, with nothing in the way. */
    NORMAL,

    /** Dispatched through the accessibility service, with Touch lock paused until it ends. */
    PAUSE_LOCK,

    /** Injected as touch events through Shizuku; Touch lock stays up. */
    SHIZUKU_INJECT;

    companion object {
        /**
         * The route for a gesture starting now. [locked] is whether touches are being blocked. A
         * Shizuku choice that can't inject right now falls back to pausing the lock.
         */
        fun decide(locked: Boolean, setting: LockedGestureRoute, injectorReady: Boolean): GestureRoute = when {
            !locked -> NORMAL
            setting == LockedGestureRoute.SHIZUKU && injectorReady -> SHIZUKU_INJECT
            else -> PAUSE_LOCK
        }
    }
}
