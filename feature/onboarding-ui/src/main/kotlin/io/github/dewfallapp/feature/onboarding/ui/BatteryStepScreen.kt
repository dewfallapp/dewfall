package io.github.dewfallapp.feature.onboarding.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.dewfallapp.core.designsystem.R as DesignR
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.designsystem.theme.ReadableWidth
import io.github.dewfallapp.feature.onboarding.logic.BatterySetup
import io.github.dewfallapp.feature.onboarding.logic.BatteryStepText
import io.github.dewfallapp.feature.onboarding.logic.DoneLine

/** The circle around a step's number, as in the "Onboarding 4, battery setup" frame. */
private val StepNumberSize = 24.dp

/** The smallest height of the bottom buttons, Material's 48dp touch target and more. */
private val BottomButtonHeight = 56.dp

/** The space between the check glyph and the done card's text, as the frame has it. */
private val CheckGap = 24.dp

/**
 * The battery step, after the design's "Onboarding 4, battery setup" and "Flow 1: battery setting
 * done" frames, without their step counter, because it is onboarding's only step. It is stateless:
 * [canRunOvernight] is null before the first read of the battery setting, when it shows only its
 * heading and text, false when it shows [setup]'s steps with "Open battery setting"
 * ([onOpenSetting]), and true when it shows the done card. On the first launch, [mode] adds "Skip
 * for now" under the steps and Finish under the done card, and no back arrow; opened from Settings,
 * it adds the frame's back arrow at its top left and no other button.
 *
 * Its background fills the window behind the system bars. Its content sits inside the safe drawing
 * area, in one column at most [ReadableWidth] wide. The text scrolls, and the buttons stay at the
 * bottom.
 */
@Composable
internal fun BatteryStepScreen(
    canRunOvernight: Boolean?,
    setup: BatterySetup,
    onOpenSetting: () -> Unit,
    mode: StepMode,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(modifier = Modifier.widthIn(max = ReadableWidth).fillMaxWidth()) {
                if (mode is StepMode.FromSettings) BackRow(onBack = mode.onBack)
                Explanation(canRunOvernight, setup)
                when (canRunOvernight) {
                    null -> Unit
                    false -> {
                        StepsButtons(
                            onOpenSetting = onOpenSetting,
                            onSkip = (mode as? StepMode.Onboarding)?.onEnd,
                        )
                    }
                    true -> if (mode is StepMode.Onboarding) FinishButton(onFinish = mode.onEnd)
                }
            }
        }
    }
}

/** The heading, the text, and the card for [canRunOvernight], which scroll together. */
@Composable
private fun ColumnScope.Explanation(canRunOvernight: Boolean?, setup: BatterySetup) {
    Column(
        modifier =
            Modifier.weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DewfallSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DewfallSpacing.lg),
    ) {
        Text(
            text = stringResource(R.string.onboarding_battery_title),
            style = MaterialTheme.typography.displayMedium,
            modifier = Modifier.padding(top = DewfallSpacing.lg).semantics { heading() },
        )
        Text(
            text = stringResource(R.string.onboarding_battery_intro),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (canRunOvernight) {
            null -> Unit
            false -> StepsCard(setup.steps)
            true -> DoneCard(setup.doneLine)
        }
    }
}

/** The cards' look, as the frames have it: [color] in [shape], with the cards' padding. */
private fun Modifier.card(shape: Shape, color: Color): Modifier =
    fillMaxWidth().clip(shape).background(color).padding(DewfallSpacing.md)

/** "On the next screen", with the numbered [steps] and the note under them. */
@Composable
private fun StepsCard(steps: List<BatteryStepText>) {
    Column(
        modifier =
            Modifier.card(
                MaterialTheme.shapes.large,
                MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        verticalArrangement = Arrangement.spacedBy(DewfallSpacing.md - DewfallSpacing.xs),
    ) {
        Text(
            text = stringResource(R.string.onboarding_battery_steps_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() },
        )
        for ((index, step) in steps.withIndex()) {
            Step(number = index + 1, text = stringResource(step.text()))
        }
        Text(
            text = stringResource(R.string.onboarding_battery_wording_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * One numbered step, which a screen reader reads as one item, such as "1, Tap App battery usage.".
 * The circle grows with the font size, as ChannelEmblem does, so the number always fits and the
 * circle stays round.
 */
@Composable
private fun Step(number: Int, text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.md - DewfallSpacing.xs),
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        val circle = StepNumberSize * LocalDensity.current.fontScale.coerceAtLeast(1f)
        Box(
            modifier =
                Modifier.size(circle)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = number.toString(), style = MaterialTheme.typography.labelMedium)
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
    }
}

/** "Dewfall can run overnight", with the check glyph beside it and [line] under it. */
@Composable
private fun DoneCard(line: DoneLine) {
    Row(
        modifier =
            Modifier.card(
                    MaterialTheme.shapes.large,
                    MaterialTheme.colorScheme.surfaceContainerLow,
                )
                .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(CheckGap),
    ) {
        Icon(
            painter = painterResource(DesignR.drawable.ic_check),
            // The glyph sits next to its own words, as the design system's Iconography allows.
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.onboarding_battery_done_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(line.text()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "Open battery setting" with its glyph, and "Skip for now" under it when there is [onSkip]. */
@Composable
private fun StepsButtons(onOpenSetting: () -> Unit, onSkip: (() -> Unit)?) {
    BottomArea {
        Button(
            onClick = onOpenSetting,
            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
            modifier = Modifier.fillMaxWidth().heightIn(min = BottomButtonHeight),
        ) {
            Icon(
                painter = painterResource(DesignR.drawable.ic_battery_charging_full),
                // The glyph sits next to the button's word, as the design system's Iconography
                // allows.
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.IconSize),
            )
            Text(
                text = stringResource(R.string.onboarding_battery_open),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = ButtonDefaults.IconSpacing),
            )
        }
        if (onSkip != null) {
            TextButton(
                onClick = onSkip,
                modifier = Modifier.fillMaxWidth().heightIn(min = BottomButtonHeight),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_battery_skip),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

/** Finish, once Dewfall can run overnight. */
@Composable
private fun FinishButton(onFinish: () -> Unit) {
    BottomArea {
        Button(
            onClick = onFinish,
            modifier = Modifier.fillMaxWidth().heightIn(min = BottomButtonHeight),
        ) {
            Text(
                text = stringResource(R.string.onboarding_battery_finish),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

/** The area under the scrolling text, which holds the step's buttons. */
@Composable
private fun BottomArea(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = DewfallSpacing.lg, vertical = DewfallSpacing.md),
        verticalArrangement = Arrangement.spacedBy(DewfallSpacing.sm),
        content = content,
    )
}

/** The string resource of a step. */
@StringRes
private fun BatteryStepText.text(): Int =
    when (this) {
        BatteryStepText.TAP_APP_BATTERY_USAGE -> R.string.onboarding_battery_step_app_battery_usage
        BatteryStepText.TAP_ALLOW_BACKGROUND_USAGE -> {
            R.string.onboarding_battery_step_allow_background_usage
        }
        BatteryStepText.IF_ALLOW_BACKGROUND_USAGE -> {
            R.string.onboarding_battery_step_if_allow_background_usage
        }
        BatteryStepText.TAP_BATTERY -> R.string.onboarding_battery_step_battery
        BatteryStepText.CHOOSE_UNRESTRICTED -> R.string.onboarding_battery_step_unrestricted
        BatteryStepText.CHOOSE_UNRESTRICTED_SWITCH_FIRST -> {
            R.string.onboarding_battery_step_unrestricted_switch_first
        }
        BatteryStepText.TAP_NOT_OPTIMIZED -> R.string.onboarding_battery_step_not_optimized
        BatteryStepText.TAP_DEWFALL -> R.string.onboarding_battery_step_dewfall
        BatteryStepText.CHOOSE_DONT_OPTIMIZE -> R.string.onboarding_battery_step_dont_optimize
    }

/** The string resource of the done card's line. */
@StringRes
private fun DoneLine.text(): Int =
    when (this) {
        DoneLine.SET_TO_UNRESTRICTED -> R.string.onboarding_battery_done_unrestricted
        DoneLine.NOT_OPTIMIZED -> R.string.onboarding_battery_done_not_optimized
    }
