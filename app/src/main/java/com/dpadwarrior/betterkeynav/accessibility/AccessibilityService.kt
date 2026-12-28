package com.dpadwarrior.betterkeynav.accessibility

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.media.AudioManager
import android.os.Build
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
    private val focusHighlightAppFilterMode = AtomicReference(AppFilterMode.ALL_EXCEPT_SELECTED)
    private val focusHighlightAppList = AtomicReference<Set<String>>(emptySet())
    private val focusHighlightOverlay by lazy { FocusHighlightOverlay(this) }
    private val overlayStyle = AtomicReference(OverlayStyle())

    private val pipeline by lazy {
        KeyPipeline(
            screen = ServiceKeyScreen(this),
            settings = settings,
            keyboard = AndroidKeyboard,
            injector = (application as BetterKeyNav).shizukuKeyInjector,
            hintOverlay = ServiceHintOverlay(this, overlayStyle::get),
            inputModeBanner = ServiceInputModeBanner(this, overlayStyle::get),
            statusToast = ServiceStatusToast(this),
            touchBlocker = ServiceTouchBlocker(this),
            longPressTimer = MainLooperLongPressTimer(),
            gestureOverlay = ServiceGestureOverlay(this, overlayStyle::get),
            pointerOverlay = ServicePointerOverlay(this),
            frameTicker = ChoreographerTicker(),
        )
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = pipeline.onScreenOff()
    }
    private var isScreenOffReceiverRegistered = false

    // Below Android 12 the pipeline notices calls by itself, on key presses and window changes.
    private var stopWatchingCalls: () -> Unit = {}

    private fun watchCalls() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val audioManager = getSystemService(AudioManager::class.java) ?: return
        val listener = AudioManager.OnModeChangedListener { pipeline.onPhoneCallChanged() }
        audioManager.addOnModeChangedListener(mainExecutor, listener)
        stopWatchingCalls = { audioManager.removeOnModeChangedListener(listener) }
    }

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
                focusHighlightTracker.onScrolled()
            }
            // The on-screen keyboard opening/closing is a window change, not a key or focus
            // event - handle it here so Input Mode's banner appears the moment a screen that
            // auto-focuses its text field pops the keyboard, without waiting for a keystroke.
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                pipeline.onWindowsChanged()
                focusHighlightTracker.onWindowsChanged()
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                pipeline.onWindowStateChanged()
                focusHighlightTracker.onWindowsChanged()
            }
            // The only sign some screens give of the focus having moved or gone.
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                focusHighlightTracker.onContentChanged()
            }
        }
    }

    private val focusHighlightTracker by lazy {
        FocusHighlightTracker(
            show = { focusHighlightOverlay.show(Rect(it.left, it.top, it.right, it.bottom)) },
            hide = { focusHighlightOverlay.hide() },
            findFocus = ::findHighlightableFocus,
            scheduler = MainLooperHighlightScheduler(),
        )
    }

    private fun canHighlight(packageName: CharSequence?): Boolean =
        settings.appEnabled && focusHighlightEnabled.get() && isFocusHighlightAllowedFor(packageName)

    private fun findHighlightableFocus(): HighlightNode? {
        if (!settings.appEnabled || !focusHighlightEnabled.get()) return null
        val rootNode = rootInActiveWindow ?: return null
        val focusedNode = rootNode.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        rootNode.recycle()
        if (focusedNode == null) return null
        if (!canHighlight(focusedNode.packageName)) {
            focusedNode.recycle()
            return null
        }
        return AccessibilityHighlightNode(focusedNode)
    }

    private fun updateFocusHighlight(source: AccessibilityNodeInfo) {
        if (canHighlight(source.packageName)) {
            focusHighlightTracker.onFocused(AccessibilityHighlightNode(AccessibilityNodeInfo.obtain(source)))
        } else {
            focusHighlightTracker.clear()
        }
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
        watchCalls()
        val prefs = (application as BetterKeyNav).preferences
        serviceScope.launch { prefs.isAppEnabled.collect { enabled ->
            settings.appEnabled = enabled
            if (!enabled) {
                focusHighlightTracker.clear()
                pipeline.onAppDisabled()
            }
        } }
        serviceScope.launch { prefs.isFocusHighlightEnabled.collect { enabled ->
            focusHighlightEnabled.set(enabled)
            if (!enabled) focusHighlightTracker.clear()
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
        serviceScope.launch { prefs.hintTapAction.collect { settings.hintTapAction = it } }
        serviceScope.launch { prefs.hintHoldAction.collect { settings.hintHoldAction = it } }
        serviceScope.launch { prefs.overlayStyle.collect { overlayStyle.set(it) } }
        serviceScope.launch { prefs.simulatedTapAppFilterMode.collect { settings.simulatedTapAppFilterMode = it } }
        serviceScope.launch { prefs.simulatedTapAppList.collect { settings.simulatedTapAppList = it } }
        serviceScope.launch { prefs.okKeyCode.collect { settings.okKeyCode = it } }
        serviceScope.launch { prefs.okTouchAppFilterMode.collect { settings.okTouchAppFilterMode = it } }
        serviceScope.launch { prefs.okTouchAppList.collect { settings.okTouchAppList = it } }
        serviceScope.launch { prefs.gestureKeyCode.collect { settings.gestureKeyCode = it } }
        serviceScope.launch { prefs.isGestureKeepOpen.collect { settings.gestureKeepOpen = it } }
        serviceScope.launch { prefs.pointerKeyCode.collect { keyCode ->
            val changed = keyCode != settings.pointerKeyCode
            settings.pointerKeyCode = keyCode
            if (changed) pipeline.onPointerKeyRebound()
        } }
        serviceScope.launch { prefs.pointerSpeed.collect { settings.pointerSpeed = it } }
        serviceScope.launch { prefs.pointerAcceleration.collect { settings.pointerAcceleration = it } }
        serviceScope.launch { prefs.pointerEdgeScroll.collect { settings.pointerEdgeScroll = it } }
        serviceScope.launch { prefs.isPausedDuringCalls.collect {
            settings.pauseDuringCalls = it
            pipeline.onPhoneCallChanged()
        } }
        serviceScope.launch { prefs.touchLockAppFilterMode.collect {
            settings.touchLockAppFilterMode = it
            pipeline.onTouchLockFilterChanged()
        } }
        serviceScope.launch { prefs.touchLockAppList.collect {
            settings.touchLockAppList = it
            pipeline.onTouchLockFilterChanged()
        } }
        serviceScope.launch { prefs.touchLockKeyCode.collect { keyCode ->
            val changed = keyCode != settings.touchLockKeyCode
            settings.touchLockKeyCode = keyCode
            if (changed) pipeline.onTouchLockKeyRebound()
        } }
        serviceScope.launch { prefs.dpadUpKeyCode.collect { settings.dpadUpKeyCode = it } }
        serviceScope.launch { prefs.dpadDownKeyCode.collect { settings.dpadDownKeyCode = it } }
        serviceScope.launch { prefs.dpadLeftKeyCode.collect { settings.dpadLeftKeyCode = it } }
        serviceScope.launch { prefs.dpadRightKeyCode.collect { settings.dpadRightKeyCode = it } }
        serviceScope.launch { prefs.dpadSelectKeyCode.collect { settings.dpadSelectKeyCode = it } }
        serviceScope.launch { prefs.openNotificationsKeyCode.collect { settings.openNotificationsKeyCode = it } }
        serviceScope.launch { prefs.openQuickSettingsKeyCode.collect { settings.openQuickSettingsKeyCode = it } }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isScreenOffReceiverRegistered) unregisterReceiver(screenOffReceiver)
        stopWatchingCalls()
        focusHighlightTracker.clear()
        pipeline.destroy()
        serviceScope.cancel()
    }

    override fun onInterrupt() {
    }
}
