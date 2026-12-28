package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePlan
import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePoint
import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerAcceleration
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerSpeed
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollAction
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollOrientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The on-screen pointer, on a 480 x 640 screen. */
class PointerTest {

    private val key = KeyEvent.KEYCODE_0
    private val ok = KeyEvent.KEYCODE_DPAD_CENTER
    private val right = KeyEvent.KEYCODE_DPAD_RIGHT
    private val up = KeyEvent.KEYCODE_DPAD_UP
    private val center = GesturePoint(240, 320)

    private fun open(vararg nodes: FakeNode = arrayOf(button(0), button(1))) = Harness(window(*nodes)).apply {
        settings.pointerKeyCode = key
        assertEquals(CONSUMED, press(key))
        assertTrue(pointerOverlay.shown)
    }

    private fun at(point: GesturePoint) = HintBounds(point.x, point.y, point.x, point.y)

    @Test
    fun `its key opens it in the middle and closes it`() {
        val h = open()
        assertEquals(center, h.pointerOverlay.point)

        assertEquals(CONSUMED, h.press(key))

        assertFalse(h.pointerOverlay.shown)
        assertEquals("the arrows are the app's again", PASSED, h.press(right))
    }

    @Test
    fun `a short press nudges it, holding goes further and faster`() {
        val h = open()

        assertEquals(CONSUMED, h.press(right))
        val nudged = h.pointerOverlay.point.x - center.x
        assertTrue("a few pixels, was $nudged", nudged in 2..10)

        h.down(up)
        h.ticker.run(200)
        val first = center.y - h.pointerOverlay.point.y
        h.ticker.run(200)
        val second = center.y - h.pointerOverlay.point.y - first
        assertTrue("$second after $first", second > first)

        h.up(up)
        assertFalse(h.ticker.running)
    }

    @Test
    fun `it crosses the screen in about a second and stops at the edge`() {
        val h = open()
        h.settings.pointerEdgeScroll = false
        h.down(right)
        h.ticker.run(1_200)
        assertEquals(479, h.pointerOverlay.point.x)

        h.ticker.run(100)
        assertFalse("nothing left to draw, even if the UP is lost", h.ticker.running)
    }

    /** How far right the arrow gets by holding the key for [ms], on a screen too wide to reach its edge. */
    private fun distance(ms: Int, speed: PointerSpeed, acceleration: PointerAcceleration): Int {
        val h = open()
        h.screen.screenArea = HintBounds(0, 0, 48_000, 4_800)
        h.settings.pointerSpeed = speed
        h.settings.pointerAcceleration = acceleration
        h.down(right)
        val start = h.pointerOverlay.point.x
        h.ticker.run(ms)
        return h.pointerOverlay.point.x - start
    }

    @Test
    fun `each speed and each acceleration goes further than the one before`() {
        for (acceleration in PointerAcceleration.entries) {
            val distances = PointerSpeed.entries.map { distance(800, it, acceleration) }
            assertEquals("$acceleration $distances", distances.distinct().sorted(), distances)
        }
        val held = PointerAcceleration.entries.map { distance(1_600, PointerSpeed.SLOW, it) }
        assertEquals("$held", held.distinct().sorted(), held)
    }

    @Test
    fun `without acceleration the speed stays the same`() {
        val once = distance(400, PointerSpeed.NORMAL, PointerAcceleration.OFF)
        val twice = distance(800, PointerSpeed.NORMAL, PointerAcceleration.OFF)
        assertEquals(once * 2f, twice.toFloat(), 2f)
    }

    @Test
    fun `two arrows move it diagonally, opposite ones hold it still`() {
        val h = open()
        h.down(right)
        h.down(up)
        h.ticker.run(300)
        val point = h.pointerOverlay.point
        assertEquals((point.x - center.x).toFloat(), (center.y - point.y).toFloat(), 1f)

        h.up(up)
        h.down(KeyEvent.KEYCODE_DPAD_LEFT)
        val still = h.pointerOverlay.point
        h.ticker.run(100)
        assertEquals(still, h.pointerOverlay.point)
    }

    @Test
    fun `OK taps at the arrow, and held long-presses once`() {
        val h = open()
        h.press(right)
        val point = h.pointerOverlay.point

        h.down(ok)
        assertTrue(h.pointerOverlay.pressed)
        h.up(ok)
        assertEquals(CONSUMED, h.hold(ok))

        assertEquals(listOf(at(point) to false, at(point) to true), h.screen.taps)
        assertFalse(h.pointerOverlay.pressed)
        assertTrue("still open for the next one", h.pointerOverlay.shown)
    }

    @Test
    fun `remapped arrows and select work too, without Shizuku`() {
        val h = open()
        h.bindDpad()
        h.shizuku.stopServer()

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_L))
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_U))

        assertTrue(h.pointerOverlay.point.x > center.x)
        assertEquals(1, h.screen.taps.size)
    }

    @Test
    fun `8 scrolls down with an upward swipe around the arrow, 6 to the right`() {
        val h = open()

        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_8))
        assertEquals(CONSUMED, h.press(KeyEvent.KEYCODE_6))

        val (down, side) = h.screen.gestures.map { (it as GesturePlan.Swipe).points }
        assertEquals(listOf(GesturePoint(240, 440), GesturePoint(240, 200)), down)
        assertEquals(listOf(GesturePoint(360, 320), GesturePoint(120, 320)), side)
    }

    @Test
    fun `scrolling from a corner stays off the edges`() {
        val h = open()
        h.settings.pointerEdgeScroll = false
        h.down(right)
        h.down(up)
        h.ticker.run(3_000)

        h.press(KeyEvent.KEYCODE_2)

        val points = (h.screen.gestures.single() as GesturePlan.Swipe).points
        assertTrue("$points", points.all { it.x in 48..432 && it.y in 48..592 })
        assertTrue("the finger goes down", points[1].y > points[0].y)
    }

    private fun list(bounds: HintBounds, vararg actions: ScrollAction, children: List<FakeNode> = emptyList()) =
        FakeNode("list", bounds = bounds, scrollActions = actions.toSet(), children = children)

    private fun FakeNode.sideways() = apply { orientation = ScrollOrientation.HORIZONTAL }

    private fun Harness.scrollPoints() = (screen.gestures.single() as GesturePlan.Swipe).points

    @Test
    fun `the finger stays inside the list, not on what is above it`() {
        val map = FakeNode("map", bounds = HintBounds(0, 0, 480, 260))
        val below = HintBounds(0, 260, 480, 640)
        val h = open(map, list(below, ScrollAction.UP, ScrollAction.DOWN))

        h.press(KeyEvent.KEYCODE_2)

        val points = h.scrollPoints()
        assertTrue("$points", points.all { it.y in 260 until 640 })
        assertTrue("the finger goes down", points[1].y - points[0].y > 200)
    }

    @Test
    fun `scrolling sideways on a row that can't doesn't press it`() {
        val row = FakeNode("row", isClickable = true, bounds = HintBounds(0, 280, 480, 380))
        val screen = HintBounds(0, 0, 480, 640)
        val h = open(list(screen, ScrollAction.UP, ScrollAction.DOWN, children = listOf(row)))

        for (sideways in listOf(KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_6)) {
            assertEquals(CONSUMED, h.press(sideways))
        }
        assertTrue(h.screen.gestures.isEmpty())

        h.press(KeyEvent.KEYCODE_8)
        assertEquals("up and down still scroll it", 1, h.screen.gestures.size)
    }

    @Test
    fun `at the end of a list nothing in it gets pressed`() {
        val card = FakeNode("card", isClickable = true, bounds = HintBounds(0, 150, 480, 450))
        val h = open(list(HintBounds(0, 0, 480, 640), ScrollAction.DOWN, children = listOf(card)))

        h.press(KeyEvent.KEYCODE_2)

        assertTrue(h.screen.gestures.isEmpty())
    }

    @Test
    fun `a carousel inside a list goes sideways, the list up and down`() {
        val item = FakeNode("item", isClickable = true, bounds = HintBounds(0, 280, 480, 380))
        val carousel = list(
            HintBounds(0, 280, 480, 380), ScrollAction.FORWARD, ScrollAction.BACKWARD, children = listOf(item),
        ).sideways()
        val h = open(list(HintBounds(0, 0, 480, 640), ScrollAction.DOWN, children = listOf(carousel)))

        h.press(KeyEvent.KEYCODE_6)
        h.press(KeyEvent.KEYCODE_8)

        val (side, down) = h.screen.gestures.map { (it as GesturePlan.Swipe).points }
        assertEquals(listOf(GesturePoint(360, 320), GesturePoint(120, 320)), side)
        assertEquals(listOf(GesturePoint(240, 440), GesturePoint(240, 200)), down)
    }

    @Test
    fun `a map or a game that fills the screen still moves every way`() {
        val h = open(FakeNode("map", isClickable = true, bounds = HintBounds(0, 40, 480, 640)))

        for (digit in listOf(KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_4, KeyEvent.KEYCODE_6, KeyEvent.KEYCODE_8)) {
            h.press(digit)
        }
        assertEquals(4, h.screen.gestures.size)
    }

    private val down = KeyEvent.KEYCODE_DPAD_DOWN

    /** A list between a title and a navigation bar, neither of which scrolls. */
    private fun middleList(vararg actions: ScrollAction) = list(HintBounds(0, 60, 480, 580), *actions)

    @Test
    fun `pushing against an edge swipes the list while the key is held`() {
        val list = middleList(ScrollAction.UP, ScrollAction.DOWN)
        val h = open(list)
        h.screen.gesturesFinishAtOnce = false
        h.down(down)
        h.ticker.run(1_000)
        assertEquals(639, h.pointerOverlay.point.y)
        h.ticker.run(500)

        val points = h.scrollPoints()
        assertTrue("$points", points.all { it.y in 60 until 580 })
        assertTrue("the finger goes up", points[1].y < points[0].y)

        h.screen.finishGesture()
        h.ticker.run(20)
        assertEquals("the next one waits for the last", 2, h.screen.gestures.size)

        h.up(down)
        h.screen.finishGesture()
        h.ticker.run(500)
        assertEquals(2, h.screen.gestures.size)
    }

    @Test
    fun `at the edge a short press scrolls once, just getting there doesn't`() {
        val h = open(middleList(ScrollAction.UP, ScrollAction.DOWN))
        h.screen.gesturesFinishAtOnce = false
        h.down(down)
        while (h.pointerOverlay.point.y < 639) h.ticker.run(20)
        h.up(down)
        assertTrue(h.screen.gestures.isEmpty())

        h.press(down)
        assertEquals(1, h.screen.gestures.size)
    }

    @Test
    fun `at the sides a carousel scrolls, not the list around it`() {
        val carousel = list(HintBounds(20, 280, 460, 380), ScrollAction.FORWARD, ScrollAction.BACKWARD).sideways()
        val around = list(HintBounds(0, 0, 480, 640), ScrollAction.DOWN, children = listOf(carousel))
        val h = open(around)
        h.screen.gesturesFinishAtOnce = false
        h.down(right)
        h.ticker.run(1_500)

        val points = h.scrollPoints()
        assertTrue("$points", points.all { it.y in 280 until 380 })
        assertTrue("the finger goes left", points[1].x < points[0].x)
    }

    @Test
    fun `at the edge a map gets a swipe, one at a time`() {
        val h = open(FakeNode("map", bounds = HintBounds(0, 0, 480, 640)))
        h.screen.gesturesFinishAtOnce = false
        h.down(down)
        h.ticker.run(3_000)
        val points = h.scrollPoints()
        assertTrue("the finger goes up", points[1].y < points[0].y)

        h.screen.finishGesture()
        h.ticker.run(20)
        assertEquals(2, h.screen.gestures.size)
    }

    @Test
    fun `the finger stays off a browser's bars, drawn over the page`() {
        val screen = HintBounds(0, 0, 480, 640)
        val top = FakeNode("top bar", bounds = HintBounds(0, 0, 480, 65))
        val button = FakeNode("home", isClickable = true, bounds = HintBounds(200, 575, 280, 640))
        val bottom = FakeNode("bottom bar", isClickable = true, bounds = HintBounds(0, 575, 480, 640), children = listOf(button))
        val pages = listOf(
            list(screen, ScrollAction.UP, ScrollAction.DOWN),
            FakeNode("page that doesn't say it scrolls", bounds = screen),
        )
        for (page in pages) {
            val content = FakeNode("content", bounds = screen, children = listOf(page))
            val layer = FakeNode("layer", bounds = screen, children = listOf(bottom))
            val h = open(FakeNode("root", bounds = screen, children = listOf(content, top, layer)))
            h.settings.pointerEdgeScroll = false
            h.down(down)
            h.ticker.run(1_500)
            h.press(KeyEvent.KEYCODE_8)

            val points = h.scrollPoints()
            assertTrue("$points", points.all { it.y in 65 until 575 })
            assertTrue("the finger goes up", points[1].y < points[0].y)
        }
    }

    @Test
    fun `at the edge a list at its end isn't pulled`() {
        val h = open(middleList(ScrollAction.DOWN))
        h.down(up)
        h.ticker.run(3_000)

        assertTrue(h.screen.gestures.isEmpty())
        assertFalse(h.ticker.running)
    }

    @Test
    fun `a lost UP doesn't scroll forever`() {
        val h = open(FakeNode("map", bounds = HintBounds(0, 0, 480, 640)))
        h.down(down)
        h.ticker.run(40_000)

        assertTrue(h.screen.gestures.isNotEmpty())
        assertFalse(h.ticker.running)
    }

    @Test
    fun `the edges don't scroll with the setting off or touch locked`() {
        val list = middleList(ScrollAction.UP, ScrollAction.DOWN)
        val off = open(list)
        off.settings.pointerEdgeScroll = false
        val locked = open(list)
        locked.settings.touchLockKeyCode = KeyEvent.KEYCODE_SPACE
        locked.hold(KeyEvent.KEYCODE_SPACE)

        for (h in listOf(off, locked)) {
            h.down(down)
            h.ticker.run(3_000)
            assertTrue(h.screen.gestures.isEmpty())
        }
    }

    @Test
    fun `a scroll isn't cut short by the next one`() {
        val h = open()
        h.screen.gesturesFinishAtOnce = false
        h.press(KeyEvent.KEYCODE_8)
        h.press(KeyEvent.KEYCODE_8)
        assertEquals(1, h.screen.gestures.size)

        h.screen.finishGesture()
        h.press(KeyEvent.KEYCODE_8)
        assertEquals(2, h.screen.gestures.size)
    }

    @Test
    fun `Back and the other keys still reach the app`() {
        val h = open()
        for (other in listOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_5)) {
            assertEquals(PASSED, h.press(other))
        }
        assertTrue(h.pointerOverlay.shown)
    }

    @Test
    fun `it steps aside while typing and comes back`() {
        val h = open()
        h.screen.imeVisible = true
        h.pipeline.onWindowsChanged()
        assertFalse(h.pointerOverlay.shown)
        for (typed in listOf(KeyEvent.KEYCODE_2, right, key)) assertEquals(PASSED, h.press(typed))

        h.screen.imeVisible = false
        h.pipeline.onWindowsChanged()
        assertTrue(h.pointerOverlay.shown)
    }

    @Test
    fun `tapping a text field starts typing on phones without an on-screen keyboard`() {
        val field = textField(3)
        val h = open(field)
        h.screen.onTap = { field.focus() }

        h.press(ok)

        assertTrue(h.banner.shown)
        assertFalse(h.pointerOverlay.shown)
        assertEquals(PASSED, h.press(KeyEvent.KEYCODE_2))
    }

    @Test
    fun `tapping elsewhere while a field has the focus doesn't`() {
        val field = textField(0).apply { focused = true }
        val h = open(field)

        h.press(ok)

        assertFalse(h.banner.shown)
        assertTrue(h.pointerOverlay.shown)
    }

    @Test
    fun `Quick Jump and the gesture grid take over from it`() {
        val h = open()
        h.settings.quickJumpKeyCode = KeyEvent.KEYCODE_STAR
        h.press(KeyEvent.KEYCODE_STAR)
        assertTrue(h.overlay.shown)
        assertFalse(h.pointerOverlay.shown)

        val other = open()
        other.settings.gestureKeyCode = KeyEvent.KEYCODE_POUND
        other.press(KeyEvent.KEYCODE_POUND)
        assertTrue(other.gestureOverlay.shown)
        assertFalse(other.pointerOverlay.shown)
    }

    @Test
    fun `screen off, a call, the off switch and losing its key all close it`() {
        val ways = listOf<(Harness) -> Unit>(
            { it.pipeline.onScreenOff() },
            { it.screen.inPhoneCall = true; it.pipeline.onPhoneCallChanged() },
            { it.settings.appEnabled = false; it.pipeline.onAppDisabled() },
            { it.settings.pointerKeyCode = null; it.pipeline.onPointerKeyRebound() },
        )
        for (close in ways) {
            val h = open()
            h.down(right)
            close(h)
            assertFalse(h.pointerOverlay.shown)
            assertFalse(h.ticker.running)
        }
    }

    @Test
    fun `it can't touch while touch is locked, nor open over the lockscreen`() {
        val h = open()
        h.settings.touchLockKeyCode = KeyEvent.KEYCODE_SPACE
        h.hold(KeyEvent.KEYCODE_SPACE)
        h.press(ok)
        h.press(KeyEvent.KEYCODE_8)
        assertTrue(h.screen.taps.isEmpty() && h.screen.gestures.isEmpty())

        val locked = Harness(window(button(0), packageName = SYSTEM_UI))
        locked.settings.pointerKeyCode = key
        locked.press(key)
        assertFalse(locked.pointerOverlay.shown)
    }

    @Test
    fun `turning the screen keeps it on screen`() {
        val h = open()
        h.down(KeyEvent.KEYCODE_DPAD_DOWN)
        h.ticker.run(2_000)
        h.up(KeyEvent.KEYCODE_DPAD_DOWN)

        h.screen.screenArea = HintBounds(0, 0, 640, 480)
        h.press(right)

        assertEquals(479, h.pointerOverlay.point.y)
    }
}
