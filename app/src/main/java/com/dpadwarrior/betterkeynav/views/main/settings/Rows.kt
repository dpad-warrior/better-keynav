package com.dpadwarrior.betterkeynav.views.main.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Alpha for rows below a paused master switch: still editable, visibly not in effect. */
private const val DIMMED_ALPHA = 0.45f

/** The side margin of everything on a settings screen, as in Android's own Settings. */
val SettingsMargin = 24.dp

/**
 * The grey background Android's Settings gives the focused row. It's drawn here, not left to the
 * ripple, whose focus state fades in and out: during fast D-pad presses two rows would show it.
 */
fun Modifier.focusedRowBackground(interactionSource: MutableInteractionSource): Modifier = composed {
    val focused by interactionSource.collectIsFocusedAsState()
    if (focused) background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)) else this
}

/**
 * How a row looks, whatever pressing it does: a title, the setting's current [value] and a line
 * about it under that, and an optional icon before and control after them. Same sizes and margins
 * as Android's Settings.
 */
@Composable
fun PreferenceLayout(
    title: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    summary: String? = null,
    warning: String? = null,
    titleMaxLines: Int = Int.MAX_VALUE,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = SettingsMargin, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        leading?.invoke()
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = 0.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = titleMaxLines,
                overflow = TextOverflow.Ellipsis
            )
            if (value != null) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (warning != null) {
                Text(
                    text = warning,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        trailing?.invoke()
    }
}

/**
 * One settings row = exactly one D-pad focus stop. With [checked] set it's a switch row: Select
 * anywhere on it toggles, and the [Switch] is drawn but not separately focusable. A row that isn't
 * [enabled] is out of the D-pad order; its [description] says why. [trailing] goes where the
 * switch would.
 */
@Composable
fun SettingRow(
    stop: FocusStop,
    stops: FocusStops,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    value: String? = null,
    description: String? = null,
    warning: String? = null,
    checked: Boolean? = null,
    trailing: (@Composable () -> Unit)? = null,
    dimmed: Boolean = false,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val press = if (checked != null) {
        Modifier.toggleable(checked, interactionSource, ripple(), enabled, Role.Switch) { onClick() }
    } else {
        Modifier.clickable(interactionSource, ripple(), enabled, onClick = onClick)
    }
    PreferenceLayout(
        title = title,
        value = value,
        summary = description,
        warning = warning,
        modifier = modifier
            .onFocusChanged { stops.onFocusChanged(stop, it.isFocused) }
            .focusRequester(stops.requester(stop))
            .focusedRowBackground(interactionSource)
            .then(press)
            .alpha(if (dimmed || !enabled) DIMMED_ALPHA else 1f),
        leading = icon?.let {
            {
                Icon(
                    painterResource(it),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        trailing = checked?.let { { Switch(checked = it, onCheckedChange = null, enabled = enabled) } } ?: trailing
    )
}

/** The switch for the whole app, as the bar Android's Settings puts on top of a feature's page. */
@Composable
fun MainSwitchBar(
    stop: FocusStop,
    stops: FocusStops,
    title: String,
    checked: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(28.dp)
    val scheme = MaterialTheme.colorScheme
    val content = if (checked) scheme.onPrimaryContainer else scheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .onFocusChanged { stops.onFocusChanged(stop, it.isFocused) }
            .focusRequester(stops.requester(stop))
            .clip(shape)
            .background(if (checked) scheme.primaryContainer else scheme.surfaceContainerHighest)
            .focusedRowBackground(interactionSource)
            .toggleable(checked, interactionSource, ripple(), role = Role.Switch) { onClick() }
            .heightIn(min = 64.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 24.sp, letterSpacing = 0.sp),
            color = content,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** The key bound to something, drawn like a key; plain text while there is none. */
@Composable
fun KeyCap(keyCode: Int?) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    Text(
        text = keyCode?.let { KeyNames.of(it) } ?: "Not set",
        style = if (keyCode != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
        color = if (keyCode != null) scheme.onSurface else scheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .widthIn(min = 40.dp, max = 140.dp)
            .then(
                if (keyCode == null) Modifier
                else Modifier
                    .background(scheme.surfaceContainerHighest, shape)
                    .border(1.dp, scheme.outline, shape)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
    )
}

/** A row showing the key bound to [target]; Select opens the binding dialog via [onEdit]. */
@Composable
fun KeyBindingRow(
    target: KeyBindingTarget,
    state: SettingsState,
    stops: FocusStops,
    title: String,
    onEdit: (KeyBindingTarget) -> Unit,
    description: String? = null,
    dimmed: Boolean = false
) {
    SettingRow(
        stop = target.stop,
        stops = stops,
        title = title,
        description = description,
        trailing = { KeyCap(state.keyCodeFor(target)) },
        warning = state.conflicts[target]?.let { "Also used by ${it.label}" },
        onClick = { onEdit(target) },
        dimmed = dimmed
    )
}

/** A row that opens a sub-screen, with its current state ([value]) under the title. */
@Composable
fun LinkRow(
    stop: FocusStop,
    stops: FocusStops,
    title: String,
    value: String,
    onClick: () -> Unit,
    description: String? = null,
    dimmed: Boolean = false
) {
    SettingRow(
        stop = stop,
        stops = stops,
        title = title,
        value = value,
        description = description,
        onClick = onClick,
        dimmed = dimmed
    )
}

/**
 * A row with one value out of [options], shown under the title. Select opens the list of them,
 * with [description] on top.
 */
@Composable
fun <T> ChoiceRow(
    stop: FocusStop,
    stops: FocusStops,
    title: String,
    description: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    dimmed: Boolean = false
) {
    var open by remember { mutableStateOf(false) }
    SettingRow(
        stop = stop,
        stops = stops,
        title = title,
        value = label(selected),
        onClick = { open = true },
        dimmed = dimmed
    )
    if (open) {
        ChoiceDialog(
            title = title,
            description = description,
            options = options,
            selected = selected,
            label = label,
            onSelect = {
                open = false
                onSelect(it)
            },
            onDismiss = { open = false }
        )
    }
}

/** Android's list of radio buttons: picking one applies it and closes the dialog. */
@Composable
fun <T> ChoiceDialog(
    title: String,
    description: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    val selectedRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { selectedRequester.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                for (option in options) {
                    val interactionSource = remember { MutableInteractionSource() }
                    val isSelected = option == selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (isSelected) Modifier.focusRequester(selectedRequester) else Modifier)
                            .clip(RoundedCornerShape(8.dp))
                            .focusedRowBackground(interactionSource)
                            .selectable(isSelected, interactionSource, ripple(), role = Role.RadioButton) {
                                onSelect(option)
                            }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        RadioButton(selected = isSelected, onClick = null)
                        Text(
                            text = label(option),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = { DialogButton("Cancel", onDismiss) }
    )
}

/** A dialog's text button, with a focused state that's easy to see. */
@Composable
fun DialogButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    TextButton(
        onClick = onClick,
        modifier = modifier,
        interactionSource = interactionSource,
        colors = ButtonDefaults.textButtonColors(
            containerColor = if (focused) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent
        )
    ) {
        Text(label)
    }
}

@Composable
fun CategoryTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = SettingsMargin, end = SettingsMargin, top = 24.dp, bottom = 8.dp)
            .semantics { heading() }
    )
}

val KeyBindingTarget.stop: FocusStop
    get() = when (this) {
        KeyBindingTarget.QUICK_JUMP -> FocusStop.QUICK_JUMP_KEY
        KeyBindingTarget.CLICK_MODIFIER -> FocusStop.CLICK_MODIFIER
        KeyBindingTarget.JUMP_TO_FIRST -> FocusStop.JUMP_TO_FIRST
        KeyBindingTarget.JUMP_TO_LAST -> FocusStop.JUMP_TO_LAST
        KeyBindingTarget.OK -> FocusStop.OK_KEY
        KeyBindingTarget.TOUCH_LOCK -> FocusStop.TOUCH_LOCK_KEY
        KeyBindingTarget.GESTURE -> FocusStop.GESTURE_KEY
        KeyBindingTarget.POINTER -> FocusStop.POINTER_KEY
        KeyBindingTarget.DPAD_UP -> FocusStop.DPAD_UP
        KeyBindingTarget.DPAD_DOWN -> FocusStop.DPAD_DOWN
        KeyBindingTarget.DPAD_LEFT -> FocusStop.DPAD_LEFT
        KeyBindingTarget.DPAD_RIGHT -> FocusStop.DPAD_RIGHT
        KeyBindingTarget.DPAD_SELECT -> FocusStop.DPAD_SELECT
        KeyBindingTarget.OPEN_NOTIFICATIONS -> FocusStop.OPEN_NOTIFICATIONS
        KeyBindingTarget.OPEN_QUICK_SETTINGS -> FocusStop.OPEN_QUICK_SETTINGS
    }
