package com.dpadwarrior.betterkeynav.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.dpadwarrior.betterkeynav.BuildConfig
import kotlin.math.abs

/**
 * Performs touch gestures on an element: presses, taps, swipes, pinches and rotations, each shown
 * by on-screen dots ([GestureCueOverlay]). It knows nothing about keys or focus, so key bindings
 * and per-app configs can both call it with a node or its screen bounds. One gesture at a time;
 * main thread only.
 *
 * The dots show when [showCue] says so at a gesture's start; off, the overlay is never created
 * (or, if it was, taken away). A gesture is sent before its dots are shown: the first one adds
 * the overlay's window, which can take long enough to make a gesture miss its timing. [destroy]
 * takes the overlay away for good.
 *
 * Each gesture goes out one of two ways, chosen by its caller with a [GestureRoute]: dispatched
 * through the accessibility service, or, for [GestureRoute.SHIZUKU_INJECT], played as touch events
 * through [motionInjector], which Touch lock doesn't capture. Both play the same steps with the
 * same timing.
 *
 * [onDone] runs once when a gesture ends: completed, cancelled, or failed to dispatch. When the
 * system cancels one, [onSystemCancel] runs first.
 */
class GestureDispatcher(
    private val service: AccessibilityService,
    private val showCue: () -> Boolean = { true },
    private val motionInjector: MotionInjector? = null,
    private val onSystemCancel: () -> Unit = {}
) {

    private val cue by lazy { GestureCueOverlay(service) }
    private var cueCreated = false

    // The gesture in progress, if any, and the last dispatched stroke of each finger to continue
    // from. A quick gesture is one released step, dispatched as a single stroke per finger.
    private var steps: HeldSteps? = null
    private var quick = false
    private var label = ""
    private var moveMs = SEGMENT_MS
    private var firstMoveMs = SEGMENT_MS
    private var liftMs = LIFT_HOLD_MS
    private var lastStrokes: List<GestureDescription.StrokeDescription> = emptyList()
    private var onDone: () -> Unit = {}
    private var startedMs = 0L
    private var cueOn = true

    // Injected gestures: the touch events of what's been played, and when they're due. Callbacks
    // are tagged with [motionToken] so a gesture that ends can drop the ones still waiting.
    private var injecting = false
    private var plan = MotionPlan()
    private var downTime = 0L
    private var segmentCount = 0
    private val handler = Handler(Looper.getMainLooper())
    private val motionToken = Any()

    /** Whether a gesture is in progress. */
    val isBusy: Boolean get() = steps != null

    /** Whether a held gesture is in progress and not yet released. */
    val isHeld: Boolean get() = steps?.isReleased == false

    fun tap(node: AccessibilityNodeInfo, onDone: () -> Unit = {}, route: GestureRoute = GestureRoute.NORMAL) =
        tap(node.screenBounds(), onDone, route)

    /** Taps the centre of the on-screen part of [bounds]: a press released right away. */
    fun tap(bounds: GestureBounds, onDone: () -> Unit = {}, route: GestureRoute = GestureRoute.NORMAL): Boolean {
        if (!startPress(bounds, onDone, route)) return false
        release()
        return true
    }

    fun startPress(node: AccessibilityNodeInfo, onDone: () -> Unit = {}, route: GestureRoute = GestureRoute.NORMAL) =
        startPress(node.screenBounds(), onDone, route)

    /**
     * Puts a finger down at the centre of the on-screen part of [bounds] and keeps it there until
     * [release], so a quick press is a tap and a long one is a long press. False if busy or it's
     * off screen.
     */
    fun startPress(bounds: GestureBounds, onDone: () -> Unit = {}, route: GestureRoute = GestureRoute.NORMAL): Boolean {
        if (isBusy) return false
        val metrics = service.resources.displayMetrics
        val point = TapGeometry.tapPoint(bounds, metrics.widthPixels, metrics.heightPixels)
        if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Press: bounds=$bounds point=$point")
        if (point == null) return false
        return begin(HeldPress(point), "Press", onDone, route, quick = false, firstMoveMs = MIN_PRESS_MS, moveMs = PRESS_SEGMENT_MS, liftMs = PRESS_LIFT_MS)
    }

    fun startSwipe(
        node: AccessibilityNodeInfo,
        direction: SwipeDirection,
        mode: SwipeMode,
        onDone: () -> Unit = {},
        route: GestureRoute = GestureRoute.NORMAL
    ) = startSwipe(node.screenBounds(), direction, mode, onDone, route)

    /**
     * Swipes in [direction] from inside [bounds] (see [SwipeGeometry.computeSwipe]). In
     * [SwipeMode.HOLD] the finger keeps moving until [release] or the edge of the screen; in
     * [SwipeMode.QUICK] it does one fixed swipe. False if busy or there's no room.
     */
    fun startSwipe(
        bounds: GestureBounds,
        direction: SwipeDirection,
        mode: SwipeMode,
        onDone: () -> Unit = {},
        route: GestureRoute = GestureRoute.NORMAL
    ): Boolean {
        if (isBusy) return false
        val metrics = service.resources.displayMetrics
        val path = SwipeGeometry.computeSwipe(
            bounds, metrics.widthPixels, metrics.heightPixels, direction, metrics.density
        )
        if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Swipe $direction ($mode): bounds=$bounds path=$path")
        if (path == null) return false
        val quick = mode == SwipeMode.QUICK
        val held = if (quick) {
            val length = maxOf(abs(path.endX - path.startX), abs(path.endY - path.startY))
            HeldSwipe(path, length, length).also { it.release() }
        } else {
            val step = (SWIPE_SPEED_DP_PER_S * metrics.density * SEGMENT_MS / 1000).toInt()
            val minDistance = (MIN_SWIPE_DISTANCE_DP * metrics.density).toInt()
            HeldSwipe(path, step, minDistance)
        }
        return begin(held.asSteps(), "Swipe $direction", onDone, route, quick, moveMs = if (quick) QUICK_SWIPE_MS else SEGMENT_MS)
    }

    fun startPinch(
        node: AccessibilityNodeInfo,
        direction: PinchDirection,
        mode: SwipeMode,
        onDone: () -> Unit = {},
        route: GestureRoute = GestureRoute.NORMAL
    ) = startPinch(node.screenBounds(), direction, mode, onDone, route)

    /**
     * Two fingers on either side of the centre of [bounds] spread ([PinchDirection.OUT]) or close
     * ([PinchDirection.IN], see [PinchGeometry.computePinch]). In [SwipeMode.HOLD] they keep moving
     * until [release] or the end; in [SwipeMode.QUICK] they do it all at once. False if busy or
     * there's no room.
     */
    fun startPinch(
        bounds: GestureBounds,
        direction: PinchDirection,
        mode: SwipeMode,
        onDone: () -> Unit = {},
        route: GestureRoute = GestureRoute.NORMAL
    ): Boolean {
        if (isBusy) return false
        val metrics = service.resources.displayMetrics
        val span = PinchGeometry.computePinch(bounds, metrics.widthPixels, metrics.heightPixels, metrics.density)
        if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Pinch $direction ($mode): bounds=$bounds span=$span")
        if (span == null) return false
        val total = (span.maxRadius - span.minRadius).toFloat()
        val quick = mode == SwipeMode.QUICK
        val held = HeldGesture(
            { PinchGeometry.fingersAt(span, direction, it) },
            stepProgress = if (quick) 1f else PINCH_SPEED_DP_PER_S * metrics.density * SEGMENT_MS / 1000 / total,
            minProgress = if (quick) 1f else MIN_PINCH_DP * metrics.density / total
        )
        if (quick) held.release()
        return begin(held, "Pinch $direction", onDone, route, quick, moveMs = if (quick) QUICK_PINCH_MS else SEGMENT_MS)
    }

    fun startRotate(
        node: AccessibilityNodeInfo,
        direction: RotateDirection,
        mode: SwipeMode,
        onDone: () -> Unit = {},
        route: GestureRoute = GestureRoute.NORMAL
    ) = startRotate(node.screenBounds(), direction, mode, onDone, route)

    /**
     * Two fingers on either side of the centre of [bounds] turn [direction] around it (see
     * [RotateGeometry.computeRotate]). In [SwipeMode.HOLD] they keep turning until [release] or a
     * full turn; in [SwipeMode.QUICK] they turn a quarter. False if busy or there's no room.
     */
    fun startRotate(
        bounds: GestureBounds,
        direction: RotateDirection,
        mode: SwipeMode,
        onDone: () -> Unit = {},
        route: GestureRoute = GestureRoute.NORMAL
    ): Boolean {
        if (isBusy) return false
        val metrics = service.resources.displayMetrics
        val circle = RotateGeometry.computeRotate(bounds, metrics.widthPixels, metrics.heightPixels, metrics.density)
        if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Rotate $direction ($mode): bounds=$bounds circle=$circle")
        if (circle == null) return false
        val quick = mode == SwipeMode.QUICK
        val totalDegrees = if (quick) QUICK_ROTATE_DEGREES else MAX_ROTATE_DEGREES
        val held = HeldGesture(
            { RotateGeometry.fingersAt(circle, direction, it * totalDegrees) },
            stepProgress = if (quick) 1f else ROTATE_SPEED_DEG_PER_S * SEGMENT_MS / 1000 / totalDegrees,
            minProgress = if (quick) 1f else MIN_ROTATE_DEGREES / totalDegrees,
            maxChordProgress = ROTATE_CHORD_DEGREES / totalDegrees
        )
        if (quick) held.release()
        return begin(held, "Rotate $direction", onDone, route, quick, moveMs = if (quick) QUICK_ROTATE_MS else SEGMENT_MS)
    }

    /** Adds the dots' overlay now, while nothing waits on the main thread, if the dots are on. */
    fun prepareCue() {
        if (!showCue()) return
        cueCreated = true
        cue.prepare()
    }

    /** Takes the dots' overlay away; call when the service is destroyed. */
    fun destroy() {
        if (cueCreated) cue.release()
    }

    /** Stops a held gesture: the fingers hold still, then lift. */
    fun release() {
        steps?.release()
    }

    private fun begin(
        gesture: HeldSteps,
        label: String,
        onDone: () -> Unit,
        route: GestureRoute,
        quick: Boolean,
        moveMs: Long,
        firstMoveMs: Long = moveMs,
        liftMs: Long = LIFT_HOLD_MS
    ): Boolean {
        this.onDone = onDone
        injecting = route == GestureRoute.SHIZUKU_INJECT
        plan = MotionPlan()
        segmentCount = 0
        this.label = label
        this.quick = quick
        this.moveMs = moveMs
        this.firstMoveMs = firstMoveMs
        this.liftMs = liftMs
        steps = gesture
        startedMs = SystemClock.uptimeMillis()
        cueOn = showCue()
        if (!cueOn) destroy()
        lastStrokes = emptyList()
        return dispatchNextSegment()
    }

    /** Dispatches the gesture's next segment; the one after goes out when this one completes. */
    private fun dispatchNextSegment(): Boolean {
        val held = steps
        if (held != null && !held.isReleased && HoldLimit.expired(startedMs, SystemClock.uptimeMillis())) {
            if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "$label held too long, releasing")
            held.release()
        }
        val step = held?.next()
        if (step == null) {
            finish()
            return false
        }
        val first = segmentCount++ == 0
        val moveDuration = if (first) firstMoveMs else moveMs
        if (injecting) return play(step, moveDuration).also { showCue(held, step, first, moveDuration) }
        val strokes = when (step) {
            // A quick gesture lifts at speed at the end, so the content flings.
            is GestureStep.Move -> step.paths.mapIndexed { i, points ->
                stroke(i, Path().apply {
                    moveTo(points.first().x.toFloat(), points.first().y.toFloat())
                    for (p in points.drop(1)) lineTo(p.x.toFloat(), p.y.toFloat())
                }, moveDuration, !quick)
            }
            is GestureStep.Lift -> step.at.mapIndexed { i, p ->
                stroke(i, Path().apply { moveTo(p.x.toFloat(), p.y.toFloat()) }, liftMs, false)
            }
        }
        lastStrokes = strokes
        return dispatch(strokes) {
            if (step is GestureStep.Lift || quick) finish() else dispatchNextSegment()
        }.also { showCue(held, step, first, moveDuration) }
    }

    /** Shows the dots for [step], unless the gesture already ended. After the gesture is sent, not before. */
    private fun showCue(held: HeldSteps, step: GestureStep, first: Boolean, moveDuration: Long) {
        if (step !is GestureStep.Move || !cueOn || steps !== held) return
        cueCreated = true
        if (first) cue.down(step.from)
        cue.moveTo(step.to, moveDuration)
    }

    /**
     * Plays [step] as touch events: the ones due now go out at once, the rest on the main thread's
     * clock, then the next segment (or the end) after the step's duration. False if the first
     * events can't be delivered, in which case the gesture is over.
     */
    private fun play(step: GestureStep, moveDuration: Long): Boolean {
        val frames = when (step) {
            is GestureStep.Move -> plan.move(step, moveDuration, lift = quick)
            is GestureStep.Lift -> plan.lift(step.at, liftMs)
        }
        val base = SystemClock.uptimeMillis()
        for (frame in frames) {
            if (frame.atMs == 0L) {
                if (!inject(frame)) return false
            } else {
                handler.postAtTime({ inject(frame) }, motionToken, base + frame.atMs)
            }
        }
        val duration = if (step is GestureStep.Move) moveDuration else liftMs
        handler.postAtTime({
            if (step is GestureStep.Lift || quick) finish() else dispatchNextSegment()
        }, motionToken, base + duration)
        return true
    }

    private fun inject(frame: MotionFrame): Boolean {
        val injector = motionInjector
        if (injector == null) {
            abortInjection()
            return false
        }
        val now = SystemClock.uptimeMillis()
        if (frame.action == MotionAction.DOWN) downTime = now
        val event = frame.toMotionEvent(downTime, now)
        if (injector.injectMotion(event)) return true
        event.recycle()
        if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "$label not injected")
        abortInjection()
        return false
    }

    /** Ends an injected gesture that can't go on: whatever is down is cancelled. */
    private fun abortInjection() {
        handler.removeCallbacksAndMessages(motionToken)
        for (frame in plan.cancel()) {
            val event = frame.toMotionEvent(downTime, SystemClock.uptimeMillis())
            if (motionInjector?.injectMotion(event) != true) event.recycle()
        }
        finish()
    }

    /** Finger [index]'s next stroke: a new one, or the continuation of its last. */
    private fun stroke(index: Int, path: Path, duration: Long, willContinue: Boolean) =
        lastStrokes.getOrNull(index)?.continueStroke(path, 0, duration, willContinue)
            ?: GestureDescription.StrokeDescription(path, 0, duration, willContinue)

    /** Dispatches [strokes] as one gesture; [onCompleted] runs when it completes, [finish] if it doesn't. */
    private fun dispatch(strokes: List<GestureDescription.StrokeDescription>, onCompleted: () -> Unit): Boolean {
        val gesture = GestureDescription.Builder().apply { strokes.forEach(::addStroke) }.build()
        val dispatched = service.dispatchGesture(gesture, object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) = onCompleted()

            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "$label cancelled")
                onSystemCancel()
                finish()
            }
        }, null)
        if (!dispatched) {
            if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "$label not dispatched")
            finish()
        }
        return dispatched
    }

    private fun finish() {
        handler.removeCallbacksAndMessages(motionToken)
        steps = null
        if (cueOn && cueCreated) cue.lift()
        val done = onDone
        onDone = {}
        done()
    }

    private fun HeldSwipe.asSteps() = object : HeldSteps {
        override val isReleased get() = this@asSteps.isReleased

        override fun release() = this@asSteps.release()

        override fun next(): GestureStep? = when (val step = this@asSteps.next()) {
            null -> null
            is SwipeStep.Move -> GestureStep.Move(listOf(listOf(step.from, step.to)))
            is SwipeStep.Lift -> GestureStep.Lift(listOf(step.at))
        }
    }

    private fun AccessibilityNodeInfo.screenBounds(): GestureBounds {
        val rect = Rect().also(::getBoundsInScreen)
        return GestureBounds(rect.left, rect.top, rect.right, rect.bottom)
    }

    private companion object {
        // A press is at least this long, then goes on in segments of PRESS_SEGMENT_MS.
        const val MIN_PRESS_MS = 50L
        const val PRESS_SEGMENT_MS = 100L
        const val PRESS_LIFT_MS = 10L
        // A Hold gesture moves at these speeds, in segments of SEGMENT_MS.
        const val SWIPE_SPEED_DP_PER_S = 600
        const val PINCH_SPEED_DP_PER_S = 300 // per finger, along its radius
        const val ROTATE_SPEED_DEG_PER_S = 180f
        const val SEGMENT_MS = 50L
        const val QUICK_SWIPE_MS = 250L
        const val QUICK_PINCH_MS = 250L
        const val QUICK_ROTATE_MS = 300L
        const val QUICK_ROTATE_DEGREES = 90f
        const val MAX_ROTATE_DEGREES = 360f
        // An arc is dispatched as straight pieces this long.
        const val ROTATE_CHORD_DEGREES = 10f
        // A short press still moves this far, past the touch slop, so it never reads as a tap.
        const val MIN_SWIPE_DISTANCE_DP = 48
        const val MIN_PINCH_DP = 48
        const val MIN_ROTATE_DEGREES = 30f
        // Still time before lifting, so the release has no velocity and the content doesn't fling.
        const val LIFT_HOLD_MS = 100L
    }
}

/** The default display; injected touches go to it, as the accessibility path's do. */
private const val DEFAULT_DISPLAY_ID = 0

// MotionEvent.setDisplayId is hidden. Without it the event has no display and the system picks one.
private val setDisplayId by lazy {
    try {
        MotionEvent::class.java.getMethod("setDisplayId", Int::class.javaPrimitiveType)
    } catch (e: ReflectiveOperationException) {
        null
    }
}

/** The touchscreen event [this] describes: fingers in contact, finger id = index. */
private fun MotionFrame.toMotionEvent(downTime: Long, eventTime: Long): MotionEvent {
    val properties = Array(pointers.size) {
        MotionEvent.PointerProperties().apply {
            id = it
            toolType = MotionEvent.TOOL_TYPE_FINGER
        }
    }
    val coords = Array(pointers.size) {
        MotionEvent.PointerCoords().apply {
            x = pointers[it].x.toFloat()
            y = pointers[it].y.toFloat()
            pressure = 1f
            size = 1f
        }
    }
    val code = when (action) {
        MotionAction.DOWN -> MotionEvent.ACTION_DOWN
        MotionAction.POINTER_DOWN ->
            MotionEvent.ACTION_POINTER_DOWN or (actionIndex shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        MotionAction.MOVE -> MotionEvent.ACTION_MOVE
        MotionAction.POINTER_UP ->
            MotionEvent.ACTION_POINTER_UP or (actionIndex shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        MotionAction.UP -> MotionEvent.ACTION_UP
        MotionAction.CANCEL -> MotionEvent.ACTION_CANCEL
    }
    val event = MotionEvent.obtain(
        downTime, eventTime, code, pointers.size, properties, coords,
        0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
    )
    try {
        setDisplayId?.invoke(event, DEFAULT_DISPLAY_ID)
    } catch (e: ReflectiveOperationException) {
        // Left to the system.
    }
    return event
}
