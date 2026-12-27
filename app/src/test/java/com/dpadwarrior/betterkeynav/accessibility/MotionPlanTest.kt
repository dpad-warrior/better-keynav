package com.dpadwarrior.betterkeynav.accessibility

import com.dpadwarrior.betterkeynav.accessibility.MotionAction.CANCEL
import com.dpadwarrior.betterkeynav.accessibility.MotionAction.DOWN
import com.dpadwarrior.betterkeynav.accessibility.MotionAction.MOVE
import com.dpadwarrior.betterkeynav.accessibility.MotionAction.POINTER_DOWN
import com.dpadwarrior.betterkeynav.accessibility.MotionAction.POINTER_UP
import com.dpadwarrior.betterkeynav.accessibility.MotionAction.UP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionPlanTest {

    private fun p(x: Int, y: Int) = GesturePoint(x, y)

    private val swipe = GestureStep.Move(listOf(listOf(p(0, 0), p(100, 0))))
    private val pinch = GestureStep.Move(listOf(listOf(p(100, 0), p(200, 0)), listOf(p(-100, 0), p(-200, 0))))

    @Test
    fun `one finger goes down, then moves along its path in ticks to the end`() {
        val frames = MotionPlan().move(swipe, 50, lift = false)

        assertEquals(listOf(DOWN, MOVE, MOVE, MOVE, MOVE), frames.map { it.action })
        assertEquals(listOf(0L, 12L, 25L, 37L, 50L), frames.map { it.atMs })
        assertEquals(listOf(p(0, 0)), frames[0].pointers)
        assertEquals(listOf(listOf(p(25, 0)), listOf(p(50, 0)), listOf(p(75, 0)), listOf(p(100, 0))), frames.drop(1).map { it.pointers })
    }

    @Test
    fun `a segment shorter than a tick is one move at its end`() {
        val frames = MotionPlan().move(swipe, 10, lift = false)

        assertEquals(listOf(DOWN, MOVE), frames.map { it.action })
        assertEquals(10L, frames.last().atMs)
        assertEquals(listOf(p(100, 0)), frames.last().pointers)
    }

    @Test
    fun `two fingers go down first then second with its index, and move together`() {
        val frames = MotionPlan().move(pinch, 16, lift = false)

        assertEquals(listOf(DOWN, POINTER_DOWN, MOVE), frames.map { it.action })
        assertEquals(listOf(p(100, 0)), frames[0].pointers)
        assertEquals(1, frames[1].actionIndex)
        assertEquals(listOf(p(100, 0), p(-100, 0)), frames[1].pointers)
        assertEquals(listOf(p(200, 0), p(-200, 0)), frames[2].pointers)
    }

    @Test
    fun `later segments carry on without going down again`() {
        val plan = MotionPlan()
        plan.move(pinch, 50, lift = false)

        val frames = plan.move(GestureStep.Move(listOf(listOf(p(200, 0), p(300, 0)), listOf(p(-200, 0), p(-300, 0)))), 50, lift = false)

        assertTrue(frames.all { it.action == MOVE })
        assertEquals(listOf(p(300, 0), p(-300, 0)), frames.last().pointers)
        assertTrue(plan.isDown)
    }

    @Test
    fun `a quick gesture lifts at the end of its move, last finger first`() {
        val plan = MotionPlan()
        val frames = plan.move(pinch, 32, lift = true)

        assertEquals(listOf(DOWN, POINTER_DOWN, MOVE, MOVE, POINTER_UP, UP), frames.map { it.action })
        val lift = frames.takeLast(2)
        assertEquals(1, lift[0].actionIndex)
        assertEquals(2, lift[0].pointers.size)
        assertEquals(0, lift[1].actionIndex)
        assertEquals(1, lift[1].pointers.size)
        assertEquals(listOf(32L, 32L), lift.map { it.atMs })
        assertFalse(plan.isDown)
    }

    @Test
    fun `a lift step holds still for its time, then lifts`() {
        val plan = MotionPlan()
        plan.move(swipe, 50, lift = false)

        val frames = plan.lift(listOf(p(100, 0)), 100)

        assertEquals(listOf(UP), frames.map { it.action })
        assertEquals(100L, frames[0].atMs)
        assertEquals(listOf(p(100, 0)), frames[0].pointers)
        assertFalse(plan.isDown)
    }

    @Test
    fun `cancelling cancels the fingers where they are, once`() {
        val plan = MotionPlan()
        plan.move(pinch, 16, lift = false)

        val frames = plan.cancel()

        assertEquals(listOf(CANCEL), frames.map { it.action })
        assertEquals(listOf(p(200, 0), p(-200, 0)), frames[0].pointers)
        assertEquals(emptyList<MotionFrame>(), plan.cancel())
    }

    @Test
    fun `nothing to cancel before the fingers go down or after they lift`() {
        val plan = MotionPlan()
        assertEquals(emptyList<MotionFrame>(), plan.cancel())

        plan.move(swipe, 50, lift = true)
        assertEquals(emptyList<MotionFrame>(), plan.cancel())
    }

    @Test
    fun `a bent path is followed by length`() {
        val path = listOf(p(0, 0), p(100, 0), p(100, 100))

        assertEquals(p(100, 0), MotionPlan.pointAlong(path, 0.5f))
        assertEquals(p(100, 50), MotionPlan.pointAlong(path, 0.75f))
        assertEquals(p(100, 100), MotionPlan.pointAlong(path, 1f))
        assertEquals(p(50, 0), MotionPlan.pointAlong(path, 0.25f))
    }

    @Test
    fun `a finger held in place stays put`() {
        val frames = MotionPlan().move(GestureStep.Move(listOf(listOf(p(5, 5)))), 100, lift = false)

        assertTrue(frames.all { it.pointers == listOf(p(5, 5)) })
        assertEquals(1 + 7, frames.size)
    }
}
