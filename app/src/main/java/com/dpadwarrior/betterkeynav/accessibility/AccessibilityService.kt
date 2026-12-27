package com.dpadwarrior.betterkeynav.accessibility

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.dpadwarrior.betterkeynav.BetterKeyNav
import com.dpadwarrior.betterkeynav.BuildConfig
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

        private const val SYSTEM_UI_PACKAGE = KeyPipeline.SYSTEM_UI_PACKAGE
    }

    private var lastFocusedViewInfo: String? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val settings = MutableKeySettings(capturingKey = { isCapturingKey })
    private val focusHighlightEnabled = AtomicBoolean(false)
    private val showGestureCue = AtomicBoolean(true)
    private val focusHighlightAppFilterMode = AtomicReference(AppFilterMode.ALL_EXCEPT_SELECTED)
    private val focusHighlightAppList = AtomicReference<Set<String>>(emptySet())
    private val focusHighlightOverlay by lazy { FocusHighlightOverlay(this) }

    private val keyScreen by lazy {
        ServiceKeyScreen(this, showGestureCue::get, (application as BetterKeyNav).shizukuKeyInjector)
    }

    private val pipeline by lazy {
        KeyPipeline(
            screen = keyScreen,
            settings = settings,
            keyboard = AndroidKeyboard,
            injector = (application as BetterKeyNav).shizukuKeyInjector,
            hintOverlay = ServiceHintOverlay(this),
            inputModeBanner = ServiceInputModeBanner(this),
            statusToast = ServiceStatusToast(this),
            touchBlocker = ServiceTouchBlocker(this),
            longPressTimer = MainLooperLongPressTimer(),
            delayTimer = MainLooperDelayTimer(),
            settingsWriter = object : SettingsWriter {
                override fun setSwipeMode(mode: SwipeMode) {
                    // Set now so the next press uses it, before the prefs round trip.
                    settings.swipeMode = mode
                    serviceScope.launch { (application as BetterKeyNav).preferences.setSwipeMode(mode) }
                }
            },
        )
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = pipeline.onScreenOff()
    }
    private var isScreenOffReceiverRegistered = false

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
                pipeline.onWindowsChanged()
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                pipeline.onWindowStateChanged()
            }
        }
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
        if (!settings.appEnabled || !focusHighlightEnabled.get() || !isFocusHighlightAllowedFor(source.packageName)) {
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
        return pipeline.onKeyEvent(KeyEventInput(event)) || super.onKeyEvent(event)
    }

    // Only called while touchscreen interception is on (API 34+): every touch is consumed here.
    override fun onMotionEvent(event: MotionEvent) {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            Log.d("BetterKeyNav", "Touch blocked by touch lock")
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        // Connect to Shizuku now, not on the first remapped key press, so the input manager
        // binder is already set up and a press that arrives early has somewhere to go.
        (application as BetterKeyNav).shizukuKeyInjector
        registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        isScreenOffReceiverRegistered = true
        val prefs = (application as BetterKeyNav).preferences
        serviceScope.launch { prefs.isAppEnabled.collect { enabled ->
            settings.appEnabled = enabled
            if (!enabled) {
                focusHighlightOverlay.hide()
                pipeline.onAppDisabled()
            }
        } }
        serviceScope.launch { prefs.isFocusHighlightEnabled.collect { enabled ->
            focusHighlightEnabled.set(enabled)
            if (!enabled) focusHighlightOverlay.hide()
        } }
        serviceScope.launch { prefs.focusHighlightAppFilterMode.collect { focusHighlightAppFilterMode.set(it) } }
        serviceScope.launch { prefs.focusHighlightAppList.collect { focusHighlightAppList.set(it) } }
        serviceScope.launch { prefs.isDpadModeEnabled.collect { settings.dpadModeEnabled = it } }
        serviceScope.launch { prefs.isScrollTallFocusEnabled.collect { settings.scrollTallFocusEnabled = it } }
        serviceScope.launch { prefs.jumpToFirstKeyCode.collect { settings.jumpToFirstKeyCode = it } }
        serviceScope.launch { prefs.jumpToLastKeyCode.collect { settings.jumpToLastKeyCode = it } }
        serviceScope.launch { prefs.quickJumpKeyCode.collect { settings.quickJumpKeyCode = it } }
        serviceScope.launch { prefs.quickJumpHintStyle.collect { settings.quickJumpHintStyle = it } }
        serviceScope.launch { prefs.clickModifierKeyCode.collect { keyCode ->
            val changed = keyCode != settings.clickModifierKeyCode
            settings.clickModifierKeyCode = keyCode
            if (changed) pipeline.onClickModifierRebound()
        } }
        serviceScope.launch { prefs.touchLockAppFilterMode.collect {
            settings.touchLockAppFilterMode = it
            pipeline.onTouchLockFilterChanged()
        } }
        serviceScope.launch { prefs.touchLockAppList.collect {
            settings.touchLockAppList = it
            pipeline.onTouchLockFilterChanged()
        } }
        serviceScope.launch { prefs.lockedGestureRoute.collect { settings.lockedGestureRoute = it } }
        serviceScope.launch { prefs.touchLockKeyCode.collect { keyCode ->
            val changed = keyCode != settings.touchLockKeyCode
            settings.touchLockKeyCode = keyCode
            if (changed) pipeline.onTouchLockKeyRebound()
        } }
        serviceScope.launch { prefs.swipeMode.collect { settings.swipeMode = it } }
        serviceScope.launch { prefs.showGestureCue.collect { show ->
            showGestureCue.set(show)
            // Add the dots' window now rather than on the first gesture, or take it away.
            if (show) keyScreen.prepareGestures() else keyScreen.destroy()
        } }
        serviceScope.launch { prefs.swipeTrigger.collect { settings.swipeTrigger = it } }
        serviceScope.launch { prefs.swipeModeKeyCode.collect { keyCode ->
            val changed = keyCode != settings.swipeModeKeyCode
            settings.swipeModeKeyCode = keyCode
            if (changed) pipeline.onSwipeModeKeyRebound()
        } }
        serviceScope.launch { prefs.swipeModifierKeyCode.collect { keyCode ->
            val changed = keyCode != settings.swipeModifierKeyCode
            settings.swipeModifierKeyCode = keyCode
            if (changed) pipeline.onSwipeModifierRebound()
        } }
        serviceScope.launch { prefs.tapKeyCode.collect { settings.tapKeyCode = it } }
        serviceScope.launch { prefs.swipeUpKeyCode.collect { settings.swipeUpKeyCode = it } }
        serviceScope.launch { prefs.swipeDownKeyCode.collect { settings.swipeDownKeyCode = it } }
        serviceScope.launch { prefs.swipeLeftKeyCode.collect { settings.swipeLeftKeyCode = it } }
        serviceScope.launch { prefs.swipeRightKeyCode.collect { settings.swipeRightKeyCode = it } }
        serviceScope.launch { prefs.pinchOutKeyCode.collect { settings.pinchOutKeyCode = it } }
        serviceScope.launch { prefs.pinchInKeyCode.collect { settings.pinchInKeyCode = it } }
        serviceScope.launch { prefs.rotateCwKeyCode.collect { settings.rotateCwKeyCode = it } }
        serviceScope.launch { prefs.rotateCcwKeyCode.collect { settings.rotateCcwKeyCode = it } }
        serviceScope.launch { prefs.dpadUpKeyCode.collect { settings.dpadUpKeyCode = it } }
        serviceScope.launch { prefs.dpadDownKeyCode.collect { settings.dpadDownKeyCode = it } }
        serviceScope.launch { prefs.dpadLeftKeyCode.collect { settings.dpadLeftKeyCode = it } }
        serviceScope.launch { prefs.dpadRightKeyCode.collect { settings.dpadRightKeyCode = it } }
        serviceScope.launch { prefs.dpadSelectKeyCode.collect { settings.dpadSelectKeyCode = it } }
        serviceScope.launch { prefs.openNotificationsKeyCode.collect { settings.openNotificationsKeyCode = it } }
        serviceScope.launch { prefs.dismissHeadsUpKeyCode.collect { settings.dismissHeadsUpKeyCode = it } }
        serviceScope.launch { prefs.clearModifierKeyCode.collect { keyCode ->
            val changed = keyCode != settings.clearModifierKeyCode
            settings.clearModifierKeyCode = keyCode
            if (changed) pipeline.onClearModifierRebound()
        } }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isScreenOffReceiverRegistered) unregisterReceiver(screenOffReceiver)
        focusHighlightOverlay.hide()
        pipeline.destroy()
        keyScreen.destroy()
        serviceScope.cancel()
    }

    override fun onInterrupt() {
    }
}
