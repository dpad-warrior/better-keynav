package com.dpadwarrior.betterkeynav.accessibility

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.BuildConfig
import com.dpadwarrior.betterkeynav.accessibility.appconfigs.AppAccessibilityConfig
import com.dpadwarrior.betterkeynav.accessibility.gestures.GestureGrid
import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePlan
import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePoint
import com.dpadwarrior.betterkeynav.accessibility.gestures.GestureRecorder
import com.dpadwarrior.betterkeynav.accessibility.hints.ClickModifier
import com.dpadwarrior.betterkeynav.accessibility.hints.HintAlphabet
import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerDirection
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerMotion
import com.dpadwarrior.betterkeynav.accessibility.pointer.PointerScroll
import com.dpadwarrior.betterkeynav.accessibility.hints.HintNodeSource
import com.dpadwarrior.betterkeynav.accessibility.hints.HintTarget
import com.dpadwarrior.betterkeynav.accessibility.hints.HintTargetCollector
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollNode
import com.dpadwarrior.betterkeynav.accessibility.scroll.TallFocusScroll
import com.dpadwarrior.betterkeynav.accessibility.scroll.TallFocusScrollDecision
import com.dpadwarrior.betterkeynav.accessibility.scroll.VerticalDirection
import kotlin.math.abs

/**
 * Decides for each hardware key event whether to consume it, replace it or pass it on, and holds
 * the modes that decision depends on (Quick Jump, Input Mode, Touch Lock). The accessibility
 * service only feeds it events; everything it touches comes in through the constructor.
 *
 * Not thread safe: call it from the service's main thread.
 */
class KeyPipeline(
    private val screen: KeyScreen,
    private val settings: KeySettings,
    private val keyboard: Keyboard,
    private val injector: KeyInjector,
    private val hintOverlay: HintOverlay,
    private val inputModeBanner: InputModeBanner,
    private val statusToast: StatusToast,
    private val touchBlocker: TouchBlocker,
    private val longPressTimer: LongPressTimer,
    private val gestureOverlay: GestureOverlay,
    private val pointerOverlay: PointerOverlay,
    private val frameTicker: FrameTicker,
) {

    companion object {
        const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        private const val WEB_VIEW_CLASS = "android.webkit.WebView"

        // How close (dp) the focused element's visible edge must be to its scroll container's
        // edge to count as cut off by it.
        private const val TALL_FOCUS_EDGE_TOLERANCE_DP = 4

        // How long the pointer pushes against an edge before it scrolls, so that just getting there
        // doesn't, and when it gives up, in case the key's UP was lost.
        private const val EDGE_PAUSE_MS = 250L
        private const val EDGE_MAX_MS = 30_000L

        // Guards the ancestor walk against a malformed (cyclic) node tree.
        private const val MAX_ANCESTOR_DEPTH = 100

        private val PHONE_KEYS = setOf(
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_CALL, KeyEvent.KEYCODE_ENDCALL, KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_HEADSETHOOK,
        )
    }

    // A focused input element has two states:
    //   1. Focused but not yet editing - button mappings stay active, keystrokes are not typed
    //      into the field. This is the default when focus lands on the field.
    //   2. Input Mode - entered by pressing D-pad Select/Enter on the field, clicking it via
    //      Quick Jump's click modifier, or automatically when the on-screen keyboard opens over
    //      it. All interception is suspended so keystrokes type normally, and the InputModeOverlay
    //      banner is shown. Exited by pressing Back, when focus leaves the field, or when the
    //      keyboard closes (for a keyboard-started session).
    // Touched from onKeyEvent and accessibility events, both on the service's main thread, so
    // no synchronization needed.
    private var isInputModeActive = false

    // Last-seen isImeVisible() result. Auto-entry into Input Mode keys off the false->true
    // transition rather than the current level: isImeVisible() lags behind reality for a while
    // after the IME closes, so a level check would immediately re-enter on the next keystroke.
    private var wasImeVisible = false

    // True when the current Input Mode session was entered automatically because the on-screen
    // keyboard opened (vs. a deliberate Enter/click). Such a session ends when the keyboard
    // closes; an Enter/click session ends when focus leaves the field.
    private var inputModeFromIme = false

    // Touch Lock long-press detection. The accessibility key filter only ever sees the physical
    // DOWN and UP - key repeats are synthesized later by InputDispatcher, after the filter - so
    // "held long enough" has to be a timer started on DOWN rather than a repeatCount check.
    // The DOWN is withheld until we know which gesture it is: if the timer fires first it was a
    // long press (toggle the lock, swallow the UP); if the UP arrives first it was a short press,
    // replayed through the normal pipeline so the key keeps its usual behavior.
    // Only touched on the main thread (onKeyEvent + longPressTimer), so no synchronization needed.
    private var touchLockPendingDown: KeyInput? = null
    private var touchLockLongPressFired = false
    private val touchLockLongPressRunnable = Runnable {
        touchLockPendingDown = null
        touchLockLongPressFired = true
        setTouchLocked(!touchLockEngaged)
    }

    // A key with something bound to holding it (see [HoldKey]). As with Touch Lock, its DOWN is
    // withheld until the timer or the UP tells which it is, or another key goes down, which makes
    // it a press: the gesture key works held together with the grid's keys. Main thread only.
    private var holdPendingDown: KeyInput? = null
    private var holdFired: KeyInput? = null
    private val holdRunnable = Runnable {
        val down = holdPendingDown ?: return@Runnable
        holdPendingDown = null
        holdFired = down
        handleKeyEvent(HeldKeyInput(down))
    }

    // Keys whose DOWN was withheld: the app must not see their UP.
    private val withheldKeysDown = mutableSetOf<Int>()

    // Whether the user has Touch Lock switched on. The overlay is only actually up while this is
    // true AND the foreground app is one the lock applies to (per the app filter) - switching to
    // an excluded app steps the overlay aside, coming back puts it up again. Main thread only.
    private var touchLockEngaged = false
    private var touchLockForegroundPackage: String? = null

    // Whether touches are currently being blocked, and by which mechanism. Preferred (API 34+):
    // claim touchscreen MotionEvents at the accessibility input filter, so no window ever sees
    // the touch - crucially, the display never enters touch mode, so the foreground app keeps
    // its D-pad focus. Fallback: the full-screen TouchLockOverlay, which blocks touches just as
    // well but, being the window that receives them, flips the display into touch mode and the
    // app loses its focus highlight.
    private var touchBlockingActive = false
    private var touchBlockingViaInputFilter = false

    // Non-null while Quick Jump mode is active. Only touched from key and accessibility events,
    // which the platform always delivers on the service's main thread, so no synchronization needed.
    // Holds every hint target across all pages; a hint press acts within the current page.
    private var quickJumpTargets: List<HintTarget<ScreenNode>>? = null
    private var quickJumpPageIndex: Int = 0

    // Hint label characters for the active session, fixed at entry (see HintAlphabet.build) so
    // labels never change under the user mid-selection. Its size is the page size.
    private var quickJumpAlphabet: List<Char> = emptyList()

    // Whether the click modifier is currently held. Tracked on every key event, session or not,
    // so holding it while pressing the Quick Jump key starts the session in click mode; while a
    // session is active it decides, at the moment a hint is picked, whether that hint is clicked
    // or focused, and drives the overlay's live "Click mode" indicator. Main thread only.
    private var clickModifierHeld = false

    // True when the modifier's DOWN was consumed by a hint session, so its UP must be consumed
    // too even if the session has ended by then (e.g. hold modifier, pick a hint, release) -
    // otherwise the app would see an UP without its DOWN. Conversely a modifier DOWN that
    // reached the app before the session started keeps its UP passing through to the app.
    private var clickModifierDownConsumed = false

    // Keys whose DOWN Quick Jump consumed (including the one that opened it) and whose UP hasn't
    // arrived. Their UPs are swallowed even if the session has closed by then, so the app never
    // sees half a press - PhoneWindow fires an app's own Back handling on key UP, for example.
    private val quickJumpKeysDown = mutableSetOf<Int>()

    // A hint key that is down while a hold action is set: it isn't acted on until we know whether
    // it's a tap (its UP comes first) or a hold (the long-press timer fires first). The action a
    // tap would do is fixed at the DOWN, so letting go of the click modifier before the hint key
    // doesn't change it. Main thread only.
    private data class PendingHint(val keyCode: Int, val index: Int, val tapAction: HintAction)
    private var pendingHint: PendingHint? = null
    private val hintHoldRunnable = Runnable {
        val pending = pendingHint ?: return@Runnable
        pendingHint = null
        val holdAction = when (settings.hintHoldAction) {
            HintHoldAction.LONG_PRESS -> HintAction.LONG_CLICK
            HintHoldAction.OPPOSITE -> pending.tapAction.opposite
            HintHoldAction.OFF -> pending.tapAction
        }
        jumpToQuickJumpHint(pending.index, holdAction)
    }

    // Non-null while the gesture grid is open. It's modal like Quick Jump: it owns every key until
    // the gesture runs or is cancelled. Opened by the gesture key; while that key is held
    // ([gestureTriggerHeld]) letting go of it runs the gesture, and once it has been let go with
    // nothing typed the grid stays open until OK or the gesture key confirms. Main thread only.
    private var gestureRecorder: GestureRecorder? = null
    private var gestureGrid: GestureGrid? = null
    private var gestureTriggerHeld = false

    // Keeping the grid open ([keepGestureGridOpen]): the gesture just run stays, for OK to repeat,
    // until the next grid key starts a new one. A repeat asked for while it's still running waits
    // for its end, since a new gesture would cut it short.
    private var gestureHasRun = false
    private var gestureRunning = false
    private var gestureRepeatWaiting = false

    // Without a gesture key nothing could close the grid, so then it doesn't stay open.
    private val keepGestureGridOpen: Boolean
        get() = settings.gestureKeepOpen && settings.gestureKeyCode != null

    // The grid key last pressed, while it's down: held past the long-press timeout it turns a tap
    // into a long press, or a swipe into a slow drag.
    private var gestureHeldKey: Int? = null
    private val gestureHoldRunnable = Runnable {
        gestureRecorder?.markLastHeld()
        refreshGestureOverlay()
    }

    // Like [quickJumpKeysDown], for keys the gesture grid consumed: their UPs are swallowed even
    // after it has closed.
    private val gestureKeysDown = mutableSetOf<Int>()

    // The OK key while it's down in an app where it touches the focused item: a tap on its UP, a
    // long press once the timer fires. The item is fixed at the DOWN. Main thread only.
    private class OkPress(val target: ScreenNode, val bounds: HintBounds)
    private var okPress: OkPress? = null
    private val okHoldRunnable = Runnable { finishOkPress(long = true) }

    // The OK key whose DOWN was consumed: its UP is swallowed too, whatever became of the press.
    private var okKeyDown: Int? = null

    // Set when a d-pad DOWN press scrolled the focused element instead of moving focus (see
    // tryScrollWithinFocused): the matching key UP is swallowed too, so the app never sees half
    // a press. Main thread only.
    private var scrollKeyUpToSwallow: Int? = null

    // Non-null while the pointer is open. Not modal: it only takes the arrows, OK and the scroll
    // keys, so Back and everything else still work under it. It steps aside while the user types
    // (see [isPointerPaused]) and comes back. Main thread only.
    private var pointer: PointerMotion? = null

    // OK is down on the pointer: a tap on its UP, a long press once the timer fires.
    private var pointerOkDown = false
    private var pointerScrolling = false

    // How long the pointer has pushed against an edge, and the edges with nothing left to scroll
    // until the next press.
    private var pointerEdgeMs = 0L
    private val pointerEdgesDone = mutableSetOf<PointerDirection>()
    private val pointerHoldRunnable = Runnable { touchAtPointer(long = true) }

    // Like [quickJumpKeysDown], for keys the pointer consumed.
    private val pointerKeysDown = mutableSetOf<Int>()

    // While a phone call goes on every key belongs to it (unless the user turned that off): "press
    // # to continue" has to reach the other end, whatever job # has here. Main thread only.
    private var inPhoneCall = false

    // Keys pressed during a call: their UPs go to the app too, even if the call has ended by then.
    private val callKeysDown = mutableSetOf<Int>()

    // Letters give up to 26 hints per page (A-Z) instead of 10 (0-9) - handy on QWERTY hardware
    // keyboards where every hint is a single direct keypress with no modifier chord needed.
    // Fewer when some of those keys are remapped to the d-pad.
    private val quickJumpPageSize: Int
        get() = quickJumpAlphabet.size

    /** Returns true if the event was consumed, false if it should go on to the app. */
    fun onKeyEvent(event: KeyInput): Boolean {
        trackClickModifier(event)

        // Pass all keys through when the app is disabled.
        if (!settings.appEnabled) {
            Log.d("BetterKeyNav", "App is disabled. Skipping")
            return false
        }

        // Pass all keys through while the user is configuring a binding in the UI.
        if (settings.isCapturingKey) {
            Log.d("BetterKeyNav", "isCapturingKey returns ${settings.isCapturingKey}. Skipping interception")
            return false
        }

        // An UP without its DOWN here was pressed before the call, so it's still ours to swallow.
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (syncPhoneCall()) {
                    callKeysDown += event.keyCode
                    return false
                }
                callKeysDown -= event.keyCode
            }
            KeyEvent.ACTION_UP -> if (callKeysDown.remove(event.keyCode)) return false
        }

        if (handleHoldKey(event)) return true

        // The gesture grid owns every key, the touch lock key included.
        if (gestureRecorder == null && handleTouchLockKey(event)) return true

        return handleKeyEvent(event)
    }

    /** A window appeared, disappeared or moved - including the on-screen keyboard. */
    fun onWindowsChanged() {
        if (settings.appEnabled) syncInputModeWithIme()
        syncPhoneCall()
        if (pointer != null) refreshPointer()
        if (touchLockEngaged) refreshTouchLockForApp()
    }

    fun onWindowStateChanged() {
        syncPhoneCall()
        if (touchLockEngaged) refreshTouchLockForApp()
    }

    /** A phone call may have started or ended, or the setting about them changed. */
    fun onPhoneCallChanged() {
        syncPhoneCall()
    }

    /**
     * Pauses everything that takes keys when a phone call starts. Touch Lock steps aside too, as
     * its key can't unlock it during the call, and comes back afterwards. Returns whether a call
     * is pausing the keys.
     */
    private fun syncPhoneCall(): Boolean {
        val inCall = settings.appEnabled && settings.pauseDuringCalls && screen.isInPhoneCall()
        if (inCall == inPhoneCall) return inCall
        inPhoneCall = inCall
        Log.d("BetterKeyNav", if (inCall) "Keys paused: phone call" else "Keys back after the phone call")
        if (inCall) {
            cancelOkPress()
            cancelHold()
            longPressTimer.cancel(touchLockLongPressRunnable)
            touchLockPendingDown = null
            exitGesture()
            exitPointer()
            if (quickJumpTargets != null) exitQuickJump()
        }
        syncTouchBlocking()
        return inCall
    }

    fun onAppDisabled() {
        cancelOkPress()
        cancelHold()
        withheldKeysDown.clear()
        exitGesture()
        exitPointer()
        exitQuickJump()
        isInputModeActive = false
        inputModeFromIme = false
        updateInputModeBanner()
        cancelTouchLock()
    }

    /** Hint keys must not outlive the screen: the next thing typed may be a lockscreen password. */
    fun onScreenOff() {
        cancelOkPress()
        cancelHold()
        exitPointer()
        if (gestureRecorder != null) {
            Log.d("BetterKeyNav", "Gesture grid closed: screen off")
            exitGesture()
        }
        if (quickJumpTargets == null) return
        Log.d("BetterKeyNav", "Quick Jump closed: screen off")
        exitQuickJump()
    }

    /** A rebind invalidates any held/consumed state tracked for the old key. */
    fun onClickModifierRebound() {
        clickModifierHeld = false
        clickModifierDownConsumed = false
    }

    /** Never leave the pointer on screen with no key that can close it. */
    fun onPointerKeyRebound() = exitPointer()

    /** Never leave the screen locked with no key that can unlock it. */
    fun onTouchLockKeyRebound() = cancelTouchLock()

    fun onTouchLockFilterChanged() = syncTouchBlocking()

    /** Takes down everything the pipeline put on screen. */
    fun destroy() {
        cancelOkPress()
        cancelHold()
        exitGesture()
        exitPointer()
        exitQuickJump()
        inputModeBanner.hide()
        longPressTimer.cancel(touchLockLongPressRunnable)
        touchBlocker.hideShield()
        statusToast.hide()
    }

    /**
     * Enters/exits the keyboard-driven Input Mode session based on whether the IME window is
     * currently shown. Called from both [onWindowsChanged] and
     * [onKeyEvent]; both run on the service's main thread so the shared state is safe. Entry is
     * edge-triggered off [wasImeVisible] because [isImeVisible] lags the real IME state after a
     * close. Only sessions started by the keyboard ([inputModeFromIme]) are ended here - an
     * Enter/click session ends when focus leaves the field, handled in [handleKeyEvent].
     */
    private fun syncInputModeWithIme(imeVisible: Boolean = screen.isImeVisible()) {
        if (isInputModeActive && inputModeFromIme && !imeVisible) {
            Log.d("BetterKeyNav", "Input mode exited (keyboard closed)")
            isInputModeActive = false
            inputModeFromIme = false
            updateInputModeBanner()
        } else if (!isInputModeActive && imeVisible && !wasImeVisible) {
            Log.d("BetterKeyNav", "Input mode entered (keyboard opened)")
            isInputModeActive = true
            inputModeFromIme = true
            updateInputModeBanner()
        }
        wasImeVisible = imeVisible
    }

    /**
     * Shows the Input Mode banner while Input Mode is on, except under an open Quick Jump: both
     * sit at the top of the screen, and the keyboard can open by itself while Quick Jump is up
     * (an app focusing its text field after a click), which drew one banner over the other.
     */
    private fun updateInputModeBanner() {
        if (isInputModeActive && quickJumpTargets == null) inputModeBanner.show() else inputModeBanner.hide()
        if (pointer != null) refreshPointer()
    }

    /**
     * The click modifier, or null when unbound. Ignored if it's the same key as the Quick Jump
     * toggle, which can't double as a held modifier.
     */
    private fun activeClickModifier(): Int? =
        settings.clickModifierKeyCode?.takeIf { it != settings.quickJumpKeyCode }

    /**
     * Keeps [clickModifierHeld] in sync and, during a hint session, refreshes the overlay's mode
     * indicator the moment it changes. Only observes - consuming the event is up to
     * [handleKeyEvent]. For a meta modifier (Shift, Alt, ...) every other key's meta state is
     * also used to resync, so a missed UP (e.g. released while a binding dialog was capturing
     * keys) can't leave click mode stuck on.
     */
    private fun trackClickModifier(event: KeyInput) {
        val modifier = activeClickModifier()
        val held = when {
            modifier == null -> false
            event.keyCode == modifier -> when (event.action) {
                KeyEvent.ACTION_DOWN -> true
                KeyEvent.ACTION_UP -> false
                else -> clickModifierHeld
            }
            ClickModifier.metaMaskFor(modifier) != 0 ->
                (event.metaState and ClickModifier.metaMaskFor(modifier)) != 0
            else -> clickModifierHeld
        }
        if (held == clickModifierHeld) return
        clickModifierHeld = held
        // The status shows what a tap does, which the modifier swaps.
        if (quickJumpTargets != null) hintOverlay.updateStatus(quickJumpStatus())
    }

    /**
     * Whether a System UI text field (lockscreen password, notification inline reply) has input
     * focus. Keys typed there must never be intercepted - see [handleKeyEvent].
     */
    private fun isSystemUiTextFieldFocused(root: ScreenNode? = null): Boolean {
        val rootNode = root ?: screen.activeRoot() ?: return false
        try {
            if (rootNode.packageName != SYSTEM_UI_PACKAGE) return false
            val focused = rootNode.findInputFocus() ?: return false
            return focused.isEditable.also { focused.recycle() }
        } finally {
            if (root == null) rootNode.recycle()
        }
    }

    /**
     * Long-press detection for the Touch Lock binding - see [touchLockPendingDown]. Returns true
     * if the event was consumed here (including a short press that was replayed).
     */
    private fun handleTouchLockKey(event: KeyInput): Boolean {
        val lockKey = settings.touchLockKeyCode ?: return false
        if (event.keyCode != lockKey) return false

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                // Leave typing alone: in Input Mode a held key should repeat its character,
                // not toggle the lock. Only gate the start of a press, so an UP whose DOWN we
                // already withheld is still resolved below.
                if (touchLockPendingDown == null && !touchLockLongPressFired) {
                    if (isInputModeActive || isSystemUiTextFieldFocused()) return false
                    touchLockPendingDown = event.copy()
                    longPressTimer.schedule(touchLockLongPressRunnable)
                }
                return true
            }
            KeyEvent.ACTION_UP -> {
                longPressTimer.cancel(touchLockLongPressRunnable)
                if (touchLockLongPressFired) {
                    touchLockLongPressFired = false
                    return true
                }
                // No withheld DOWN (e.g. the DOWN went through in Input Mode): not ours.
                val down = touchLockPendingDown ?: return false
                touchLockPendingDown = null
                replayShortPress(down, event)
                return true
            }
        }
        return false
    }

    /** Whether something is bound to holding [keyCode]. */
    private fun hasHoldBinding(keyCode: Int): Boolean {
        val held = HoldKey.of(keyCode)
        return held == settings.quickJumpKeyCode || held == settings.gestureKeyCode ||
            held == settings.pointerKeyCode || held == settings.jumpToFirstKeyCode ||
            held == settings.jumpToLastKeyCode || held == settings.openNotificationsKeyCode ||
            held == settings.openQuickSettingsKeyCode
    }

    /** Tells a press from a hold for the keys that have a job for each. True if consumed. */
    private fun handleHoldKey(event: KeyInput): Boolean {
        val keyCode = event.keyCode
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                // A new DOWN means an UP still awaited for this key was lost.
                withheldKeysDown -= keyCode
                if (holdFired?.keyCode == keyCode) holdFired = null
                if (holdPendingDown?.keyCode == keyCode) cancelHold()
                pressPendingHoldKey()

                if (!hasHoldBinding(keyCode)) return false
                // Quick Jump and the grid give keys their own meaning, held or not.
                if (gestureRecorder != null || quickJumpTargets != null) return false
                // Leave typing alone, as for Touch Lock.
                if (isInputModeActive || screen.isImeVisible() || isSystemUiTextFieldFocused()) return false
                withheldKeysDown += keyCode
                holdPendingDown = event.copy()
                longPressTimer.schedule(holdRunnable)
                return true
            }
            KeyEvent.ACTION_UP -> {
                if (!withheldKeysDown.remove(keyCode)) return false
                val down = holdPendingDown
                if (down?.keyCode == keyCode) {
                    cancelHold()
                    replayShortPress(down, event)
                } else if (holdFired?.keyCode == keyCode) {
                    holdFired = null
                    handleKeyEvent(HeldKeyInput(event))
                }
                return true
            }
        }
        return false
    }

    /** Another key went down before the hold timeout: the key was pressed, not held. */
    private fun pressPendingHoldKey() {
        val down = holdPendingDown ?: return
        cancelHold()
        // Consumed: its UP goes the normal way too. Otherwise the app got the whole press here.
        if (handleKeyEvent(down)) withheldKeysDown -= down.keyCode else forwardPress(down.keyCode)
    }

    private fun cancelHold() {
        longPressTimer.cancel(holdRunnable)
        holdPendingDown = null
    }

    /** Whether [keyCode] is the physical key of [binding], held or not. */
    private fun isKeyOf(binding: Int?, keyCode: Int): Boolean =
        binding != null && (keyCode == binding || keyCode == HoldKey.keyCodeOf(binding))

    /**
     * A short press of a key withheld to see if it's held keeps the key's normal meaning: run it through the
     * regular pipeline (so it still triggers any other BetterKeyNav binding on the same key), and
     * if nothing there wants it, forward it to the foreground app via Shizuku. Without Shizuku
     * there's no way to un-swallow a key from an accessibility service, so the press is dropped.
     */
    private fun replayShortPress(down: KeyInput, up: KeyInput) {
        val consumed = handleKeyEvent(down)
        handleKeyEvent(up)
        if (!consumed) forwardPress(down.keyCode)
    }

    private fun forwardPress(keyCode: Int) {
        if (injector.sendKeyEvent(keyCode)) {
            if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Short press forwarded to app: $keyCode")
        } else {
            Log.d("BetterKeyNav", "Short press dropped (Shizuku ${injector.state.value})")
        }
    }

    private fun setTouchLocked(locked: Boolean) {
        if (locked == touchLockEngaged) return
        touchLockEngaged = locked
        if (locked) touchLockForegroundPackage = currentForegroundPackage()
        syncTouchBlocking()
        showTouchLockToast(
            when {
                !locked -> "Touch unlocked"
                touchBlockingActive -> "Touch locked. Hold ${touchLockKeyName()} to unlock"
                else -> "Touch lock on - paused in this app"
            }
        )
        Log.d("BetterKeyNav", "Touch lock ${if (locked) "enabled" else "disabled"}")
    }

    private fun touchLockKeyName(): String =
        settings.touchLockKeyCode?.let { keyboard.keyName(it) }
            ?: "the touch lock key"

    /** Re-checks the foreground app after a window change and blocks/unblocks touch to match. */
    private fun refreshTouchLockForApp() {
        val packageName = currentForegroundPackage() ?: return
        if (packageName == touchLockForegroundPackage) return
        touchLockForegroundPackage = packageName
        syncTouchBlocking()
    }

    // System UI (shade, volume dialog, ...) can take the active window without the user having
    // left their app, so it's ignored rather than treated as an app switch - otherwise the lock
    // would flicker on/off with every system panel.
    private fun currentForegroundPackage(): String? {
        val root = screen.activeRoot() ?: return touchLockForegroundPackage
        val packageName = root.packageName?.toString()
        root.recycle()
        if (packageName == null || packageName == "com.android.systemui") return touchLockForegroundPackage
        return packageName
    }

    private fun syncTouchBlocking() {
        val shouldBlock = touchLockEngaged && !inPhoneCall && isTouchLockAppliedTo(touchLockForegroundPackage)
        if (shouldBlock == touchBlockingActive) return
        touchBlockingActive = shouldBlock
        if (shouldBlock) {
            touchBlockingViaInputFilter = touchBlocker.canUseInputFilter()
            if (touchBlockingViaInputFilter) touchBlocker.setInputFilter(true) else touchBlocker.showShield()
        } else {
            if (touchBlockingViaInputFilter) touchBlocker.setInputFilter(false) else touchBlocker.hideShield()
        }
        Log.d(
            "BetterKeyNav",
            "Touch blocking ${if (shouldBlock) "on" else "off"} for $touchLockForegroundPackage " +
                "(${if (touchBlockingViaInputFilter) "input filter" else "overlay"})"
        )
    }

    private fun isTouchLockAppliedTo(packageName: String?): Boolean {
        val inList = packageName != null && packageName in settings.touchLockAppList
        return when (settings.touchLockAppFilterMode) {
            AppFilterMode.ALL_EXCEPT_SELECTED -> !inList
            AppFilterMode.ONLY_SELECTED -> inList
        }
    }

    private fun showTouchLockToast(message: String) {
        statusToast.show(message)
    }

    private fun cancelTouchLock() {
        longPressTimer.cancel(touchLockLongPressRunnable)
        touchLockPendingDown = null
        touchLockLongPressFired = false
        if (touchLockEngaged) setTouchLocked(false)
    }

    /** The regular key pipeline. Returns true if the event was consumed. */
    private fun handleKeyEvent(event: KeyInput): Boolean {
        // A System UI text field wins over an open Quick Jump. Checked first, so that none of the
        // session's keys - the click modifier included - are taken from a password.
        closeQuickJumpOverSystemUiTextField()

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                // Another key may move the focus or open something over the item.
                cancelOkPress()
                if (event.keyCode == okKeyDown) okKeyDown = null
            }
            KeyEvent.ACTION_UP -> if (event.keyCode == okKeyDown) {
                okKeyDown = null
                finishOkPress(long = false)
                return true
            }
        }

        if (gestureRecorder != null) {
            if (isSystemUiTextFieldFocused()) {
                Log.d("BetterKeyNav", "Gesture grid closed: System UI text field focused")
                exitGesture()
            } else if (passesOpenGestureGrid(event.keyCode)) {
                return false
            } else {
                handleGestureKeyEvent(event)
                return true
            }
        }
        if (event.action == KeyEvent.ACTION_DOWN) gestureKeysDown -= event.keyCode
        if (event.action == KeyEvent.ACTION_UP && gestureKeysDown.remove(event.keyCode)) return true

        if (handlePointerKey(event)) return true

        // The click modifier (held state already tracked in trackClickModifier). During a hint
        // session its DOWN is consumed - it only switches the mode, never picks a hint or
        // cancels - and so is the matching UP, even after the session ends. Outside a session
        // it's an ordinary key, and an UP whose DOWN reached the app goes to the app too.
        val clickModifier = activeClickModifier()
        if (clickModifier != null && event.keyCode == clickModifier) {
            when (event.action) {
                KeyEvent.ACTION_DOWN -> {
                    clickModifierDownConsumed = quickJumpTargets != null
                    if (clickModifierDownConsumed) return true
                }
                KeyEvent.ACTION_UP -> {
                    if (clickModifierDownConsumed) {
                        clickModifierDownConsumed = false
                        return true
                    }
                    if (quickJumpTargets != null) return false
                }
            }
        }

        if (quickJumpTargets == null) {
            // A new DOWN means an UP still awaited for this key was lost.
            if (event.action == KeyEvent.ACTION_DOWN) quickJumpKeysDown -= event.keyCode
            if (event.action == KeyEvent.ACTION_UP && quickJumpKeysDown.remove(event.keyCode)) return true
        }

        screen.activeRoot()?.let { rootNode ->
            // Quick Jump is modal: once active it owns every subsequent key event (digits,
            // paging, cancel) until it jumps or is cancelled/toggled off again.
            if (quickJumpTargets != null) {
                if (event.action == KeyEvent.ACTION_DOWN) quickJumpKeysDown += event.keyCode
                if (event.action == KeyEvent.ACTION_UP) quickJumpKeysDown -= event.keyCode
                handleQuickJumpKeyEvent(event)
                rootNode.recycle()
                return true
            }

            if (event.action == KeyEvent.ACTION_UP && event.keyCode == scrollKeyUpToSwallow) {
                scrollKeyUpToSwallow = null
                rootNode.recycle()
                return true
            }

            // System UI (notification shade, lockscreen/bouncer) gets Quick Jump (including its
            // click modifier) and d-pad remap, but not the per-app first/last bindings below. While one of
            // its text fields is focused - the lockscreen password field, a notification's
            // inline reply - every key passes through untouched: typing a credential must never
            // be hijacked by remap or a hint toggle, and there's no Enter-to-edit step there.
            val isSystemUi = rootNode.packageName == SYSTEM_UI_PACKAGE
            if (isSystemUi && isSystemUiTextFieldFocused(rootNode)) {
                Log.d("BetterKeyNav", "System UI text field focused. Skipping interception")
                rootNode.recycle()
                return false
            }

            // Input Mode, state 2 of a focused input element (state 1 is "focused, mappings
            // still active"). Suspends all interception so mapped keys type their literal
            // character normally. Entered when the user presses Enter / D-pad Select while an
            // editable field is focused (the deliberate "start editing" gesture), or clicks
            // one via Quick Jump's click modifier, or automatically when a real on-screen
            // keyboard opens over a focused editable field (e.g. a screen that auto-focuses its search box). Exited
            // by pressing Back (still passed through normally below, so the app's own Back
            // handling behaves as usual) or when focus otherwise leaves the field.
            val inputFocusedNode = rootNode.findInputFocus()
            val isFocusedEditable = inputFocusedNode?.isEditable == true

            // Checked via the actual IME window, not "is the focused node editable" - the latter
            // is unreliable once the keyboard is up (findFocus can land on the IME's own tree,
            // and some toolkits expose the field as a virtual node), which is exactly when we
            // need this signal.
            val imeVisible = screen.isImeVisible()

            // Keyboard-driven enter/exit (also handled on window changes in onAccessibilityEvent).
            syncInputModeWithIme(imeVisible)

            // An Enter/click session isn't tied to the keyboard, so it ends when focus leaves
            // the field, or on Back.
            val isBackPress = event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_BACK
            if (isInputModeActive && (isBackPress ||
                    (!inputModeFromIme && !isFocusedEditable && !imeVisible))) {
                Log.d("BetterKeyNav", "Input mode exited")
                isInputModeActive = false
                inputModeFromIme = false
                updateInputModeBanner()
            }

            // Handled on both DOWN and UP: often the field isn't directly D-pad-focusable and
            // the user's Enter lands on a wrapper view whose click is what moves focus into the
            // real EditText - so by the time the field is editable, only the UP is left. The
            // isInputModeActive guard below makes sure a single press can't trigger twice.
            if (!isInputModeActive && isFocusedEditable &&
                (event.action == KeyEvent.ACTION_DOWN || event.action == KeyEvent.ACTION_UP)) {
                val selectKey = settings.dpadSelectKeyCode
                val isEnterPress = event.keyCode == selectKey ||
                    event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                    event.keyCode == KeyEvent.KEYCODE_ENTER ||
                    event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                if (isEnterPress) {
                    Log.d("BetterKeyNav", "Input mode entered")
                    isInputModeActive = true
                    inputModeFromIme = false
                    // Move real (editing) focus into the field and open the IME if there is one.
                    inputFocusedNode?.focus()
                    inputFocusedNode?.click()
                    updateInputModeBanner()
                    inputFocusedNode?.recycle()
                    rootNode.recycle()
                    return true
                }
            }

            inputFocusedNode?.recycle()

            if (isInputModeActive) {
                rootNode.recycle()
                return false
            }

            // OK as a real touch on the focused item. Ahead of the remap, so a key remapped to
            // Select counts as OK too and needs no Shizuku here.
            if (event.action == KeyEvent.ACTION_DOWN && !isSystemUi && !imeVisible && startOkPress(rootNode, event)) {
                rootNode.recycle()
                return true
            }

            // Dpad-remap keys never type a literal character - a mapped physical key always
            // substitutes a synthetic dpad key event, so there's no "let it type normally" case
            // to preserve, and no on-screen-keyboard detection needed here (that detection is
            // unreliable anyway on hardware-keyboard devices, where the IME never shows). On a
            // focused text field, try exiting to the adjacent widget at the text boundary first;
            // fall back to an in-field cursor move only when there's more text to traverse.
            // Next, an up/down press on an element cut off by the screen edge scrolls more of it
            // into view instead of jumping past it.
            // Outside Input Mode (which returned above) a remapped key never does its original
            // job - not even when the Shizuku key service isn't connected (yet): a stray letter
            // typed into the app is worse than a press that does nothing, and Settings shows the
            // connection state. Its UP is swallowed too, so the app never sees half a press.
            if (settings.dpadModeEnabled) {
                val dpadKeyEvent = dpadKeyEventFor(event.keyCode)
                if (dpadKeyEvent != null) {
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        if (tryExitInputAtBoundary(rootNode, dpadKeyEvent)) {
                            rootNode.recycle()
                            return true
                        }
                        if (tryScrollWithinFocused(rootNode, dpadKeyEvent)) {
                            scrollKeyUpToSwallow = event.keyCode
                            rootNode.recycle()
                            return true
                        }
                        if (!injector.sendKeyEvent(dpadKeyEvent)) {
                            Log.d("BetterKeyNav", "Remapped key dropped: Shizuku ${injector.state.value}")
                        }
                    }
                    rootNode.recycle()
                    return true
                }
            }

            // A real (not remapped) d-pad up/down otherwise goes straight to the app; it gets the
            // same scroll-before-moving treatment, and passes through untouched when there's
            // nothing to reveal.
            if (event.action == KeyEvent.ACTION_DOWN && !imeVisible &&
                (event.keyCode == KeyEvent.KEYCODE_DPAD_UP || event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) &&
                (!settings.dpadModeEnabled || dpadKeyEventFor(event.keyCode) == null) &&
                tryScrollWithinFocused(rootNode, event.keyCode)
            ) {
                scrollKeyUpToSwallow = event.keyCode
                rootNode.recycle()
                return true
            }

            // Don't intercept the remaining bindings while the on-screen keyboard is actually
            // shown, so real typing isn't hijacked - only relevant on devices with a software
            // IME (dpad-remap above already handles hardware-keyboard devices where this never
            // shows, since those keys can't type literally either way).
            if (imeVisible) {
                Log.d("BetterKeyNav", "Keyboard is active. Skipping interception")
                rootNode.recycle()
                return false
            }

            if (event.action == KeyEvent.ACTION_DOWN) {
                // Logging every key code would make release logcat a keylogger.
                if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Input event received. Key code: ${event.keyCode}")

                // System-wide actions (notifications, quick settings) - work everywhere,
                // including from inside System UI itself (e.g. notifications -> quick settings).
                val globalAction = globalActionFor(event.keyCode)
                if (globalAction != null) {
                    val performed = screen.performGlobalAction(globalAction)
                    Log.d("BetterKeyNav", "Global action $globalAction performed: $performed")
                    rootNode.recycle()
                    return true
                }

                // Jump to first focusable element (per-app override, then generic tree-walk).
                // First/last are per-app navigation helpers; in System UI their keys pass
                // through untouched.
                val firstKey = settings.jumpToFirstKeyCode
                if (!isSystemUi && firstKey != null && event.keyCode == firstKey) {
                    val firstFocusableNode =
                        screen.elementOverride(AppAccessibilityConfig.ElementType.FIRST, rootNode)
                            ?: findFirstFocusable(rootNode)
                    if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "First focusable node found: $firstFocusableNode")
                    firstFocusableNode?.focus()
                    rootNode.recycle()
                    return true
                }

                // Jump to last focusable element (per-app override, then generic tree-walk).
                val lastKey = settings.jumpToLastKeyCode
                if (!isSystemUi && lastKey != null && event.keyCode == lastKey) {
                    val lastFocusableNode =
                        screen.elementOverride(AppAccessibilityConfig.ElementType.LAST, rootNode)
                            ?: findLastFocusable(rootNode)
                    if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Last focusable node found: $lastFocusableNode")
                    lastFocusableNode?.focus()
                    rootNode.recycle()
                    return true
                }

                // Toggle Quick Jump: labels every focusable/clickable element on screen so the
                // user can type its label to focus it - or click it, with the click modifier held.
                // Open the gesture grid. Never over System UI: a path drawn there could trace the
                // lockscreen pattern or pull the shade.
                val gestureKey = settings.gestureKeyCode
                if (!isSystemUi && gestureKey != null && event.keyCode == gestureKey) {
                    enterGesture(rootNode, event)
                    rootNode.recycle()
                    return true
                }

                val pointerKey = settings.pointerKeyCode
                if (!isSystemUi && pointerKey != null && event.keyCode == pointerKey) {
                    enterPointer(event)
                    rootNode.recycle()
                    return true
                }

                val quickJumpKey = settings.quickJumpKeyCode
                if (quickJumpKey != null && event.keyCode == quickJumpKey) {
                    // rootNode isn't recycled: it may itself be one of the held hint targets.
                    enterQuickJump(rootNode, event)
                    return true
                }
            }

            rootNode.recycle()
        }

        return false
    }

    private fun dpadKeyEventFor(keyCode: Int): Int? = when (keyCode) {
        settings.dpadUpKeyCode -> KeyEvent.KEYCODE_DPAD_UP
        settings.dpadDownKeyCode -> KeyEvent.KEYCODE_DPAD_DOWN
        settings.dpadLeftKeyCode -> KeyEvent.KEYCODE_DPAD_LEFT
        settings.dpadRightKeyCode -> KeyEvent.KEYCODE_DPAD_RIGHT
        settings.dpadSelectKeyCode -> KeyEvent.KEYCODE_DPAD_CENTER
        else -> null
    }

    private fun globalActionFor(keyCode: Int): Int? = when {
        keyCode == settings.openNotificationsKeyCode -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
        keyCode == settings.openQuickSettingsKeyCode -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
        else -> null
    }

    private enum class ExitDirection { PREVIOUS, NEXT }

    /**
     * If the focused text field's cursor is already at the boundary the given dpad direction
     * would move past - start/end for left/right, first/last line for up/down - moves
     * accessibility focus to the adjacent focusable element in tree order instead of doing
     * nothing. A field with no newlines is always at both the first and last line, so this
     * degrades correctly for single-line fields. Returns false if not at that boundary yet, or
     * if selection info isn't available (e.g. a non-text-editing field briefly reports focus).
     */
    private fun tryExitInputAtBoundary(rootNode: ScreenNode, dpadKeyEvent: Int): Boolean {
        val direction = when (dpadKeyEvent) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP -> ExitDirection.PREVIOUS
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN -> ExitDirection.NEXT
            else -> return false
        }

        val focusedNode = rootNode.findInputFocus() ?: return false
        try {
            val text = focusedNode.text?.toString() ?: ""
            val selectionStart = focusedNode.textSelectionStart
            val selectionEnd = focusedNode.textSelectionEnd
            if (selectionStart < 0 || selectionEnd < 0) return false

            val atBoundary = when (dpadKeyEvent) {
                KeyEvent.KEYCODE_DPAD_LEFT -> selectionStart == 0 && selectionEnd == 0
                KeyEvent.KEYCODE_DPAD_RIGHT -> selectionStart == text.length && selectionEnd == text.length
                KeyEvent.KEYCODE_DPAD_UP ->
                    !text.substring(0, selectionStart.coerceAtMost(text.length)).contains('\n')
                KeyEvent.KEYCODE_DPAD_DOWN ->
                    !text.substring(selectionEnd.coerceAtMost(text.length)).contains('\n')
                else -> false
            }
            if (!atBoundary) return false

            val focusables = mutableListOf<ScreenNode>()
            collectFocusables(rootNode, focusables)
            val index = focusables.indexOfFirst { it == focusedNode }
            val target = when (direction) {
                ExitDirection.PREVIOUS -> focusables.getOrNull(index - 1)
                ExitDirection.NEXT -> focusables.getOrNull(index + 1)
            }
            if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Exiting input field ($direction) to: $target")
            return target?.focus() ?: false
        } finally {
            focusedNode.recycle()
        }
    }

    /**
     * If the focused element is cut off at the edge an up/down press heads towards, scrolls one
     * step to reveal more of it instead of letting focus jump past it - see [TallFocusScroll]
     * for the decision. Returns true if it scrolled (the press is consumed).
     *
     * Skipped for editable fields (Input Mode and [tryExitInputAtBoundary] own those) and for
     * anything in a WebView, where the browser already scrolls on arrow keys.
     */
    private fun tryScrollWithinFocused(rootNode: ScreenNode, dpadKeyEvent: Int): Boolean {
        if (!settings.scrollTallFocusEnabled) return false
        val direction = when (dpadKeyEvent) {
            KeyEvent.KEYCODE_DPAD_DOWN -> VerticalDirection.DOWN
            KeyEvent.KEYCODE_DPAD_UP -> VerticalDirection.UP
            else -> return false
        }

        val focused = rootNode.findInputFocus() ?: return false
        val ancestors = mutableListOf<ScreenNode>()
        try {
            if (focused.isEditable || focused.className == WEB_VIEW_CLASS) return false

            // Walks all the way up (not just to the first scrollable ancestor) since a WebView
            // anywhere above means web content.
            var container: ScreenNode? = null
            var containerInfo: ScrollNode? = null
            var parent = focused.parent
            while (parent != null && ancestors.size < MAX_ANCESTOR_DEPTH) {
                ancestors += parent
                if (parent.className == WEB_VIEW_CLASS) return false
                if (container == null) {
                    val info = parent.toScrollNode()
                    if (TallFocusScroll.scrollActionFor(info, direction) != null) {
                        container = parent
                        containerInfo = info
                    }
                }
                parent = parent.parent
            }

            val focusedInfo = focused.toScrollNode()
            val tolerancePx = (TALL_FOCUS_EDGE_TOLERANCE_DP * screen.density).toInt()
            val decision = TallFocusScroll.decide(direction, focusedInfo, containerInfo, tolerancePx)
            val (target, action) = when (decision) {
                is TallFocusScrollDecision.ScrollFocused -> focused to decision.action
                is TallFocusScrollDecision.ScrollContainer -> (container ?: return false) to decision.action
                TallFocusScrollDecision.PassThrough -> null to null
            }
            // Bounds and decisions only, never node text. System UI not even that (the bouncer).
            // Debug builds only: it fires on every up/down press.
            if (BuildConfig.DEBUG && rootNode.packageName != SYSTEM_UI_PACKAGE) {
                Log.d(
                    "BetterKeyNav",
                    "Tall focus $direction: focused ${focused.className} ${focusedInfo.bounds} " +
                        "fullHeight=${focusedInfo.fullHeight} actions=${focusedInfo.actions}, " +
                        "container ${container?.className} ${containerInfo?.bounds} " +
                        "${containerInfo?.orientation} -> $decision"
                )
            }
            if (target == null || action == null) return false
            val performed = target.scroll(action)
            Log.d("BetterKeyNav", "Tall focus scroll $action performed: $performed")
            return performed
        } finally {
            focused.recycle()
            ancestors.forEach { it.recycle() }
        }
    }

    private fun collectFocusables(node: ScreenNode, out: MutableList<ScreenNode>) {
        if (node.isFocusable) out.add(node)
        for (i in 0 until node.childCount) {
            node.child(i)?.let { collectFocusables(it, out) }
        }
    }

    private fun enterQuickJump(rootNode: ScreenNode, triggerEvent: KeyInput) {
        exitPointer()
        val alphabet = buildHintAlphabet(triggerEvent)
        // The trigger's DOWN is consumed even when no session opens, so its UP must be too.
        quickJumpKeysDown += triggerEvent.keyCode
        if (alphabet.isEmpty()) {
            statusToast.show("No hint keys left - they're all remapped to the D-pad")
            rootNode.recycle()
            return
        }

        // Clickable-but-not-focusable nodes (QS tiles, notification actions, PIN pad keys) are
        // always labeled, not only while the click modifier is held: the modifier can be pressed
        // or released at any moment, and relabeling then would move every hint just as the user
        // is about to type one. Focusing such a target falls back to the nearest focusable
        // ancestor - see focusHintTarget.
        val rowBucketPx = (32 * screen.density).toInt().coerceAtLeast(1)
        val targets = HintTargetCollector(ScreenNodeHintSource, rowBucketPx)
            .collect(screen.hintWindows(rootNode), includeClickable = true)
        if (targets.isEmpty()) {
            // The key is consumed either way, so say why nothing appeared.
            statusToast.show("Nothing to jump to on this screen")
            rootNode.recycle()
            return
        }

        quickJumpAlphabet = alphabet
        quickJumpTargets = targets
        quickJumpPageIndex = 0
        updateInputModeBanner()
        showQuickJumpPage()
        Log.d("BetterKeyNav", "Quick Jump entered with ${targets.size} targets over ${quickJumpPageCount()} page(s)")
    }

    /**
     * Hint characters for a new session: the style's alphabet minus whatever the d-pad-remapped
     * keys (which page through hints) and a non-meta click modifier type on the keyboard that
     * triggered Quick Jump.
     */
    private fun buildHintAlphabet(triggerEvent: KeyInput): List<Char> {
        val charForKeyCode = keyboard.charsFor(triggerEvent.deviceId)
        val excluded = remappedDpadKeyCodes() + listOfNotNull(activeClickModifier())
        return HintAlphabet.build(settings.quickJumpHintStyle, excluded, charForKeyCode)
    }

    /** Keys currently remapped to d-pad functions - none while d-pad remapping is switched off. */
    private fun remappedDpadKeyCodes(): List<Int> =
        if (!settings.dpadModeEnabled) emptyList()
        else listOfNotNull(
            settings.dpadUpKeyCode,
            settings.dpadDownKeyCode,
            settings.dpadLeftKeyCode,
            settings.dpadRightKeyCode,
            settings.dpadSelectKeyCode,
        )

    private fun closeQuickJumpOverSystemUiTextField() {
        if (quickJumpTargets == null) return
        val root = screen.activeRoot() ?: return
        if (isSystemUiTextFieldFocused(root)) {
            Log.d("BetterKeyNav", "Quick Jump closed: System UI text field focused")
            exitQuickJump()
        }
        root.recycle()
    }

    private fun exitQuickJump() {
        longPressTimer.cancel(hintHoldRunnable)
        pendingHint = null
        quickJumpTargets?.forEach { it.node.recycle() }
        val wasOpen = quickJumpTargets != null
        quickJumpTargets = null
        quickJumpPageIndex = 0
        hintOverlay.hide()
        if (wasOpen) updateInputModeBanner()
    }

    private fun quickJumpPageCount(): Int {
        val total = quickJumpTargets?.size ?: 0
        return if (total == 0) 0 else (total + quickJumpPageSize - 1) / quickJumpPageSize
    }

    private fun quickJumpHintLabel(index: Int): String = quickJumpAlphabet[index].toString()

    /** What picking a hint with a tap does right now: the setting, swapped by the modifier. */
    private fun currentTapAction(): HintAction =
        if (clickModifierHeld) settings.hintTapAction.opposite else settings.hintTapAction

    private fun quickJumpStatus() = QuickJumpOverlay.Status(
        clickMode = currentTapAction() == HintAction.CLICK,
        modifierName = activeClickModifier()?.let { keyboard.keyName(it) },
        page = quickJumpPageIndex + 1,
        pageCount = quickJumpPageCount(),
        modifierHeld = clickModifierHeld,
    )

    private fun showQuickJumpPage() {
        val targets = quickJumpTargets ?: return
        val pageSize = quickJumpPageSize
        val pageStart = quickJumpPageIndex * pageSize
        val pageTargets = targets.subList(pageStart, (pageStart + pageSize).coerceAtMost(targets.size))
        val labels = pageTargets.mapIndexed { index, target -> quickJumpHintLabel(index) to target.bounds }
        hintOverlay.show(labels, quickJumpStatus())
    }

    private fun handleQuickJumpKeyEvent(event: KeyInput) {
        val pending = pendingHint
        if (event.action == KeyEvent.ACTION_UP) {
            // Let go before the long-press timeout: a tap.
            if (pending != null && event.keyCode == pending.keyCode) {
                longPressTimer.cancel(hintHoldRunnable)
                pendingHint = null
                jumpToQuickJumpHint(pending.index, pending.tapAction)
            }
            return
        }
        if (event.action != KeyEvent.ACTION_DOWN) return

        // Another key goes down while a hint key is held: the hint was a tap, and this key is
        // swallowed with the session it would have acted in. Back still means cancel.
        if (pending != null) {
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                Log.d("BetterKeyNav", "Quick Jump cancelled via back")
                exitQuickJump()
                return
            }
            longPressTimer.cancel(hintHoldRunnable)
            pendingHint = null
            jumpToQuickJumpHint(pending.index, pending.tapAction)
            return
        }

        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            Log.d("BetterKeyNav", "Quick Jump cancelled via back")
            exitQuickJump()
            return
        }

        // Checked before the toggle-key cancel and the raw-keyCode dpad paging check below: on a
        // hardware keyboard, the same physical key can simultaneously be configured as the toggle
        // key (or a dpad direction) AND, via an Alt/modifier chord, resolve to a hint character -
        // the key character map result (which reflects the currently-held modifier state)
        // disambiguates which one the user meant. A hint match always jumps immediately, no
        // confirm key needed, and takes priority so an element hinted with the toggle key can
        // still be acted on instead of the press always cancelling the session.
        val hintIndex = resolveQuickJumpHintIndex(event)
        if (hintIndex != null) {
            if (settings.hintHoldAction == HintHoldAction.OFF) {
                jumpToQuickJumpHint(hintIndex, currentTapAction())
            } else {
                pendingHint = PendingHint(event.keyCode, hintIndex, currentTapAction())
                longPressTimer.schedule(hintHoldRunnable)
            }
            return
        }

        // The toggle key cancels the active session.
        if (isKeyOf(settings.quickJumpKeyCode, event.keyCode)) {
            Log.d("BetterKeyNav", "Quick Jump cancelled via toggle key")
            exitQuickJump()
            return
        }

        // Page browsing accepts either a real hardware dpad press or the user's remapped
        // left/right binding, same as the rest of the app's dpad handling. Remapped keys' own
        // characters are left out of the hint alphabet, so they always reach this check.
        if (event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || isRemappedDpadKey(event.keyCode, settings.dpadRightKeyCode)) {
            if (quickJumpPageIndex < quickJumpPageCount() - 1) {
                quickJumpPageIndex++
                showQuickJumpPage()
            }
            return
        }
        if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || isRemappedDpadKey(event.keyCode, settings.dpadLeftKeyCode)) {
            if (quickJumpPageIndex > 0) {
                quickJumpPageIndex--
                showQuickJumpPage()
            }
            return
        }

        if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Quick Jump: unhandled key code ${event.keyCode}")
    }

    private fun isRemappedDpadKey(keyCode: Int, binding: Int?): Boolean =
        settings.dpadModeEnabled && keyCode == binding

    // Resolved via the key character map (not a raw keyCode range check): on hardware keyboards
    // with a modifier-chord number row (e.g. Alt+letter), the physical key is a letter - only the
    // character map, given the currently-held meta state, knows what it actually produces.
    // The click modifier's own meta bits are ignored first, so e.g. Shift+1 with a Shift modifier
    // still picks "1" (to click it). If that types no hint, the full meta state is tried too: with
    // an Alt modifier on an Alt-chord number row the digit only exists with Alt held - the hint
    // still works, it just always clicks.
    private fun resolveQuickJumpHintIndex(event: KeyInput): Int? {
        val modifier = activeClickModifier()
        if (event.keyCode == modifier) return null
        val withoutModifier = event.getUnicodeChar(ClickModifier.stripFrom(event.metaState, modifier))
        return HintAlphabet.indexOf(quickJumpAlphabet, withoutModifier.toHintChar())
            ?: HintAlphabet.indexOf(quickJumpAlphabet, event.unicodeChar.toHintChar())
    }

    private fun Int.toHintChar(): Char? = takeIf { it > 0 }?.toChar()

    private fun jumpToQuickJumpHint(hintIndex: Int, action: HintAction) {
        val targets = quickJumpTargets ?: return
        val index = quickJumpPageIndex * quickJumpPageSize + hintIndex
        val target = targets.getOrNull(index)
        // System UI targets are logged without hint index or node details - on the bouncer
        // either would reveal which PIN key was pressed.
        if (target?.node?.packageName == SYSTEM_UI_PACKAGE) {
            Log.d("BetterKeyNav", "Quick Jump acted on a System UI target")
        } else if (BuildConfig.DEBUG) {
            Log.d("BetterKeyNav", "Quick Jump $action hint $hintIndex on page $quickJumpPageIndex -> $target")
        }
        when (action) {
            HintAction.FOCUS -> target?.node?.let(::focusHintTarget)
            HintAction.CLICK -> target?.let { if (!simulateTap(it, long = false)) it.node.click() }
            HintAction.LONG_CLICK -> target?.let { if (!simulateTap(it, long = true)) longClickHintTarget(it.node) }
        }

        // Clicking an input element starts editing it, so go straight to Input Mode (state 2)
        // and show the banner - matching what happens when the user presses Enter on a focused
        // field. Merely focusing one leaves it in state 1, mappings still active.
        if (action == HintAction.CLICK && target?.node?.isEditable == true) {
            Log.d("BetterKeyNav", "Input mode entered via click modifier")
            target.node.focus()
            isInputModeActive = true
            inputModeFromIme = false
            updateInputModeBanner()
        }
        exitQuickJump()
    }

    /**
     * Focuses a hint target. Targets that are clickable but not focusable (QS tiles,
     * notification actions, PIN pad keys) can't take input focus themselves, so focus goes to
     * the nearest focusable ancestor instead - the closest spot the d-pad can reach. With none,
     * a toast points the user at the click modifier, since clicking is all such a target supports.
     */
    private fun focusHintTarget(node: ScreenNode) {
        if (node.isFocusable) {
            node.focus()
            return
        }
        var ancestor = node.parent
        while (ancestor != null) {
            if (ancestor.isFocusable) {
                ancestor.focus()
                ancestor.recycle()
                return
            }
            val next = ancestor.parent
            ancestor.recycle()
            ancestor = next
        }
        val modifierName = activeClickModifier()?.let { keyboard.keyName(it) }
        statusToast.show(
            if (modifierName != null) "Can't focus that - hold $modifierName to click it"
            else "Can't focus that - set a click modifier to click it"
        )
    }

    /**
     * In the apps the user picked, clicks and long-presses a hint target with a real touch at its
     * center instead of an accessibility action, for apps that ignore those (Telegram, some
     * games and custom views). Returns false when it didn't touch, so the caller falls back to
     * the accessibility action.
     *
     * Never in System UI: a touch there could land on a PIN pad key next to the labeled one.
     * Never while Touch Lock blocks the screen, which would swallow it or be bypassed by it.
     */
    private fun simulateTap(target: HintTarget<ScreenNode>, long: Boolean): Boolean {
        val packageName = target.node.packageName?.toString() ?: return false
        if (packageName == SYSTEM_UI_PACKAGE) return false
        if (!isAppPicked(packageName, settings.simulatedTapAppFilterMode, settings.simulatedTapAppList)) return false
        if (touchBlockingActive) {
            Log.d("BetterKeyNav", "Simulated tap skipped: touch lock is on")
            return false
        }
        val dispatched = screen.tap(target.bounds, long)
        Log.d("BetterKeyNav", "Simulated ${if (long) "long press" else "tap"} dispatched: $dispatched")
        return dispatched
    }

    private fun isAppPicked(packageName: String, mode: AppFilterMode, apps: Set<String>): Boolean = when (mode) {
        AppFilterMode.ALL_EXCEPT_SELECTED -> packageName !in apps
        AppFilterMode.ONLY_SELECTED -> packageName in apps
    }

    /**
     * Takes an OK key DOWN in an app where OK touches the focused item. Returns false to leave
     * the key its normal job: not OK, another app, touch locked, or nothing to aim at.
     */
    private fun startOkPress(rootNode: ScreenNode, event: KeyInput): Boolean {
        val okKey = settings.okKeyCode ?: return false
        if (event.keyCode != okKey && !isRemappedDpadKey(event.keyCode, settings.dpadSelectKeyCode)) return false
        val packageName = rootNode.packageName?.toString() ?: return false
        if (!isAppPicked(packageName, settings.okTouchAppFilterMode, settings.okTouchAppList)) return false
        if (touchBlockingActive) return false

        val target = okTouchTarget(rootNode)
        val bounds = target?.boundsInScreen()?.intersect(screen.gestureArea(rootNode))
        if (target == null || bounds == null || bounds.isEmpty) {
            Log.d("BetterKeyNav", "OK touch: nothing to aim at, passing the key on")
            target?.recycle()
            return false
        }
        okKeyDown = event.keyCode
        okPress = OkPress(target, bounds)
        longPressTimer.schedule(okHoldRunnable)
        return true
    }

    /**
     * What OK touches: the focused item. A classic list keeps the focus on itself and only selects
     * a row, so there it's that row. Anything else that scrolls (a web page, a slider) is too big
     * or too position-sensitive for a touch in its middle to mean OK: null.
     */
    private fun okTouchTarget(rootNode: ScreenNode): ScreenNode? {
        val focused = rootNode.findInputFocus() ?: return null
        val isContainer = focused.isCollection || focused.className == WEB_VIEW_CLASS ||
            focused.toScrollNode().actions.isNotEmpty()
        if (!isContainer) return focused
        val selected = if (focused.isCollection) findSelected(focused, 0) else null
        focused.recycle()
        return selected
    }

    private fun findSelected(node: ScreenNode, depth: Int): ScreenNode? {
        if (depth >= MAX_ANCESTOR_DEPTH) return null
        for (i in 0 until node.childCount) {
            val child = node.child(i) ?: continue
            if (child.isSelected && child.isVisibleToUser) return child
            val found = findSelected(child, depth + 1)
            child.recycle()
            if (found != null) return found
        }
        return null
    }

    private fun finishOkPress(long: Boolean) {
        longPressTimer.cancel(okHoldRunnable)
        val press = okPress ?: return
        okPress = null
        // Something else may have come up while the key was down, the lockscreen included.
        if (touchBlockingActive || !isInActiveWindow(press.target)) {
            Log.d("BetterKeyNav", "OK touch dropped: the screen changed")
            press.target.recycle()
            return
        }
        val dispatched = screen.tap(press.bounds, long) { refocusAfterTouch(press.target) }
        Log.d("BetterKeyNav", "OK ${if (long) "long press" else "tap"} dispatched: $dispatched")
        if (!dispatched) {
            if (long) longClickHintTarget(press.target) else press.target.click()
            press.target.recycle()
        }
    }

    private fun cancelOkPress() {
        longPressTimer.cancel(okHoldRunnable)
        okPress?.target?.recycle()
        okPress = null
    }

    /**
     * A touch puts the screen in touch mode, where most items lose the focus. Gives it back to the
     * touched item, so the next OK or arrow starts from there - unless the touch opened another
     * window or moved the focus itself, to a text field for example.
     */
    private fun refocusAfterTouch(target: ScreenNode) {
        val root = screen.activeRoot()
        val focused = root?.findInputFocus()
        if (root?.windowId == target.windowId && (focused == null || focused == target)) target.focus()
        focused?.recycle()
        root?.recycle()
        target.recycle()
    }

    private fun isInActiveWindow(node: ScreenNode): Boolean {
        val root = screen.activeRoot() ?: return false
        return (root.windowId == node.windowId).also { root.recycle() }
    }

    /**
     * Long-presses a hint target. A label often sits on a child of the element that handles the
     * long press (a message bubble's text, a list row's title), so the nearest long-clickable
     * ancestor gets it instead. With none, the target is asked anyway: some apps handle the
     * action without declaring it.
     */
    private fun longClickHintTarget(node: ScreenNode) {
        if (node.isLongClickable) {
            node.longClick()
            return
        }
        var ancestor = node.parent
        var depth = 0
        while (ancestor != null && depth++ < MAX_ANCESTOR_DEPTH) {
            if (ancestor.isLongClickable) {
                ancestor.longClick()
                ancestor.recycle()
                return
            }
            val next = ancestor.parent
            ancestor.recycle()
            ancestor = next
        }
        ancestor?.recycle()
        if (!node.longClick()) statusToast.show("Can't long-press that")
    }

    private fun enterGesture(rootNode: ScreenNode, triggerEvent: KeyInput) {
        gestureKeysDown += triggerEvent.keyCode
        if (touchBlockingActive) {
            statusToast.show("Gestures are off while touch is locked")
            return
        }
        exitPointer()
        gestureGrid = GestureGrid(screen.gestureArea(rootNode))
        gestureRecorder = GestureRecorder()
        gestureTriggerHeld = true
        gestureRunning = false
        refreshGestureOverlay()
        Log.d("BetterKeyNav", "Gesture grid opened")
    }

    private fun exitGesture() {
        longPressTimer.cancel(gestureHoldRunnable)
        gestureHeldKey = null
        gestureRecorder = null
        gestureGrid = null
        gestureTriggerHeld = false
        gestureHasRun = false
        gestureRepeatWaiting = false
        gestureOverlay.hide()
    }

    /** Volume and call keys keep working under a grid that stays open, unless they have a job in it. */
    private fun passesOpenGestureGrid(keyCode: Int): Boolean =
        keepGestureGridOpen && keyCode in PHONE_KEYS && !isKeyOf(settings.gestureKeyCode, keyCode) &&
            !isConfirmKey(keyCode) &&
            !isRemappedDpadKey(keyCode, settings.dpadUpKeyCode) &&
            !isRemappedDpadKey(keyCode, settings.dpadDownKeyCode) &&
            !isRemappedDpadKey(keyCode, settings.dpadLeftKeyCode) &&
            !isRemappedDpadKey(keyCode, settings.dpadRightKeyCode)

    /** The recorder for the next key typed: a new one if its gesture has already run. */
    private fun recorderForTyping(current: GestureRecorder): GestureRecorder {
        if (!gestureHasRun) return current
        return resetGesture()
    }

    private fun resetGesture(): GestureRecorder {
        longPressTimer.cancel(gestureHoldRunnable)
        gestureHeldKey = null
        gestureHasRun = false
        gestureRepeatWaiting = false
        return GestureRecorder().also { gestureRecorder = it }
    }

    private fun handleGestureKeyEvent(event: KeyInput) {
        val recorder = gestureRecorder ?: return
        val isTrigger = isKeyOf(settings.gestureKeyCode, event.keyCode)
        when (event.action) {
            KeyEvent.ACTION_DOWN -> gestureKeysDown += event.keyCode
            KeyEvent.ACTION_UP -> gestureKeysDown -= event.keyCode
        }

        if (event.action == KeyEvent.ACTION_UP) {
            if (event.keyCode == gestureHeldKey) {
                longPressTimer.cancel(gestureHoldRunnable)
                gestureHeldKey = null
            }
            if (isTrigger && gestureTriggerHeld) {
                gestureTriggerHeld = false
                // Let go with nothing typed: the grid stays open for typing at leisure.
                if (recorder.isEmpty) refreshGestureOverlay() else runGesture()
            }
            return
        }
        if (event.action != KeyEvent.ACTION_DOWN) return

        if (keepGestureGridOpen) {
            if (isTrigger) {
                Log.d("BetterKeyNav", "Gesture grid closed via its key")
                exitGesture()
                return
            }
            if (event.keyCode == KeyEvent.KEYCODE_BACK) {
                resetGesture()
                refreshGestureOverlay()
                return
            }
        }
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            Log.d("BetterKeyNav", "Gesture grid cancelled via back")
            exitGesture()
            return
        }
        // The gesture key comes first, even when it's a grid key itself (# or *): it confirms.
        if (isTrigger || isConfirmKey(event.keyCode)) {
            runGesture()
            return
        }
        val cell = gestureCellFor(event)
        if (cell != null) {
            recorderForTyping(recorder).addCell(cell)
            longPressTimer.cancel(gestureHoldRunnable)
            gestureHeldKey = event.keyCode
            longPressTimer.schedule(gestureHoldRunnable)
            refreshGestureOverlay()
            return
        }
        // Up and down zoom in and out; right and left twirl clockwise and counterclockwise.
        val keyCode = event.keyCode
        when {
            keyCode == KeyEvent.KEYCODE_DPAD_UP || isRemappedDpadKey(keyCode, settings.dpadUpKeyCode) ->
                recorderForTyping(recorder).addZoom(zoomIn = true)
            keyCode == KeyEvent.KEYCODE_DPAD_DOWN || isRemappedDpadKey(keyCode, settings.dpadDownKeyCode) ->
                recorderForTyping(recorder).addZoom(zoomIn = false)
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || isRemappedDpadKey(keyCode, settings.dpadRightKeyCode) ->
                recorderForTyping(recorder).addTurn(clockwise = true)
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT || isRemappedDpadKey(keyCode, settings.dpadLeftKeyCode) ->
                recorderForTyping(recorder).addTurn(clockwise = false)
            else -> return
        }
        refreshGestureOverlay()
    }

    private fun isConfirmKey(keyCode: Int): Boolean =
        keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == KeyEvent.KEYCODE_ENTER ||
            keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
            isRemappedDpadKey(keyCode, settings.dpadSelectKeyCode)

    /**
     * The grid key a press types: by the character it types first (so an Alt-chord number row on
     * a QWERTY keyboard works), then by key code. A digit wins over a d-pad remap of the same key.
     */
    private fun gestureCellFor(event: KeyInput): Char? {
        event.unicodeChar.toHintChar()?.takeIf { it in GestureGrid.KEYS }?.let { return it }
        return when (event.keyCode) {
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> '0' + (event.keyCode - KeyEvent.KEYCODE_0)
            in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> '0' + (event.keyCode - KeyEvent.KEYCODE_NUMPAD_0)
            KeyEvent.KEYCODE_STAR, KeyEvent.KEYCODE_NUMPAD_MULTIPLY -> '*'
            KeyEvent.KEYCODE_POUND -> '#'
            else -> null
        }
    }

    /** Arrows move the finger, with real or remapped d-pad keys. */
    /** "Zoom in", "Zoom out ×2"... for a count of presses one way or the other; null for none. */
    private fun stepsName(count: Int, positive: String, negative: String): String? = when {
        count == 0 -> null
        else -> (if (count > 0) positive else negative) + if (abs(count) > 1) " ×${abs(count)}" else ""
    }

    /** Runs the gesture and leaves the grid open with it, for OK to run it again. */
    private fun runGestureAndKeepOpen() {
        // Settled now: letting go of a key still down must not change or run it.
        longPressTimer.cancel(gestureHoldRunnable)
        gestureHeldKey = null
        gestureTriggerHeld = false
        if (gestureRunning) {
            gestureRepeatWaiting = true
            return
        }
        val recorder = gestureRecorder ?: return
        // The app may have changed since the grid opened. Never over System UI, as when opening.
        val root = screen.activeRoot()
        val area = root?.takeIf { it.packageName?.toString() != SYSTEM_UI_PACKAGE }?.let(screen::gestureArea)
        root?.recycle()
        if (area == null) {
            statusToast.show("Gestures are off here")
            return
        }
        val grid = GestureGrid(area).also { gestureGrid = it }
        val plan = recorder.plan(grid)
        if (plan != null && touchBlockingActive) {
            statusToast.show("Gestures are off while touch is locked")
        } else if (plan != null) {
            gestureHasRun = true
            gestureRunning = true
            val performed = screen.performGesture(plan, ::onGestureFinished)
            if (!performed) gestureRunning = false
            Log.d("BetterKeyNav", "Gesture ${plan.name} performed, grid kept open: $performed")
        }
        refreshGestureOverlay()
    }

    private fun onGestureFinished() {
        gestureRunning = false
        if (!gestureRepeatWaiting) return
        gestureRepeatWaiting = false
        runGestureAndKeepOpen()
    }

    private fun runGesture() {
        if (keepGestureGridOpen) {
            runGestureAndKeepOpen()
            return
        }
        val plan = gestureGrid?.let { grid -> gestureRecorder?.plan(grid) }
        // The grid comes down first: it lets touches through, but shouldn't be on screen.
        exitGesture()
        if (plan == null) return
        if (touchBlockingActive) {
            statusToast.show("Gestures are off while touch is locked")
            return
        }
        val performed = screen.performGesture(plan)
        Log.d("BetterKeyNav", "Gesture ${plan.name} performed: $performed")
    }

    private fun refreshGestureOverlay() {
        val grid = gestureGrid ?: return
        val recorder = gestureRecorder ?: return
        val keyName = settings.gestureKeyCode?.let { keyboard.keyName(HoldKey.keyCodeOf(it)) } ?: "the gesture key"
        val plan = recorder.plan(grid)
        val title = plan?.let { "Gesture: ${it.name.lowercase()}" } ?: "Gesture grid"
        val detail = when {
            keepGestureGridOpen && gestureTriggerHeld -> "release $keyName to run  ·  Back clears"
            keepGestureGridOpen -> "OK runs  ·  $keyName closes  ·  Back clears"
            gestureTriggerHeld -> "release $keyName to run  ·  Back cancels"
            else -> "OK or $keyName to run  ·  Back cancels"
        }
        val twoFinger = plan as? GesturePlan.TwoFinger
        // Two fingers draw their own paths instead of the one that led to their center.
        val path = if (twoFinger != null) emptyList() else recorder.points(grid)
        gestureOverlay.show(grid.area, path, twoFinger, listOf(title, detail))
    }

    private val GesturePlan.name: String
        get() = when (this) {
            is GesturePlan.Tap -> "Tap"
            is GesturePlan.LongPress -> "Long press"
            is GesturePlan.DoubleTap -> "Double tap"
            is GesturePlan.Swipe -> if (slow) "Drag" else "Swipe"
            is GesturePlan.TwoFinger -> listOfNotNull(
                stepsName(zoom, "Zoom in", "Zoom out"),
                stepsName(turn, "Twirl right", "Twirl left"),
            ).joinToString(" + ")
        }

    private fun enterPointer(triggerEvent: KeyInput) {
        pointerKeysDown += triggerEvent.keyCode
        if (touchBlockingActive) {
            statusToast.show("The pointer is off while touch is locked")
            return
        }
        pointer = PointerMotion(screen.screenArea())
        refreshPointer()
        val keyName = keyboard.keyName(HoldKey.keyCodeOf(triggerEvent.keyCode))
        statusToast.show(
            if (HoldKey.isHold(triggerEvent.keyCode)) "Pointer on. Hold $keyName to close it"
            else "Pointer on. $keyName closes it"
        )
        Log.d("BetterKeyNav", "Pointer opened")
    }

    private fun exitPointer() {
        if (pointer == null) return
        frameTicker.stop()
        longPressTimer.cancel(pointerHoldRunnable)
        pointer = null
        pointerOkDown = false
        pointerScrolling = false
        pointerOverlay.hide()
        Log.d("BetterKeyNav", "Pointer closed")
    }

    /** While the user types, every key belongs to the text. */
    private fun isPointerPaused(): Boolean =
        isInputModeActive || quickJumpTargets != null || screen.isImeVisible() || isSystemUiTextFieldFocused()

    private fun refreshPointer() {
        val pointer = pointer ?: return
        if (isPointerPaused()) {
            stopPointer()
            pointerOverlay.hide()
        } else {
            pointerOverlay.show(pointer.point, pointerOkDown)
        }
    }

    /** Forgets the keys held on the pointer, leaving it where it is. */
    private fun stopPointer() {
        frameTicker.stop()
        pointer?.stop()
        longPressTimer.cancel(pointerHoldRunnable)
        pointerOkDown = false
    }

    /** The pointer's own keys, while it's open. Returns true if the event was consumed. */
    private fun handlePointerKey(event: KeyInput): Boolean {
        if (event.action == KeyEvent.ACTION_UP) {
            if (!pointerKeysDown.remove(event.keyCode)) return false
            pointerDirectionFor(event.keyCode)?.let { direction ->
                pointer?.release(direction)
                if (pointer?.isMoving == false) frameTicker.stop()
            }
            if (isPointerOkKey(event.keyCode) && pointerOkDown) touchAtPointer(long = false)
            return true
        }
        if (event.action != KeyEvent.ACTION_DOWN) return false
        // A new DOWN means an UP still awaited for this key was lost.
        pointerKeysDown -= event.keyCode
        val pointer = pointer ?: return false
        if (isPointerPaused()) return false

        val direction = pointerDirectionFor(event.keyCode)
        val scroll = pointerScrollFor(event)
        when {
            event.keyCode == settings.pointerKeyCode -> exitPointer()
            direction != null -> {
                pointer.moveInto(screen.screenArea())
                // Already at the edge, a press can only mean to scroll.
                pointerEdgeMs = if (pointer.isAtEdge(direction)) EDGE_PAUSE_MS else 0
                pointerEdgesDone.clear()
                pointer.press(direction)
                pointerOverlay.show(pointer.point, pointerOkDown)
                scrollAtEdge(pointer, elapsedMs = 0)
                frameTicker.start(::onPointerFrame)
            }
            isPointerOkKey(event.keyCode) -> {
                pointerOkDown = true
                longPressTimer.schedule(pointerHoldRunnable)
                pointerOverlay.show(pointer.point, pressed = true)
            }
            scroll != null -> scrollAtPointer(pointer, scroll)
            else -> return false
        }
        pointerKeysDown += event.keyCode
        return true
    }

    private fun onPointerFrame(elapsedMs: Long) {
        val pointer = pointer
        if (pointer == null) {
            frameTicker.stop()
            return
        }
        val moved = pointer.step(elapsedMs, settings.pointerSpeed, settings.pointerAcceleration)
        if (moved) pointerOverlay.show(pointer.point, pointerOkDown)
        val scrolls = scrollAtEdge(pointer, elapsedMs)
        // At the edge there may be nothing left to do, even if the key's UP never comes.
        if (!moved && !scrolls) frameTicker.stop()
    }

    /**
     * Scrolls towards the edge the pointer is pushed against, again and again while the key is
     * held. Returns false if there is nothing (more) to scroll.
     */
    private fun scrollAtEdge(pointer: PointerMotion, elapsedMs: Long): Boolean {
        if (!settings.pointerEdgeScroll || touchBlockingActive) return false
        val direction = pointer.pushedEdges.firstOrNull { it !in pointerEdgesDone }
        if (direction == null) {
            pointerEdgeMs = 0
            return false
        }
        pointerEdgeMs += elapsedMs
        if (pointerEdgeMs > EDGE_MAX_MS) return false
        // Not under a press of OK, and another swipe would cut the last one short.
        if (pointerEdgeMs < EDGE_PAUSE_MS || pointerOkDown || pointerScrolling) return true

        val root = screen.activeRoot()
        val path = PointerScroll.edgePath(root, pointer, direction)
        root?.recycle()
        Log.d("BetterKeyNav", "Pointer edge scroll $direction: ${if (path == null) "nothing to scroll" else "swipe"}")
        if (path == null) {
            pointerEdgesDone += direction
        } else {
            swipeAtPointer(GesturePlan.Swipe(path, slow = false, steady = true))
        }
        return true
    }

    private fun pointerDirectionFor(keyCode: Int): PointerDirection? = when {
        keyCode == KeyEvent.KEYCODE_DPAD_UP || isRemappedDpadKey(keyCode, settings.dpadUpKeyCode) -> PointerDirection.UP
        keyCode == KeyEvent.KEYCODE_DPAD_DOWN || isRemappedDpadKey(keyCode, settings.dpadDownKeyCode) -> PointerDirection.DOWN
        keyCode == KeyEvent.KEYCODE_DPAD_LEFT || isRemappedDpadKey(keyCode, settings.dpadLeftKeyCode) -> PointerDirection.LEFT
        keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || isRemappedDpadKey(keyCode, settings.dpadRightKeyCode) -> PointerDirection.RIGHT
        else -> null
    }

    private fun isPointerOkKey(keyCode: Int): Boolean = isConfirmKey(keyCode) || keyCode == settings.okKeyCode

    /** 2, 4, 6 and 8 scroll, as the arrows they are on a keypad. Not on the lockscreen: a PIN has them too. */
    private fun pointerScrollFor(event: KeyInput): PointerDirection? {
        val direction = when (gestureCellFor(event)) {
            '2' -> PointerDirection.UP
            '4' -> PointerDirection.LEFT
            '6' -> PointerDirection.RIGHT
            '8' -> PointerDirection.DOWN
            else -> return null
        }
        val root = screen.activeRoot() ?: return direction
        val isSystemUi = root.packageName?.toString() == SYSTEM_UI_PACKAGE
        root.recycle()
        return direction.takeUnless { isSystemUi }
    }

    private fun scrollAtPointer(pointer: PointerMotion, direction: PointerDirection) {
        if (touchBlockingActive) {
            statusToast.show("The pointer is off while touch is locked")
            return
        }
        // Another swipe would cut this one short.
        if (pointerScrolling) return
        pointer.moveInto(screen.screenArea())
        val root = screen.activeRoot()
        val path = PointerScroll.path(root, pointer, direction)
        root?.recycle()
        if (path == null) {
            statusToast.show("Nothing to scroll ${direction.name.lowercase()} here")
            return
        }
        swipeAtPointer(GesturePlan.Swipe(path, slow = false))
    }

    private fun swipeAtPointer(plan: GesturePlan.Swipe) {
        pointerScrolling = true
        if (!screen.performGesture(plan) { pointerScrolling = false }) pointerScrolling = false
    }

    private fun touchAtPointer(long: Boolean) {
        longPressTimer.cancel(pointerHoldRunnable)
        pointerOkDown = false
        val point = pointer?.point ?: return
        if (isPointerPaused()) return
        if (touchBlockingActive) {
            statusToast.show("The pointer is off while touch is locked")
        } else {
            val bounds = HintBounds(point.x, point.y, point.x, point.y)
            // Never log where: on the lockscreen that would give away a PIN.
            val dispatched = screen.tap(bounds, long) { if (!long) startTypingAt(point) }
            Log.d("BetterKeyNav", "Pointer ${if (long) "long press" else "tap"} dispatched: $dispatched")
        }
        refreshPointer()
    }

    /**
     * Touching a text field starts editing it, as when Quick Jump clicks one. Where a keyboard
     * opens on screen Input Mode starts by itself; this is for phones that only have real keys.
     */
    private fun startTypingAt(point: GesturePoint) {
        if (pointer == null || isInputModeActive) return
        val root = screen.activeRoot() ?: return
        val focused = root.findInputFocus()
        val bounds = focused?.boundsInScreen()
        val isTouched = bounds != null && point.x in bounds.left until bounds.right &&
            point.y in bounds.top until bounds.bottom
        if (focused?.isEditable == true && isTouched && root.packageName?.toString() != SYSTEM_UI_PACKAGE) {
            Log.d("BetterKeyNav", "Input mode entered via the pointer")
            isInputModeActive = true
            inputModeFromIme = false
            updateInputModeBanner()
        }
        focused?.recycle()
        root.recycle()
    }

    private fun findFirstFocusable(node: ScreenNode): ScreenNode? {
        if (node.isFocusable) return node
        for (i in 0 until node.childCount) {
            val result = node.child(i)?.let { findFirstFocusable(it) }
            if (result != null) return result
        }
        return null
    }

    private fun findLastFocusable(node: ScreenNode): ScreenNode? {
        var last: ScreenNode? = if (node.isFocusable) node else null
        for (i in 0 until node.childCount) {
            val childLast = node.child(i)?.let { findLastFocusable(it) }
            if (childLast != null) last = childLast
        }
        return last
    }
}

/** Adapts [ScreenNode]s for [HintTargetCollector]. */
private object ScreenNodeHintSource : HintNodeSource<ScreenNode> {
    override fun children(node: ScreenNode): List<ScreenNode> =
        (0 until node.childCount).mapNotNull { node.child(it) }

    override fun isFocusable(node: ScreenNode) = node.isFocusable
    override fun isClickable(node: ScreenNode) = node.isClickable
    override fun isVisibleToUser(node: ScreenNode) = node.isVisibleToUser
    override fun bounds(node: ScreenNode) = node.boundsInScreen()
}
