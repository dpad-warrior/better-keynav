package com.dpadwarrior.betterkeynav.views.main.settings

import android.view.KeyEvent as AndroidKeyEvent
import android.view.ViewConfiguration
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
import com.dpadwarrior.betterkeynav.accessibility.HoldKey
import com.dpadwarrior.betterkeynav.shizuku.ShizukuState
import com.dpadwarrior.betterkeynav.views.dpadFocusHighlight
import kotlinx.coroutines.delay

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
    // The key that is down in the key area. Its UP ends the capture, or a hold would leave the
    // buttons with a key still pressed.
    var pressedKeyCode by remember { mutableStateOf<Int?>(null) }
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

    LaunchedEffect(pressedKeyCode) {
        val keyCode = pressedKeyCode ?: return@LaunchedEffect
        if (!target.canBeHeld) return@LaunchedEffect
        delay(ViewConfiguration.getLongPressTimeout().toLong())
        capturedKeyCode = HoldKey.of(keyCode)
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
                    text = when {
                        !isListening -> "Move up to press a different key."
                        target.canBeHeld -> "Press a key, or hold it to use a long press."
                        else -> "Press any key on your keyboard."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    // The longest one takes two lines: the dialog mustn't resize after a key.
                    minLines = if (target.canBeHeld) 2 else 1,
                    modifier = Modifier.fillMaxWidth()
                )
                Box(
                    modifier = Modifier
                        .dpadFocusHighlight()
                        .onFocusChanged {
                            pressedKeyCode = null
                            if (it.isFocused) isListening = true
                        }
                        .focusRequester(listenFocusRequester)
                        .focusable()
                        .onKeyEvent { event ->
                            if (!isListening) return@onKeyEvent false
                            val keyCode = event.nativeKeyEvent.keyCode
                            // Back stays Back, so the dialog can always be dismissed.
                            if (keyCode == AndroidKeyEvent.KEYCODE_BACK) return@onKeyEvent false
                            if (event.type == KeyEventType.KeyDown) {
                                if (event.nativeKeyEvent.repeatCount == 0) {
                                    capturedKeyCode = keyCode
                                    pressedKeyCode = keyCode
                                } else if (keyCode == pressedKeyCode && target.canBeHeld) {
                                    // Not a repeat of a key pressed elsewhere, like the arrow that led here.
                                    capturedKeyCode = HoldKey.of(keyCode)
                                }
                            } else if (event.type == KeyEventType.KeyUp && keyCode == pressedKeyCode) {
                                pressedKeyCode = null
                                isListening = false
                            }
                            true
                        }
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    KeyLabel(capturedKeyCode, textStyle = MaterialTheme.typography.headlineMedium)
                }
                // Same here, for a warning that appears.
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
            DialogButton("Set", { onConfirm(capturedKeyCode) }, Modifier.focusRequester(confirmFocusRequester))
        },
        dismissButton = {
            Row {
                DialogButton("Clear", { onConfirm(null) })
                DialogButton("Cancel", onDismiss)
            }
        }
    )
}

/** The warning [KeyBindingDialog] shows for [keyCode] when binding it to [target]. */
fun SettingsState.keyWarning(target: KeyBindingTarget, keyCode: Int): String? {
    val owner = KeyConflicts.ownersOf(keyCode, keyBindings, except = target).firstOrNull()
    if (owner != null) return "Already used by ${owner.label}. Set will remove it there."

    // A press can only be told from a hold by keeping it from the app, and only Shizuku gives it back.
    if (!HoldKey.isHold(keyCode) || shizukuState == ShizukuState.READY) return null
    val key = HoldKey.keyCodeOf(keyCode)
    val pressDoesSomething = keyBindings.any { (other, bound) -> other != target && bound == key }
    return if (pressDoesSomething) null else "Without Shizuku, pressing ${KeyNames.of(key)} won't reach your apps."
}
