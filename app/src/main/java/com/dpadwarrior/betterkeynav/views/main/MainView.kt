package com.dpadwarrior.betterkeynav.views.main

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.dpadwarrior.betterkeynav.accessibility.BetterKeyNavAccessibilityService
import com.dpadwarrior.betterkeynav.views.BetterKeyNavTheme
import com.dpadwarrior.betterkeynav.views.main.settings.AppFilterFeature
import com.dpadwarrior.betterkeynav.views.main.settings.AppFilterScreen
import com.dpadwarrior.betterkeynav.views.main.settings.FocusStop
import com.dpadwarrior.betterkeynav.views.main.settings.FocusStops
import com.dpadwarrior.betterkeynav.views.main.settings.SettingsAction
import com.dpadwarrior.betterkeynav.views.main.settings.SettingsPage
import com.dpadwarrior.betterkeynav.views.main.settings.SettingsPageScreen
import com.dpadwarrior.betterkeynav.views.main.settings.SettingsViewModel
import kotlinx.coroutines.launch

private val AppFilterFeature.modeDescription: String
    get() = when (this) {
        AppFilterFeature.FOCUS_HIGHLIGHT -> "Which apps get the focus highlight"
        AppFilterFeature.TOUCH_LOCK -> "Which apps touch lock applies to. Touch still works in the others"
        AppFilterFeature.SIMULATED_TAP ->
            "Apps where Quick Jump touches the screen to click. The app then leaves D-pad mode " +
                "until the next arrow key"
        AppFilterFeature.OK_TOUCH ->
            "Apps where OK touches the middle of the focused item instead of clicking it"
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
                // What's open over the main screen: a page, and over it one of its app lists.
                var page by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
                var appFilter by rememberSaveable { mutableStateOf<AppFilterFeature?>(null) }
                val stops = remember { FocusStops() }
                // Where focus should go next on the main screen or page, which moves it there and
                // clears this. Set on resume, on opening a page and when coming back from one.
                var pendingFocus by remember { mutableStateOf<FocusStop?>(null) }
                var hasResumed by remember { mutableStateOf(false) }
                // The setup button last used to leave for App info / Accessibility settings, and
                // whether the user has left that way since the last resume.
                var lastSetupStep by remember { mutableStateOf<FocusStop?>(null) }
                var setupTripPending by remember { mutableStateOf(false) }
                val screenStates = rememberSaveableStateHolder()
                val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
                // Android 13+ can grey out the service toggle for apps installed from an APK file.
                // Whether it did depends on how the installer worked, which we can't reliably
                // tell, so every 13+ user sees the (conditionally worded) restricted settings step.
                val showRestrictedSettingsStep = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

                val leavePage = { left: SettingsPage ->
                    page = null
                    // Opens at the top next time.
                    screenStates.removeState(left.name)
                    pendingFocus = left.homeStop
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            val enabled = isAccessibilityServiceEnabled(context)
                            serviceEnabled = enabled
                            // Only on first launch or back from a setup trip: any other resume
                            // (e.g. the screen waking up) leaves focus where the user had it.
                            val openPage = page
                            if (openPage != null) {
                                if (!hasResumed) pendingFocus = openPage.stops.first()
                            } else if (!hasResumed || setupTripPending) {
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

                val saveBackup = rememberLauncherForActivityResult(
                    ActivityResultContracts.CreateDocument("text/plain")
                ) { file ->
                    if (file != null) lifecycleScope.launch {
                        val saved = settingsViewModel.saveBackup(file)
                        showMessage(if (saved) "Settings saved" else "Couldn't save the settings")
                    }
                }
                val restoreBackup = rememberLauncherForActivityResult(
                    ActivityResultContracts.OpenDocument()
                ) { file ->
                    if (file != null) lifecycleScope.launch {
                        val restored = settingsViewModel.restoreBackup(file)
                        showMessage(if (restored) "Settings restored" else "This isn't a DumbKeyNav backup")
                    }
                }

                val onAction: (SettingsAction) -> Unit = { action ->
                    when (action) {
                        is SettingsAction.OpenPage -> {
                            page = action.page
                            pendingFocus = action.page.stops.first()
                        }
                        is SettingsAction.OpenAppFilter -> appFilter = action.feature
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
                        // Any type of file: a backup sent through a chat may have lost its own.
                        SettingsAction.SaveBackup -> pickFile { saveBackup.launch("dumbkeynav-settings.txt") }
                        SettingsAction.RestoreBackup -> pickFile { restoreBackup.launch(arrayOf("*/*")) }
                        else -> settingsViewModel.onAction(action)
                    }
                }

                val currentPage = page
                val feature = appFilter
                // The state holder keeps a screen's scroll position while another replaces it.
                when {
                    feature != null -> AppFilterScreen(
                        feature = feature,
                        modeDescription = feature.modeDescription,
                        mode = settingsState.appFilterMode(feature),
                        selectedPackages = settingsState.appFilterApps(feature),
                        onAction = onAction,
                        loadInstalledApps = settingsViewModel::loadInstalledApps,
                        onBack = {
                            appFilter = null
                            pendingFocus = stops.lastFocused
                        }
                    )
                    currentPage != null -> screenStates.SaveableStateProvider(currentPage.name) {
                        SettingsPageScreen(
                            page = currentPage,
                            state = settingsState,
                            stops = stops,
                            onAction = onAction,
                            onBack = { leavePage(currentPage) },
                            pendingFocus = pendingFocus,
                            onPendingFocusHandled = { pendingFocus = null }
                        )
                    }
                    else -> screenStates.SaveableStateProvider("main") {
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
                }
            }
        }
    }

    private fun pickFile(launch: () -> Unit) {
        try {
            launch()
        } catch (_: ActivityNotFoundException) {
            showMessage("This phone has no file picker")
        }
    }

    private fun showMessage(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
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
    serviceEnabled -> FocusStop.PAGE_QUICK_JUMP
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
