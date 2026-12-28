package com.dpadwarrior.betterkeynav.accessibility

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.appconfigs.AppAccessibilityConfig
import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePlan
import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePoint
import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerAcceleration
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerSpeed
import com.dpadwarrior.betterkeynav.accessibility.hints.HintWindow
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollAction
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollNode
import com.dpadwarrior.betterkeynav.shizuku.ShizukuState
import kotlinx.coroutines.flow.StateFlow

// Everything [KeyPipeline] needs from the outside world. AndroidKeyAdapters.kt has the real
// implementations; none of these interfaces needs the Android framework to be faked.

/** One physical key event, as much of android.view.KeyEvent as the pipeline reads. */
interface KeyInput {
    val action: Int
    val keyCode: Int
    val metaState: Int
    val deviceId: Int
    val unicodeChar: Int
    fun getUnicodeChar(metaState: Int): Int

    /** A copy that stays valid after the event has been handled. */
    fun copy(): KeyInput
}

/** One accessibility node. Implementations must compare equal when they are the same node. */
interface ScreenNode {
    val packageName: CharSequence?
    val className: CharSequence?
    val isEditable: Boolean
    val isFocusable: Boolean
    val isClickable: Boolean
    val isLongClickable: Boolean
    val isVisibleToUser: Boolean

    /** Selected, like the current row of a classic list - which keeps the focus on itself. */
    val isSelected: Boolean

    /** A list or grid, whose rows are its descendants. */
    val isCollection: Boolean
    val windowId: Int
    val text: CharSequence?
    val textSelectionStart: Int
    val textSelectionEnd: Int
    val childCount: Int
    val parent: ScreenNode?
    fun child(index: Int): ScreenNode?
    fun boundsInScreen(): HintBounds
    fun findInputFocus(): ScreenNode?
    fun focus(): Boolean
    fun click(): Boolean
    fun longClick(): Boolean
    fun scroll(action: ScrollAction): Boolean
    fun toScrollNode(): ScrollNode
    fun recycle()
}

/** What is on screen, and the system-wide actions on it. */
interface KeyScreen {
    val density: Float
    fun activeRoot(): ScreenNode?
    fun isImeVisible(): Boolean

    /** Whether a phone call is dialing or going on. A call still ringing doesn't count. */
    fun isInPhoneCall(): Boolean

    /** The windows Quick Jump collects targets from. */
    fun hintWindows(activeRoot: ScreenNode): List<HintWindow<ScreenNode>>

    /** A per-app override for the first/last element, or null to search the tree. */
    fun elementOverride(elementType: AppAccessibilityConfig.ElementType, root: ScreenNode): ScreenNode?

    fun performGlobalAction(action: Int): Boolean

    /**
     * Touches the screen at the center of [bounds], like a finger: a short tap, or a long press
     * with [long]. Returns false if the gesture couldn't be dispatched.
     */
    fun tap(bounds: HintBounds, long: Boolean, onFinished: () -> Unit = {}): Boolean

    /** The whole screen, for the pointer. */
    fun screenArea(): HintBounds

    /** The part of the screen the gesture grid covers: the active app's window. */
    fun gestureArea(activeRoot: ScreenNode): HintBounds

    /** Performs [plan] with a real touch. Returns false if it couldn't be dispatched. */
    fun performGesture(plan: GesturePlan, onFinished: () -> Unit = {}): Boolean
}

/** Facts about the hardware keyboard. */
interface Keyboard {
    /** The key's name without the KEYCODE_ prefix. */
    fun keyName(keyCode: Int): String

    /** Looks up what a key of the given device types with no modifier held. */
    fun charsFor(deviceId: Int): (keyCode: Int) -> Char?
}

/** Injects key presses into the foreground app. */
interface KeyInjector {
    val state: StateFlow<ShizukuState>

    /** Queues a key down+up. Returns false, without queueing anything, if it can't be delivered. */
    fun sendKeyEvent(keyCode: Int): Boolean
}

/**
 * Runs a long-press task (Touch Lock, a held Quick Jump hint) after the system's long-press
 * timeout. Each task is scheduled and cancelled on its own.
 */
interface LongPressTimer {
    fun schedule(task: Runnable)
    fun cancel(task: Runnable)
}

interface HintOverlay {
    fun show(labels: List<Pair<String, HintBounds>>, status: QuickJumpOverlay.Status)
    fun updateStatus(status: QuickJumpOverlay.Status)
    fun hide()
}

/** The 3×4 gesture grid over [area], with the finger's path so far and a status banner. */
interface GestureOverlay {
    fun show(area: HintBounds, path: List<GesturePoint>, twoFinger: GesturePlan.TwoFinger?, lines: List<String>)
    fun hide()
}

/** The pointer's arrow, with its tip at a point on screen; [show] again to move it. */
interface PointerOverlay {
    fun show(point: GesturePoint, pressed: Boolean)
    fun hide()
}

/** Calls back on every screen frame with the time since the last one, for smooth movement. */
interface FrameTicker {
    fun start(onFrame: (elapsedMs: Long) -> Unit)
    fun stop()
}

interface InputModeBanner {
    fun show()
    fun hide()
}

interface StatusToast {
    fun show(message: String)
    fun hide()
}

/** The two ways Touch Lock can block touches: the input filter, or a full-screen shield. */
interface TouchBlocker {
    fun canUseInputFilter(): Boolean
    fun setInputFilter(enabled: Boolean)
    fun showShield()
    fun hideShield()
}

/** The settings key handling depends on, read afresh on every use. */
interface KeySettings {
    val appEnabled: Boolean

    /** Lets every key through to the phone while a call goes on. */
    val pauseDuringCalls: Boolean

    /** True while a key binding dialog is open, so all keys pass through to the UI. */
    val isCapturingKey: Boolean

    val dpadModeEnabled: Boolean
    val scrollTallFocusEnabled: Boolean
    val jumpToFirstKeyCode: Int?
    val jumpToLastKeyCode: Int?
    val quickJumpKeyCode: Int?
    val quickJumpHintStyle: QuickJumpHintStyle
    val clickModifierKeyCode: Int?

    /** What a tap on a hint key does (the click modifier swaps focus and click). */
    val hintTapAction: HintAction

    /** What holding a hint key does. */
    val hintHoldAction: HintHoldAction

    /** Apps where a hint's click or long-press is a real touch on the screen instead. */
    val simulatedTapAppFilterMode: AppFilterMode
    val simulatedTapAppList: Set<String>

    /** The D-pad's OK key, which touches the focused item in the apps below. Null turns that off. */
    val okKeyCode: Int?
    val okTouchAppFilterMode: AppFilterMode
    val okTouchAppList: Set<String>

    /** Opens the gesture grid: hold it and type a path, or tap it and confirm with OK. */
    val gestureKeyCode: Int?

    /** Leaves the grid open after a gesture, for OK to repeat it; only the gesture key closes it. */
    val gestureKeepOpen: Boolean

    /** Opens and closes the pointer, which the D-pad moves and OK touches with. */
    val pointerKeyCode: Int?
    val pointerSpeed: PointerSpeed
    val pointerAcceleration: PointerAcceleration

    /** Pushing the pointer against an edge of the screen scrolls that way. */
    val pointerEdgeScroll: Boolean
    val touchLockKeyCode: Int?
    val touchLockAppFilterMode: AppFilterMode
    val touchLockAppList: Set<String>
    val dpadUpKeyCode: Int?
    val dpadDownKeyCode: Int?
    val dpadLeftKeyCode: Int?
    val dpadRightKeyCode: Int?
    val dpadSelectKeyCode: Int?
    val openNotificationsKeyCode: Int?
    val openQuickSettingsKeyCode: Int?
}

/** [KeySettings] the service fills in as preferences arrive. Starts with the defaults. */
class MutableKeySettings(private val capturingKey: () -> Boolean = { false }) : KeySettings {
    override val isCapturingKey: Boolean get() = capturingKey()

    @Volatile override var appEnabled = true
    @Volatile override var pauseDuringCalls = true
    @Volatile override var dpadModeEnabled = true
    @Volatile override var scrollTallFocusEnabled = true
    @Volatile override var jumpToFirstKeyCode: Int? = null
    @Volatile override var jumpToLastKeyCode: Int? = null
    @Volatile override var quickJumpKeyCode: Int? = null
    @Volatile override var quickJumpHintStyle = QuickJumpHintStyle.NUMBERS
    @Volatile override var clickModifierKeyCode: Int? = null
    @Volatile override var hintTapAction = HintAction.FOCUS
    @Volatile override var hintHoldAction = HintHoldAction.LONG_PRESS
    @Volatile override var simulatedTapAppFilterMode = AppFilterMode.ONLY_SELECTED
    @Volatile override var simulatedTapAppList: Set<String> = emptySet()
    @Volatile override var okKeyCode: Int? = KeyEvent.KEYCODE_DPAD_CENTER
    @Volatile override var okTouchAppFilterMode = AppFilterMode.ONLY_SELECTED
    @Volatile override var okTouchAppList: Set<String> = emptySet()
    @Volatile override var gestureKeyCode: Int? = null
    @Volatile override var gestureKeepOpen = false
    @Volatile override var pointerKeyCode: Int? = null
    @Volatile override var pointerSpeed = PointerSpeed.NORMAL
    @Volatile override var pointerAcceleration = PointerAcceleration.NORMAL
    @Volatile override var pointerEdgeScroll = true
    @Volatile override var touchLockKeyCode: Int? = null
    @Volatile override var touchLockAppFilterMode = AppFilterMode.ALL_EXCEPT_SELECTED
    @Volatile override var touchLockAppList: Set<String> = emptySet()
    @Volatile override var dpadUpKeyCode: Int? = null
    @Volatile override var dpadDownKeyCode: Int? = null
    @Volatile override var dpadLeftKeyCode: Int? = null
    @Volatile override var dpadRightKeyCode: Int? = null
    @Volatile override var dpadSelectKeyCode: Int? = null
    @Volatile override var openNotificationsKeyCode: Int? = null
    @Volatile override var openQuickSettingsKeyCode: Int? = null
}
