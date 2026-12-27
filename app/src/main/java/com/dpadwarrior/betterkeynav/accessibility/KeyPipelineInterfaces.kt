package com.dpadwarrior.betterkeynav.accessibility

import com.dpadwarrior.betterkeynav.accessibility.appconfigs.AppAccessibilityConfig
import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds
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
    val repeatCount: Int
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
    val isVisibleToUser: Boolean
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

    /** Clears the notification this node is the row of. False if it doesn't offer that. */
    fun dismiss(): Boolean
    fun scroll(action: ScrollAction): Boolean
    fun toScrollNode(): ScrollNode
    fun recycle()
}

/** What is on screen, and the system-wide actions on it. */
interface KeyScreen {
    val density: Float
    fun activeRoot(): ScreenNode?
    fun isImeVisible(): Boolean

    /** The windows Quick Jump collects targets from. */
    fun hintWindows(activeRoot: ScreenNode): List<HintWindow<ScreenNode>>

    /** A per-app override for the first/last element, or null to search the tree. */
    fun elementOverride(elementType: AppAccessibilityConfig.ElementType, root: ScreenNode): ScreenNode?

    fun performGlobalAction(action: Int): Boolean

    /**
     * Whether the notification shade (notifications or quick settings) is open: System UI owns a
     * large window. Not a heads-up popup or the status bar.
     */
    fun isShadeOpen(): Boolean

    /** Closes the shade: the dismiss-shade global action where it exists, else Back. */
    fun closeShade(): Boolean

    /**
     * The notification row of the heads-up popup on screen, or null when none is showing or the
     * shade is open.
     */
    fun headsUp(): ScreenNode?

    /**
     * Swipes the heads-up popup away, which hides it but keeps its notification in the shade.
     * Best effort: true means the swipe was dispatched, not that the popup went.
     */
    fun hideHeadsUp(headsUp: ScreenNode): Boolean

    /**
     * Puts a finger down inside the focused element under [root] and swipes in [direction]: in
     * [SwipeMode.HOLD] it keeps moving until [endGesture] or the edge of the screen, in
     * [SwipeMode.QUICK] it does one fixed swipe and [endGesture] has nothing to stop.
     * Returns false if nothing was dispatched (no focused element, no usable area, another
     * gesture still held). [route] says how it's delivered; the screen only tells
     * [GestureRoute.SHIZUKU_INJECT] from the rest, pausing Touch lock is the caller's.
     */
    fun startSwipe(root: ScreenNode, direction: SwipeDirection, mode: SwipeMode, route: GestureRoute): Boolean

    /**
     * Puts two fingers on either side of the focused element's centre and pinches them [direction],
     * held or quick like [startSwipe]. Returns false if nothing was dispatched.
     */
    fun startPinch(root: ScreenNode, direction: PinchDirection, mode: SwipeMode, route: GestureRoute): Boolean

    /**
     * Puts two fingers on either side of the focused element's centre and turns them [direction]
     * around it, held or quick like [startSwipe]. Returns false if nothing was dispatched.
     */
    fun startRotate(root: ScreenNode, direction: RotateDirection, mode: SwipeMode, route: GestureRoute): Boolean

    /**
     * Puts a finger down on the centre of the focused element under [root] and keeps it there
     * until [endGesture]: a quick press is a tap, a long one a long press. Returns false if
     * nothing was dispatched (no focused element, element off screen, a gesture still held).
     */
    fun startTap(root: ScreenNode, route: GestureRoute): Boolean

    /** Ends the held gesture: the fingers stop and lift. */
    fun endGesture()

    /** Releases the active gesture and drops a queued one, as when the app is turned off. */
    fun cancelGestures()

    /** True while a gesture is being dispatched, or one is queued to run once it finishes. */
    fun isGestureActive(): Boolean

    /**
     * Runs whenever no gesture is running or queued any more, however the last one ended
     * (completed, cancelled, failed, dropped). May run more than once for one gesture.
     */
    var onGesturesIdle: () -> Unit

    /**
     * Runs when the system cancels a gesture that was dispatched (not when [cancelGestures] ends
     * one), just before [onGesturesIdle] for it.
     */
    var onGestureCancelled: () -> Unit

    /**
     * Puts focus back now if a finished gesture left that waiting, so a key that moves focus
     * starts from the right element.
     */
    fun settleGesture()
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

/** Runs a long-press task (Touch Lock, Switch gesture mode) after the system's long-press timeout. */
interface LongPressTimer {
    fun schedule(task: Runnable)
    fun cancel(task: Runnable)
}

/** Runs a task after a delay, and says what time it is, so tests can drive both. */
interface DelayTimer {
    fun postDelayed(task: Runnable, delayMs: Long)
    fun cancel(task: Runnable)
    fun uptimeMs(): Long
}

interface HintOverlay {
    fun show(labels: List<Pair<String, HintBounds>>, status: QuickJumpOverlay.Status)
    fun updateStatus(status: QuickJumpOverlay.Status)
    fun hide()
}

interface InputModeBanner {
    fun show()
    fun hide()
}

/** Settings a key press can change. Writes them to storage; they come back through [KeySettings]. */
interface SettingsWriter {
    fun setSwipeMode(mode: SwipeMode)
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

    /** True while a key binding dialog is open, so all keys pass through to the UI. */
    val isCapturingKey: Boolean

    val dpadModeEnabled: Boolean
    val scrollTallFocusEnabled: Boolean
    val jumpToFirstKeyCode: Int?
    val jumpToLastKeyCode: Int?
    val quickJumpKeyCode: Int?
    val quickJumpHintStyle: QuickJumpHintStyle
    val clickModifierKeyCode: Int?
    val touchLockKeyCode: Int?
    val touchLockAppFilterMode: AppFilterMode
    val touchLockAppList: Set<String>

    /** How gesture keys get past Touch lock. */
    val lockedGestureRoute: LockedGestureRoute
    val swipeMode: SwipeMode
    val swipeTrigger: SwipeTrigger
    val swipeModeKeyCode: Int?
    val swipeModifierKeyCode: Int?
    val tapKeyCode: Int?
    val swipeUpKeyCode: Int?
    val swipeDownKeyCode: Int?
    val swipeLeftKeyCode: Int?
    val swipeRightKeyCode: Int?
    val pinchOutKeyCode: Int?
    val pinchInKeyCode: Int?
    val rotateCwKeyCode: Int?
    val rotateCcwKeyCode: Int?
    val dpadUpKeyCode: Int?
    val dpadDownKeyCode: Int?
    val dpadLeftKeyCode: Int?
    val dpadRightKeyCode: Int?
    val dpadSelectKeyCode: Int?
    val openNotificationsKeyCode: Int?
    val dismissHeadsUpKeyCode: Int?
    val clearModifierKeyCode: Int?
}

/** [KeySettings] the service fills in as preferences arrive. Starts with the defaults. */
class MutableKeySettings(private val capturingKey: () -> Boolean = { false }) : KeySettings {
    override val isCapturingKey: Boolean get() = capturingKey()

    @Volatile override var appEnabled = true
    @Volatile override var dpadModeEnabled = true
    @Volatile override var scrollTallFocusEnabled = true
    @Volatile override var jumpToFirstKeyCode: Int? = null
    @Volatile override var jumpToLastKeyCode: Int? = null
    @Volatile override var quickJumpKeyCode: Int? = null
    @Volatile override var quickJumpHintStyle = QuickJumpHintStyle.NUMBERS
    @Volatile override var clickModifierKeyCode: Int? = null
    @Volatile override var touchLockKeyCode: Int? = null
    @Volatile override var touchLockAppFilterMode = AppFilterMode.ALL_EXCEPT_SELECTED
    @Volatile override var touchLockAppList: Set<String> = emptySet()
    @Volatile override var lockedGestureRoute = LockedGestureRoute.PAUSE_LOCK
    @Volatile override var swipeMode = SwipeMode.HOLD
    @Volatile override var swipeTrigger = SwipeTrigger.DEDICATED
    @Volatile override var swipeModeKeyCode: Int? = null
    @Volatile override var swipeModifierKeyCode: Int? = null
    @Volatile override var tapKeyCode: Int? = null
    @Volatile override var swipeUpKeyCode: Int? = null
    @Volatile override var swipeDownKeyCode: Int? = null
    @Volatile override var swipeLeftKeyCode: Int? = null
    @Volatile override var swipeRightKeyCode: Int? = null
    @Volatile override var pinchOutKeyCode: Int? = null
    @Volatile override var pinchInKeyCode: Int? = null
    @Volatile override var rotateCwKeyCode: Int? = null
    @Volatile override var rotateCcwKeyCode: Int? = null
    @Volatile override var dpadUpKeyCode: Int? = null
    @Volatile override var dpadDownKeyCode: Int? = null
    @Volatile override var dpadLeftKeyCode: Int? = null
    @Volatile override var dpadRightKeyCode: Int? = null
    @Volatile override var dpadSelectKeyCode: Int? = null
    @Volatile override var openNotificationsKeyCode: Int? = null
    @Volatile override var dismissHeadsUpKeyCode: Int? = null
    @Volatile override var clearModifierKeyCode: Int? = null
}
