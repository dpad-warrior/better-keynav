package com.dpadwarrior.betterkeynav.accessibility.keys

import android.accessibilityservice.AccessibilityService
import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.GestureRoute
import com.dpadwarrior.betterkeynav.accessibility.HintOverlay
import com.dpadwarrior.betterkeynav.accessibility.InputModeBanner
import com.dpadwarrior.betterkeynav.accessibility.KeyInput
import com.dpadwarrior.betterkeynav.accessibility.KeyPipeline
import com.dpadwarrior.betterkeynav.accessibility.KeyScreen
import com.dpadwarrior.betterkeynav.accessibility.Keyboard
import com.dpadwarrior.betterkeynav.accessibility.DelayTimer
import com.dpadwarrior.betterkeynav.accessibility.LongPressTimer
import com.dpadwarrior.betterkeynav.accessibility.MutableKeySettings
import com.dpadwarrior.betterkeynav.accessibility.PinchDirection
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpOverlay
import com.dpadwarrior.betterkeynav.accessibility.RotateDirection
import com.dpadwarrior.betterkeynav.accessibility.ScreenNode
import com.dpadwarrior.betterkeynav.accessibility.SettingsWriter
import com.dpadwarrior.betterkeynav.accessibility.StatusToast
import com.dpadwarrior.betterkeynav.accessibility.SwipeDirection
import com.dpadwarrior.betterkeynav.accessibility.SwipeMode
import com.dpadwarrior.betterkeynav.accessibility.SwipeTrigger
import com.dpadwarrior.betterkeynav.accessibility.TouchBlocker
import com.dpadwarrior.betterkeynav.accessibility.appconfigs.AppAccessibilityConfig.ElementType
import com.dpadwarrior.betterkeynav.accessibility.hints.HintBounds
import com.dpadwarrior.betterkeynav.accessibility.hints.HintWindow
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollAction
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollNode
import com.dpadwarrior.betterkeynav.accessibility.scroll.ScrollOrientation
import com.dpadwarrior.betterkeynav.shizuku.InputManagerConnection
import com.dpadwarrior.betterkeynav.shizuku.ShizukuApi
import com.dpadwarrior.betterkeynav.shizuku.ShizukuKeyInjector
import org.junit.Assert.assertEquals

// Replays key presses through the real KeyPipeline and ShizukuKeyInjector against a fake screen,
// keyboard and Shizuku.

const val APP = "com.example.app"
const val SYSTEM_UI = "com.android.systemui"

/** What happened to the two halves of one key press. */
data class Press(val downConsumed: Boolean, val upConsumed: Boolean)

/** The app sees nothing of the press. */
val CONSUMED = Press(downConsumed = true, upConsumed = true)

/** The app sees the whole press. */
val PASSED = Press(downConsumed = false, upConsumed = false)

class FakeNode(
    private val name: String,
    override var isFocusable: Boolean = false,
    override var isClickable: Boolean = false,
    override var isEditable: Boolean = false,
    override var className: CharSequence? = "android.view.View",
    override var text: CharSequence? = null,
    var bounds: HintBounds = HintBounds(0, 0, 1000, 1000),
    var scrollActions: Set<ScrollAction> = emptySet(),
    var orientation: ScrollOrientation = ScrollOrientation.UNKNOWN,
    children: List<FakeNode> = emptyList(),
) : ScreenNode {
    private val children = children.toMutableList()
    override var packageName: CharSequence? = APP
    override var parent: FakeNode? = null
    override val isVisibleToUser = true
    override var textSelectionStart = text?.length ?: -1
    override var textSelectionEnd = textSelectionStart

    var focused = false
    var clicks = 0
    var dismissals = 0
    var dismissible = false
    val scrolls = mutableListOf<ScrollAction>()

    init {
        this.children.forEach { it.parent = this }
    }

    fun cursorAt(position: Int) = apply {
        textSelectionStart = position
        textSelectionEnd = position
    }

    override val childCount get() = children.size
    override fun child(index: Int) = children[index]
    override fun boundsInScreen() = bounds

    private fun tree(): List<FakeNode> = listOf(this) + children.flatMap { it.tree() }

    override fun findInputFocus(): FakeNode? = tree().firstOrNull { it.focused }

    override fun focus(): Boolean {
        if (!isFocusable) return false
        generateSequence(this) { it.parent }.last().tree().forEach { it.focused = false }
        focused = true
        return true
    }

    override fun click(): Boolean {
        clicks++
        return true
    }

    override fun dismiss(): Boolean {
        if (!dismissible) return false
        dismissals++
        return true
    }

    override fun scroll(action: ScrollAction): Boolean {
        scrolls += action
        return action in scrollActions
    }

    override fun toScrollNode() = ScrollNode(bounds, scrollActions, orientation)
    override fun recycle() = Unit
    override fun toString() = name
}

/** The [index]th row of a list, 100px tall. */
fun row(index: Int) = HintBounds(0, 100 * index, 500, 100 * index + 100)

fun button(index: Int) =
    FakeNode("button$index", isFocusable = true, isClickable = true, bounds = row(index))

fun textField(index: Int, text: String = "") =
    FakeNode("field$index", isFocusable = true, isEditable = true, text = text, bounds = row(index))

/** An app (or System UI) window holding [children]. */
fun window(vararg children: FakeNode, packageName: String = APP) =
    FakeNode("window", children = children.toList()).also { root ->
        fun assign(node: FakeNode) {
            node.packageName = packageName
            for (i in 0 until node.childCount) assign(node.child(i))
        }
        assign(root)
    }

class FakeScreen(var root: FakeNode?) : KeyScreen {
    override val density = 1f
    var imeVisible = false
    val overrides = mutableMapOf<ElementType, FakeNode>()
    val globalActions = mutableListOf<Int>()
    var globalActionsSucceed = true
    var closeShadeSucceeds = true
    var shadeOpen = false
    var headsUp: FakeNode? = null
    val hiddenHeadsUps = mutableListOf<ScreenNode>()
    var shadeClosings = 0

    override fun activeRoot() = root
    override fun isImeVisible() = imeVisible
    override fun hintWindows(activeRoot: ScreenNode): List<HintWindow<ScreenNode>> = listOf(
        HintWindow(activeRoot, isActive = true, isSystemUi = false, layer = 0, HintBounds(0, 0, 1000, 2000))
    )

    override fun elementOverride(elementType: ElementType, root: ScreenNode) = overrides[elementType]

    /** Swipes started, in order; [gestureHeld] is true from any gesture's start until its end. */
    val swipes = mutableListOf<SwipeDirection>()
    var gestureHeld = false
    var gestureEnds = 0

    val swipeModes = mutableListOf<SwipeMode>()

    /** False when there's no room to start a gesture, whatever kind. */
    var canStart = true

    /** The route each gesture was started with, in order, whatever kind it was. */
    val routes = mutableListOf<GestureRoute>()

    override fun startSwipe(root: ScreenNode, direction: SwipeDirection, mode: SwipeMode, route: GestureRoute): Boolean {
        if (!canStart) return false
        routes += route
        swipes += direction
        swipeModes += mode
        gestureHeld = true
        gestureActive = true
        return true
    }

    /** Pinches and rotations started, with the mode each got. */
    val pinches = mutableListOf<Pair<PinchDirection, SwipeMode>>()
    val rotates = mutableListOf<Pair<RotateDirection, SwipeMode>>()

    /** Taps (presses) started. */
    var taps = 0

    override fun startPinch(root: ScreenNode, direction: PinchDirection, mode: SwipeMode, route: GestureRoute): Boolean {
        if (!canStart) return false
        routes += route
        pinches += direction to mode
        gestureHeld = true
        gestureActive = true
        return true
    }

    override fun startRotate(root: ScreenNode, direction: RotateDirection, mode: SwipeMode, route: GestureRoute): Boolean {
        if (!canStart) return false
        routes += route
        rotates += direction to mode
        gestureHeld = true
        gestureActive = true
        return true
    }

    var gestureActive = false
    var settles = 0

    override fun isGestureActive() = gestureActive

    override var onGesturesIdle: () -> Unit = {}
    override var onGestureCancelled: () -> Unit = {}

    /** The system cancels the running gesture, as when Touch lock was still capturing its touches. */
    fun systemCancelGesture() {
        onGestureCancelled()
        finishGesture()
    }

    /** The gesture's last stroke is done, or it was cancelled. */
    fun finishGesture() {
        gestureActive = false
        onGesturesIdle()
    }

    override fun settleGesture() {
        settles++
    }

    override fun startTap(root: ScreenNode, route: GestureRoute): Boolean {
        if (!canStart) return false
        routes += route
        taps++
        gestureHeld = true
        gestureActive = true
        return true
    }

    /** How many times the app being turned off cancelled the gestures. */
    var gestureCancels = 0

    // Like the real one: a held gesture lifts over a moment, so it stays active (and the lock
    // paused) until the test calls finishGesture().
    override fun cancelGestures() {
        gestureCancels++
        gestureHeld = false
    }

    override fun endGesture() {
        gestureHeld = false
        gestureEnds++
    }

    // Like System UI: the shade opens for either action, and a heads-up gives way to it.
    override fun performGlobalAction(action: Int): Boolean {
        globalActions += action
        if (!globalActionsSucceed) return false
        if (action == AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS ||
            action == AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
        ) {
            shadeOpen = true
        }
        return true
    }

    override fun isShadeOpen() = shadeOpen

    override fun closeShade(): Boolean {
        shadeClosings++
        if (!closeShadeSucceeds) return false
        shadeOpen = false
        return true
    }

    override fun headsUp() = headsUp.takeIf { !shadeOpen }

    override fun hideHeadsUp(headsUp: ScreenNode): Boolean {
        hiddenHeadsUps += headsUp
        return true
    }
}

/** A keyboard whose letter and number keys type what they say. */
object FakeKeyboard : Keyboard {
    fun char(keyCode: Int): Char? = when (keyCode) {
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> '0' + (keyCode - KeyEvent.KEYCODE_0)
        in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> 'a' + (keyCode - KeyEvent.KEYCODE_A)
        else -> null
    }

    override fun keyName(keyCode: Int) = "key$keyCode"
    override fun charsFor(deviceId: Int): (Int) -> Char? = ::char
}

internal data class FakeKey(
    override val action: Int,
    override val keyCode: Int,
    override val metaState: Int,
    override val repeatCount: Int = 0,
) : KeyInput {
    override val deviceId = 1
    override val unicodeChar = FakeKeyboard.char(keyCode)?.code ?: 0
    override fun getUnicodeChar(metaState: Int) = unicodeChar
    override fun copy() = this
}

data class Injected(val action: Int, val keyCode: Int)

class FakeShizuku : ShizukuApi {
    var running = true
    var allowed = true
    var lookupFails = false
    var injectionThrows = false
    var lookups = 0
    val injected = mutableListOf<Injected>()

    /** The keys the foreground app received, one entry per complete down + up. */
    val keys: List<Int>
        get() = injected.filter { it.action == KeyEvent.ACTION_UP }.map { it.keyCode }

    private var onBinderReceived: () -> Unit = {}
    private var onBinderDead: () -> Unit = {}

    override fun addBinderReceivedListenerSticky(listener: () -> Unit) {
        onBinderReceived = listener
    }

    override fun addBinderDeadListener(listener: () -> Unit) {
        onBinderDead = listener
    }

    override fun addRequestPermissionResultListener(listener: (requestCode: Int) -> Unit) = Unit
    override fun pingBinder() = running
    override fun hasPermission() = allowed
    override fun requestPermission(requestCode: Int) = Unit

    override fun connectInputManager(): InputManagerConnection {
        lookups++
        check(!lookupFails) { "hidden API blocked" }
        return InputManagerConnection { _, action, keyCode ->
            check(!injectionThrows) { "binder died" }
            injected += Injected(action, keyCode)
        }
    }

    fun stopServer() {
        running = false
        onBinderDead()
    }

    fun startServer() {
        running = true
        onBinderReceived()
    }
}

class FakeHintOverlay : HintOverlay {
    var shown = false
    var labels: List<Pair<String, HintBounds>> = emptyList()
    var status: QuickJumpOverlay.Status? = null

    override fun show(labels: List<Pair<String, HintBounds>>, status: QuickJumpOverlay.Status) {
        shown = true
        this.labels = labels
        this.status = status
    }

    override fun updateStatus(status: QuickJumpOverlay.Status) {
        this.status = status
    }

    override fun hide() {
        shown = false
    }
}

class FakeBanner : InputModeBanner {
    var shown = false
    override fun show() {
        shown = true
    }

    override fun hide() {
        shown = false
    }
}

class FakeToast : StatusToast {
    val messages = mutableListOf<String>()
    override fun show(message: String) {
        messages += message
    }

    override fun hide() = Unit
}

class FakeTouchBlocker : TouchBlocker {
    var hasInputFilter = true
    var inputFilterOn = false
    var shieldUp = false
    val blocking get() = inputFilterOn || shieldUp

    override fun canUseInputFilter() = hasInputFilter
    override fun setInputFilter(enabled: Boolean) {
        inputFilterOn = enabled
    }

    override fun showShield() {
        shieldUp = true
    }

    override fun hideShield() {
        shieldUp = false
    }
}

class FakeTimer : LongPressTimer {
    private val pending = mutableListOf<Runnable>()

    override fun schedule(task: Runnable) {
        pending += task
    }

    override fun cancel(task: Runnable) {
        pending.remove(task)
    }

    /** The long-press timeout passes. */
    fun elapse() {
        val due = pending.toList()
        pending.clear()
        due.forEach { it.run() }
    }
}

/** A clock and delayed tasks that only move when the test says so. */
class FakeDelayTimer : DelayTimer {
    private class Task(val runnable: Runnable, val dueMs: Long)

    private val pending = mutableListOf<Task>()
    var nowMs = 0L
        private set

    override fun postDelayed(task: Runnable, delayMs: Long) {
        pending += Task(task, nowMs + delayMs)
    }

    override fun cancel(task: Runnable) {
        pending.removeAll { it.runnable == task }
    }

    override fun uptimeMs() = nowMs

    /** Time passes: the tasks that fall due run, in order. */
    fun advance(ms: Long) {
        val end = nowMs + ms
        while (true) {
            val next = pending.filter { it.dueMs <= end }.minByOrNull { it.dueMs } ?: break
            pending.remove(next)
            nowMs = maxOf(nowMs, next.dueMs)
            next.runnable.run()
        }
        nowMs = end
    }
}

class Harness(root: FakeNode = window(button(0), button(1), button(2))) {
    var capturingKey = false
    val settings = MutableKeySettings(capturingKey = { capturingKey })
    val screen = FakeScreen(root)
    val shizuku = FakeShizuku()
    val overlay = FakeHintOverlay()
    val banner = FakeBanner()
    val toast = FakeToast()
    val blocker = FakeTouchBlocker()
    val timer = FakeTimer()
    val delays = FakeDelayTimer()

    private val settingsWriter = object : SettingsWriter {
        override fun setSwipeMode(mode: SwipeMode) {
            settings.swipeMode = mode
        }
    }

    private val injector by lazy {
        ShizukuKeyInjector(shizuku, onMain = { it() }, injectionExecutor = { it.run() })
    }

    // Lazy so a test can break Shizuku before the injector first looks at it.
    val pipeline by lazy {
        KeyPipeline(screen, settings, FakeKeyboard, injector, overlay, banner, toast, blocker, timer, settingsWriter, delays)
    }

    // Like a real keyboard, every event carries the state of a held Alt key.
    private var metaState = 0

    fun down(keyCode: Int): Boolean {
        if (keyCode == KeyEvent.KEYCODE_ALT_LEFT) metaState = KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
        if (keyCode == KeyEvent.KEYCODE_SHIFT_LEFT) metaState = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
        return pipeline.onKeyEvent(FakeKey(KeyEvent.ACTION_DOWN, keyCode, metaState))
    }

    /** An auto-repeat of a held key. */
    fun repeat(keyCode: Int, count: Int): Boolean =
        pipeline.onKeyEvent(FakeKey(KeyEvent.ACTION_DOWN, keyCode, metaState, repeatCount = count))

    fun up(keyCode: Int): Boolean {
        if (keyCode == KeyEvent.KEYCODE_ALT_LEFT || keyCode == KeyEvent.KEYCODE_SHIFT_LEFT) metaState = 0
        return pipeline.onKeyEvent(FakeKey(KeyEvent.ACTION_UP, keyCode, metaState))
    }

    fun press(keyCode: Int) = Press(down(keyCode), up(keyCode))

    /** Holds the key past the long-press timeout. */
    fun hold(keyCode: Int): Press {
        val downConsumed = down(keyCode)
        timer.elapse()
        return Press(downConsumed, up(keyCode))
    }

    /** The wait after a gesture paused Touch lock passes, and the gesture starts. */
    fun settle() = delays.advance(KeyPipeline.PAUSE_SETTLE_MS)

    /** I/K/J/L move up/down/left/right and U selects. */
    fun bindDpad() = apply {
        settings.dpadUpKeyCode = KeyEvent.KEYCODE_I
        settings.dpadDownKeyCode = KeyEvent.KEYCODE_K
        settings.dpadLeftKeyCode = KeyEvent.KEYCODE_J
        settings.dpadRightKeyCode = KeyEvent.KEYCODE_L
        settings.dpadSelectKeyCode = KeyEvent.KEYCODE_U
    }

    /** One of every binding. */
    fun bindEverything() = bindDpad().apply {
        settings.quickJumpKeyCode = KeyEvent.KEYCODE_M
        settings.clickModifierKeyCode = KeyEvent.KEYCODE_ALT_LEFT
        settings.touchLockKeyCode = KeyEvent.KEYCODE_SPACE
        settings.jumpToFirstKeyCode = KeyEvent.KEYCODE_Q
        settings.jumpToLastKeyCode = KeyEvent.KEYCODE_P
        settings.openNotificationsKeyCode = KeyEvent.KEYCODE_N
        settings.dismissHeadsUpKeyCode = KeyEvent.KEYCODE_D
        settings.clearModifierKeyCode = KeyEvent.KEYCODE_SHIFT_LEFT
        settings.swipeTrigger = SwipeTrigger.DEDICATED
        settings.tapKeyCode = KeyEvent.KEYCODE_T
        settings.swipeUpKeyCode = KeyEvent.KEYCODE_W
        settings.swipeDownKeyCode = KeyEvent.KEYCODE_E
        settings.swipeLeftKeyCode = KeyEvent.KEYCODE_R
        settings.swipeRightKeyCode = KeyEvent.KEYCODE_Y
        settings.pinchOutKeyCode = KeyEvent.KEYCODE_F
        settings.pinchInKeyCode = KeyEvent.KEYCODE_G
        settings.rotateCwKeyCode = KeyEvent.KEYCODE_H
        settings.rotateCcwKeyCode = KeyEvent.KEYCODE_B
        settings.swipeModeKeyCode = KeyEvent.KEYCODE_V
        swipeModeAtBind = settings.swipeMode
    }

    private var swipeModeAtBind = settings.swipeMode

    /** Every key [bindEverything] gives a job, plus the ones with a built-in one. */
    val boundKeys = listOf(
        KeyEvent.KEYCODE_I, KeyEvent.KEYCODE_K, KeyEvent.KEYCODE_J, KeyEvent.KEYCODE_L,
        KeyEvent.KEYCODE_U, KeyEvent.KEYCODE_M, KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_SPACE,
        KeyEvent.KEYCODE_Q, KeyEvent.KEYCODE_P, KeyEvent.KEYCODE_N,
        KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_SHIFT_LEFT,
        KeyEvent.KEYCODE_T, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_R,
        KeyEvent.KEYCODE_Y, KeyEvent.KEYCODE_F, KeyEvent.KEYCODE_G, KeyEvent.KEYCODE_H,
        KeyEvent.KEYCODE_B, KeyEvent.KEYCODE_V,
        KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_DOWN,
    )

    /** Every bound key reaches the app, and BetterKeyNav does nothing. */
    fun assertEverythingPassesThrough(expectBlocking: Boolean = false) {
        for (key in boundKeys) assertEquals("key $key", PASSED, hold(key))
        assertEquals(emptyList<Injected>(), shizuku.injected)
        assertEquals(emptyList<Int>(), screen.globalActions)
        assertEquals(false, overlay.shown)
        assertEquals(false, banner.shown)
        assertEquals(expectBlocking, blocker.blocking)
        assertEquals(emptyList<SwipeDirection>(), screen.swipes)
        assertEquals(emptyList<Pair<PinchDirection, SwipeMode>>(), screen.pinches)
        assertEquals(emptyList<Pair<RotateDirection, SwipeMode>>(), screen.rotates)
        assertEquals(0, screen.taps)
        assertEquals(false, screen.gestureHeld)
        assertEquals(swipeModeAtBind, settings.swipeMode)
    }
}
