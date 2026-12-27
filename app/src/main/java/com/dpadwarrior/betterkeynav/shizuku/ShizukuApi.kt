package com.dpadwarrior.betterkeynav.shizuku

import android.content.pm.PackageManager
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper

/** Everything [ShizukuKeyInjector] asks of Shizuku and the hidden input manager behind it. */
interface ShizukuApi {
    /** Also calls [listener] right away if the server's binder is already here. */
    fun addBinderReceivedListenerSticky(listener: () -> Unit)
    fun addBinderDeadListener(listener: () -> Unit)
    fun addRequestPermissionResultListener(listener: (requestCode: Int) -> Unit)
    fun pingBinder(): Boolean
    fun hasPermission(): Boolean
    fun requestPermission(requestCode: Int)

    /** Looks up `IInputManager` through Shizuku. Throws if that isn't possible. */
    fun connectInputManager(): InputManagerConnection
}

/** A usable `IInputManager`. */
fun interface InputManagerConnection {
    /** Injects one key event. Throws if the call fails; a rejected event is only logged. */
    fun injectKey(downTime: Long, action: Int, keyCode: Int)

    /** Injects one touch event. Throws if the call fails; a rejected event is only logged. */
    fun injectMotion(event: MotionEvent) = Unit
}

class RealShizukuApi : ShizukuApi {

    override fun addBinderReceivedListenerSticky(listener: () -> Unit) {
        Shizuku.addBinderReceivedListenerSticky { listener() }
    }

    override fun addBinderDeadListener(listener: () -> Unit) {
        Shizuku.addBinderDeadListener { listener() }
    }

    override fun addRequestPermissionResultListener(listener: (requestCode: Int) -> Unit) {
        Shizuku.addRequestPermissionResultListener { requestCode, _ -> listener(requestCode) }
    }

    override fun pingBinder() = Shizuku.pingBinder()

    override fun hasPermission() =
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED

    override fun requestPermission(requestCode: Int) = Shizuku.requestPermission(requestCode)

    /** Builds the `IInputManager` proxy whose binder calls are relayed through Shizuku. */
    override fun connectInputManager(): InputManagerConnection {
        val inputBinder: IBinder = ShizukuBinderWrapper(SystemServiceHelper.getSystemService("input"))
        val inputManagerClass = Class.forName("android.hardware.input.IInputManager")
        val stubClass = Class.forName("android.hardware.input.IInputManager\$Stub")
        val proxy = stubClass.getMethod("asInterface", IBinder::class.java).invoke(null, inputBinder)!!
        val injectInputEvent = inputManagerClass.getMethod(
            "injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType
        )
        return object : InputManagerConnection {
            override fun injectKey(downTime: Long, action: Int, keyCode: Int) = inject(keyEvent(downTime, action, keyCode))

            override fun injectMotion(event: MotionEvent) = inject(event)

            private fun inject(event: InputEvent) {
                val injected = injectInputEvent.invoke(proxy, event, INJECT_INPUT_EVENT_MODE_ASYNC) as? Boolean
                if (injected == false) Log.w("BetterKeyNav", "injectInputEvent rejected $event")
            }
        }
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

    private companion object {
        // InputManager.INJECT_INPUT_EVENT_MODE_ASYNC: return once queued, don't wait for the
        // target window to handle the event (so a focused window of our own app can't deadlock).
        const val INJECT_INPUT_EVENT_MODE_ASYNC = 0
    }
}
