package com.dpadwarrior.betterkeynav.views.main.settings

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dpadwarrior.betterkeynav.R
import com.dpadwarrior.betterkeynav.views.BetterKeyNavTheme

/** One [page] of the settings, one D-pad focus stop per row. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPageScreen(
    page: SettingsPage,
    state: SettingsState,
    stops: FocusStops,
    onAction: (SettingsAction) -> Unit,
    onBack: () -> Unit,
    pendingFocus: FocusStop? = null,
    onPendingFocusHandled: () -> Unit = {}
) {
    var editing by remember { mutableStateOf<KeyBindingTarget?>(null) }

    BackHandler(onBack = onBack)

    LaunchedEffect(pendingFocus) {
        val stop = pendingFocus ?: return@LaunchedEffect
        // Wait a frame so the rows are attached before focus is requested.
        withFrameNanos {}
        // The first row can be off, like the D-pad switch without Shizuku.
        stops.requestFirst(listOf(stop) + page.stops.filter(state::shows))
        onPendingFocusHandled()
    }

    // Back on the first row, whatever is above it shows again too: nothing there takes focus.
    val scrollState = rememberScrollState()
    val isOnFirstRow = stops.lastFocused == page.stops.firstOrNull(state::shows)
    LaunchedEffect(isOnFirstRow) { if (isOnFirstRow) scrollState.animateScrollTo(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(page.title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(bottom = 8.dp)
        ) {
            page.intro?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = SettingsMargin, end = SettingsMargin, bottom = 12.dp)
                )
            }
            for (section in page.sections) {
                section.title?.let { CategoryTitle(it) }
                for (stop in section.stops.filter(state::shows)) {
                    key(stop) { SettingsPageRow(stop, state, stops, onAction, onEdit = { editing = it }) }
                }
            }
        }
    }

    editing?.let { target ->
        KeyBindingDialog(
            target = target,
            currentKeyCode = state.keyCodeFor(target),
            warningFor = { state.keyWarning(target, it) },
            onDismiss = { editing = null },
            onConfirm = { keyCode ->
                onAction(SettingsAction.SetKey(target, keyCode))
                editing = null
            }
        )
    }
}

/** The main screen's rows. */
@Composable
fun SettingsHome(state: SettingsState, stops: FocusStops, onAction: (SettingsAction) -> Unit) {
    for (group in HomeGroup.entries) {
        CategoryTitle(group.title)
        for (stop in group.stops) {
            val page = SettingsPage.entries.firstOrNull { it.homeStop == stop }
            if (page == null) {
                // No key among these: those have a page.
                SettingsPageRow(stop, state, stops, onAction, onEdit = {})
            } else {
                SettingRow(
                    stop = stop,
                    stops = stops,
                    icon = page.icon,
                    title = page.title,
                    description = page.summary,
                    warning = if (page.hasConflict(state)) "A key is used twice" else null,
                    trailing = page.key?.let { { KeyCap(state.keyCodeFor(it)) } },
                    onClick = { onAction(SettingsAction.OpenPage(page)) }
                )
            }
        }
    }
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun SettingsPageScreenPreview() {
    BetterKeyNavTheme {
        val state = SettingsState(quickJump = KeyEvent.KEYCODE_M, dpadUp = KeyEvent.KEYCODE_M)
        SettingsPageScreen(
            page = SettingsPage.QUICK_JUMP,
            state = state.copy(conflicts = KeyConflicts.find(state.keyBindings)),
            stops = remember { FocusStops() },
            onAction = {},
            onBack = {}
        )
    }
}
