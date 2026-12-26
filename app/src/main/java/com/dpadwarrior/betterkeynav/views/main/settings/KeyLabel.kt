package com.dpadwarrior.betterkeynav.views.main.settings

import android.view.KeyEvent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.dpadwarrior.betterkeynav.views.BetterKeyNavTheme

/**
 * A bound key as plain text ("Alt", "M") in the primary color, "Not set" when nothing is bound,
 * or in the error color when [warning] (the key is also bound to something else).
 */
@Composable
fun KeyLabel(
    keyCode: Int?,
    modifier: Modifier = Modifier,
    warning: Boolean = false,
    textStyle: TextStyle = MaterialTheme.typography.labelLarge
) {
    Text(
        text = keyCode?.let { KeyNames.of(it) } ?: "Not set",
        style = textStyle,
        color = when {
            keyCode == null -> MaterialTheme.colorScheme.onSurfaceVariant
            warning -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.primary
        },
        textAlign = TextAlign.Center,
        maxLines = 2,
        modifier = modifier
    )
}

@Preview(showBackground = true)
@Composable
private fun KeyLabelPreview() {
    BetterKeyNavTheme {
        Column {
            KeyLabel(KeyEvent.KEYCODE_ALT_LEFT)
            KeyLabel(KeyEvent.KEYCODE_M, warning = true)
            KeyLabel(null)
        }
    }
}
