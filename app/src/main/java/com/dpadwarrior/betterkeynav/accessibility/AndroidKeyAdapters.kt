package com.dpadwarrior.betterkeynav.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Point
import android.graphics.Rect
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.dpadwarrior.betterkeynav.accessibility.appconfigs.AppAccessibilityConfig
import com.dpadwarrior.betterkeynav.accessibility.appconfigs.AppConfigLoader
import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePlan
import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePoint
import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds
import com.dpadwarrior.betterkeynav.accessibility.hints.HintWindow
import com.dpadwarrior.betterkeynav.accessibility.hints.toHintBounds
import com.dpadwarrior.betterkeynav.accessibility.hints.toRect
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollAction
import com.dpadwarrior.betterkeynav.accessibility.scroll.accessibilityActionId
import com.dpadwarrior.betterkeynav.accessibility.scroll.toScrollNode

// The real implementations of the interfaces in KeyPipelineInterfaces.kt.

class KeyEventInput(private val event: KeyEvent) : KeyInput {
    override val action get() = event.action
    override val keyCode get() = event.keyCode
    override val metaState get() = event.metaState
    override val deviceId get() = event.deviceId
    override val unicodeChar get() = event.unicodeChar
    override fun getUnicodeChar(metaState: Int) = event.getUnicodeChar(metaState)
    override fun copy() = KeyEventInput(KeyEvent(event))
}

class AccessibilityScreenNode(val node: AccessibilityNodeInfo) : ScreenNode {
    override val packageName get() = node.packageName
    override val className get() = node.className
    override val isEditable get() = node.isEditable
    override val isFocusable get() = node.isFocusable
    override val isClickable get() = node.isClickable
    override val isLongClickable get() = node.isLongClickable
    override val isVisibleToUser get() = node.isVisibleToUser
    override val isSelected get() = node.isSelected
    override val isCollection get() = node.collectionInfo != null
    override val windowId get() = node.windowId
    override val text get() = node.text
    override val textSelectionStart get() = node.textSelectionStart
    override val textSelectionEnd get() = node.textSelectionEnd
    override val childCount get() = node.childCount
    override val parent get() = node.parent?.let(::AccessibilityScreenNode)
    override fun child(index: Int) = node.getChild(index)?.let(::AccessibilityScreenNode)

    override fun boundsInScreen(): HintBounds =
        Rect().also(node::getBoundsInScreen).toHintBounds()

    override fun findInputFocus() =
        node.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let(::AccessibilityScreenNode)

    override fun focus() = node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
    override fun click() = node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    override fun longClick() = node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
    override fun scroll(action: ScrollAction) = node.performAction(action.accessibilityActionId())
    override fun toScrollNode() = node.toScrollNode()

    @Suppress("DEPRECATION")
    override fun recycle() = node.recycle()

    override fun equals(other: Any?) = other is AccessibilityScreenNode && node == other.node
    override fun hashCode() = node.hashCode()
    override fun toString() = node.toString()
}

class ServiceKeyScreen(private val service: AccessibilityService) : KeyScreen {

    private val appConfigs = AppConfigLoader.configs
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = service.getSystemService(AudioManager::class.java)

    override val density get() = service.resources.displayMetrics.density

    override fun activeRoot(): ScreenNode? =
        service.rootInActiveWindow?.let(::AccessibilityScreenNode)

    /**
     * Whether the on-screen keyboard is currently shown, checked via the actual IME window
     * rather than "is the focused node editable" - requires flagRetrieveInteractiveWindows in
     * the service config, without which getWindows always returns an empty list.
     */
    override fun isImeVisible(): Boolean {
        val windowList = service.windows
        val visible = windowList.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        windowList.forEach { it.recycle() }
        return visible
    }

    // The audio mode tells calls apart without the phone permission. Calls made by apps like
    // WhatsApp use MODE_IN_COMMUNICATION: they have no tones to type, so they don't count.
    override fun isInPhoneCall() = audioManager?.mode == AudioManager.MODE_IN_CALL

    /**
     * The active window plus any System UI windows (heads-up notifications, status bar) on
     * screen alongside it, for HintTargetCollector. Needs flagRetrieveInteractiveWindows.
     */
    override fun hintWindows(activeRoot: ScreenNode): List<HintWindow<ScreenNode>> {
        val activeNode = (activeRoot as AccessibilityScreenNode).node
        val result = mutableListOf<HintWindow<ScreenNode>>()
        var activeFound = false
        val windowList = service.windows
        for (window in windowList) {
            val bounds = Rect().also(window::getBoundsInScreen).toHintBounds()
            if (window.id == activeNode.windowId) {
                result += HintWindow(activeRoot, isActive = true, isSystemUi = false, window.layer, bounds)
                activeFound = true
            } else if (window.type == AccessibilityWindowInfo.TYPE_SYSTEM) {
                val root = window.root ?: continue
                if (root.packageName == KeyPipeline.SYSTEM_UI_PACKAGE) {
                    result += HintWindow(
                        AccessibilityScreenNode(root), isActive = false, isSystemUi = true, window.layer, bounds
                    )
                }
            }
        }
        windowList.forEach { it.recycle() }
        if (!activeFound) {
            result += HintWindow(
                activeRoot, isActive = true, isSystemUi = false, Int.MIN_VALUE, activeRoot.boundsInScreen()
            )
        }
        Log.d("BetterKeyNav", "Hint windows: " + result.joinToString {
            "${it.root.packageName}(active=${it.isActive}, layer=${it.layer}, ${it.bounds})"
        })
        return result
    }

    override fun elementOverride(
        elementType: AppAccessibilityConfig.ElementType,
        root: ScreenNode,
    ): ScreenNode? = appConfigs[root.packageName?.toString()]
        ?.getElementOverride(elementType, (root as AccessibilityScreenNode).node)
        ?.let(::AccessibilityScreenNode)

    override fun performGlobalAction(action: Int) = service.performGlobalAction(action)

    override fun tap(bounds: HintBounds, long: Boolean, onFinished: () -> Unit): Boolean {
        val path = Path().apply { moveTo(bounds.centerX.toFloat(), bounds.centerY.toFloat()) }
        // A long press is held past the app's long-press timeout, with some margin so a busy app
        // still sees it as long; a tap is short enough never to count as one.
        val duration = if (long) ViewConfiguration.getLongPressTimeout() + LONG_PRESS_MARGIN_MS else TAP_MS
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, duration))
            .build()
        val callback = object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) = finish()
            override fun onCancelled(gestureDescription: GestureDescription?) = finish()

            // The touch is over, but the app may still be reacting to it.
            private fun finish() {
                mainHandler.postDelayed(onFinished, TAP_SETTLE_MS)
            }
        }
        return service.dispatchGesture(gesture, callback, null)
    }

    override fun screenArea(): HintBounds {
        val windowManager = service.getSystemService(WindowManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return windowManager.maximumWindowMetrics.bounds.toHintBounds()
        }
        val size = Point()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealSize(size)
        return HintBounds(0, 0, size.x, size.y)
    }

    override fun gestureArea(activeRoot: ScreenNode): HintBounds {
        val windowId = (activeRoot as AccessibilityScreenNode).node.windowId
        val windowList = service.windows
        val bounds = windowList.firstOrNull { it.id == windowId }
            ?.let { window -> Rect().also(window::getBoundsInScreen).toHintBounds() }
        windowList.forEach { it.recycle() }
        return bounds?.takeUnless { it.isEmpty } ?: activeRoot.boundsInScreen()
    }

    override fun performGesture(plan: GesturePlan, onFinished: () -> Unit): Boolean {
        val builder = GestureDescription.Builder()
        when (plan) {
            is GesturePlan.Tap -> builder.addStroke(stroke(listOf(plan.point), 0, TAP_MS))
            is GesturePlan.LongPress -> builder.addStroke(
                stroke(listOf(plan.point), 0, ViewConfiguration.getLongPressTimeout() + LONG_PRESS_MARGIN_MS)
            )
            // Well inside the double-tap timeout (300 ms by default).
            is GesturePlan.DoubleTap -> builder
                .addStroke(stroke(listOf(plan.point), 0, TAP_MS))
                .addStroke(stroke(listOf(plan.point), DOUBLE_TAP_GAP_MS, TAP_MS))
            // A flick fast enough to fling a list; a drag slow enough not to.
            is GesturePlan.Swipe -> builder.addStroke(
                stroke(
                    plan.points, 0,
                    when {
                        plan.slow -> DRAG_MS
                        plan.steady -> STEADY_MS
                        else -> FLICK_MS
                    }
                )
            )
            // Both fingers down together, moving at the same pace.
            is GesturePlan.TwoFinger -> {
                val duration = if (plan.turn != 0) TWIRL_MS else PINCH_MS
                builder
                    .addStroke(stroke(plan.first, 0, duration))
                    .addStroke(stroke(plan.second, 0, duration))
            }
        }
        val callback = object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) = onFinished()
            override fun onCancelled(gestureDescription: GestureDescription?) = onFinished()
        }
        return service.dispatchGesture(builder.build(), callback, null)
    }

    private fun stroke(points: List<GesturePoint>, startMs: Long, durationMs: Long): GestureDescription.StrokeDescription {
        val path = Path().apply {
            moveTo(points[0].x.toFloat(), points[0].y.toFloat())
            for (point in points.drop(1)) lineTo(point.x.toFloat(), point.y.toFloat())
        }
        return GestureDescription.StrokeDescription(path, startMs, durationMs)
    }

    private companion object {
        const val FLICK_MS = 250L
        const val STEADY_MS = 450L
        const val PINCH_MS = 400L
        const val TWIRL_MS = 600L
        const val DRAG_MS = 1_200L
        const val DOUBLE_TAP_GAP_MS = 120L
        const val TAP_MS = 50L
        const val TAP_SETTLE_MS = 100L
        const val LONG_PRESS_MARGIN_MS = 300L
    }
}

object AndroidKeyboard : Keyboard {
    override fun keyName(keyCode: Int) = KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")

    override fun charsFor(deviceId: Int): (Int) -> Char? {
        val keyCharacterMap = try {
            KeyCharacterMap.load(deviceId)
        } catch (e: KeyCharacterMap.UnavailableException) {
            KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD)
        }
        return { keyCode -> keyCharacterMap.get(keyCode, 0).takeIf { it > 0 }?.toChar() }
    }
}

class MainLooperLongPressTimer : LongPressTimer {
    private val handler = Handler(Looper.getMainLooper())

    override fun schedule(task: Runnable) {
        handler.postDelayed(task, ViewConfiguration.getLongPressTimeout().toLong())
    }

    override fun cancel(task: Runnable) = handler.removeCallbacks(task)
}

class ServiceHintOverlay(
    service: AccessibilityService,
    style: () -> OverlayStyle,
) : HintOverlay {
    private val overlay by lazy { QuickJumpOverlay(service, style) }

    override fun show(labels: List<Pair<String, HintBounds>>, status: QuickJumpOverlay.Status) =
        overlay.show(labels.map { (label, bounds) -> label to bounds.toRect() }, status)

    override fun updateStatus(status: QuickJumpOverlay.Status) = overlay.updateStatus(status)
    override fun hide() = overlay.hide()
}

class ServiceGestureOverlay(
    service: AccessibilityService,
    style: () -> OverlayStyle,
) : GestureOverlay {
    private val overlay by lazy { GestureGridOverlay(service, style) }

    override fun show(area: HintBounds, path: List<GesturePoint>, twoFinger: GesturePlan.TwoFinger?, lines: List<String>) =
        overlay.show(area, path, twoFinger, lines)

    override fun hide() = overlay.hide()
}

class ServicePointerOverlay(service: AccessibilityService) : PointerOverlay {
    private val overlay by lazy { PointerArrowOverlay(service) }

    override fun show(point: GesturePoint, pressed: Boolean) = overlay.show(point, pressed)
    override fun hide() = overlay.hide()
}

class ChoreographerTicker : FrameTicker, Choreographer.FrameCallback {
    private var onFrame: ((Long) -> Unit)? = null
    private var lastFrameNanos = 0L

    override fun start(onFrame: (elapsedMs: Long) -> Unit) {
        val wasRunning = this.onFrame != null
        this.onFrame = onFrame
        if (wasRunning) return
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun stop() {
        onFrame = null
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        // A frame that comes late mustn't make the movement jump.
        val elapsedMs = ((frameTimeNanos - lastFrameNanos) / 1_000_000).coerceIn(0, MAX_FRAME_MS)
        if (lastFrameNanos != 0L) onFrame?.invoke(elapsedMs)
        lastFrameNanos = frameTimeNanos
        if (onFrame != null) Choreographer.getInstance().postFrameCallback(this)
    }

    private companion object {
        const val MAX_FRAME_MS = 50L
    }
}

class ServiceInputModeBanner(
    service: AccessibilityService,
    style: () -> OverlayStyle,
) : InputModeBanner {
    private val overlay by lazy { InputModeOverlay(service, style) }

    override fun show() = overlay.show()
    override fun hide() = overlay.hide()
}

class ServiceStatusToast(service: AccessibilityService) : StatusToast {
    // See StatusToastOverlay for why not a real Toast.
    private val overlay by lazy { StatusToastOverlay(service) }

    override fun show(message: String) = overlay.show(message)
    override fun hide() = overlay.hide()
}

class ServiceTouchBlocker(private val service: AccessibilityService) : TouchBlocker {
    private val shield by lazy { TouchLockOverlay(service) }

    // The input filter only hands touchscreen events to services while touch exploration
    // (TalkBack) is off - with it on, the claim would silently not apply, so use the overlay.
    override fun canUseInputFilter(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        val accessibilityManager =
            service.getSystemService(AccessibilityService.ACCESSIBILITY_SERVICE) as AccessibilityManager
        return !accessibilityManager.isTouchExplorationEnabled
    }

    override fun setInputFilter(enabled: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val info = service.serviceInfo ?: return
        info.motionEventSources = if (enabled) InputDevice.SOURCE_TOUCHSCREEN else 0
        service.serviceInfo = info
    }

    override fun showShield() = shield.show()
    override fun hideShield() = shield.hide()
}

/** [HighlightNode] over a framework node. */
class AccessibilityHighlightNode(private val node: AccessibilityNodeInfo) : HighlightNode {
    override val isFocused get() = node.isFocused
    override val isVisible get() = node.isVisibleToUser
    override val bounds get() = Rect().also(node::getBoundsInScreen).toHintBounds()
    override fun refresh() = node.refresh()
    override fun recycle() = node.recycle()
}

class MainLooperHighlightScheduler : FocusHighlightTracker.Scheduler {
    private val handler = Handler(Looper.getMainLooper())

    override fun schedule(delayMs: Long, block: () -> Unit) {
        handler.postDelayed(block, delayMs)
    }

    override fun cancel() = handler.removeCallbacksAndMessages(null)
    override fun now() = SystemClock.uptimeMillis()
}
