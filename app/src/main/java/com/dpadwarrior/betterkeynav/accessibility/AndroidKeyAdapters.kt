package com.dpadwarrior.betterkeynav.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.dpadwarrior.betterkeynav.BuildConfig
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.dpadwarrior.betterkeynav.accessibility.appconfigs.AppAccessibilityConfig
import com.dpadwarrior.betterkeynav.accessibility.appconfigs.AppConfigLoader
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
    override val repeatCount get() = event.repeatCount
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
    override val isVisibleToUser get() = node.isVisibleToUser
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

    override fun dismiss() =
        node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_DISMISS } &&
            node.performAction(AccessibilityNodeInfo.ACTION_DISMISS)

    override fun scroll(action: ScrollAction) = node.performAction(action.accessibilityActionId())
    override fun toScrollNode() = node.toScrollNode()

    @Suppress("DEPRECATION")
    override fun recycle() = node.recycle()

    override fun equals(other: Any?) = other is AccessibilityScreenNode && node == other.node
    override fun hashCode() = node.hashCode()
    override fun toString() = node.toString()
}

class ServiceKeyScreen(
    private val service: AccessibilityService,
    private val showGestureCue: () -> Boolean = { true },
    private val motionInjector: MotionInjector? = null
) : KeyScreen {

    private val appConfigs = AppConfigLoader.configs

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

    /**
     * The shade is open when System UI owns a TYPE_SYSTEM window at least half the display tall.
     * A heads-up popup or the status bar is a short window, and an accessibility window's bounds
     * are its touchable area, so a collapsed shade window that is only showing a heads-up is
     * short too. Needs flagRetrieveInteractiveWindows.
     */
    override fun isShadeOpen(): Boolean {
        val windowList = service.windows
        val open = windowList.any(::isShadeWindow)
        windowList.forEach { it.recycle() }
        return open
    }

    private fun isShadeWindow(window: AccessibilityWindowInfo): Boolean {
        if (window.type != AccessibilityWindowInfo.TYPE_SYSTEM) return false
        val bounds = Rect().also(window::getBoundsInScreen)
        if (bounds.height() * 2 < service.resources.displayMetrics.heightPixels) return false
        val root = window.root ?: return false
        val isSystemUi = root.packageName == KeyPipeline.SYSTEM_UI_PACKAGE
        @Suppress("DEPRECATION")
        root.recycle()
        return isSystemUi
    }

    override fun closeShade(): Boolean = service.performGlobalAction(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AccessibilityService.GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE
        } else {
            AccessibilityService.GLOBAL_ACTION_BACK
        }
    )

    /**
     * The notification row inside a System UI TYPE_SYSTEM window while the shade is closed. The
     * status bar window has no row, so a row is what tells a heads-up popup from it. A row is a
     * node with System UI's notification row view id, or one that offers ACTION_DISMISS.
     */
    override fun headsUp(): ScreenNode? {
        val windowList = service.windows
        try {
            if (windowList.any(::isShadeWindow)) return null
            for (window in windowList) {
                if (window.type != AccessibilityWindowInfo.TYPE_SYSTEM) continue
                val root = window.root ?: continue
                if (root.packageName != KeyPipeline.SYSTEM_UI_PACKAGE) continue
                findNotificationRow(root, budget = intArrayOf(MAX_HEADS_UP_NODES))?.let {
                    return AccessibilityScreenNode(it)
                }
            }
            return null
        } finally {
            windowList.forEach { it.recycle() }
        }
    }

    // Outermost first, so a row is found before anything inside it.
    private fun findNotificationRow(node: AccessibilityNodeInfo, budget: IntArray): AccessibilityNodeInfo? {
        if (budget[0]-- <= 0) return null
        if (node.isVisibleToUser &&
            (node.viewIdResourceName == NOTIFICATION_ROW_ID ||
                node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_DISMISS })
        ) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findNotificationRow(child, budget)?.let { return it }
        }
        return null
    }

    /**
     * Swipes up across the row, which on stock Android hides a heads-up popup and keeps the
     * notification in the shade. There's no public API for it. Needs canPerformGestures.
     */
    override fun hideHeadsUp(headsUp: ScreenNode): Boolean {
        val bounds = headsUp.boundsInScreen()
        if (bounds.right <= bounds.left || bounds.bottom <= bounds.top) return false
        val height = bounds.bottom - bounds.top
        val startY = (bounds.bottom - height / 4).toFloat()
        val path = Path().apply {
            moveTo((bounds.left + bounds.right) / 2f, startY)
            lineTo((bounds.left + bounds.right) / 2f, maxOf(0f, startY - height))
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, SWIPE_DURATION_MS))
            .build()
        return service.dispatchGesture(gesture, null, null)
    }

    private val gestures by lazy {
        GestureDispatcher(service, showGestureCue, motionInjector, onSystemCancel = { onGestureCancelled() })
    }

    /** Releases what the gesture dots hold; the service is going away. */
    fun destroy() = gestures.destroy()

    /** Sets up the gesture dots' overlay ahead of the first gesture (see GestureCueOverlay.prepare). */
    fun prepareGestures() = gestures.prepareCue()
    private val handler = Handler(Looper.getMainLooper())

    // Where focus goes back once a gesture ends (see FocusRestore): the focused element's
    // on-screen centre, in the window the gesture started in.
    private var restorePoint: GesturePoint? = null
    private var gestureWindowId = -1
    private var restorePending = false
    // The element the last restore focused. The app applies that late, so until it does the
    // reported focus is still the list; null once a restore focuses nothing.
    private var lastRestored: GestureBounds? = null
    private val restoreFocus = Runnable { restoreFocusAfterGesture() }

    // A press that came while the previous gesture was still finishing; it starts once that one
    // is done. [windowId] is the window it was pressed in: it's dropped if another is active by then.
    private class QueuedGesture(val label: String, val windowId: Int, val begin: (GestureBounds) -> Boolean) {
        // Its key came up before it started.
        var released = false
    }
    private var queued: QueuedGesture? = null

    override var onGesturesIdle: () -> Unit = {}
    override var onGestureCancelled: () -> Unit = {}

    override fun startSwipe(root: ScreenNode, direction: SwipeDirection, mode: SwipeMode, route: GestureRoute) =
        start(root, "Swipe $direction") { gestures.startSwipe(it, direction, mode, ::onGestureDone, route) }

    override fun startPinch(root: ScreenNode, direction: PinchDirection, mode: SwipeMode, route: GestureRoute) =
        start(root, "Pinch $direction") { gestures.startPinch(it, direction, mode, ::onGestureDone, route) }

    override fun startRotate(root: ScreenNode, direction: RotateDirection, mode: SwipeMode, route: GestureRoute) =
        start(root, "Rotate $direction") { gestures.startRotate(it, direction, mode, ::onGestureDone, route) }

    override fun startTap(root: ScreenNode, route: GestureRoute) =
        start(root, "Tap") { gestures.startPress(it, ::onGestureDone, route) }

    override fun endGesture() {
        val waiting = queued
        if (waiting != null) waiting.released = true else gestures.release()
    }

    override fun cancelGestures() {
        queued = null
        gestures.release()
        if (!gestures.isBusy) onGesturesIdle()
    }

    private fun start(root: ScreenNode, label: String, begin: (GestureBounds) -> Boolean): Boolean {
        val gesture = QueuedGesture(label, windowIdOf(root), begin)
        if (gestures.isBusy) return queue(gesture)
        restoreFocusIfPending()
        return beginGesture(root, gesture)
    }

    /** Runs [next] once the gesture that's finishing is done. Dropped while a gesture is held. */
    private fun queue(next: QueuedGesture): Boolean {
        if (gestures.isHeld) {
            if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Gesture: a gesture is held, skipping")
            return false
        }
        queued = next
        return true
    }

    override fun isGestureActive() = gestures.isBusy || queued != null

    override fun settleGesture() {
        restoreFocusIfPending()
    }

    /** A quick repeat press: put focus back first, or there'd be nothing focused to act on. */
    private fun restoreFocusIfPending() {
        if (!restorePending) return
        handler.removeCallbacks(restoreFocus)
        restoreFocusAfterGesture()
    }

    private fun beginGesture(root: ScreenNode, gesture: QueuedGesture): Boolean {
        val bounds = focusedBounds(root, gesture.label) ?: return false
        return gesture.begin(bounds)
    }

    /**
     * The gesture target's screen bounds, noting where to put focus back afterwards. The app applies
     * our restore a moment late, so what it reports can still be the list; see FocusRestore.gestureTarget.
     */
    private fun focusedBounds(root: ScreenNode, label: String): GestureBounds? {
        val focused = root.findInputFocus()
        val reported = focused?.boundsInScreen()?.toGestureBounds()
        // A restore in another window (the user has since opened something) says nothing here.
        val rootWindowId = windowIdOf(root)
        val sameWindow = rootWindowId == gestureWindowId &&
            (focused == null || (focused as AccessibilityScreenNode).node.windowId == gestureWindowId)
        val bounds = FocusRestore.gestureTarget(reported, lastRestored.takeIf { sameWindow })
        if (bounds == null) {
            if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "$label: no focused element")
            focused?.recycle()
            return null
        }
        if (bounds != reported && BuildConfig.DEBUG) {
            Log.d("BetterKeyNav", "$label: target is the restored element, app reported $reported")
        }
        noteRestorePoint(bounds)
        // The window the gesture targets, where focus goes back afterwards.
        gestureWindowId = rootWindowId
        focused?.recycle()
        return bounds
    }

    private fun noteRestorePoint(bounds: GestureBounds) {
        val metrics = service.resources.displayMetrics
        restorePoint = TapGeometry.tapPoint(bounds, metrics.widthPixels, metrics.heightPixels)
    }

    private fun onGestureDone() {
        val next = queued
        if (next == null) {
            // Give the content a moment to settle (a fling, a swiped-away row) before looking.
            restorePending = true
            handler.postDelayed(restoreFocus, RESTORE_FOCUS_DELAY_MS)
            onGesturesIdle()
            return
        }
        queued = null
        restoreFocusAfterGesture()
        val root = activeRoot()
        if (root == null) {
            onGesturesIdle()
            return
        }
        if (windowIdOf(root) != next.windowId) {
            if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "${next.label}: window changed, queued gesture dropped")
            onGesturesIdle()
            return
        }
        if (!beginGesture(root, next)) onGesturesIdle() else if (next.released) gestures.release()
    }

    /**
     * The touch put the app in touch mode, which can take focus off a row and hand it to the list.
     * Focus the element now at the old focus's spot; ACTION_FOCUS also leaves touch mode.
     * Remembers that element's bounds in [lastRestored], or null if nothing was focused.
     */
    private fun restoreFocusAfterGesture() {
        restorePending = false
        lastRestored = null
        val point = restorePoint ?: return
        restorePoint = null
        val root = service.rootInActiveWindow ?: return
        if (root.windowId != gestureWindowId) {
            if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Gesture: window changed, focus left alone")
            return
        }
        val target = FocusRestore.focusableAt(AccessibilityScreenNode(root), point.x, point.y)
            as? AccessibilityScreenNode
        val focused = target?.let { it.node.isFocused || it.focus() }
        if (BuildConfig.DEBUG) {
            Log.d("BetterKeyNav", "Gesture: focus at $point -> ${target?.node?.className} ${target?.boundsInScreen()}: $focused")
        }
        if (target == null || focused != true) return
        lastRestored = target.boundsInScreen().toGestureBounds()
        target.recycle()
    }

    private fun windowIdOf(root: ScreenNode) = (root as AccessibilityScreenNode).node.windowId

    private fun HintBounds.toGestureBounds() = GestureBounds(left, top, right, bottom)

    private companion object {
        const val RESTORE_FOCUS_DELAY_MS = 150L
        const val NOTIFICATION_ROW_ID = "com.android.systemui:id/expandableNotificationRow"
        const val MAX_HEADS_UP_NODES = 300
        const val SWIPE_DURATION_MS = 350L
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

class MainLooperDelayTimer : DelayTimer {
    private val handler = Handler(Looper.getMainLooper())

    override fun postDelayed(task: Runnable, delayMs: Long) {
        handler.postDelayed(task, delayMs)
    }

    override fun cancel(task: Runnable) = handler.removeCallbacks(task)
    override fun uptimeMs() = SystemClock.uptimeMillis()
}

class MainLooperLongPressTimer : LongPressTimer {
    private val handler = Handler(Looper.getMainLooper())

    override fun schedule(task: Runnable) {
        handler.postDelayed(task, ViewConfiguration.getLongPressTimeout().toLong())
    }

    override fun cancel(task: Runnable) = handler.removeCallbacks(task)
}

class ServiceHintOverlay(service: AccessibilityService) : HintOverlay {
    private val overlay by lazy { QuickJumpOverlay(service) }

    override fun show(labels: List<Pair<String, HintBounds>>, status: QuickJumpOverlay.Status) =
        overlay.show(labels.map { (label, bounds) -> label to bounds.toRect() }, status)

    override fun updateStatus(status: QuickJumpOverlay.Status) = overlay.updateStatus(status)
    override fun hide() = overlay.hide()
}

class ServiceInputModeBanner(service: AccessibilityService) : InputModeBanner {
    private val overlay by lazy { InputModeOverlay(service) }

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
