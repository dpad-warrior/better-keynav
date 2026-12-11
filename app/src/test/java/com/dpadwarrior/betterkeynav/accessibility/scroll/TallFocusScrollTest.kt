package com.dpadwarrior.betterkeynav.accessibility.scroll

import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds
import com.dpadwarrior.betterkeynav.accessibility.scroll.TallFocusScrollDecision.PassThrough
import com.dpadwarrior.betterkeynav.accessibility.scroll.TallFocusScrollDecision.ScrollContainer
import com.dpadwarrior.betterkeynav.accessibility.scroll.TallFocusScrollDecision.ScrollFocused
import com.dpadwarrior.betterkeynav.accessibility.scroll.VerticalDirection.DOWN
import com.dpadwarrior.betterkeynav.accessibility.scroll.VerticalDirection.UP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TallFocusScrollTest {

    private val tolerance = 10

    // A vertical list occupying y = 100..900.
    private val list = ScrollNode(
        bounds = HintBounds(0, 100, 500, 900),
        actions = setOf(ScrollAction.UP, ScrollAction.DOWN),
        orientation = ScrollOrientation.VERTICAL,
    )

    private fun element(
        top: Int,
        bottom: Int,
        fullHeight: Int? = null,
        actions: Set<ScrollAction> = emptySet(),
        orientation: ScrollOrientation = ScrollOrientation.UNKNOWN,
    ) = ScrollNode(HintBounds(0, top, 500, bottom), actions, orientation, fullHeight)

    // --- Focused element that scrolls by itself ---

    @Test
    fun `given focused vertical node offers only forward, when pressing down, then it scrolls forward`() {
        val focused = element(300, 500, actions = setOf(ScrollAction.FORWARD), orientation = ScrollOrientation.VERTICAL)

        assertEquals(ScrollFocused(ScrollAction.FORWARD), TallFocusScroll.decide(DOWN, focused, null, tolerance))
    }

    @Test
    fun `given focused node of unknown orientation offers only forward, when pressing down, then it does not scroll itself`() {
        // E.g. a slider: forward/backward adjust its value, not a vertical scroll.
        val focused = element(300, 500, actions = setOf(ScrollAction.FORWARD, ScrollAction.BACKWARD))

        assertEquals(PassThrough, TallFocusScroll.decide(DOWN, focused, list, tolerance))
    }

    @Test
    fun `given focused node offers scroll up, when pressing up, then it scrolls itself up`() {
        val focused = element(300, 500, actions = setOf(ScrollAction.UP, ScrollAction.DOWN))

        assertEquals(ScrollFocused(ScrollAction.UP), TallFocusScroll.decide(UP, focused, list, tolerance))
    }

    // --- Cut off by the container, full height unknown (Compose) ---

    @Test
    fun `given unknown height element within tolerance of both edges, when pressing down, then container scrolls`() {
        val focused = element(105, 895)

        assertEquals(ScrollContainer(ScrollAction.DOWN), TallFocusScroll.decide(DOWN, focused, list, tolerance))
    }

    @Test
    fun `given short unknown height element flush with bottom, when pressing down, then focus moves as usual`() {
        // A normal list item that bring-into-view left flush with the bottom edge.
        val focused = element(780, 900)

        assertEquals(PassThrough, TallFocusScroll.decide(DOWN, focused, list, tolerance))
    }

    @Test
    fun `given element whose top is visible, when pressing up, then focus moves as usual`() {
        val focused = element(400, 900)

        assertEquals(PassThrough, TallFocusScroll.decide(UP, focused, list, tolerance))
    }

    // --- Cut off by the container, full height known (View) ---

    @Test
    fun `given known tall element flush with bottom, when pressing down, then container scrolls`() {
        // Top starts mid-screen, the rest of its 1200px runs past the bottom.
        val focused = element(500, 900, fullHeight = 1200)

        assertEquals(ScrollContainer(ScrollAction.DOWN), TallFocusScroll.decide(DOWN, focused, list, tolerance))
    }

    @Test
    fun `given known short element exactly flush with bottom, when pressing down, then focus moves as usual`() {
        val focused = element(780, 900, fullHeight = 120)

        assertEquals(PassThrough, TallFocusScroll.decide(DOWN, focused, list, tolerance))
    }

    @Test
    fun `given known element exactly the container height, when pressing down, then focus moves as usual`() {
        val focused = element(100, 900, fullHeight = 800)

        assertEquals(PassThrough, TallFocusScroll.decide(DOWN, focused, list, tolerance))
    }

    @Test
    fun `given known tall element flush with top, when pressing up, then container scrolls up`() {
        val focused = element(100, 400, fullHeight = 1200)

        assertEquals(ScrollContainer(ScrollAction.UP), TallFocusScroll.decide(UP, focused, list, tolerance))
    }

    @Test
    fun `given known tall element cut off only at the top, when pressing down, then focus moves as usual`() {
        val focused = element(100, 600, fullHeight = 1200)

        assertEquals(PassThrough, TallFocusScroll.decide(DOWN, focused, list, tolerance))
    }

    @Test
    fun `given zero full height reported, when element fills container, then falls back to the edge-to-edge check`() {
        val focused = element(100, 900, fullHeight = 0)

        assertEquals(ScrollContainer(ScrollAction.DOWN), TallFocusScroll.decide(DOWN, focused, list, tolerance))
    }

    // --- Container capabilities ---

    @Test
    fun `given no scrollable container, when element is tall, then focus moves as usual`() {
        val focused = element(100, 900)

        assertEquals(PassThrough, TallFocusScroll.decide(DOWN, focused, null, tolerance))
    }

    @Test
    fun `given container without a directional action but vertical, when cut off, then container scrolls forward`() {
        val container = list.copy(actions = setOf(ScrollAction.FORWARD, ScrollAction.BACKWARD))
        val focused = element(100, 900)

        assertEquals(ScrollContainer(ScrollAction.FORWARD), TallFocusScroll.decide(DOWN, focused, container, tolerance))
        assertEquals(ScrollContainer(ScrollAction.BACKWARD), TallFocusScroll.decide(UP, focused, container, tolerance))
    }

    @Test
    fun `given container of unknown orientation offering forward, when cut off, then container scrolls forward`() {
        val container = list.copy(actions = setOf(ScrollAction.FORWARD), orientation = ScrollOrientation.UNKNOWN)
        val focused = element(100, 900)

        assertEquals(ScrollContainer(ScrollAction.FORWARD), TallFocusScroll.decide(DOWN, focused, container, tolerance))
    }

    @Test
    fun `given horizontal carousel container offering forward, when pressing down, then it never scrolls sideways`() {
        val carousel = list.copy(
            actions = setOf(ScrollAction.FORWARD, ScrollAction.RIGHT),
            orientation = ScrollOrientation.HORIZONTAL,
        )
        val focused = element(100, 900)

        assertEquals(PassThrough, TallFocusScroll.decide(DOWN, focused, carousel, tolerance))
    }

    @Test
    fun `given element outside the container, when pressing down, then focus moves as usual`() {
        val focused = element(900, 1000)

        assertEquals(PassThrough, TallFocusScroll.decide(DOWN, focused, list, tolerance))
    }

    @Test
    fun `given empty focused bounds, when pressing down, then focus moves as usual`() {
        val focused = element(900, 900)

        assertEquals(PassThrough, TallFocusScroll.decide(DOWN, focused, list, tolerance))
    }

    // --- scrollActionFor ---

    @Test
    fun `given node with directional and forward actions, when asking for down, then directional is preferred`() {
        val node = list.copy(actions = setOf(ScrollAction.FORWARD, ScrollAction.DOWN))

        assertEquals(ScrollAction.DOWN, TallFocusScroll.scrollActionFor(node, DOWN))
    }

    @Test
    fun `given node that can only scroll down, when asking for up, then there is no action`() {
        val node = list.copy(actions = setOf(ScrollAction.DOWN, ScrollAction.FORWARD))

        assertNull(TallFocusScroll.scrollActionFor(node, UP))
    }

    // --- orientationOf ---

    @Test
    fun `given one row and many columns, then orientation is horizontal`() {
        assertEquals(
            ScrollOrientation.HORIZONTAL,
            TallFocusScroll.orientationOf("androidx.recyclerview.widget.RecyclerView", 1, 12, setOf(ScrollAction.FORWARD)),
        )
    }

    @Test
    fun `given one row and unknown column count, then orientation is horizontal`() {
        // Compose LazyRow reports columnCount = -1.
        assertEquals(ScrollOrientation.HORIZONTAL, TallFocusScroll.orientationOf(null, 1, -1, setOf(ScrollAction.FORWARD)))
    }

    @Test
    fun `given one column and many or unknown rows, then orientation is vertical`() {
        assertEquals(ScrollOrientation.VERTICAL, TallFocusScroll.orientationOf(null, 30, 1, setOf(ScrollAction.FORWARD)))
        assertEquals(ScrollOrientation.VERTICAL, TallFocusScroll.orientationOf(null, -1, 1, setOf(ScrollAction.FORWARD)))
    }

    @Test
    fun `given horizontal scroll view or view pager class, then orientation is horizontal`() {
        assertEquals(
            ScrollOrientation.HORIZONTAL,
            TallFocusScroll.orientationOf("android.widget.HorizontalScrollView", null, null, setOf(ScrollAction.FORWARD)),
        )
        assertEquals(
            ScrollOrientation.HORIZONTAL,
            TallFocusScroll.orientationOf("androidx.viewpager.widget.ViewPager", 30, 1, setOf(ScrollAction.FORWARD)),
        )
    }

    @Test
    fun `given only left or right actions, then orientation is horizontal`() {
        assertEquals(
            ScrollOrientation.HORIZONTAL,
            TallFocusScroll.orientationOf(null, null, null, setOf(ScrollAction.FORWARD, ScrollAction.RIGHT)),
        )
    }

    @Test
    fun `given only up or down actions, then orientation is vertical`() {
        assertEquals(
            ScrollOrientation.VERTICAL,
            TallFocusScroll.orientationOf(null, null, null, setOf(ScrollAction.FORWARD, ScrollAction.DOWN)),
        )
    }

    @Test
    fun `given a scroll view with only forward, then orientation is vertical`() {
        assertEquals(
            ScrollOrientation.VERTICAL,
            TallFocusScroll.orientationOf("android.widget.ScrollView", null, null, setOf(ScrollAction.FORWARD)),
        )
    }

    @Test
    fun `given a grid with no other signal, then orientation is unknown`() {
        assertEquals(ScrollOrientation.UNKNOWN, TallFocusScroll.orientationOf(null, 4, 3, setOf(ScrollAction.FORWARD)))
    }
}
