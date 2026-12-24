package com.dpadwarrior.betterkeynav.accessibility

import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusHighlightTrackerTest {

    private class Node(override var bounds: HintBounds) : HighlightNode {
        override var isFocused = true
        override var isVisible = true
        var exists = true
        var refreshes = 0
        override fun refresh() = exists.also { refreshes++ }
        override fun recycle() = Unit
    }

    /** Runs the tracker's checks as [advance] moves the time on. */
    private class FakeScheduler : FocusHighlightTracker.Scheduler {
        private var time = 0L
        private var pending: Pair<Long, () -> Unit>? = null
        override fun schedule(delayMs: Long, block: () -> Unit) { pending = time + delayMs to block }
        override fun cancel() { pending = null }
        override fun now() = time

        fun advance(ms: Long) {
            val end = time + ms
            while (true) {
                val (at, block) = pending?.takeIf { it.first <= end } ?: break
                pending = null
                time = at
                block()
            }
            time = end
        }
    }

    private val scheduler = FakeScheduler()
    private var shown: HintBounds? = null
    private var appFocus: Node? = null
    private val tracker = FocusHighlightTracker(
        show = { shown = it }, hide = { shown = null }, findFocus = { appFocus }, scheduler = scheduler,
    )

    private val homeIcon = Node(HintBounds(317, 476, 471, 588))
    private val drawerIcon = Node(HintBounds(1, 197, 120, 335))

    private fun focus(node: Node) {
        appFocus = node
        tracker.onFocused(node)
    }

    @Test
    fun `the highlight is drawn at once`() {
        focus(homeIcon)
        assertEquals(homeIcon.bounds, shown)
    }

    @Test
    fun `an app drawer opening without a focus event takes the highlight along`() {
        focus(homeIcon)
        scheduler.advance(500)

        // The icon loses the focus; for a moment the app still names it as the focused one.
        homeIcon.isFocused = false
        tracker.onContentChanged()
        scheduler.advance(100)
        assertNull(shown)

        // The drawer slides in with the focus on its first app.
        appFocus = drawerIcon
        tracker.onContentChanged()
        scheduler.advance(FocusHighlightTracker.CONTENT_CHECK_MS)
        drawerIcon.bounds = HintBounds(1, 116, 120, 254)
        scheduler.advance(500)

        assertEquals(HintBounds(1, 116, 120, 254), shown)
    }

    @Test
    fun `the highlight goes when its item is hidden or gone, with no focus elsewhere`() {
        for (lose in listOf<(Node) -> Unit>({ it.isVisible = false }, { it.exists = false })) {
            val item = Node(HintBounds(0, 0, 100, 100))
            focus(item)
            scheduler.advance(500)
            lose(item)
            tracker.onWindowsChanged()
            scheduler.advance(500)
            assertNull(shown)
        }
    }

    @Test
    fun `an item is followed until it stops, then left alone`() {
        focus(homeIcon)
        repeat(10) {
            scheduler.advance(40)
            homeIcon.bounds = HintBounds(0, 500 - it * 10, 100, 600 - it * 10)
        }
        scheduler.advance(500)
        assertEquals(homeIcon.bounds, shown)

        val refreshes = homeIcon.refreshes
        scheduler.advance(5000)
        assertEquals(refreshes, homeIcon.refreshes)
    }

    @Test
    fun `an item never reported as focused keeps its highlight`() {
        homeIcon.isFocused = false
        focus(homeIcon)
        tracker.onContentChanged()
        scheduler.advance(500)
        assertEquals(homeIcon.bounds, shown)
    }

    @Test
    fun `the highlight comes back when a window over the item closes`() {
        focus(homeIcon)
        homeIcon.isVisible = false
        tracker.onWindowsChanged()
        scheduler.advance(5000)
        assertNull(shown)

        homeIcon.isVisible = true
        tracker.onWindowsChanged()
        scheduler.advance(100)
        assertEquals(homeIcon.bounds, shown)
    }

    @Test
    fun `a constantly changing screen is checked sparingly, and not at all without a highlight`() {
        focus(homeIcon)
        scheduler.advance(500)
        val before = homeIcon.refreshes
        repeat(100) { tracker.onContentChanged(); scheduler.advance(10) }
        assertTrue("${homeIcon.refreshes - before} checks in a second", homeIcon.refreshes - before <= 17)

        tracker.clear()
        val after = homeIcon.refreshes
        repeat(100) { tracker.onContentChanged(); scheduler.advance(10) }
        assertEquals(after, homeIcon.refreshes)
        assertNull(shown)
    }
}
