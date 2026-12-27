package com.dpadwarrior.betterkeynav.accessibility

import android.view.MotionEvent

/** Injects touch events into the foreground app, past Touch lock. */
interface MotionInjector {
    /** Whether [injectMotion] can deliver right now. */
    val ready: Boolean

    /**
     * Queues [event] and recycles it once it's sent, in order with the events before it. Returns
     * false, without queueing it or taking it over, if it can't be delivered.
     */
    fun injectMotion(event: MotionEvent): Boolean
}
