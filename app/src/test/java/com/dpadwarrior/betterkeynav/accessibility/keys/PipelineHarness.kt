package com.dpadwarrior.betterkeynav.accessibility.keys

import android.view.KeyEvent
import com.dpadwarrior.betterkeynav.accessibility.FrameTicker
import com.dpadwarrior.betterkeynav.accessibility.GestureOverlay
import com.dpadwarrior.betterkeynav.accessibility.HintOverlay
import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePlan
import com.dpadwarrior.betterkeynav.accessibility.gestures.GesturePoint
import com.dpadwarrior.betterkeynav.accessibility.InputModeBanner
import com.dpadwarrior.betterkeynav.accessibility.KeyInput
import com.dpadwarrior.betterkeynav.accessibility.KeyPipeline
import com.dpadwarrior.betterkeynav.accessibility.KeyScreen
import com.dpadwarrior.betterkeynav.accessibility.Keyboard
import com.dpadwarrior.betterkeynav.accessibility.LongPressTimer
import com.dpadwarrior.betterkeynav.accessibility.MutableKeySettings
import com.dpadwarrior.betterkeynav.accessibility.PointerOverlay
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpOverlay
import com.dpadwarrior.betterkeynav.accessibility.ScreenNode
import com.dpadwarrior.betterkeynav.accessibility.StatusToast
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
    override var isLongClickable: Boolean = false,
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
    override var isSelected = false
    override var isCollection = false
    override val windowId get() = generateSequence(this) { it.parent }.last().id
    private val id = System.identityHashCode(this)
    override var textSelectionStart = text?.length ?: -1
    override var textSelectionEnd = textSelectionStart

    var focused = false
    var clicks = 0
    var longClicks = 0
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

    override fun longClick(): Boolean {
        longClicks++
        return isLongClickable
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

    override fun activeRoot() = root
    override fun isImeVisible() = imeVisible

    var screenArea = HintBounds(0, 0, 480, 640)
    override fun screenArea() = screenArea

    var inPhoneCall = false
    override fun isInPhoneCall() = inPhoneCall
    override fun hintWindows(activeRoot: ScreenNode): List<HintWindow<ScreenNode>> = listOf(
        HintWindow(activeRoot, isActive = true, isSystemUi = false, layer = 0, HintBounds(0, 0, 1000, 2000))
    )

    override fun elementOverride(elementType: ElementType, root: ScreenNode) = overrides[elementType]

    override fun performGlobalAction(action: Int): Boolean {
        globalActions += action
        return true
    }

    /** Real touches dispatched: where, and whether long. */
    val taps = mutableListOf<Pair<HintBounds, Boolean>>()
    var tapsDispatch = true

    /** What the app does when touched, before the touch counts as finished. */
    var onTap: () -> Unit = {}

    override fun tap(bounds: HintBounds, long: Boolean, onFinished: () -> Unit): Boolean {
        if (!tapsDispatch) return false
        taps += bounds to long
        onTap()
        onFinished()
        return true
    }

    /** The gesture grid's area: a 480 x 640 screen, so cells are 160 x 160. */
    var gestureArea = HintBounds(0, 0, 480, 640)
    val gestures = mutableListOf<GesturePlan>()

    override fun gestureArea(activeRoot: ScreenNode) = gestureArea

    /** Gestures take time: set to false to finish them by hand with [finishGesture]. */
    var gesturesFinishAtOnce = true
    private var gestureFinished: () -> Unit = {}

    override fun performGesture(plan: GesturePlan, onFinished: () -> Unit): Boolean {
        gestures += plan
        gestureFinished = onFinished
        if (gesturesFinishAtOnce) onFinished()
        return true
    }

    fun finishGesture() = gestureFinished()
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

private data class FakeKey(
    override val action: Int,
    override val keyCode: Int,
    override val metaState: Int,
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

class FakeGestureOverlay : GestureOverlay {
    var shown = false
    var path: List<GesturePoint> = emptyList()
    var lines: List<String> = emptyList()
    var pinch: GesturePlan.TwoFinger? = null

    override fun show(area: HintBounds, path: List<GesturePoint>, pinch: GesturePlan.TwoFinger?, lines: List<String>) {
        shown = true
        this.pinch = pinch
        this.path = path
        this.lines = lines
    }

    override fun hide() {
        shown = false
    }
}

class FakePointerOverlay : PointerOverlay {
    var shown = false
    var point = GesturePoint(-1, -1)
    var pressed = false

    override fun show(point: GesturePoint, pressed: Boolean) {
        shown = true
        this.point = point
        this.pressed = pressed
    }

    override fun hide() {
        shown = false
    }
}

class FakeTicker : FrameTicker {
    private var onFrame: ((Long) -> Unit)? = null
    val running get() = onFrame != null

    override fun start(onFrame: (elapsedMs: Long) -> Unit) {
        this.onFrame = onFrame
    }

    override fun stop() {
        onFrame = null
    }

    /** Time passes, at 50 frames a second. */
    fun run(ms: Int) = repeat(ms / 20) { onFrame?.invoke(20) }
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
        pending -= task
        pending += task
    }

    override fun cancel(task: Runnable) {
        pending -= task
    }

    /** The long-press timeout passes. */
    fun elapse() {
        val tasks = pending.toList()
        pending.clear()
        tasks.forEach { it.run() }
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
    val gestureOverlay = FakeGestureOverlay()
    val pointerOverlay = FakePointerOverlay()
    val ticker = FakeTicker()

    private val injector by lazy {
        ShizukuKeyInjector(shizuku, onMain = { it() }, injectionExecutor = { it.run() })
    }

    // Lazy so a test can break Shizuku before the injector first looks at it.
    val pipeline by lazy {
        KeyPipeline(
            screen, settings, FakeKeyboard, injector, overlay, banner, toast, blocker, timer, gestureOverlay,
            pointerOverlay, ticker,
        )
    }

    // Like a real keyboard, every event carries the state of a held Alt key.
    private var metaState = 0

    fun down(keyCode: Int): Boolean {
        if (keyCode == KeyEvent.KEYCODE_ALT_LEFT) metaState = KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
        return pipeline.onKeyEvent(FakeKey(KeyEvent.ACTION_DOWN, keyCode, metaState))
    }

    fun up(keyCode: Int): Boolean {
        if (keyCode == KeyEvent.KEYCODE_ALT_LEFT) metaState = 0
        return pipeline.onKeyEvent(FakeKey(KeyEvent.ACTION_UP, keyCode, metaState))
    }

    fun press(keyCode: Int) = Press(down(keyCode), up(keyCode))

    /** Holds the key past the long-press timeout. */
    fun hold(keyCode: Int): Press {
        val downConsumed = down(keyCode)
        timer.elapse()
        return Press(downConsumed, up(keyCode))
    }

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
        settings.openQuickSettingsKeyCode = KeyEvent.KEYCODE_S
    }

    /** Every key [bindEverything] gives a job, plus the ones with a built-in one. */
    val boundKeys = listOf(
        KeyEvent.KEYCODE_I, KeyEvent.KEYCODE_K, KeyEvent.KEYCODE_J, KeyEvent.KEYCODE_L,
        KeyEvent.KEYCODE_U, KeyEvent.KEYCODE_M, KeyEvent.KEYCODE_ALT_LEFT, KeyEvent.KEYCODE_SPACE,
        KeyEvent.KEYCODE_Q, KeyEvent.KEYCODE_P, KeyEvent.KEYCODE_N, KeyEvent.KEYCODE_S,
        KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_DOWN,
    )

    /** Every bound key reaches the app, and BetterKeyNav does nothing. */
    fun assertEverythingPassesThrough() {
        for (key in boundKeys) assertEquals("key $key", PASSED, hold(key))
        assertEquals(emptyList<Injected>(), shizuku.injected)
        assertEquals(emptyList<Int>(), screen.globalActions)
        assertEquals(false, overlay.shown)
        assertEquals(false, banner.shown)
        assertEquals(false, blocker.blocking)
    }
}
