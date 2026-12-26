package com.dpadwarrior.betterkeynav.views.main.settings

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.dpadwarrior.betterkeynav.accessibility.BetterKeyNavAccessibilityService
import com.dpadwarrior.betterkeynav.views.dpadFocusHighlight

/**
 * Captures one hardware key for [target]. While the key area is focused the accessibility
 * service passes every key through untouched, so even a key that's remapped or bound to
 * something else can be captured. Once a key is caught, focus moves to Set and the service is
 * back to normal, so remapped D-pad keys can reach Clear / Cancel / Set; moving back up to the
 * key area listens again.
 *
 * [warningFor] explains what's wrong with a captured key (already used elsewhere), or returns
 * null.
 */
@Composable
fun KeyBindingDialog(
    target: KeyBindingTarget,
    currentKeyCode: Int?,
    warningFor: (Int) -> String?,
    onDismiss: () -> Unit,
    onConfirm: (Int?) -> Unit
) {
    var capturedKeyCode by remember { mutableStateOf(currentKeyCode) }
    var isListening by remember { mutableStateOf(true) }
    val listenFocusRequester = remember { FocusRequester() }
    val confirmFocusRequester = remember { FocusRequester() }

    DisposableEffect(isListening) {
        BetterKeyNavAccessibilityService.isCapturingKey = isListening
        onDispose { BetterKeyNavAccessibilityService.isCapturingKey = false }
    }

    LaunchedEffect(isListening) {
        if (isListening) listenFocusRequester.requestFocus()
        else confirmFocusRequester.requestFocus()
    }

    val warning = capturedKeyCode?.let(warningFor)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set key for ${target.label}") },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isListening) "Press any key on your keyboard." else "Move up to press a different key.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Box(
                    modifier = Modifier
                        .dpadFocusHighlight()
                        .onFocusChanged { if (it.isFocused) isListening = true }
                        .focusRequester(listenFocusRequester)
                        .focusable()
                        .onKeyEvent { event ->
                            if (!isListening || event.type != KeyEventType.KeyDown) return@onKeyEvent false
                            val keyCode = event.nativeKeyEvent.keyCode
                            // Back stays Back, so the dialog can always be dismissed.
                            if (keyCode == AndroidKeyEvent.KEYCODE_BACK) return@onKeyEvent false
                            capturedKeyCode = keyCode
                            isListening = false
                            true
                        }
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    KeyLabel(capturedKeyCode, textStyle = MaterialTheme.typography.headlineMedium)
                }
                // Reserves two lines so a warning appearing doesn't resize the dialog.
                Text(
                    text = warning.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    minLines = 2,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(capturedKeyCode) },
                modifier = Modifier.dpadFocusHighlight().focusRequester(confirmFocusRequester)
            ) {
                Text("Set")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onConfirm(null) }, modifier = Modifier.dpadFocusHighlight()) {
                    Text("Clear")
                }
                TextButton(onClick = onDismiss, modifier = Modifier.dpadFocusHighlight()) {
                    Text("Cancel")
                }
            }
        }
    )
}

/**
 * The warning [KeyBindingDialog] shows for [keyCode] when binding it to [target]: every action
 * Set will unbind, hidden ones marked as such.
 */
fun SettingsState.keyWarning(target: KeyBindingTarget, keyCode: Int): String? {
    val owners = keyOwners(target, keyCode)
    if (owners.isEmpty()) return null
    val hidden = KeyConflicts.inactiveTargets(swipeTrigger)
    val names = owners.joinToString(", ") {
        if (it in hidden) "${it.label} (hidden while swiping with ${swipeTrigger.label})" else it.label
    }
    return "Already used by $names. Set will remove it there."
}
