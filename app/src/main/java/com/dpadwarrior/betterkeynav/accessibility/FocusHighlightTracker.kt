package com.dpadwarrior.betterkeynav.accessibility

import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds

/** The item the highlight is on, or could move to. */
interface HighlightNode {
    val isFocused: Boolean
    val isVisible: Boolean
    val bounds: HintBounds

    /** Reads the item's state again from its app. False once it's gone. */
    fun refresh(): Boolean
    fun recycle()
}

/**
 * Keeps the focus highlight on the focused item.
 *
 * Focus events alone aren't enough. Bringing an item into view can go on moving it after its
 * event, and some screens take the focus away, or move it, without any event: a launcher opening
 * its app drawer leaves the highlight where the home screen's icon was. So the item is followed
 * until it stops, and looked at again whenever the screen changes.
 */
class FocusHighlightTracker(
    private val show: (HintBounds) -> Unit,
    private val hide: () -> Unit,
    /** The active window's focused item, if it may be highlighted. */
    private val findFocus: () -> HighlightNode?,
    private val scheduler: Scheduler,
) {
    interface Scheduler {
        fun schedule(delayMs: Long, block: () -> Unit)
        fun cancel()
        fun now(): Long
    }

    private var node: HighlightNode? = null

    // Some apps send focus events for items they never report as focused. Those can't lose it.
    private var wasFocused = false
    private var lastBounds: HintBounds? = null
    private var ticksLeft = 0
    private var isScheduled = false

    // With nothing highlighted, screen changes look for a focused item only until then, so an
    // app that keeps changing (a video) isn't asked for its focus forever.
    private var searchUntil = 0L

    /** [focused] got the focus. Takes ownership of it. */
    fun onFocused(focused: HighlightNode) {
        release()
        node = focused
        wasFocused = focused.isFocused
        draw(focused)
        ticksLeft = STILL_TICKS
        schedule(TICK_MS)
    }

    /** Something scrolled, the focused item possibly along with it. */
    fun onScrolled() {
        if (node == null) return
        ticksLeft = STILL_TICKS
        schedule(TICK_MS)
    }

    /** The screen's content changed. These come in floods, hence one look for all of them. */
    fun onContentChanged() {
        if (node == null && scheduler.now() > searchUntil) return
        schedule(CONTENT_CHECK_MS)
    }

    /** A window opened, closed or changed. */
    fun onWindowsChanged() {
        searchUntil = scheduler.now() + SEARCH_MS
        schedule(TICK_MS)
    }

    fun clear() {
        release()
        searchUntil = 0L
        hide()
    }

    private fun release() {
        scheduler.cancel()
        isScheduled = false
        ticksLeft = 0
        node?.recycle()
        node = null
        lastBounds = null
    }

    private fun schedule(delayMs: Long) {
        if (isScheduled) return
        isScheduled = true
        scheduler.schedule(delayMs) {
            isScheduled = false
            check()
        }
    }

    private fun check() {
        val current = node
        if (current == null) {
            search()
            return
        }
        val isThere = current.refresh() && current.isVisible
        if (current.isFocused) wasFocused = true
        if (!isThere || (wasFocused && !current.isFocused)) {
            release()
            hide()
            searchUntil = scheduler.now() + SEARCH_MS
            search()
            return
        }
        if (current.bounds != lastBounds) ticksLeft = STILL_TICKS else ticksLeft--
        draw(current)
        if (ticksLeft > 0) schedule(TICK_MS)
    }

    /** Looks for an item that has the focus without having said so. */
    private fun search() {
        val found = findFocus() ?: return
        // Refreshed first: right after a change, the item found can be the one just left.
        if (found.refresh() && found.isFocused && found.isVisible) onFocused(found) else found.recycle()
    }

    private fun draw(target: HighlightNode) {
        val bounds = target.bounds
        lastBounds = bounds
        show(bounds)
    }

    companion object {
        const val TICK_MS = 32L
        const val STILL_TICKS = 4
        const val CONTENT_CHECK_MS = 60L
        const val SEARCH_MS = 1000L
    }
}
