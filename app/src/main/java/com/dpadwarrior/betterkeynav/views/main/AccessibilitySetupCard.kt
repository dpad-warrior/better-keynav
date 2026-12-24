package com.dpadwarrior.betterkeynav.views.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dpadwarrior.betterkeynav.R
import com.dpadwarrior.betterkeynav.views.BetterKeyNavTheme
import com.dpadwarrior.betterkeynav.views.dpadFocusHighlight

private const val ENABLE_SERVICE_TEXT =
    "Turn on DumbKeyNav in Accessibility settings to enable all its features."

/**
 * Shown while the accessibility service is off: a setup notice with a button to Accessibility
 * settings. Nothing works until this is done, so it uses the primary container to stand out -
 * but it's a setup step, not an error, so not error red.
 *
 * With [showRestrictedSettingsStep] (Android 13+) it becomes two numbered steps, since Android
 * can grey out the service toggle for apps installed from an APK file until "Allow restricted
 * settings" is chosen on the app's App info page. There's no public API to tell whether that
 * applies or has been done, so step 1 is always shown; the whole card goes away once the service
 * is enabled.
 */
@Composable
fun AccessibilitySetupCard(
    showRestrictedSettingsStep: Boolean,
    onOpenAppInfoClick: () -> Unit,
    onOpenAccessibilitySettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    appInfoButtonModifier: Modifier = Modifier,
    accessibilitySettingsButtonModifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            NoticeHeader()
            if (showRestrictedSettingsStep) {
                SetupStep(
                    number = 1,
                    label = "Required on Android 13+",
                    text = "Open App info, tap the three-dot menu at the top right and choose " +
                        "Allow restricted settings. Not there? Try step 2 once, then come back.",
                    buttonLabel = "Open App info",
                    onClick = onOpenAppInfoClick,
                    buttonModifier = appInfoButtonModifier
                )
                SetupStep(
                    number = 2,
                    text = ENABLE_SERVICE_TEXT,
                    buttonLabel = "Open Accessibility settings",
                    onClick = onOpenAccessibilitySettingsClick,
                    buttonModifier = accessibilitySettingsButtonModifier
                )
            } else {
                Text(
                    text = ENABLE_SERVICE_TEXT,
                    style = MaterialTheme.typography.bodyMedium
                )
                StepButton(
                    label = "Open Accessibility settings",
                    onClick = onOpenAccessibilitySettingsClick,
                    modifier = accessibilitySettingsButtonModifier
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NoticeHeader() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_info),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Text(
            text = "Accessibility access needed",
            style = MaterialTheme.typography.titleMediumEmphasized
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SetupStep(
    number: Int,
    text: String,
    buttonLabel: String,
    onClick: () -> Unit,
    label: String? = null,
    buttonModifier: Modifier = Modifier
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number.toString(),
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onPrimary
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(text = text, style = MaterialTheme.typography.bodyMedium)
            StepButton(label = buttonLabel, onClick = onClick, modifier = buttonModifier)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StepButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // dpadFocusHighlight goes in the button's modifier so it sits before the button's own
    // clickable (the focus target) and sees its focus state. So does [modifier], which the
    // caller uses to move focus to the button.
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = Modifier.dpadFocusHighlight().then(modifier)
    ) {
        Text(label)
    }
}

@Preview(showBackground = true)
@Composable
private fun AccessibilitySetupCardPreview() {
    BetterKeyNavTheme {
        AccessibilitySetupCard(
            showRestrictedSettingsStep = false,
            onOpenAppInfoClick = {},
            onOpenAccessibilitySettingsClick = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun AccessibilitySetupCardRestrictedPreview() {
    BetterKeyNavTheme {
        AccessibilitySetupCard(
            showRestrictedSettingsStep = true,
            onOpenAppInfoClick = {},
            onOpenAccessibilitySettingsClick = {}
        )
    }
}
