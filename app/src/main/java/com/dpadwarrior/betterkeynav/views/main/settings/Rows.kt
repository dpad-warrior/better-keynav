package com.dpadwarrior.betterkeynav.views.main.settings

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.LocalRippleThemeConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.RippleDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp

/** Alpha for rows below a paused master switch: still editable, visibly not in effect. */
private const val DIMMED_ALPHA = 0.45f

/** The shapes of the row being composed, from its position in its [SettingsSection]. */
private val LocalRowShapes = compositionLocalOf<ListItemShapes?> { null }

/**
 * Shapes for row [index] of a group of [count] rows: large corners only at the group's ends.
 * Focus and checked state keep that same shape: the library's focused shape rounds all four
 * corners, which breaks the group outline, and the inset focus ring (see [ListFocusRing]) is
 * drawn on the current shape, so it follows the row's segmented corners too. A checked (switch
 * or checkbox) row's control already shows its state.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun groupedRowShapes(index: Int, count: Int): ListItemShapes {
    val shapes = ListItemDefaults.segmentedShapes(index, count)
    return remember(shapes) { shapes.copy(selectedShape = shapes.shape, focusedShape = shapes.shape) }
}

/**
 * Colors for a grouped row. The tiles sit on surfaceContainer (the segmented default is the same
 * surface as the screen, so the group wouldn't show), and checked rows keep the same neutral
 * colors so only the focused row stands out. [dimmed] fades the text for rows below a paused
 * master switch, which stay enabled and editable.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun groupedRowColors(dimmed: Boolean = false): ListItemColors {
    val scheme = MaterialTheme.colorScheme
    val alpha = if (dimmed) DIMMED_ALPHA else 1f
    return ListItemDefaults.segmentedColors(
        containerColor = scheme.surfaceContainer,
        contentColor = scheme.onSurface.copy(alpha = alpha),
        supportingContentColor = scheme.onSurfaceVariant.copy(alpha = alpha),
        leadingContentColor = scheme.onSurfaceVariant.copy(alpha = alpha),
        trailingContentColor = scheme.onSurfaceVariant.copy(alpha = alpha),
        disabledContainerColor = scheme.surfaceContainer,
        selectedContainerColor = scheme.surfaceContainer,
        selectedContentColor = scheme.onSurface.copy(alpha = alpha),
        selectedSupportingContentColor = scheme.onSurfaceVariant.copy(alpha = alpha),
        selectedLeadingContentColor = scheme.onSurfaceVariant.copy(alpha = alpha),
        selectedTrailingContentColor = scheme.onSurfaceVariant.copy(alpha = alpha)
    )
}

/**
 * Turns on Material 3's inset focus ring (RippleDefaults.InsetFocusRingThemeConfiguration) for
 * the list rows in [content]. SegmentedListItem's default focus indication is a ~10% state layer,
 * which is too faint to follow on the Titan 2's screen; the ring is the library's own stronger
 * indicator (2dp secondary + 3dp onSecondary strokes on the row's shape), not a custom overlay.
 *
 * The ring grows in with the theme's fastSpatialSpec and fades out with its fastEffectsSpec, so
 * during fast D-pad presses it lags and two rings show at once. The rows get a motion scheme
 * where both specs snap ([FocusSnapMotionScheme]): the ring is there on the first frame and gone
 * on the next, so only one ever shows. Nothing else in a row animates on focus (the focused
 * shape equals the resting one); controls inside a row get the theme's motion back via
 * [ThemeMotion].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ListFocusRing(content: @Composable () -> Unit) {
    val motionScheme = MaterialTheme.motionScheme
    val snapping = remember(motionScheme) { FocusSnapMotionScheme(motionScheme) }
    MaterialTheme(motionScheme = snapping) {
        CompositionLocalProvider(
            LocalRippleThemeConfiguration provides RippleDefaults.InsetFocusRingThemeConfiguration,
            content = content
        )
    }
}

/**
 * The theme's [base] motion with fastSpatialSpec and fastEffectsSpec snapping - see
 * [ListFocusRing].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private class FocusSnapMotionScheme(val base: MotionScheme) : MotionScheme by base {
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()

    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

/**
 * Restores the theme's own motion for [content] inside a [ListFocusRing] row, e.g. so a Switch
 * thumb still slides.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ThemeMotion(content: @Composable () -> Unit) {
    val motionScheme = MaterialTheme.motionScheme
    MaterialTheme(motionScheme = (motionScheme as? FocusSnapMotionScheme)?.base ?: motionScheme, content = content)
}

/** Spacing between the rows of a group. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
val RowGap = ListItemDefaults.SegmentedGap

/**
 * One settings row = exactly one D-pad focus stop, built on Material 3 Expressive's
 * [SegmentedListItem], whose own focused shape, state layer and colors show focus. Title, then an
 * optional [description] and [warning] under it; [trailing] (a key or value) on the right.
 *
 * With [checked] set the row uses the toggleable overload: Select anywhere on it toggles, and the
 * stock [Switch] is drawn but not separately focusable. A row that isn't [enabled] uses the
 * library's disabled state, which also takes it out of the D-pad order; its description says why.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingRow(
    stop: FocusStop,
    stops: FocusStops,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    warning: String? = null,
    checked: Boolean? = null,
    dimmed: Boolean = false,
    enabled: Boolean = true,
    trailing: @Composable () -> Unit = {}
) {
    val shapes = LocalRowShapes.current ?: groupedRowShapes(0, 1)
    val colors = groupedRowColors(dimmed)
    val rowModifier = modifier
        .fillMaxWidth()
        .onFocusChanged { stops.onFocusChanged(stop, it.isFocused) }
        .focusRequester(stops.requester(stop))
    val supporting: (@Composable () -> Unit)? = if (description != null || warning != null) {
        {
            Column {
                if (description != null) Text(description)
                if (warning != null) WarningText(warning)
            }
        }
    } else {
        null
    }
    val trailingAlpha = if (dimmed) Modifier.alpha(DIMMED_ALPHA) else Modifier
    if (checked != null) {
        SegmentedListItem(
            checked = checked,
            onCheckedChange = { onClick() },
            shapes = shapes,
            modifier = rowModifier,
            enabled = enabled,
            supportingContent = supporting,
            trailingContent = {
                ThemeMotion {
                    Switch(checked = checked, onCheckedChange = null, enabled = enabled, modifier = trailingAlpha)
                }
            },
            colors = colors
        ) {
            Text(title)
        }
    } else {
        SegmentedListItem(
            onClick = onClick,
            shapes = shapes,
            modifier = rowModifier,
            enabled = enabled,
            supportingContent = supporting,
            trailingContent = { Box(trailingAlpha) { trailing() } },
            colors = colors
        ) {
            Text(title)
        }
    }
}

/** A key conflict warning: the one place rows use a container color (errorContainer). */
@Composable
private fun WarningText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier
            .padding(top = 4.dp)
            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

/** A row showing the key bound to [target]; Select opens the binding dialog via [onEdit]. */
@Composable
fun KeyBindingRow(
    target: KeyBindingTarget,
    state: SettingsState,
    stops: FocusStops,
    title: String,
    description: String,
    onEdit: (KeyBindingTarget) -> Unit,
    dimmed: Boolean = false
) {
    val conflict = state.conflicts[target]
    val warning = conflict?.let { "Also used by ${it.label}" }
    SettingRow(
        stop = target.stop,
        stops = stops,
        title = title,
        description = description,
        warning = warning,
        onClick = { onEdit(target) },
        dimmed = dimmed
    ) {
        KeyLabel(state.keyCodeFor(target), warning = warning != null)
    }
}

/** A row that opens a sub-screen, with its current state ([summary]) under the title. */
@Composable
fun LinkRow(
    stop: FocusStop,
    stops: FocusStops,
    title: String,
    summary: String,
    onClick: () -> Unit,
    dimmed: Boolean = false
) {
    SettingRow(
        stop = stop,
        stops = stops,
        title = title,
        description = summary,
        onClick = onClick,
        dimmed = dimmed
    ) {
        Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * A row that opens the sub-screen of a whole section: [description] says what the section is,
 * [summary] shows its state at the trailing edge, and a conflict inside it is a warning under
 * the description.
 */
@Composable
fun SectionLinkRow(
    stop: FocusStop,
    stops: FocusStops,
    title: String,
    description: String,
    summary: SectionSummary,
    onClick: () -> Unit,
    dimmed: Boolean = false
) {
    SettingRow(
        stop = stop,
        stops = stops,
        title = title,
        description = description,
        warning = summary.conflict,
        onClick = onClick,
        dimmed = dimmed
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = summary.state,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Collects the rows of a [SettingsSection], so each can be given its place in the group. */
class SectionScope internal constructor() {
    internal val rows = mutableListOf<@Composable () -> Unit>()

    fun row(content: @Composable () -> Unit) {
        rows += content
    }
}

/**
 * A group of rows in one rounded container: each row is its own tile, with small gaps between
 * them and the larger corner radius only at the top and bottom of the group. [title], if given,
 * is an emphasized header in the primary color.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsSection(
    title: String?,
    modifier: Modifier = Modifier,
    content: SectionScope.() -> Unit
) {
    val rows = SectionScope().apply(content).rows
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 8.dp)
            )
        }
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(RowGap)
        ) {
            ListFocusRing {
                rows.forEachIndexed { index, row ->
                    CompositionLocalProvider(LocalRowShapes provides groupedRowShapes(index, rows.size)) { row() }
                }
            }
        }
    }
}

val KeyBindingTarget.stop: FocusStop
    get() = when (this) {
        KeyBindingTarget.QUICK_JUMP -> FocusStop.QUICK_JUMP_KEY
        KeyBindingTarget.CLICK_MODIFIER -> FocusStop.CLICK_MODIFIER
        KeyBindingTarget.JUMP_TO_FIRST -> FocusStop.JUMP_TO_FIRST
        KeyBindingTarget.JUMP_TO_LAST -> FocusStop.JUMP_TO_LAST
        KeyBindingTarget.TOUCH_LOCK -> FocusStop.TOUCH_LOCK_KEY
        KeyBindingTarget.SWIPE_MODE -> FocusStop.SWIPE_MODE_KEY
        KeyBindingTarget.SWIPE_MODIFIER -> FocusStop.SWIPE_MODIFIER
        KeyBindingTarget.TAP -> FocusStop.TAP
        KeyBindingTarget.SWIPE_UP -> FocusStop.SWIPE_UP
        KeyBindingTarget.SWIPE_DOWN -> FocusStop.SWIPE_DOWN
        KeyBindingTarget.SWIPE_LEFT -> FocusStop.SWIPE_LEFT
        KeyBindingTarget.SWIPE_RIGHT -> FocusStop.SWIPE_RIGHT
        KeyBindingTarget.PINCH_OUT -> FocusStop.PINCH_OUT
        KeyBindingTarget.PINCH_IN -> FocusStop.PINCH_IN
        KeyBindingTarget.ROTATE_CW -> FocusStop.ROTATE_CW
        KeyBindingTarget.ROTATE_CCW -> FocusStop.ROTATE_CCW
        KeyBindingTarget.DPAD_UP -> FocusStop.DPAD_UP
        KeyBindingTarget.DPAD_DOWN -> FocusStop.DPAD_DOWN
        KeyBindingTarget.DPAD_LEFT -> FocusStop.DPAD_LEFT
        KeyBindingTarget.DPAD_RIGHT -> FocusStop.DPAD_RIGHT
        KeyBindingTarget.DPAD_SELECT -> FocusStop.DPAD_SELECT
        KeyBindingTarget.OPEN_NOTIFICATIONS -> FocusStop.OPEN_NOTIFICATIONS
        KeyBindingTarget.OPEN_QUICK_SETTINGS -> FocusStop.OPEN_QUICK_SETTINGS
        KeyBindingTarget.DISMISS_HEADS_UP -> FocusStop.DISMISS_HEADS_UP
        KeyBindingTarget.CLEAR_MODIFIER -> FocusStop.CLEAR_MODIFIER
    }
