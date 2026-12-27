package com.dpadwarrior.betterkeynav.shizuku

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import com.dpadwarrior.betterkeynav.accessibility.KeyInjector
import com.dpadwarrior.betterkeynav.accessibility.MotionInjector
import java.lang.reflect.InvocationTargetException
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * [CONNECTING]: Shizuku is running and has granted permission, but the input manager binder isn't
 * usable (yet). [READY]: keys can actually be injected.
 */
enum class ShizukuState { UNAVAILABLE, NEEDS_PERMISSION, CONNECTING, READY }

/**
 * Emulates real dpad key presses via Shizuku instead of accessibility-tree focus search, so
 * remapped keys work even in apps/screens that don't expose a proper accessibility focus tree
 * (custom-drawn UIs, games, etc).
 *
 * Events are injected by calling the system's `IInputManager.injectInputEvent` directly, through a
 * `ShizukuBinderWrapper` (see [RealShizukuApi]): the transaction is relayed to the already-running Shizuku server and
 * executes there with shell/root identity, which holds android.permission.INJECT_EVENTS (our own
 * app never does). No second process is involved. We used to start one via Shizuku's UserService
 * API, but that spawns an `app_process` that boots a fake system `ActivityThread`, which crashes
 * on ROMs whose framework patches (e.g. GrapheneOS-style GmsCompat hooks) don't expect it.
 *
 * `IInputManager` is a hidden API, so it is reached by reflection.
 */
class ShizukuKeyInjector(
    private val shizuku: ShizukuApi = RealShizukuApi(),
    private val onMain: (block: () -> Unit) -> Unit = ::runOnMainThread,
    // Injection is a binder round-trip into the Shizuku server; keep it off the main thread (the
    // caller is the accessibility service's onKeyEvent) while preserving key ordering.
    private val injectionExecutor: Executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "dpad-key-injection").apply { isDaemon = true }
    },
) : KeyInjector, MotionInjector {

    private val requestCode = 5721

    private val _state = MutableStateFlow(ShizukuState.UNAVAILABLE)

    /**
     * [ShizukuState.READY] only once the input manager binder was obtained - not merely when
     * Shizuku has granted permission. If that fails (e.g. hidden API access is blocked) the state
     * stays [ShizukuState.CONNECTING] so the settings screen can say so, instead of keys silently
     * vanishing.
     */
    override val state: StateFlow<ShizukuState> = _state

    // Written on the main thread, read from the injection thread.
    @Volatile
    private var handle: InputManagerConnection? = null

    init {
        shizuku.addBinderReceivedListenerSticky { onMain { refreshState() } }
        shizuku.addBinderDeadListener {
            onMain {
                handle = null
                refreshState()
            }
        }
        shizuku.addRequestPermissionResultListener { code ->
            if (code == requestCode) onMain { refreshState() }
        }
        onMain { refreshState() }
    }

    fun requestPermission() {
        if (!shizuku.pingBinder()) return
        shizuku.requestPermission(requestCode)
    }

    /**
     * Queues a key down+up for [keyCode]. Returns false, without queueing anything, when Shizuku
     * isn't ready - callers decide what an undeliverable key means.
     */
    override fun sendKeyEvent(keyCode: Int): Boolean = inject {
        val downTime = SystemClock.uptimeMillis()
        injectKey(downTime, KeyEvent.ACTION_DOWN, keyCode)
        injectKey(downTime, KeyEvent.ACTION_UP, keyCode)
    }

    override val ready: Boolean get() = handle != null

    /**
     * Queues [event] for injection and recycles it afterwards. Returns false, without queueing
     * anything (the event is left to the caller), when Shizuku isn't ready.
     */
    override fun injectMotion(event: MotionEvent): Boolean = inject(onDone = event::recycle) {
        injectMotion(event)
    }

    /** Runs [block] on the injection thread; a failure drops the connection so the state shows it. */
    private fun inject(onDone: () -> Unit = {}, block: InputManagerConnection.() -> Unit): Boolean {
        val current = handle ?: return false
        injectionExecutor.execute {
            try {
                current.block()
            } catch (e: Exception) {
                val cause = (e as? InvocationTargetException)?.targetException ?: e
                Log.w("BetterKeyNav", "Failed to inject event via Shizuku", cause)
                onMain {
                    if (handle === current) {
                        handle = null
                        refreshState()
                    }
                }
            } finally {
                onDone()
            }
        }
        return true
    }

    private fun connectInputManager(): InputManagerConnection? = try {
        shizuku.connectInputManager()
    } catch (e: Exception) {
        Log.w("BetterKeyNav", "Could not get IInputManager through Shizuku", e)
        null
    }

    private fun refreshState() {
        if (!shizuku.pingBinder()) {
            handle = null
            _state.value = ShizukuState.UNAVAILABLE
            return
        }
        if (!shizuku.hasPermission()) {
            handle = null
            _state.value = ShizukuState.NEEDS_PERMISSION
            return
        }
        if (handle == null) handle = connectInputManager()
        _state.value = if (handle != null) ShizukuState.READY else ShizukuState.CONNECTING
    }
}

private fun runOnMainThread(block: () -> Unit) {
    val mainLooper = Looper.getMainLooper()
    if (Looper.myLooper() == mainLooper) block() else Handler(mainLooper).post(block)
}
