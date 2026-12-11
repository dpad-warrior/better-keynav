package com.dpadwarrior.betterkeynav.accessibility

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.os.Build
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.dpadwarrior.betterkeynav.BetterKeyNav
import com.dpadwarrior.betterkeynav.BuildConfig
import com.dpadwarrior.betterkeynav.accessibility.appconfigs.AppAccessibilityConfig
import com.dpadwarrior.betterkeynav.accessibility.appconfigs.AppConfigLoader
import com.dpadwarrior.betterkeynav.accessibility.hints.AccessibilityNodeHintSource
import com.dpadwarrior.betterkeynav.accessibility.hints.ClickModifier
import com.dpadwarrior.betterkeynav.accessibility.hints.HintAlphabet
import com.dpadwarrior.betterkeynav.accessibility.hints.HintTarget
import com.dpadwarrior.betterkeynav.accessibility.hints.HintTargetCollector
import com.dpadwarrior.betterkeynav.accessibility.hints.HintWindow
import com.dpadwarrior.betterkeynav.accessibility.hints.toHintBounds
import com.dpadwarrior.betterkeynav.accessibility.hints.toRect
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollNode
import com.dpadwarrior.betterkeynav.accessibility.scroll.TallFocusScroll
import com.dpadwarrior.betterkeynav.accessibility.scroll.TallFocusScrollDecision
import com.dpadwarrior.betterkeynav.accessibility.scroll.VerticalDirection
import com.dpadwarrior.betterkeynav.accessibility.scroll.accessibilityActionId
import com.dpadwarrior.betterkeynav.accessibility.scroll.toScrollNode
import com.dpadwarrior.betterkeynav.shizuku.ShizukuKeyInjector
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

@SuppressLint("AccessibilityPolicy")
class BetterKeyNavAccessibilityService : AccessibilityService() {

    companion object {
        // Set to true while a key binding dialog is open so all keys pass through to the UI.
        @Volatile var isCapturingKey = false

        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        private const val WEB_VIEW_CLASS = "android.webkit.WebView"

        // How close (dp) the focused element's visible edge must be to its scroll container's
        // edge to count as cut off by it.
        private const val TALL_FOCUS_EDGE_TOLERANCE_DP = 4

        // Guards the ancestor walk against a malformed (cyclic) node tree.
        private const val MAX_ANCESTOR_DEPTH = 100
    }

    private var lastFocusedViewInfo: String? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val appEnabled = AtomicBoolean(true)
    private val focusHighlightEnabled = AtomicBoolean(false)
    private val focusHighlightAppFilterMode = AtomicReference(AppFilterMode.ALL_EXCEPT_SELECTED)
    private val focusHighlightAppList = AtomicReference<Set<String>>(emptySet())
    private val dpadModeEnabled = AtomicBoolean(true)
    private val scrollTallFocusEnabled = AtomicBoolean(true)
    private val jumpToFirstKeyCode = AtomicReference<Int?>(null)
    private val jumpToLastKeyCode = AtomicReference<Int?>(null)
    private val quickJumpKeyCode = AtomicReference<Int?>(null)
    private val clickModifierKeyCode = AtomicReference<Int?>(null)
    private val touchLockKeyCode = AtomicReference<Int?>(null)
    private val touchLockAppFilterMode = AtomicReference(AppFilterMode.ALL_EXCEPT_SELECTED)
    private val touchLockAppList = AtomicReference<Set<String>>(emptySet())
    private val dpadUpKeyCode = AtomicReference<Int?>(null)
    private val dpadDownKeyCode = AtomicReference<Int?>(null)
    private val dpadLeftKeyCode = AtomicReference<Int?>(null)
    private val dpadRightKeyCode = AtomicReference<Int?>(null)
    private val dpadSelectKeyCode = AtomicReference<Int?>(null)
    private val openNotificationsKeyCode = AtomicReference<Int?>(null)
    private val openQuickSettingsKeyCode = AtomicReference<Int?>(null)

    // A focused input element has two states:
    //   1. Focused but not yet editing - button mappings stay active, keystrokes are not typed
    //      into the field. This is the default when focus lands on the field.
    //   2. Input Mode - entered by pressing D-pad Select/Enter on the field, clicking it via
    //      Quick Jump's click modifier, or automatically when the on-screen keyboard opens over
    //      it. All interception is suspended so keystrokes type normally, and the InputModeOverlay
    //      banner is shown. Exited by pressing Back, when focus leaves the field, or when the
    //      keyboard closes (for a keyboard-started session).
    // Touched from onKeyEvent and onAccessibilityEvent, both on the service's main thread, so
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

    private val appConfigs = AppConfigLoader.configs
    private val focusHighlightOverlay by lazy { FocusHighlightOverlay(this) }
    private val inputModeOverlay by lazy { InputModeOverlay(this) }
    private val quickJumpOverlay by lazy { QuickJumpOverlay(this) }
    private val touchLockOverlay by lazy { TouchLockOverlay(this) }

    // Toast-style status pill for Touch Lock on/off (see StatusToastOverlay for why not a real
    // Toast). Blocked touches deliberately show nothing - a pill on every tap is just noise.
    private val statusToastOverlay by lazy { StatusToastOverlay(this) }
    private val mainHandler = Handler(Looper.getMainLooper())

    // Touch Lock long-press detection. The accessibility key filter only ever sees the physical
    // DOWN and UP - key repeats are synthesized later by InputDispatcher, after the filter - so
    // "held long enough" has to be a timer started on DOWN rather than a repeatCount check.
    // The DOWN is withheld until we know which gesture it is: if the timer fires first it was a
    // long press (toggle the lock, swallow the UP); if the UP arrives first it was a short press,
    // replayed through the normal pipeline so the key keeps its usual behavior.
    // Only touched on the main thread (onKeyEvent + mainHandler), so no synchronization needed.
    private var touchLockPendingDown: KeyEvent? = null
    private var touchLockLongPressFired = false
    private val touchLockLongPressRunnable = Runnable {
        touchLockPendingDown = null
        touchLockLongPressFired = true
        setTouchLocked(!touchLockEngaged)
    }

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
    private val shizukuKeyInjector: ShizukuKeyInjector
        get() = (application as BetterKeyNav).shizukuKeyInjector

    // Non-null while Quick Jump mode is active. Only touched from onKeyEvent/onAccessibilityEvent,
    // which the platform always calls on the service's main thread, so no synchronization needed.
    // Holds every hint target across all pages; a hint press acts within the current page.
    private var quickJumpTargets: List<HintTarget<AccessibilityNodeInfo>>? = null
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

    // Set whenever a key DOWN ends the Quick Jump session (back/toggle cancel, or a hint jump -
    // all of which null out quickJumpTargets). The matching key UP must be swallowed too: the
    // "quickJumpTargets != null" guard below only matches while the session is still active, but
    // PhoneWindow fires an app's own Back handling on key UP, not DOWN, so without this the UP
    // half of the same physical press falls through to super.onKeyEvent() and reaches the
    // foreground app - e.g. actually navigating it back, right after we've already cancelled the
    // hint overlay for that same press.
    private var quickJumpKeyUpToSwallow: Int? = null
    private val quickJumpHintStyle = AtomicReference(QuickJumpHintStyle.NUMBERS)

    // Set when a d-pad DOWN press scrolled the focused element instead of moving focus (see
    // tryScrollWithinFocused): the matching key UP is swallowed too, so the app never sees half
    // a press. Main thread only.
    private var scrollKeyUpToSwallow: Int? = null

    // Letters give up to 26 hints per page (A-Z) instead of 10 (0-9) - handy on QWERTY hardware
    // keyboards where every hint is a single direct keypress with no modifier chord needed.
    // Fewer when some of those keys are remapped to the d-pad.
    private val quickJumpPageSize: Int
        get() = quickJumpAlphabet.size

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        when (event?.eventType) {
            AccessibilityEvent.TYPE_VIEW_FOCUSED -> {
                event.source?.let { source ->
                    // Never log System UI node details: on the bouncer they name PIN keys.
                    val currentFocusedViewInfo = if (source.packageName == SYSTEM_UI_PACKAGE) {
                        "App: $SYSTEM_UI_PACKAGE"
                    } else {
                        "App: ${source.packageName}, " +
                            "View: ${source.className}, " +
                            "Content-Description: ${source.contentDescription}, " +
                            "ID: ${source.viewIdResourceName}"
                    }

                    // Per-event node details stay out of release logcat.
                    if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Current focused view: $currentFocusedViewInfo")

                    lastFocusedViewInfo = currentFocusedViewInfo
                    updateFocusHighlight(source)
                    source.recycle()
                }
            }
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                event.source?.let { source ->
                    // Never log System UI node details: on the bouncer they name PIN keys.
                    // Release builds don't log clicked-view details at all.
                    if (BuildConfig.DEBUG && source.packageName != SYSTEM_UI_PACKAGE) {
                        val clickedViewInfo = "App: ${source.packageName}, " +
                                "View: ${source.className}, " +
                                "Content-Description: ${source.contentDescription}, " +
                                "ID: ${source.viewIdResourceName}"
                        Log.d("BetterKeyNav", "Clicked view: $clickedViewInfo")
                    }
                    source.recycle()
                }
            }
            // Bringing the newly-focused item into view can scroll after the FOCUSED event
            // already fired, leaving the overlay's cached bounds stale mid-scroll. Resync it
            // to wherever the focused node actually is now.
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                refreshFocusHighlight()
            }
            // The on-screen keyboard opening/closing is a window change, not a key or focus
            // event - handle it here so Input Mode's banner appears the moment a screen that
            // auto-focuses its text field pops the keyboard, without waiting for a keystroke.
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                if (appEnabled.get()) syncInputModeWithIme()
                if (touchLockEngaged) refreshTouchLockForApp()
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (touchLockEngaged) refreshTouchLockForApp()
            }
        }
    }

    /**
     * Enters/exits the keyboard-driven Input Mode session based on whether the IME window is
     * currently shown. Called from both [onAccessibilityEvent] (window changes) and
     * [onKeyEvent]; both run on the service's main thread so the shared state is safe. Entry is
     * edge-triggered off [wasImeVisible] because [isImeVisible] lags the real IME state after a
     * close. Only sessions started by the keyboard ([inputModeFromIme]) are ended here - an
     * Enter/click session ends when focus leaves the field, handled in [onKeyEvent].
     */
    private fun syncInputModeWithIme(imeVisible: Boolean = isImeVisible()) {
        if (isInputModeActive && inputModeFromIme && !imeVisible) {
            Log.d("BetterKeyNav", "Input mode exited (keyboard closed)")
            isInputModeActive = false
            inputModeFromIme = false
            inputModeOverlay.hide()
        } else if (!isInputModeActive && imeVisible && !wasImeVisible) {
            Log.d("BetterKeyNav", "Input mode entered (keyboard opened)")
            isInputModeActive = true
            inputModeFromIme = true
            inputModeOverlay.show()
        }
        wasImeVisible = imeVisible
    }

    private fun refreshFocusHighlight() {
        rootInActiveWindow?.let { rootNode ->
            rootNode.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let { focusedNode ->
                updateFocusHighlight(focusedNode)
                focusedNode.recycle()
            }
            rootNode.recycle()
        }
    }

    private fun updateFocusHighlight(source: AccessibilityNodeInfo) {
        if (!appEnabled.get() || !focusHighlightEnabled.get() || !isFocusHighlightAllowedFor(source.packageName)) {
            focusHighlightOverlay.hide()
            return
        }
        val bounds = Rect()
        source.getBoundsInScreen(bounds)
        focusHighlightOverlay.show(bounds)
    }

    private fun isFocusHighlightAllowedFor(packageName: CharSequence?): Boolean {
        val inList = packageName?.toString() in focusHighlightAppList.get()
        return when (focusHighlightAppFilterMode.get()) {
            AppFilterMode.ALL_EXCEPT_SELECTED -> !inList
            AppFilterMode.ONLY_SELECTED -> inList
        }
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event == null) return super.onKeyEvent(event)

        trackClickModifier(event)

        // Pass all keys through when the app is disabled.
        if (!appEnabled.get()) {
            Log.d("BetterKeyNav", "App is disabled. Skipping")
            return super.onKeyEvent(event)
        }

        // Pass all keys through while the user is configuring a binding in the UI.
        if (isCapturingKey) {
            Log.d("BetterKeyNav", "isCapturingKey returns ${isCapturingKey}. Skipping interception")
            return super.onKeyEvent(event)
        }

        if (handleTouchLockKey(event)) return true

        return handleKeyEvent(event)
    }

    /**
     * The click modifier, or null when unbound. Ignored if it's the same key as the Quick Jump
     * toggle, which can't double as a held modifier.
     */
    private fun activeClickModifier(): Int? =
        clickModifierKeyCode.get()?.takeIf { it != quickJumpKeyCode.get() }

    /**
     * Keeps [clickModifierHeld] in sync and, during a hint session, refreshes the overlay's mode
     * indicator the moment it changes. Only observes - consuming the event is up to
     * [handleKeyEvent]. For a meta modifier (Shift, Alt, ...) every other key's meta state is
     * also used to resync, so a missed UP (e.g. released while a binding dialog was capturing
     * keys) can't leave click mode stuck on.
     */
    private fun trackClickModifier(event: KeyEvent) {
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
        if (quickJumpTargets != null) quickJumpOverlay.updateStatus(quickJumpStatus())
    }

    /**
     * Whether a System UI text field (lockscreen password, notification inline reply) has input
     * focus. Keys typed there must never be intercepted - see [handleKeyEvent].
     */
    private fun isSystemUiTextFieldFocused(root: AccessibilityNodeInfo? = null): Boolean {
        val rootNode = root ?: rootInActiveWindow ?: return false
        try {
            if (rootNode.packageName != SYSTEM_UI_PACKAGE) return false
            val focused = rootNode.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
            return focused.isEditable.also { focused.recycle() }
        } finally {
            if (root == null) rootNode.recycle()
        }
    }

    /**
     * Long-press detection for the Touch Lock binding - see [touchLockPendingDown]. Returns true
     * if the event was consumed here (including a short press that was replayed).
     */
    private fun handleTouchLockKey(event: KeyEvent): Boolean {
        val lockKey = touchLockKeyCode.get() ?: return false
        if (event.keyCode != lockKey) return false

        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                // Leave typing alone: in Input Mode a held key should repeat its character,
                // not toggle the lock. Only gate the start of a press, so an UP whose DOWN we
                // already withheld is still resolved below.
                if (touchLockPendingDown == null && !touchLockLongPressFired) {
                    if (isInputModeActive || isSystemUiTextFieldFocused()) return false
                    touchLockPendingDown = KeyEvent(event)
                    mainHandler.postDelayed(
                        touchLockLongPressRunnable,
                        ViewConfiguration.getLongPressTimeout().toLong()
                    )
                }
                return true
            }
            KeyEvent.ACTION_UP -> {
                mainHandler.removeCallbacks(touchLockLongPressRunnable)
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

    /**
     * A short press of the Touch Lock key keeps the key's normal meaning: run it through the
     * regular pipeline (so it still triggers any other BetterKeyNav binding on the same key), and
     * if nothing there wants it, forward it to the foreground app via Shizuku. Without Shizuku
     * there's no way to un-swallow a key from an accessibility service, so the press is dropped.
     */
    private fun replayShortPress(down: KeyEvent, up: KeyEvent) {
        val consumed = handleKeyEvent(down)
        handleKeyEvent(up)
        if (consumed) return
        if (shizukuKeyInjector.sendKeyEvent(down.keyCode)) {
            if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Touch lock key short press forwarded to app: ${down.keyCode}")
        } else {
            Log.d("BetterKeyNav", "Touch lock key short press dropped (Shizuku ${shizukuKeyInjector.state.value})")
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
        touchLockKeyCode.get()?.let { KeyEvent.keyCodeToString(it).removePrefix("KEYCODE_") }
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
        val root = rootInActiveWindow ?: return touchLockForegroundPackage
        val packageName = root.packageName?.toString()
        root.recycle()
        if (packageName == null || packageName == "com.android.systemui") return touchLockForegroundPackage
        return packageName
    }

    private fun syncTouchBlocking() {
        val shouldBlock = touchLockEngaged && isTouchLockAppliedTo(touchLockForegroundPackage)
        if (shouldBlock == touchBlockingActive) return
        touchBlockingActive = shouldBlock
        if (shouldBlock) {
            touchBlockingViaInputFilter = canBlockTouchViaInputFilter()
            if (touchBlockingViaInputFilter) setTouchscreenInterception(true) else touchLockOverlay.show()
        } else {
            if (touchBlockingViaInputFilter) setTouchscreenInterception(false) else touchLockOverlay.hide()
        }
        Log.d(
            "BetterKeyNav",
            "Touch blocking ${if (shouldBlock) "on" else "off"} for $touchLockForegroundPackage " +
                "(${if (touchBlockingViaInputFilter) "input filter" else "overlay"})"
        )
    }

    // The input filter only hands touchscreen events to services while touch exploration
    // (TalkBack) is off - with it on, the claim would silently not apply, so use the overlay.
    private fun canBlockTouchViaInputFilter(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        val accessibilityManager = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
        return !accessibilityManager.isTouchExplorationEnabled
    }

    private fun setTouchscreenInterception(enabled: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val info = serviceInfo ?: return
        info.motionEventSources = if (enabled) InputDevice.SOURCE_TOUCHSCREEN else 0
        serviceInfo = info
    }

    // Only called while touchscreen interception is on (API 34+): every touch is consumed here.
    override fun onMotionEvent(event: MotionEvent) {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            Log.d("BetterKeyNav", "Touch blocked by touch lock")
        }
    }

    private fun isTouchLockAppliedTo(packageName: String?): Boolean {
        val inList = packageName != null && packageName in touchLockAppList.get()
        return when (touchLockAppFilterMode.get()) {
            AppFilterMode.ALL_EXCEPT_SELECTED -> !inList
            AppFilterMode.ONLY_SELECTED -> inList
        }
    }

    private fun showTouchLockToast(message: String) {
        statusToastOverlay.show(message)
    }

    private fun cancelTouchLock() {
        mainHandler.removeCallbacks(touchLockLongPressRunnable)
        touchLockPendingDown = null
        touchLockLongPressFired = false
        if (touchLockEngaged) setTouchLocked(false)
    }

    /** The regular key pipeline. Returns true if the event was consumed. */
    private fun handleKeyEvent(event: KeyEvent): Boolean {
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
                    if (quickJumpTargets != null) return super.onKeyEvent(event)
                }
            }
        }

        rootInActiveWindow?.let { rootNode ->
            // Quick Jump is modal: once active it owns every subsequent key event (digits,
            // paging, cancel) until it jumps or is cancelled/toggled off again.
            if (quickJumpTargets != null) {
                handleQuickJumpKeyEvent(event)
                if (quickJumpTargets == null && event.action == KeyEvent.ACTION_DOWN) {
                    // This DOWN just ended the session (back/toggle cancel, or a hint jump) -
                    // swallow the matching UP too, see quickJumpKeyUpToSwallow's kdoc.
                    quickJumpKeyUpToSwallow = event.keyCode
                }
                rootNode.recycle()
                return true
            }

            if (event.action == KeyEvent.ACTION_UP && event.keyCode == quickJumpKeyUpToSwallow) {
                quickJumpKeyUpToSwallow = null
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
                return super.onKeyEvent(event)
            }

            // Input Mode, state 2 of a focused input element (state 1 is "focused, mappings
            // still active"). Suspends all interception so mapped keys type their literal
            // character normally. Entered when the user presses Enter / D-pad Select while an
            // editable field is focused (the deliberate "start editing" gesture), or clicks
            // one via Quick Jump's click modifier, or automatically when a real on-screen
            // keyboard opens over a focused editable field (e.g. a screen that auto-focuses its search box). Exited
            // by pressing Back (still passed through normally below, so the app's own Back
            // handling behaves as usual) or when focus otherwise leaves the field.
            val inputFocusedNode = rootNode.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            val isFocusedEditable = inputFocusedNode?.isEditable == true

            // Checked via the actual IME window, not "is the focused node editable" - the latter
            // is unreliable once the keyboard is up (findFocus can land on the IME's own tree,
            // and some toolkits expose the field as a virtual node), which is exactly when we
            // need this signal.
            val imeVisible = isImeVisible()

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
                inputModeOverlay.hide()
            }

            // Handled on both DOWN and UP: often the field isn't directly D-pad-focusable and
            // the user's Enter lands on a wrapper view whose click is what moves focus into the
            // real EditText - so by the time the field is editable, only the UP is left. The
            // isInputModeActive guard below makes sure a single press can't trigger twice.
            if (!isInputModeActive && isFocusedEditable &&
                (event.action == KeyEvent.ACTION_DOWN || event.action == KeyEvent.ACTION_UP)) {
                val selectKey = dpadSelectKeyCode.get()
                val isEnterPress = event.keyCode == selectKey ||
                    event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                    event.keyCode == KeyEvent.KEYCODE_ENTER ||
                    event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                if (isEnterPress) {
                    Log.d("BetterKeyNav", "Input mode entered")
                    isInputModeActive = true
                    inputModeFromIme = false
                    // Move real (editing) focus into the field and open the IME if there is one.
                    inputFocusedNode?.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                    inputFocusedNode?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    inputModeOverlay.show()
                    inputFocusedNode?.recycle()
                    rootNode.recycle()
                    return true
                }
            }

            inputFocusedNode?.recycle()

            if (isInputModeActive) {
                rootNode.recycle()
                return super.onKeyEvent(event)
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
            if (dpadModeEnabled.get()) {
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
                        if (!shizukuKeyInjector.sendKeyEvent(dpadKeyEvent)) {
                            Log.d("BetterKeyNav", "Remapped key dropped: Shizuku ${shizukuKeyInjector.state.value}")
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
                (!dpadModeEnabled.get() || dpadKeyEventFor(event.keyCode) == null) &&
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
                return super.onKeyEvent(event)
            }

            val appConfig = appConfigs[rootNode.packageName?.toString()]

            if (event.action == KeyEvent.ACTION_DOWN) {
                // Logging every key code would make release logcat a keylogger.
                if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Input event received. Key code: ${event.keyCode}")

                // System-wide actions (notifications, quick settings) - work everywhere,
                // including from inside System UI itself (e.g. notifications -> quick settings).
                val globalAction = globalActionFor(event.keyCode)
                if (globalAction != null) {
                    val performed = performGlobalAction(globalAction)
                    Log.d("BetterKeyNav", "Global action $globalAction performed: $performed")
                    rootNode.recycle()
                    return true
                }

                // Jump to first focusable element (per-app override, then generic tree-walk).
                // First/last are per-app navigation helpers; in System UI their keys pass
                // through untouched.
                val firstKey = jumpToFirstKeyCode.get()
                if (!isSystemUi && firstKey != null && event.keyCode == firstKey) {
                    val firstFocusableNode =
                        appConfig?.getElementOverride(AppAccessibilityConfig.ElementType.FIRST, rootNode)
                            ?: findFirstFocusable(rootNode)
                    if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "First focusable node found: $firstFocusableNode")
                    firstFocusableNode?.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                    rootNode.recycle()
                    return true
                }

                // Jump to last focusable element (per-app override, then generic tree-walk).
                val lastKey = jumpToLastKeyCode.get()
                if (!isSystemUi && lastKey != null && event.keyCode == lastKey) {
                    val lastFocusableNode =
                        appConfig?.getElementOverride(AppAccessibilityConfig.ElementType.LAST, rootNode)
                            ?: findLastFocusable(rootNode)
                    if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Last focusable node found: $lastFocusableNode")
                    lastFocusableNode?.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                    rootNode.recycle()
                    return true
                }

                // Toggle Quick Jump: labels every focusable/clickable element on screen so the
                // user can type its label to focus it - or click it, with the click modifier held.
                val quickJumpKey = quickJumpKeyCode.get()
                if (quickJumpKey != null && event.keyCode == quickJumpKey) {
                    // rootNode isn't recycled: it may itself be one of the held hint targets.
                    enterQuickJump(rootNode, event)
                    return true
                }
            }

            rootNode.recycle()
        }

        return super.onKeyEvent(event)
    }

    private fun dpadKeyEventFor(keyCode: Int): Int? = when (keyCode) {
        dpadUpKeyCode.get() -> KeyEvent.KEYCODE_DPAD_UP
        dpadDownKeyCode.get() -> KeyEvent.KEYCODE_DPAD_DOWN
        dpadLeftKeyCode.get() -> KeyEvent.KEYCODE_DPAD_LEFT
        dpadRightKeyCode.get() -> KeyEvent.KEYCODE_DPAD_RIGHT
        dpadSelectKeyCode.get() -> KeyEvent.KEYCODE_DPAD_CENTER
        else -> null
    }

    private fun globalActionFor(keyCode: Int): Int? = when {
        keyCode == openNotificationsKeyCode.get() -> GLOBAL_ACTION_NOTIFICATIONS
        keyCode == openQuickSettingsKeyCode.get() -> GLOBAL_ACTION_QUICK_SETTINGS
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
    private fun tryExitInputAtBoundary(rootNode: AccessibilityNodeInfo, dpadKeyEvent: Int): Boolean {
        val direction = when (dpadKeyEvent) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP -> ExitDirection.PREVIOUS
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN -> ExitDirection.NEXT
            else -> return false
        }

        val focusedNode = rootNode.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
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

            val focusables = mutableListOf<AccessibilityNodeInfo>()
            collectFocusables(rootNode, focusables)
            val index = focusables.indexOfFirst { it == focusedNode }
            val target = when (direction) {
                ExitDirection.PREVIOUS -> focusables.getOrNull(index - 1)
                ExitDirection.NEXT -> focusables.getOrNull(index + 1)
            }
            if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Exiting input field ($direction) to: $target")
            return target?.performAction(AccessibilityNodeInfo.ACTION_FOCUS) ?: false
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
    private fun tryScrollWithinFocused(rootNode: AccessibilityNodeInfo, dpadKeyEvent: Int): Boolean {
        if (!scrollTallFocusEnabled.get()) return false
        val direction = when (dpadKeyEvent) {
            KeyEvent.KEYCODE_DPAD_DOWN -> VerticalDirection.DOWN
            KeyEvent.KEYCODE_DPAD_UP -> VerticalDirection.UP
            else -> return false
        }

        val focused = rootNode.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        val ancestors = mutableListOf<AccessibilityNodeInfo>()
        try {
            if (focused.isEditable || focused.className == WEB_VIEW_CLASS) return false

            // Walks all the way up (not just to the first scrollable ancestor) since a WebView
            // anywhere above means web content.
            var container: AccessibilityNodeInfo? = null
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
            val tolerancePx = (TALL_FOCUS_EDGE_TOLERANCE_DP * resources.displayMetrics.density).toInt()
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
            val performed = target.performAction(action.accessibilityActionId())
            Log.d("BetterKeyNav", "Tall focus scroll $action performed: $performed")
            return performed
        } finally {
            focused.recycle()
            ancestors.forEach { it.recycle() }
        }
    }

    /**
     * Whether the on-screen keyboard is currently shown, checked via the actual IME window
     * rather than "is the focused node editable" - requires flagRetrieveInteractiveWindows in
     * the service config, without which [getWindows] always returns an empty list.
     */
    private fun isImeVisible(): Boolean {
        val windowList = windows
        val visible = windowList.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
        windowList.forEach { it.recycle() }
        return visible
    }

    private fun collectFocusables(node: AccessibilityNodeInfo, out: MutableList<AccessibilityNodeInfo>) {
        if (node.isFocusable) out.add(node)
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { collectFocusables(it, out) }
        }
    }

    private fun enterQuickJump(rootNode: AccessibilityNodeInfo, triggerEvent: KeyEvent) {
        val alphabet = buildHintAlphabet(triggerEvent)
        if (alphabet.isEmpty()) {
            statusToastOverlay.show("No hint keys left - they're all remapped to the D-pad")
            rootNode.recycle()
            return
        }

        // Clickable-but-not-focusable nodes (QS tiles, notification actions, PIN pad keys) are
        // always labeled, not only while the click modifier is held: the modifier can be pressed
        // or released at any moment, and relabeling then would move every hint just as the user
        // is about to type one. Focusing such a target falls back to the nearest focusable
        // ancestor - see focusHintTarget.
        val rowBucketPx = (32 * resources.displayMetrics.density).toInt().coerceAtLeast(1)
        val targets = HintTargetCollector(AccessibilityNodeHintSource, rowBucketPx)
            .collect(hintWindows(rootNode), includeClickable = true)
        if (targets.isEmpty()) return

        quickJumpAlphabet = alphabet
        quickJumpTargets = targets
        quickJumpPageIndex = 0
        showQuickJumpPage()
        Log.d("BetterKeyNav", "Quick Jump entered with ${targets.size} targets over ${quickJumpPageCount()} page(s)")
    }

    /**
     * Hint characters for a new session: the style's alphabet minus whatever the d-pad-remapped
     * keys (which page through hints) and a non-meta click modifier type on the keyboard that
     * triggered Quick Jump.
     */
    private fun buildHintAlphabet(triggerEvent: KeyEvent): List<Char> {
        val keyCharacterMap = try {
            KeyCharacterMap.load(triggerEvent.deviceId)
        } catch (e: KeyCharacterMap.UnavailableException) {
            KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD)
        }
        val excluded = remappedDpadKeyCodes() + listOfNotNull(activeClickModifier())
        return HintAlphabet.build(quickJumpHintStyle.get(), excluded) { keyCode ->
            keyCharacterMap.get(keyCode, 0).takeIf { it > 0 }?.toChar()
        }
    }

    /** Keys currently remapped to d-pad functions - none while d-pad remapping is switched off. */
    private fun remappedDpadKeyCodes(): List<Int> =
        if (!dpadModeEnabled.get()) emptyList()
        else listOfNotNull(
            dpadUpKeyCode.get(),
            dpadDownKeyCode.get(),
            dpadLeftKeyCode.get(),
            dpadRightKeyCode.get(),
            dpadSelectKeyCode.get(),
        )

    /**
     * The active window plus any System UI windows (heads-up notifications, status bar) on
     * screen alongside it, for [HintTargetCollector]. Needs flagRetrieveInteractiveWindows.
     */
    private fun hintWindows(activeRoot: AccessibilityNodeInfo): List<HintWindow<AccessibilityNodeInfo>> {
        val result = mutableListOf<HintWindow<AccessibilityNodeInfo>>()
        var activeFound = false
        val windowList = windows
        for (window in windowList) {
            val bounds = Rect().also(window::getBoundsInScreen).toHintBounds()
            if (window.id == activeRoot.windowId) {
                result += HintWindow(activeRoot, isActive = true, isSystemUi = false, window.layer, bounds)
                activeFound = true
            } else if (window.type == AccessibilityWindowInfo.TYPE_SYSTEM) {
                val root = window.root ?: continue
                if (root.packageName == SYSTEM_UI_PACKAGE) {
                    result += HintWindow(root, isActive = false, isSystemUi = true, window.layer, bounds)
                }
            }
        }
        windowList.forEach { it.recycle() }
        if (!activeFound) {
            val bounds = Rect().also(activeRoot::getBoundsInScreen).toHintBounds()
            result += HintWindow(activeRoot, isActive = true, isSystemUi = false, Int.MIN_VALUE, bounds)
        }
        Log.d("BetterKeyNav", "Hint windows: " + result.joinToString {
            "${it.root.packageName}(active=${it.isActive}, layer=${it.layer}, ${it.bounds})"
        })
        return result
    }

    private fun exitQuickJump() {
        quickJumpTargets?.forEach { it.node.recycle() }
        quickJumpTargets = null
        quickJumpPageIndex = 0
        quickJumpOverlay.hide()
    }

    private fun quickJumpPageCount(): Int {
        val total = quickJumpTargets?.size ?: 0
        return if (total == 0) 0 else (total + quickJumpPageSize - 1) / quickJumpPageSize
    }

    private fun quickJumpHintLabel(index: Int): String = quickJumpAlphabet[index].toString()

    private fun quickJumpStatus() = QuickJumpOverlay.Status(
        clickMode = clickModifierHeld,
        modifierName = activeClickModifier()?.let { KeyEvent.keyCodeToString(it).removePrefix("KEYCODE_") },
        page = quickJumpPageIndex + 1,
        pageCount = quickJumpPageCount(),
    )

    private fun showQuickJumpPage() {
        val targets = quickJumpTargets ?: return
        val pageSize = quickJumpPageSize
        val pageStart = quickJumpPageIndex * pageSize
        val pageTargets = targets.subList(pageStart, (pageStart + pageSize).coerceAtMost(targets.size))
        val labels = pageTargets.mapIndexed { index, target -> quickJumpHintLabel(index) to target.bounds.toRect() }
        quickJumpOverlay.show(labels, quickJumpStatus())
    }

    private fun handleQuickJumpKeyEvent(event: KeyEvent) {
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
        if (event.keyCode == quickJumpKeyCode.get()) {
            Log.d("BetterKeyNav", "Quick Jump cancelled via toggle key")
            exitQuickJump()
            return
        }

        // Page browsing accepts either a real hardware dpad press or the user's remapped
        // left/right binding, same as the rest of the app's dpad handling. Remapped keys' own
        // characters are left out of the hint alphabet, so they always reach this check.
        if (event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT || isRemappedDpadKey(event.keyCode, dpadRightKeyCode)) {
            if (quickJumpPageIndex < quickJumpPageCount() - 1) {
                quickJumpPageIndex++
                showQuickJumpPage()
            }
            return
        }
        if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || isRemappedDpadKey(event.keyCode, dpadLeftKeyCode)) {
            if (quickJumpPageIndex > 0) {
                quickJumpPageIndex--
                showQuickJumpPage()
            }
            return
        }

        if (BuildConfig.DEBUG) Log.d("BetterKeyNav", "Quick Jump: unhandled key code ${event.keyCode}")
    }

    private fun isRemappedDpadKey(keyCode: Int, binding: AtomicReference<Int?>): Boolean =
        dpadModeEnabled.get() && keyCode == binding.get()

    // Resolved via the key character map (not a raw keyCode range check): on hardware keyboards
    // with a modifier-chord number row (e.g. Alt+letter), the physical key is a letter - only the
    // character map, given the currently-held meta state, knows what it actually produces.
    // The click modifier's own meta bits are ignored first, so e.g. Shift+1 with a Shift modifier
    // still picks "1" (to click it). If that types no hint, the full meta state is tried too: with
    // an Alt modifier on an Alt-chord number row the digit only exists with Alt held - the hint
    // still works, it just always clicks.
    private fun resolveQuickJumpHintIndex(event: KeyEvent): Int? {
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
            HintAction.CLICK -> target?.node?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }

        // Clicking an input element starts editing it, so go straight to Input Mode (state 2)
        // and show the banner - matching what happens when the user presses Enter on a focused
        // field. Merely focusing one leaves it in state 1, mappings still active.
        if (action == HintAction.CLICK && target?.node?.isEditable == true) {
            Log.d("BetterKeyNav", "Input mode entered via click modifier")
            target.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            isInputModeActive = true
            inputModeFromIme = false
            inputModeOverlay.show()
        }
        exitQuickJump()
    }

    /**
     * Focuses a hint target. Targets that are clickable but not focusable (QS tiles,
     * notification actions, PIN pad keys) can't take input focus themselves, so focus goes to
     * the nearest focusable ancestor instead - the closest spot the d-pad can reach. With none,
     * a toast points the user at the click modifier, since clicking is all such a target supports.
     */
    private fun focusHintTarget(node: AccessibilityNodeInfo) {
        if (node.isFocusable) {
            node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            return
        }
        var ancestor = node.parent
        while (ancestor != null) {
            if (ancestor.isFocusable) {
                ancestor.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                ancestor.recycle()
                return
            }
            val next = ancestor.parent
            ancestor.recycle()
            ancestor = next
        }
        val modifierName = activeClickModifier()?.let { KeyEvent.keyCodeToString(it).removePrefix("KEYCODE_") }
        statusToastOverlay.show(
            if (modifierName != null) "Can't focus that - hold $modifierName to click it"
            else "Can't focus that - set a click modifier to click it"
        )
    }

    private fun findFirstFocusable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isFocusable) return node
        for (i in 0 until node.childCount) {
            val result = node.getChild(i)?.let { findFirstFocusable(it) }
            if (result != null) return result
        }
        return null
    }

    private fun findLastFocusable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var last: AccessibilityNodeInfo? = if (node.isFocusable) node else null
        for (i in 0 until node.childCount) {
            val childLast = node.getChild(i)?.let { findLastFocusable(it) }
            if (childLast != null) last = childLast
        }
        return last
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        // Connect to Shizuku now, not on the first remapped key press, so the input manager
        // binder is already set up and a press that arrives early has somewhere to go.
        shizukuKeyInjector
        val prefs = (application as BetterKeyNav).preferences
        serviceScope.launch { prefs.isAppEnabled.collect { enabled ->
            appEnabled.set(enabled)
            if (!enabled) {
                focusHighlightOverlay.hide()
                exitQuickJump()
                isInputModeActive = false
                inputModeFromIme = false
                inputModeOverlay.hide()
                cancelTouchLock()
            }
        } }
        serviceScope.launch { prefs.isFocusHighlightEnabled.collect { enabled ->
            focusHighlightEnabled.set(enabled)
            if (!enabled) focusHighlightOverlay.hide()
        } }
        serviceScope.launch { prefs.focusHighlightAppFilterMode.collect { focusHighlightAppFilterMode.set(it) } }
        serviceScope.launch { prefs.focusHighlightAppList.collect { focusHighlightAppList.set(it) } }
        serviceScope.launch { prefs.isDpadModeEnabled.collect { dpadModeEnabled.set(it) } }
        serviceScope.launch { prefs.isScrollTallFocusEnabled.collect { scrollTallFocusEnabled.set(it) } }
        serviceScope.launch { prefs.jumpToFirstKeyCode.collect { jumpToFirstKeyCode.set(it) } }
        serviceScope.launch { prefs.jumpToLastKeyCode.collect { jumpToLastKeyCode.set(it) } }
        serviceScope.launch { prefs.quickJumpKeyCode.collect { quickJumpKeyCode.set(it) } }
        serviceScope.launch { prefs.quickJumpHintStyle.collect { quickJumpHintStyle.set(it) } }
        serviceScope.launch { prefs.clickModifierKeyCode.collect { keyCode ->
            // A rebind invalidates any held/consumed state tracked for the old key.
            if (keyCode != clickModifierKeyCode.getAndSet(keyCode)) {
                clickModifierHeld = false
                clickModifierDownConsumed = false
            }
        } }
        serviceScope.launch { prefs.touchLockAppFilterMode.collect {
            touchLockAppFilterMode.set(it)
            syncTouchBlocking()
        } }
        serviceScope.launch { prefs.touchLockAppList.collect {
            touchLockAppList.set(it)
            syncTouchBlocking()
        } }
        serviceScope.launch { prefs.touchLockKeyCode.collect { keyCode ->
            // Never leave the screen locked with no key that can unlock it.
            if (keyCode != touchLockKeyCode.getAndSet(keyCode)) cancelTouchLock()
        } }
        serviceScope.launch { prefs.dpadUpKeyCode.collect { dpadUpKeyCode.set(it) } }
        serviceScope.launch { prefs.dpadDownKeyCode.collect { dpadDownKeyCode.set(it) } }
        serviceScope.launch { prefs.dpadLeftKeyCode.collect { dpadLeftKeyCode.set(it) } }
        serviceScope.launch { prefs.dpadRightKeyCode.collect { dpadRightKeyCode.set(it) } }
        serviceScope.launch { prefs.dpadSelectKeyCode.collect { dpadSelectKeyCode.set(it) } }
        serviceScope.launch { prefs.openNotificationsKeyCode.collect { openNotificationsKeyCode.set(it) } }
        serviceScope.launch { prefs.openQuickSettingsKeyCode.collect { openQuickSettingsKeyCode.set(it) } }
    }

    override fun onDestroy() {
        super.onDestroy()
        focusHighlightOverlay.hide()
        exitQuickJump()
        inputModeOverlay.hide()
        mainHandler.removeCallbacks(touchLockLongPressRunnable)
        touchLockOverlay.hide()
        statusToastOverlay.hide()
        serviceScope.cancel()
    }

    override fun onInterrupt() {
    }
}
