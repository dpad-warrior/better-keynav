package com.dpadwarrior.betterkeynav.views.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dpadwarrior.betterkeynav.accessibility.QuickJumpHintStyle
import com.dpadwarrior.betterkeynav.views.BetterKeyNavTheme
import com.dpadwarrior.betterkeynav.views.dpadFocusHighlight

/**
 * First-run dialog asking which Quick Jump hint style to use. Picking an option saves it, which
 * is also what makes the dialog go away (it's only shown while no style is stored). Back or an
 * outside tap saves the default ([QuickJumpHintStyle.NUMBERS]) so the dialog doesn't come back
 * on every launch - the style can still be changed later in settings.
 *
 * Built for d-pad use: the first option is focused on open, both options use the app's d-pad
 * focus highlight, and Select/Enter activates the focused option.
 */
@Composable
fun HintStyleOnboardingDialog(onSelect: (QuickJumpHintStyle) -> Unit) {
    val firstOptionFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) { firstOptionFocusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = { onSelect(QuickJumpHintStyle.NUMBERS) },
        title = { Text("Pick a label style") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Quick Jump labels everything on screen with a key to press. " +
                        "You can change this later in settings.",
                    style = MaterialTheme.typography.bodyMedium
                )
                HintStyleOption(
                    title = "Numbers (0–9)",
                    description = "10 labels per page. Best if your keypad has number keys.",
                    onClick = { onSelect(QuickJumpHintStyle.NUMBERS) },
                    modifier = Modifier.focusRequester(firstOptionFocusRequester)
                )
                HintStyleOption(
                    title = "Letters (QWERTY, A–Z)",
                    description = "26 labels per page. Best on a full QWERTY keyboard.",
                    onClick = { onSelect(QuickJumpHintStyle.LETTERS) }
                )
            }
        },
        confirmButton = {}
    )
}

@Composable
private fun HintStyleOption(
    title: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // focusRequester / dpadFocusHighlight must sit before clickable (the focus target) so they
    // see its focus state.
    Column(
        modifier = modifier
            .fillMaxWidth()
            .dpadFocusHighlight()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HintStyleOnboardingDialogPreview() {
    BetterKeyNavTheme {
        HintStyleOnboardingDialog(onSelect = {})
    }
}
