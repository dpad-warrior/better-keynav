package com.dpadwarrior.betterkeynav.accessibility

import android.accessibilityservice.AccessibilityService
import android.util.Log
import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.BuildConfig
import com.dpadwarrior.betterkeynav.accessibility.appconfigs.AppAccessibilityConfig
import com.dpadwarrior.betterkeynav.accessibility.hints.ClickModifier
import com.dpadwarrior.betterkeynav.accessibility.hints.HintAlphabet
import com.dpadwarrior.betterkeynav.accessibility.hints.HintNodeSource
import com.dpadwarrior.betterkeynav.accessibility.hints.HintTarget
import com.dpadwarrior.betterkeynav.accessibility.hints.HintTargetCollector
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollNode
import com.dpadwarrior.betterkeynav.accessibility.scroll.TallFocusScroll
import com.dpadwarrior.betterkeynav.accessibility.scroll.TallFocusScrollDecision
import com.dpadwarrior.betterkeynav.accessibility.scroll.VerticalDirection
import com.dpadwarrior.betterkeynav.shizuku.ShizukuState

/** Starts a gesture on the root by a route, in a swipe mode that only swipes, pinches and rotates use. */
private typealias GestureStarter = (ScreenNode, GestureRoute, SwipeMode) -> Boolean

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
    private val settingsWriter: SettingsWriter,
    private val delayTimer: DelayTimer,
) {

    companion object {
        const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        private const val WEB_VIEW_CLASS = "android.webkit.WebView"

        // How close (dp) the focused element's visible edge must be to its scroll container's
        // edge to count as cut off by it.
        private const val TALL_FOCUS_EDGE_TOLERANCE_DP = 4

        // Guards the ancestor walk against a malformed (cyclic) node tree.
        private const val MAX_ANCESTOR_DEPTH = 100

        /**
         * How long a gesture waits after Touch lock is paused for it. The system applies the
         * input filter change asynchronously, so a gesture dispatched at once is still captured
         * by the lock, and cancelled.
         */
        const val PAUSE_SETTLE_MS = 150L

        // A gesture cancelled this soon after it started was probably cancelled by a pause that
        // took effect late: it's retried once.
        private const val RETRY_WINDOW_MS = 300L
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

    // The Switch gesture mode binding is a long press too, detected the same way as Touch Lock's
    // (see above): withheld DOWN, timer on DOWN, short press replayed on UP.
    private var swipeModePendingDown: KeyInput? = null
    private var swipeModeLongPressFired = false
    // Set when the long-press timer found Quick Jump open: the key's DOWN was withheld, so its UP
    // is consumed too, with no mode change and no replay.
    private var swipeModeUpToSwallow = false
    private val swipeModeLongPressRunnable = Runnable {
        swipeModePendingDown = null
        // Quick Jump opened while the key was down (e.g. it's also the click modifier, held
        // first): leave the mode alone.
        if (quickJumpTargets != null) {
            swipeModeUpToSwallow = true
            return@Runnable
        }
        swipeModeLongPressFired = true
        val mode = settings.swipeMode.other
        settingsWriter.setSwipeMode(mode)
        statusToast.show("Gesture mode: ${mode.label}")
    }

    // Whether the user has Touch Lock switched on. The overlay is only actually up while this is
    // true AND the foreground app is one the lock applies to (per the app filter) - switching to
    // an excluded app steps the overlay aside, coming back puts it up again. Main thread only.
    private var touchLockEngaged = false

    // The key holding a gesture down, so its release ends the gesture.
    private var heldGestureKey: Int? = null

    // Whether the swipe modifier is currently held. Tracked on every key event (see
    // trackSwipeModifier), so it's right even when other handling returns early. Main thread only.
    private var swipeModifierHeld = false

    private var touchLockForegroundPackage: String? = null

    // Whether touches are currently being blocked, and by which mechanism. Preferred (API 34+):
    // claim touchscreen MotionEvents at the accessibility input filter, so no window ever sees
    // the touch - crucially, the display never enters touch mode, so the foreground app keeps
    // its D-pad focus. Fallback: the full-screen TouchLockOverlay, which blocks touches just as
    // well but, being the window that receives them, flips the display into touch mode and the
    // app loses its focus highlight.
    private var touchBlockingActive = false
    private var touchBlockingViaInputFilter = false

    // True while a gesture has the blocking lifted so it can get through: touchBlockingActive
    // stays what the lock says, but the input filter / shield are off until the gesture ends
    // (see pauseTouchBlocking, resumeTouchBlocking).
    private var touchPausedForGesture = false

    // Whether this lock engagement has already told the user Shizuku isn't connected.
    private var shizukuFallbackToastShown = false

    /**
     * A gesture started under [GestureRoute.PAUSE_LOCK] waits [PAUSE_SETTLE_MS] for the pause to
     * take effect. It counts as active meanwhile; its key's UP only marks it [released]. A
     * gesture under that route is started released: it runs in its Quick form and doesn't wait
     * for its key's UP, which can be lost while the pause rebuilds the input filter.
     */
    private class PendingGesture(val start: GestureStarter, var released: Boolean) {
        var retried = false
        var startedMs = 0L
    }

    // The gesture waiting for the pause to settle, and the one that started after such a wait and
    // may still be retried if it's cancelled early.
    private var pendingGesture: PendingGesture? = null
    private var retryableGesture: PendingGesture? = null
    private val startPendingGesture = Runnable { startPendingGestureNow() }

    init {
        screen.onGesturesIdle = ::resumeTouchBlocking
        screen.onGestureCancelled = ::onGestureCancelled
    }

    /** Whether a gesture is running, queued or waiting for the pause to settle. */
    private fun isGestureActive() = pendingGesture != null || screen.isGestureActive()

    /** Drops a gesture still waiting for the pause to settle. */
    private fun dropPendingGesture() {
        delayTimer.cancel(startPendingGesture)
        pendingGesture = null
        retryableGesture = null
    }

    /** Ends every gesture, including one still waiting to start, and gives the lock back if it's due. */
    private fun cancelGestures() {
        dropPendingGesture()
        screen.cancelGestures()
        resumeTouchBlocking()
    }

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

    // Whether the clear modifier is held, tracked like [clickModifierHeld]. Main thread only.
    private var clearModifierHeld = false

    // Where the Notification shade key last took the shade, or null when it's closed or was
    // opened some other way. Android doesn't say whether the shade shows notifications or quick
    // settings, so the cycle follows our own last step. Main thread only.
    private var shadeStep: ShadeStep? = null

    private enum class ShadeStep { NOTIFICATIONS, QUICK_SETTINGS }

    // Shortcut keys (notifications, hide heads-up) whose DOWN was consumed and whose UP hasn't
    // arrived, so the app never sees an UP without its DOWN.
    private val shortcutKeysDown = mutableSetOf<Int>()

    // Keys whose DOWN Quick Jump consumed (including the one that opened it) and whose UP hasn't
    // arrived. Their UPs are swallowed even if the session has closed by then, so the app never
    // sees half a press - PhoneWindow fires an app's own Back handling on key UP, for example.
    private val quickJumpKeysDown = mutableSetOf<Int>()

    // Set when a d-pad DOWN press scrolled the focused element instead of moving focus (see
    // tryScrollWithinFocused): the matching key UP is swallowed too, so the app never sees half
    // a press. Main thread only.
    private var scrollKeyUpToSwallow: Int? = null

    // Keys whose DOWN a gesture consumed, so the app never saw it: a d-pad key pressed while a
    // gesture was running (see KeyScreen.isGestureActive), a gesture key whose start failed, a swipe
    // modifier chord that started nothing. Each one's UP is swallowed too, even if the gesture has
    // finished by then; an UP not in here belongs to a DOWN the app got and passes through.
    // Main thread only.
    private val gestureKeyUpsToSwallow = mutableSetOf<Int>()

    // Letters give up to 26 hints per page (A-Z) instead of 10 (0-9) - handy on QWERTY hardware
    // keyboards where every hint is a single direct keypress with no modifier chord needed.
    // Fewer when some of those keys are remapped to the d-pad.
    private val quickJumpPageSize: Int
        get() = quickJumpAlphabet.size

    /** Returns true if the event was consumed, false if it should go on to the app. */
    fun onKeyEvent(event: KeyInput): Boolean {
        trackClickModifier(event)
        trackClearModifier(event)
        trackSwipeModifier(event)

        if (endHeldGesture(event)) return true
        // Before the gates below: the app never got this shortcut's DOWN, so it must not get the UP.
        if (endShortcutPress(event)) return true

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

        if (handleTouchLockKey(event)) return true
        if (handleSwipeModeKey(event)) return true

        return handleKeyEvent(event)
    }

    /** A window appeared, disappeared or moved - including the on-screen keyboard. */
    fun onWindowsChanged() {
        if (settings.appEnabled) syncInputModeWithIme()
        if (touchLockEngaged) refreshTouchLockForApp()
        // The shade closed by other means (swipe, Back): the next press starts the cycle over.
        if (shadeStep != null && !screen.isShadeOpen()) shadeStep = null
    }

    fun onWindowStateChanged() {
        if (touchLockEngaged) refreshTouchLockForApp()
    }

    fun onAppDisabled() {
        exitQuickJump()
        isInputModeActive = false
        inputModeFromIme = false
        inputModeBanner.hide()
        cancelTouchLock()
        cancelSwipeModePress()
        // The key's UP is still consumed (heldGestureKey, gestureKeyUpsToSwallow stay): the app never got its DOWN.
        cancelGestures()
    }

    /**
     * Hint keys must not outlive the screen: the next thing typed may be a lockscreen password.
     * A running gesture is cancelled too, so it can't carry on over the lockscreen.
     */
    fun onScreenOff() {
        cancelGestures()
        if (quickJumpTargets == null) return
        Log.d("BetterKeyNav", "Quick Jump closed: screen off")
        exitQuickJump()
    }

    /** A rebind invalidates any held/consumed state tracked for the old key. */
    fun onClickModifierRebound() {
        clickModifierHeld = false
        clickModifierDownConsumed = false
    }

    /** A rebind invalidates any held state tracked for the old key. */
    fun onClearModifierRebound() {
        clearModifierHeld = false
    }

    /** Never leave the screen locked with no key that can unlock it. */
    fun onTouchLockKeyRebound() = cancelTouchLock()

    /** A rebind invalidates a press of the old key that's still withheld. */
    fun onSwipeModeKeyRebound() = cancelSwipeModePress()

    fun onSwipeModifierRebound() {
        swipeModifierHeld = false
    }

    fun onTouchLockFilterChanged() = syncTouchBlocking()

    /** Takes down everything the pipeline put on screen. */
    fun destroy() {
        exitQuickJump()
        inputModeBanner.hide()
        longPressTimer.cancel(touchLockLongPressRunnable)
        longPressTimer.cancel(swipeModeLongPressRunnable)
        cancelGestures()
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
            inputModeBanner.hide()
        } else if (!isInputModeActive && imeVisible && !wasImeVisible) {
            Log.d("BetterKeyNav", "Input mode entered (keyboard opened)")
            isInputModeActive = true
            inputModeFromIme = true
            inputModeBanner.show()
        }
        wasImeVisible = imeVisible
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
        val held = modifierHeldAfter(activeClickModifier(), event, clickModifierHeld)
        if (held == clickModifierHeld) return
        clickModifierHeld = held
        if (quickJumpTargets != null) hintOverlay.updateStatus(quickJumpStatus())
    }

    /**
     * Whether a held modifier is still held once [event] has happened. A meta modifier is also
     * resynced from every other key's meta state; any other key is only known from its own events.
     */
    private fun modifierHeldAfter(modifier: Int?, event: KeyInput, wasHeld: Boolean): Boolean = when {
        modifier == null -> false
        event.keyCode == modifier -> when (event.action) {
            KeyEvent.ACTION_DOWN -> true
            KeyEvent.ACTION_UP -> false
            else -> wasHeld
        }
        ClickModifier.metaMaskFor(modifier) != 0 ->
            (event.metaState and ClickModifier.metaMaskFor(modifier)) != 0
        else -> wasHeld
    }

    /**
     * The clear modifier, or null when unbound. Ignored if it's the hide key, or shares its
     * meta state (Shift left and right): pressing the hide key would then hold the modifier.
     */
    private fun activeClearModifier(): Int? {
        val clear = settings.clearModifierKeyCode ?: return null
        val hide = settings.dismissHeadsUpKeyCode
        if (clear == hide) return null
        val mask = ClickModifier.metaMaskFor(clear)
        return clear.takeUnless { mask != 0 && mask == ClickModifier.metaMaskFor(hide) }
    }

    private fun trackClearModifier(event: KeyInput) {
        clearModifierHeld = modifierHeldAfter(activeClearModifier(), event, clearModifierHeld)
    }

    /** Keeps [swipeModifierHeld] in sync, the way [trackClickModifier] does for the click modifier. */
    private fun trackSwipeModifier(event: KeyInput) {
        swipeModifierHeld = modifierHeldAfter(settings.swipeModifierKeyCode, event, swipeModifierHeld)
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
     * Releasing a held gesture key always ends its gesture, whatever changed while it was held.
     * Also consumes the UP of a key whose DOWN was consumed (see [gestureKeyUpsToSwallow]).
     * Returns true if [event] was one of those.
     */
    private fun endHeldGesture(event: KeyInput): Boolean {
        // A new press of the key means any UP still awaited for it was lost: forget it, or it
        // would swallow the UP of a press the app gets (e.g. typing that letter).
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) gestureKeyUpsToSwallow -= event.keyCode
        if (event.action != KeyEvent.ACTION_UP) return false
        // A Quick gesture doesn't wait for its key: the UP, if it comes, is just consumed.
        if (event.keyCode != heldGestureKey) return gestureKeyUpsToSwallow.remove(event.keyCode)
        heldGestureKey = null
        retryableGesture?.released = true
        val waiting = pendingGesture
        if (waiting != null) waiting.released = true else screen.endGesture()
        return true
    }

    /**
     * A shortcut key's DOWN clears any UP still awaited for it (that UP was lost); the UP of a
     * consumed shortcut DOWN is swallowed. Returns true if [event] was that UP.
     */
    private fun endShortcutPress(event: KeyInput): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) shortcutKeysDown -= event.keyCode
        return event.action == KeyEvent.ACTION_UP && shortcutKeysDown.remove(event.keyCode)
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
                replayShortPress(down, event, "Touch lock")
                return true
            }
        }
        return false
    }

    /**
     * Long-press detection for the Switch gesture mode binding, modeled on [handleTouchLockKey].
     * Skipped while Quick Jump is open (so the key can double as the click modifier in hint
     * mode), in Input Mode and in System UI text fields, and while the keyboard is up, where
     * gesture keys don't act either. Returns true if the event was consumed here.
     */
    private fun handleSwipeModeKey(event: KeyInput): Boolean {
        val modeKey = settings.swipeModeKeyCode ?: return false
        if (event.keyCode != modeKey) return false

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                // Only gate the start of a press, so an UP whose DOWN we withheld is still resolved.
                if (swipeModePendingDown == null && !swipeModeLongPressFired) {
                    if (quickJumpTargets != null || isInputModeActive ||
                        screen.isImeVisible() || isSystemUiTextFieldFocused()) return false
                    swipeModePendingDown = event.copy()
                    longPressTimer.schedule(swipeModeLongPressRunnable)
                }
                return true
            }
            KeyEvent.ACTION_UP -> {
                longPressTimer.cancel(swipeModeLongPressRunnable)
                if (swipeModeLongPressFired || swipeModeUpToSwallow) {
                    swipeModeLongPressFired = false
                    swipeModeUpToSwallow = false
                    return true
                }
                val down = swipeModePendingDown ?: return false
                swipeModePendingDown = null
                replayShortPress(down, event, "Swipe mode")
                return true
            }
        }
        return false
    }

    private fun cancelSwipeModePress() {
        longPressTimer.cancel(swipeModeLongPressRunnable)
        swipeModePendingDown = null
        swipeModeLongPressFired = false
        swipeModeUpToSwallow = false
    }

    /**
     * A short press of a long-press key (Touch Lock, Switch gesture mode) keeps the key's normal
     * meaning: run it through the regular pipeline (so it still triggers any other BetterKeyNav binding on the same key), and
     * if nothing there wants it, forward it to the foreground app via Shizuku. Without Shizuku
     * there's no way to un-swallow a key from an accessibility service, so the press is dropped.
     */
    private fun replayShortPress(down: KeyInput, up: KeyInput, binding: String) {
        val consumed = handleKeyEvent(down)
        // The replayed DOWN may have started a gesture (a gesture key that's also a long-press key).
        if (!endHeldGesture(up) && !endShortcutPress(up)) handleKeyEvent(up)
        if (consumed) return
        if (injector.sendKeyEvent(down.keyCode)) {
            if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "$binding key short press forwarded to app: ${down.keyCode}")
        } else {
            Log.d("BetterKeyNav", "$binding key short press dropped (Shizuku ${injector.state.value})")
        }
    }

    private fun setTouchLocked(locked: Boolean) {
        if (locked == touchLockEngaged) return
        touchLockEngaged = locked
        shizukuFallbackToastShown = false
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
        val shouldBlock = touchLockEngaged && isTouchLockAppliedTo(touchLockForegroundPackage)
        if (shouldBlock == touchBlockingActive) return
        touchBlockingActive = shouldBlock
        if (shouldBlock) touchBlockingViaInputFilter = touchBlocker.canUseInputFilter()
        // Blocking that starts mid-gesture (e.g. switching into a locked app) would capture and
        // cancel the gesture's own touches: hold it back like a pause until the gesture lifts.
        if (shouldBlock && !touchPausedForGesture && isGestureActive()) touchPausedForGesture = true
        // Lifted for a gesture: it's off already, and comes back (or not) when the gesture ends.
        if (!touchPausedForGesture) applyTouchBlocking(shouldBlock)
        Log.d(
            "BetterKeyNav",
            "Touch blocking ${if (shouldBlock) "on" else "off"} for $touchLockForegroundPackage " +
                "(${if (touchBlockingViaInputFilter) "input filter" else "overlay"}" +
                "${if (touchPausedForGesture) ", paused for a gesture" else ""})"
        )
    }

    private fun applyTouchBlocking(block: Boolean) {
        if (block) {
            if (touchBlockingViaInputFilter) touchBlocker.setInputFilter(true) else touchBlocker.showShield()
        } else {
            if (touchBlockingViaInputFilter) touchBlocker.setInputFilter(false) else touchBlocker.hideShield()
        }
    }

    /** Lifts the blocking so a gesture's touches get through, until [resumeTouchBlocking]. */
    private fun pauseTouchBlocking(): Boolean {
        if (!touchBlockingActive || touchPausedForGesture) return false
        touchPausedForGesture = true
        applyTouchBlocking(false)
        Log.d("BetterKeyNav", "Touch blocking paused for a gesture")
        return true
    }

    /**
     * Ends a pause once no gesture is running or queued. The lock's state now decides: if it was
     * switched off meanwhile it stays off, if it's on the blocking comes back.
     */
    private fun resumeTouchBlocking() {
        if (!touchPausedForGesture || isGestureActive()) return
        touchPausedForGesture = false
        if (touchBlockingActive) applyTouchBlocking(true)
        Log.d("BetterKeyNav", "Touch blocking resumed after a gesture")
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
        // The key holding a gesture belongs to it until released (endHeldGesture, in onKeyEvent):
        // repeats must neither reach the app nor be recorded by the D-pad gate below, whose
        // gestureKeyUpsToSwallow would then eat the key's next UP.
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == heldGestureKey) return true

        // A System UI text field wins over an open Quick Jump. Checked first, so that none of the
        // session's keys - the click modifier included - are taken from a password.
        closeQuickJumpOverSystemUiTextField()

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

            if (event.action == KeyEvent.ACTION_UP && gestureKeyUpsToSwallow.remove(event.keyCode)) {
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
                inputModeBanner.hide()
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
                    inputModeBanner.show()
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

            // A d-pad key would move focus mid-gesture and fight the focus restore that follows
            // it, so it does nothing until the gesture is over. Once it is, a pending restore
            // runs first so the move starts from the restored focus.
            // With the swipe modifier held, a D-pad key swipes that way instead of moving focus.
            // Before the gate below, which would otherwise swallow it while a swipe is running.
            if (!imeVisible && handleSwipeModifierKey(event, rootNode)) {
                rootNode.recycle()
                return true
            }

            val isDpadKey = event.keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                (settings.dpadModeEnabled && dpadKeyEventFor(event.keyCode) != null)
            if (isDpadKey) {
                // Only DOWNs: an UP whose DOWN reached the app (before the gesture started) must
                // reach it too, and one whose DOWN was consumed here was swallowed above.
                if (isGestureActive() && event.action == KeyEvent.ACTION_DOWN) {
                    if (event.repeatCount == 0) {
                        gestureKeyUpsToSwallow += event.keyCode
                        if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "D-pad key ${event.keyCode} ignored: gesture in progress")
                    }
                    rootNode.recycle()
                    return true
                }
                if (event.action == KeyEvent.ACTION_DOWN) screen.settleGesture()
            }

            // Gesture bindings: Quick Jump is modal and returned earlier, Input Mode and System UI
            // text fields above. Nothing is dispatched while the on-screen keyboard is up (so real
            // typing isn't hijacked); the key then falls through to the rest of the pipeline.
            // Touch lock doesn't stop them: see routeGesture.
            if (!imeVisible && handleGestureKey(event, rootNode)) {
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

                // The shade cycle (notifications, quick settings) works everywhere, including
                // from inside System UI itself (e.g. notifications -> quick settings).
                if (event.keyCode == settings.openNotificationsKeyCode) {
                    cycleShade()
                    shortcutKeysDown += event.keyCode
                    rootNode.recycle()
                    return true
                }

                // Hide the heads-up popup (or, with the clear modifier held, clear its
                // notification). With no heads-up showing the key goes on to the app.
                val dismissKey = settings.dismissHeadsUpKeyCode
                if (dismissKey != null && event.keyCode == dismissKey) {
                    val headsUp = screen.headsUp()
                    if (headsUp != null) {
                        // A swipe now would cut across the held gesture, as a d-pad key would.
                        if (isGestureActive()) {
                            Log.d("BetterKeyNav", "Heads-up hide ignored: gesture in progress")
                            shortcutKeysDown += event.keyCode
                            rootNode.recycle()
                            return true
                        }
                        dismissHeadsUp(headsUp)
                        shortcutKeysDown += event.keyCode
                        rootNode.recycle()
                        return true
                    }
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

    /** The swipe keys only act under [SwipeTrigger.DEDICATED]; under MODIFIER they're unbound. */
    private fun swipeDirectionFor(keyCode: Int): SwipeDirection? {
        if (settings.swipeTrigger != SwipeTrigger.DEDICATED) return null
        return when (keyCode) {
            settings.swipeUpKeyCode -> SwipeDirection.UP
            settings.swipeDownKeyCode -> SwipeDirection.DOWN
            settings.swipeLeftKeyCode -> SwipeDirection.LEFT
            settings.swipeRightKeyCode -> SwipeDirection.RIGHT
            else -> null
        }
    }

    /** What pressing [keyCode] starts, or null if it isn't a gesture key. Pinch and rotate act under either trigger. */
    private fun gestureStarterFor(keyCode: Int): GestureStarter? {
        if (keyCode == settings.tapKeyCode) return { root, route, _ -> screen.startTap(root, route) }
        swipeDirectionFor(keyCode)?.let { direction ->
            return { root, route, mode -> screen.startSwipe(root, direction, mode, route) }
        }
        return when (keyCode) {
            settings.pinchOutKeyCode -> ({ root, route, mode -> screen.startPinch(root, PinchDirection.OUT, mode, route) })
            settings.pinchInKeyCode -> ({ root, route, mode -> screen.startPinch(root, PinchDirection.IN, mode, route) })
            settings.rotateCwKeyCode -> ({ root, route, mode -> screen.startRotate(root, RotateDirection.CW, mode, route) })
            settings.rotateCcwKeyCode -> ({ root, route, mode -> screen.startRotate(root, RotateDirection.CCW, mode, route) })
            else -> null
        }
    }

    /**
     * Starts the gesture [keyCode] asks for with [start], handing it the route that gets it past
     * Touch lock and the swipe mode to use. Under [GestureRoute.PAUSE_LOCK] the blocking is lifted
     * first and comes back when no gesture is left (see [resumeTouchBlocking]), at once if this one
     * didn't start. When that lifts it, the gesture starts [PAUSE_SETTLE_MS] later (see
     * [PendingGesture]), so it isn't known until then whether it starts. That route runs the
     * gesture in its Quick form, released right away: the key's UP can be lost while the pause
     * rebuilds the input filter, so nothing waits for it. Otherwise the key holds the gesture
     * until its UP ([heldGestureKey]). Either way the key's UP is consumed, as its DOWN was.
     */
    private fun startGesture(keyCode: Int, rootNode: ScreenNode, start: GestureStarter) {
        val route = GestureRoute.decide(
            locked = touchBlockingActive,
            setting = settings.lockedGestureRoute,
            injectorReady = injector.state.value == ShizukuState.READY
        )
        val started = startGesture(rootNode, route, start)
        if (started && route != GestureRoute.PAUSE_LOCK) heldGestureKey = keyCode else gestureKeyUpsToSwallow += keyCode
    }

    private fun startGesture(rootNode: ScreenNode, route: GestureRoute, start: GestureStarter): Boolean {
        // One gesture at a time, and the one waiting hasn't started yet to say it's busy.
        if (pendingGesture != null) return false
        retryableGesture = null
        val quick = route == GestureRoute.PAUSE_LOCK
        var paused = false
        if (route == GestureRoute.PAUSE_LOCK) {
            if (settings.lockedGestureRoute == LockedGestureRoute.SHIZUKU && !shizukuFallbackToastShown) {
                shizukuFallbackToastShown = true
                Log.d("BetterKeyNav", "Keep lock needs Shizuku. Gestures pause the lock for now")
                statusToast.show("Keep lock needs Shizuku. Gestures pause the lock for now")
            }
            paused = pauseTouchBlocking()
        }
        if (paused) {
            // Started once the pause has settled; whether it starts isn't known until then.
            pendingGesture = PendingGesture(start, released = true)
            delayTimer.postDelayed(startPendingGesture, PAUSE_SETTLE_MS)
            return true
        }
        val started = start(rootNode, route, if (quick) SwipeMode.QUICK else settings.swipeMode)
        if (started && quick) screen.endGesture()
        if (!started && !isGestureActive()) resumeTouchBlocking()
        return started
    }

    /** The pause has settled: starts the waiting gesture, released if its key already came up. */
    private fun startPendingGestureNow() {
        val gesture = pendingGesture ?: return
        pendingGesture = null
        val root = screen.activeRoot()
        val started = root != null && gesture.start(root, GestureRoute.PAUSE_LOCK, SwipeMode.QUICK)
        root?.recycle()
        if (!started) {
            resumeTouchBlocking()
            return
        }
        gesture.startedMs = delayTimer.uptimeMs()
        if (!gesture.retried) retryableGesture = gesture
        if (gesture.released) screen.endGesture()
    }

    /**
     * The system cancelled a gesture. If it started right after a pause, the pause probably
     * hadn't taken effect: try it once more, after another wait.
     */
    private fun onGestureCancelled() {
        val gesture = retryableGesture ?: return
        retryableGesture = null
        if (!touchPausedForGesture || delayTimer.uptimeMs() - gesture.startedMs > RETRY_WINDOW_MS) return
        Log.d("BetterKeyNav", "Gesture retried after the lock paused late")
        gesture.retried = true
        pendingGesture = gesture
        delayTimer.postDelayed(startPendingGesture, PAUSE_SETTLE_MS)
    }

    /**
     * Gesture bindings. A gesture key's first DOWN starts its gesture on the focused element: the
     * tap key presses and holds a finger, a swipe, pinch or rotate key moves them, and in
     * [SwipeMode.HOLD] keeps moving while the key is held (the swipe mode key is a long press, see
     * [handleSwipeModeKey]). The UP (see [onKeyEvent]) ends it. The DOWN, its repeats and the UP
     * are all consumed, but only when the DOWN was: a key pressed while this didn't apply (the
     * keyboard) passes its UP and repeats to the app. Returns true if [event] was consumed.
     */
    private fun handleGestureKey(event: KeyInput, rootNode: ScreenNode): Boolean {
        val start = gestureStarterFor(event.keyCode) ?: return false
        if (event.action != KeyEvent.ACTION_DOWN) return false
        if (event.repeatCount > 0) return event.keyCode in gestureKeyUpsToSwallow
        startGesture(event.keyCode, rootNode, start)
        return true
    }

    /**
     * Under [SwipeTrigger.MODIFIER], the swipe modifier held plus a D-pad key - a real one, or a
     * key remapped to one - starts a swipe that way, like a swipe key, and the DOWN is consumed
     * even when no swipe starts
     * (the user is asking for a swipe, not a focus move). D-pad Select isn't a direction. An UP
     * is left to [endHeldGesture], or, when no swipe started, to [gestureKeyUpsToSwallow]. Returns
     * true if [event] was consumed.
     */
    private fun handleSwipeModifierKey(event: KeyInput, rootNode: ScreenNode): Boolean {
        if (settings.swipeTrigger != SwipeTrigger.MODIFIER) return false
        if (!swipeModifierHeld || event.action != KeyEvent.ACTION_DOWN) return false
        val remapped = if (settings.dpadModeEnabled) dpadKeyEventFor(event.keyCode) else null
        val direction = when (remapped ?: event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> SwipeDirection.UP
            KeyEvent.KEYCODE_DPAD_DOWN -> SwipeDirection.DOWN
            KeyEvent.KEYCODE_DPAD_LEFT -> SwipeDirection.LEFT
            KeyEvent.KEYCODE_DPAD_RIGHT -> SwipeDirection.RIGHT
            else -> return false
        }
        if (event.repeatCount == 0) {
            startGesture(event.keyCode, rootNode) { root, route, mode -> screen.startSwipe(root, direction, mode, route) }
        }
        return true
    }

    private fun dpadKeyEventFor(keyCode: Int): Int? = when (keyCode) {
        settings.dpadUpKeyCode -> KeyEvent.KEYCODE_DPAD_UP
        settings.dpadDownKeyCode -> KeyEvent.KEYCODE_DPAD_DOWN
        settings.dpadLeftKeyCode -> KeyEvent.KEYCODE_DPAD_LEFT
        settings.dpadRightKeyCode -> KeyEvent.KEYCODE_DPAD_RIGHT
        settings.dpadSelectKeyCode -> KeyEvent.KEYCODE_DPAD_CENTER
        else -> null
    }

    /**
     * Closed -> notifications -> quick settings -> closed. A shade that's open but wasn't opened
     * by this key (the user pulled it down) goes to quick settings, as if it showed notifications.
     */
    private fun cycleShade() {
        val open = screen.isShadeOpen()
        val step = shadeStep.takeIf { open }
        val (done, next) = when {
            !open -> screen.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) to ShadeStep.NOTIFICATIONS
            step == ShadeStep.QUICK_SETTINGS -> screen.closeShade() to null
            else -> screen.performGlobalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS) to ShadeStep.QUICK_SETTINGS
        }
        // A failed action keeps the step, so the next press retries it.
        if (done) shadeStep = next
        Log.d("BetterKeyNav", "Shade open=$open, action succeeded=$done, now $shadeStep")
    }

    private fun dismissHeadsUp(headsUp: ScreenNode) {
        if (clearModifierHeld && activeClearModifier() != null) {
            if (headsUp.dismiss()) return
            statusToast.show("Can't clear this notification")
        }
        val hidden = screen.hideHeadsUp(headsUp)
        Log.d("BetterKeyNav", "Heads-up hide swipe dispatched: $hidden")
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
        val alphabet = buildHintAlphabet(triggerEvent)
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
        if (targets.isEmpty()) return

        quickJumpAlphabet = alphabet
        quickJumpTargets = targets
        quickJumpPageIndex = 0
        quickJumpKeysDown += triggerEvent.keyCode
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
        quickJumpTargets?.forEach { it.node.recycle() }
        quickJumpTargets = null
        quickJumpPageIndex = 0
        hintOverlay.hide()
    }

    private fun quickJumpPageCount(): Int {
        val total = quickJumpTargets?.size ?: 0
        return if (total == 0) 0 else (total + quickJumpPageSize - 1) / quickJumpPageSize
    }

    private fun quickJumpHintLabel(index: Int): String = quickJumpAlphabet[index].toString()

    private fun quickJumpStatus() = QuickJumpOverlay.Status(
        clickMode = clickModifierHeld,
        modifierName = activeClickModifier()?.let { keyboard.keyName(it) },
        page = quickJumpPageIndex + 1,
        pageCount = quickJumpPageCount(),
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
        if (event.action != KeyEvent.ACTION_DOWN) return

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
            jumpToQuickJumpHint(hintIndex)
            return
        }

        // The toggle key cancels the active session.
        if (event.keyCode == settings.quickJumpKeyCode) {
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

    private fun jumpToQuickJumpHint(hintIndex: Int) {
        val targets = quickJumpTargets ?: return
        val index = quickJumpPageIndex * quickJumpPageSize + hintIndex
        val target = targets.getOrNull(index)
        // Decided at the moment of the pick, so pressing/releasing the modifier mid-session works.
        val action = if (clickModifierHeld) HintAction.CLICK else HintAction.FOCUS
        // System UI targets are logged without hint index or node details - on the bouncer
        // either would reveal which PIN key was pressed.
        if (target?.node?.packageName == SYSTEM_UI_PACKAGE) {
            Log.d("BetterKeyNav", "Quick Jump acted on a System UI target")
        } else if (BuildConfig.DEBUG) {
            Log.d("BetterKeyNav", "Quick Jump $action hint $hintIndex on page $quickJumpPageIndex -> $target")
        }
        when (action) {
            HintAction.FOCUS -> target?.node?.let(::focusHintTarget)
            HintAction.CLICK -> target?.node?.click()
        }

        // Clicking an input element starts editing it, so go straight to Input Mode (state 2)
        // and show the banner - matching what happens when the user presses Enter on a focused
        // field. Merely focusing one leaves it in state 1, mappings still active.
        if (action == HintAction.CLICK && target?.node?.isEditable == true) {
            Log.d("BetterKeyNav", "Input mode entered via click modifier")
            target.node.focus()
            isInputModeActive = true
            inputModeFromIme = false
            inputModeBanner.show()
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
