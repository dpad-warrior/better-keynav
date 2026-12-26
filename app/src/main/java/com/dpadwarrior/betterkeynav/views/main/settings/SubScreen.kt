package com.dpadwarrior.betterkeynav.views.main.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * A settings section on its own screen: [title] in the top bar, then [content]: one or more
 * [SettingsSection]s of rows (each one focus stop). Focus starts on [firstFocus]; Back leaves in one press. Key
 * binding dialogs work as on the main screen.
 *
 * [stops] belongs to this screen, so the main screen's last focused row stays the section's own
 * row for the trip back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScreen(
    title: String,
    state: SettingsState,
    stops: FocusStops,
    firstFocus: FocusStop,
    fallbackFocus: FocusStop = firstFocus,
    onAction: (SettingsAction) -> Unit,
    onBack: () -> Unit,
    content: @Composable ColumnScope.(onEdit: (KeyBindingTarget) -> Unit) -> Unit
) {
    var editing by remember { mutableStateOf<KeyBindingTarget?>(null) }

    LaunchedEffect(Unit) {
        // Wait a frame so the rows are attached before focus is requested.
        withFrameNanos {}
        // The first row can be missing by now (a D-pad row when Shizuku went away).
        if (!stops.request(firstFocus)) stops.request(fallbackFocus)
    }

    BackHandler(onBack = onBack)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Text("<", style = MaterialTheme.typography.titleLarge)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp)
        ) {
            content { editing = it }
        }
    }

    editing?.let { EditKeyBindingDialog(it, state, onAction) { editing = null } }
}
