package com.dpadwarrior.betterkeynav.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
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

    override fun performSwipe(root: ScreenNode, direction: SwipeDirection): Boolean {
        val metrics = service.resources.displayMetrics
        val screenW = metrics.widthPixels
        val screenH = metrics.heightPixels
        val focused = root.findInputFocus()
        if (focused == null) {
            if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Swipe $direction: no focused element")
            return false
        }
        val minSpan = (SwipeGeometry.MIN_SWIPE_SPAN_DP * metrics.density).toInt()
        var node: ScreenNode = focused
        var depth = 0
        // Walk up from a too-small focused item (e.g. a list row) to the first big enough ancestor.
        while (true) {
            val span = SwipeGeometry.clippedSpan(node.boundsInScreen().toSwipeBounds(), screenW, screenH, direction)
            if (span >= minSpan || depth >= MAX_ANCESTOR_DEPTH) break
            val parent = node.parent ?: break
            node.recycle()
            node = parent
            depth++
        }
        val bounds = node.boundsInScreen().toSwipeBounds()
        node.recycle()
        val path = SwipeGeometry.computeSwipe(bounds, screenW, screenH, direction, metrics.density)
        if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Swipe $direction: bounds=$bounds path=$path")
        if (path == null) {
            if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Swipe $direction: no usable area, skipping")
            return false
        }
        val gesturePath = Path().apply {
            moveTo(path.startX.toFloat(), path.startY.toFloat())
            lineTo(path.endX.toFloat(), path.endY.toFloat())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(gesturePath, 0, SWIPE_DURATION_MS))
            .build()
        val dispatched = service.dispatchGesture(gesture, object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Swipe $direction completed")
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Swipe $direction cancelled")
            }
        }, null)
        if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Swipe $direction dispatched: $dispatched")
        return dispatched
    }

    private fun HintBounds.toSwipeBounds() = SwipeBounds(left, top, right, bottom)

    private companion object {
        const val SWIPE_DURATION_MS = 250L
        // Guards the ancestor walk against a malformed (cyclic) node tree.
        const val MAX_ANCESTOR_DEPTH = 100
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
