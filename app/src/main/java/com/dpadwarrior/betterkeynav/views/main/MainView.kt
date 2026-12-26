package com.dpadwarrior.betterkeynav.views.main

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dpadwarrior.betterkeynav.accessibility.BetterKeyNavAccessibilityService
import com.dpadwarrior.betterkeynav.views.BetterKeyNavTheme
import com.dpadwarrior.betterkeynav.views.main.settings.AppFilterFeature
import com.dpadwarrior.betterkeynav.views.main.settings.AppFilterScreen
import com.dpadwarrior.betterkeynav.views.main.settings.DpadScreen
import com.dpadwarrior.betterkeynav.views.main.settings.FocusStop
import com.dpadwarrior.betterkeynav.views.main.settings.FocusStops
import com.dpadwarrior.betterkeynav.views.main.settings.GesturesScreen
import com.dpadwarrior.betterkeynav.views.main.settings.SettingsAction
import com.dpadwarrior.betterkeynav.views.main.settings.SettingsViewModel

private enum class Screen(val feature: AppFilterFeature? = null) {
    MAIN,
    GESTURES,
    DPAD_REMAPPING,
    FOCUS_HIGHLIGHT_APP_FILTER(AppFilterFeature.FOCUS_HIGHLIGHT),
    TOUCH_LOCK_APP_FILTER(AppFilterFeature.TOUCH_LOCK)
}

private val AppFilterFeature.screen: Screen
    get() = Screen.entries.first { it.feature == this }

private val AppFilterFeature.modeDescription: String
    get() = when (this) {
        AppFilterFeature.FOCUS_HIGHLIGHT -> "Which apps get the focus highlight"
        AppFilterFeature.TOUCH_LOCK -> "Which apps touch lock applies to. Touch still works in the others"
    }

class MainView : ComponentActivity() {
    private val settingsViewModel: SettingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BetterKeyNavTheme {
                val context = LocalContext.current
                var serviceEnabled by remember { mutableStateOf(false) }
                var screen by remember { mutableStateOf(Screen.MAIN) }
                val stops = remember { FocusStops() }
                // Where focus should go next on the main screen; MainScreen moves it there and
                // clears this. Set on resume and when coming back from a sub-screen.
                var pendingFocus by remember { mutableStateOf<FocusStop?>(null) }
                var hasResumed by remember { mutableStateOf(false) }
                // The setup button last used to leave for App info / Accessibility settings, and
                // whether the user has left that way since the last resume.
                var lastSetupStep by remember { mutableStateOf<FocusStop?>(null) }
                var setupTripPending by remember { mutableStateOf(false) }
                val mainScreenState = rememberSaveableStateHolder()
                val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
                // Android 13+ can grey out the service toggle for apps installed from an APK file.
                // Whether it did depends on how the installer worked, which we can't reliably
                // tell, so every 13+ user sees the (conditionally worded) restricted settings step.
                val showRestrictedSettingsStep = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

                val leaveSubScreen = {
                    screen = Screen.MAIN
                    pendingFocus = stops.lastFocused
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            val enabled = isAccessibilityServiceEnabled(context)
                            serviceEnabled = enabled
                            // Only on first launch or back from a setup trip: any other resume
                            // (e.g. the screen waking up) leaves focus where the user had it.
                            if (screen == Screen.MAIN && (!hasResumed || setupTripPending)) {
                                pendingFocus = nextFocusOnResume(
                                    serviceEnabled = enabled,
                                    showRestrictedSettingsStep = showRestrictedSettingsStep,
                                    lastSetupStep = lastSetupStep
                                )
                            }
                            hasResumed = true
                            setupTripPending = false
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                // Null while DataStore loads - only show once we know no style was ever stored.
                val showHintStyleOnboarding by settingsViewModel.showHintStyleOnboarding
                    .collectAsStateWithLifecycle()
                if (showHintStyleOnboarding == true) {
                    HintStyleOnboardingDialog(onSelect = settingsViewModel::setQuickJumpHintStyle)
                }

                val onAction: (SettingsAction) -> Unit = { action ->
                    when (action) {
                        is SettingsAction.OpenAppFilter -> screen = action.feature.screen
                        SettingsAction.OpenGestures -> screen = Screen.GESTURES
                        SettingsAction.OpenDpadRemapping -> screen = Screen.DPAD_REMAPPING
                        SettingsAction.OpenAccessibilitySettings -> {
                            lastSetupStep = FocusStop.SETUP_ACCESSIBILITY
                            setupTripPending = true
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }
                        SettingsAction.OpenAppInfo -> {
                            lastSetupStep = FocusStop.SETUP_APP_INFO
                            setupTripPending = true
                            startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", packageName, null)
                                )
                            )
                        }
                        else -> settingsViewModel.onAction(action)
                    }
                }

                when (val current = screen) {
                    // The state holder keeps MainScreen's scroll position while a sub-screen
                    // replaces it.
                    Screen.MAIN -> mainScreenState.SaveableStateProvider(Screen.MAIN.name) {
                        MainScreen(
                            serviceEnabled = serviceEnabled,
                            showRestrictedSettingsStep = showRestrictedSettingsStep,
                            settingsState = settingsState,
                            stops = stops,
                            onAction = onAction,
                            pendingFocus = pendingFocus,
                            onPendingFocusHandled = { pendingFocus = null }
                        )
                    }
                    Screen.GESTURES -> GesturesScreen(
                        state = settingsState,
                        onAction = onAction,
                        onBack = leaveSubScreen
                    )
                    Screen.DPAD_REMAPPING -> DpadScreen(
                        state = settingsState,
                        onAction = onAction,
                        onBack = leaveSubScreen
                    )
                    else -> {
                        val feature = checkNotNull(current.feature)
                        AppFilterScreen(
                            feature = feature,
                            modeDescription = feature.modeDescription,
                            mode = settingsState.appFilterMode(feature),
                            selectedPackages = settingsState.appFilterApps(feature),
                            onAction = onAction,
                            loadInstalledApps = settingsViewModel::loadInstalledApps,
                            onBack = leaveSubScreen
                        )
                    }
                }
            }
        }
    }
}

/**
 * Where focus goes on first launch and on coming back from App info / Accessibility settings.
 * While the service is off that's the setup card's next useful button: on Android 13+, step 2
 * after a trip to App info, and step 1 (Allow restricted settings) after Accessibility settings,
 * since coming back with the service still off usually means its toggle was greyed out. Once the
 * service is on, it's the first setting - never the master switch, where one stray Select would
 * turn everything off.
 */
private fun nextFocusOnResume(
    serviceEnabled: Boolean,
    showRestrictedSettingsStep: Boolean,
    lastSetupStep: FocusStop?
): FocusStop = when {
    serviceEnabled -> FocusStop.QUICK_JUMP_KEY
    !showRestrictedSettingsStep -> FocusStop.SETUP_ACCESSIBILITY
    lastSetupStep == FocusStop.SETUP_APP_INFO -> FocusStop.SETUP_ACCESSIBILITY
    else -> FocusStop.SETUP_APP_INFO
}

private fun isAccessibilityServiceEnabled(context: Context): Boolean {
    var accessibilityEnabled = 0
    val service = context.packageName + "/" + BetterKeyNavAccessibilityService::class.java.canonicalName
    try {
        accessibilityEnabled = Settings.Secure.getInt(
            context.contentResolver,
            Settings.Secure.ACCESSIBILITY_ENABLED
        )
    } catch (_: Settings.SettingNotFoundException) {
        // accessibility is not enabled
    }
    val stringColonSplitter = TextUtils.SimpleStringSplitter(':')
    if (accessibilityEnabled == 1) {
        val settingValue = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )
        if (settingValue != null) {
            stringColonSplitter.setString(settingValue)
            while (stringColonSplitter.hasNext()) {
                if (stringColonSplitter.next().equals(service, ignoreCase = true)) return true
            }
        }
    }
    return false
}
