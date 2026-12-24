package com.dpadwarrior.betterkeynav.views.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dpadwarrior.betterkeynav.views.BetterKeyNavTheme
import com.dpadwarrior.betterkeynav.views.main.settings.FocusStop
import com.dpadwarrior.betterkeynav.views.main.settings.FocusStops
import com.dpadwarrior.betterkeynav.views.main.settings.MainSwitchBar
import com.dpadwarrior.betterkeynav.views.main.settings.SettingsAction
import com.dpadwarrior.betterkeynav.views.main.settings.SettingsList
import com.dpadwarrior.betterkeynav.views.main.settings.SettingsState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    serviceEnabled: Boolean,
    showRestrictedSettingsStep: Boolean,
    settingsState: SettingsState,
    stops: FocusStops,
    onAction: (SettingsAction) -> Unit,
    modifier: Modifier = Modifier,
    pendingFocus: FocusStop? = null,
    onPendingFocusHandled: () -> Unit = {}
) {
    LaunchedEffect(pendingFocus) {
        val stop = pendingFocus ?: return@LaunchedEffect
        // Wait a frame so rows composed in this same pass (e.g. right after the setup card
        // went away) are attached before focus is requested.
        withFrameNanos {}
        if (!stops.request(stop)) stops.request(FocusStop.QUICK_JUMP_KEY)
        onPendingFocusHandled()
    }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("DumbKeyNav") }) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp)
        ) {
            if (!serviceEnabled) {
                AccessibilitySetupCard(
                    showRestrictedSettingsStep = showRestrictedSettingsStep,
                    onOpenAppInfoClick = { onAction(SettingsAction.OpenAppInfo) },
                    onOpenAccessibilitySettingsClick = { onAction(SettingsAction.OpenAccessibilitySettings) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    appInfoButtonModifier = Modifier.focusStop(FocusStop.SETUP_APP_INFO, stops),
                    accessibilitySettingsButtonModifier = Modifier.focusStop(FocusStop.SETUP_ACCESSIBILITY, stops)
                )
                Spacer(modifier = Modifier.height(8.dp))
            } else {
                MainSwitchBar(
                    stop = FocusStop.MASTER_SWITCH,
                    stops = stops,
                    title = "Use DumbKeyNav",
                    checked = settingsState.appEnabled,
                    onClick = { onAction(SettingsAction.SetAppEnabled(!settingsState.appEnabled)) }
                )
            }

            SettingsList(state = settingsState, stops = stops, onAction = onAction)
        }
    }
}

private fun Modifier.focusStop(stop: FocusStop, stops: FocusStops): Modifier =
    onFocusChanged { stops.onFocusChanged(stop, it.isFocused) }
        .focusRequester(stops.requester(stop))

@Preview(showBackground = true, widthDp = 360, heightDp = 400)
@Composable
fun MainScreenPreview() {
    BetterKeyNavTheme {
        MainScreen(
            serviceEnabled = true,
            showRestrictedSettingsStep = false,
            settingsState = SettingsState(),
            stops = remember { FocusStops() },
            onAction = {}
        )
    }
}
