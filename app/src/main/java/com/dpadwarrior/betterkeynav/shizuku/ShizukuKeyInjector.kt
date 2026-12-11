package com.dpadwarrior.betterkeynav.shizuku

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper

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
 * [ShizukuBinderWrapper]: the transaction is relayed to the already-running Shizuku server and
 * executes there with shell/root identity, which holds android.permission.INJECT_EVENTS (our own
 * app never does). No second process is involved. We used to start one via Shizuku's UserService
 * API, but that spawns an `app_process` that boots a fake system `ActivityThread`, which crashes
 * on ROMs whose framework patches (e.g. GrapheneOS-style GmsCompat hooks) don't expect it.
 *
 * `IInputManager` is a hidden API, so it is reached by reflection.
 */
class ShizukuKeyInjector(private val context: Context) {

    private val requestCode = 5721

    private val _state = MutableStateFlow(ShizukuState.UNAVAILABLE)

    /**
     * [ShizukuState.READY] only once the input manager binder was obtained - not merely when
     * Shizuku has granted permission. If that fails (e.g. hidden API access is blocked) the state
     * stays [ShizukuState.CONNECTING] so the settings screen can say so, instead of keys silently
     * vanishing.
     */
    val state: StateFlow<ShizukuState> = _state

    /** The hidden `IInputManager` proxy plus its `injectInputEvent(InputEvent, int)` method. */
    private class InputManagerHandle(val proxy: Any, val injectInputEvent: Method)

    // Written on the main thread, read from the injection thread.
    @Volatile
    private var handle: InputManagerHandle? = null

    private val mainHandler = Handler(Looper.getMainLooper())

    // Injection is a binder round-trip into the Shizuku server; keep it off the main thread (the
    // caller is the accessibility service's onKeyEvent) while preserving key ordering.
    private val injectionExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "dpad-key-injection").apply { isDaemon = true }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener { onMain { refreshState() } }
    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        onMain {
            handle = null
            refreshState()
        }
    }
    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { code, _ ->
        if (code == requestCode) onMain { refreshState() }
    }

    init {
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
        onMain { refreshState() }
    }

    fun requestPermission() {
        if (!Shizuku.pingBinder()) return
        Shizuku.requestPermission(requestCode)
    }

    /**
     * Queues a key down+up for [keyCode]. Returns false, without queueing anything, when Shizuku
     * isn't ready - callers decide what an undeliverable key means.
     */
    fun sendKeyEvent(keyCode: Int): Boolean {
        val current = handle ?: return false
        injectionExecutor.execute {
            try {
                val downTime = SystemClock.uptimeMillis()
                inject(current, keyEvent(downTime, KeyEvent.ACTION_DOWN, keyCode))
                inject(current, keyEvent(downTime, KeyEvent.ACTION_UP, keyCode))
            } catch (e: Exception) {
                val cause = (e as? InvocationTargetException)?.targetException ?: e
                Log.w("BetterKeyNav", "Failed to inject key event via Shizuku", cause)
                onMain {
                    if (handle === current) {
                        handle = null
                        refreshState()
                    }
                }
            }
        }
        return true
    }

    private fun keyEvent(downTime: Long, action: Int, keyCode: Int) = KeyEvent(
        downTime,
        SystemClock.uptimeMillis(),
        action,
        keyCode,
        0,
        0,
        KeyCharacterMap.VIRTUAL_KEYBOARD,
        0,
        0,
        InputDevice.SOURCE_KEYBOARD,
    )

    private fun inject(handle: InputManagerHandle, event: InputEvent) {
        val injected = handle.injectInputEvent.invoke(
            handle.proxy, event, INJECT_INPUT_EVENT_MODE_ASYNC
        ) as? Boolean
        if (injected == false) Log.w("BetterKeyNav", "injectInputEvent rejected $event")
    }

    /** Builds the `IInputManager` proxy whose binder calls are relayed through Shizuku. */
    private fun connectInputManager(): InputManagerHandle? = try {
        val inputBinder: IBinder = ShizukuBinderWrapper(SystemServiceHelper.getSystemService("input"))
        val inputManagerClass = Class.forName("android.hardware.input.IInputManager")
        val stubClass = Class.forName("android.hardware.input.IInputManager\$Stub")
        val proxy = stubClass.getMethod("asInterface", IBinder::class.java).invoke(null, inputBinder)
        val method = inputManagerClass.getMethod(
            "injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType
        )
        InputManagerHandle(proxy!!, method)
    } catch (e: Exception) {
        Log.w("BetterKeyNav", "Could not get IInputManager through Shizuku", e)
        null
    }

    private fun refreshState() {
        if (!Shizuku.pingBinder()) {
            handle = null
            _state.value = ShizukuState.UNAVAILABLE
            return
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            handle = null
            _state.value = ShizukuState.NEEDS_PERMISSION
            return
        }
        if (handle == null) handle = connectInputManager()
        _state.value = if (handle != null) ShizukuState.READY else ShizukuState.CONNECTING
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    private companion object {
        // InputManager.INJECT_INPUT_EVENT_MODE_ASYNC: return once queued, don't wait for the
        // target window to handle the event (so a focused window of our own app can't deadlock).
        const val INJECT_INPUT_EVENT_MODE_ASYNC = 0
    }
}
