package io.github.dewfallapp.feature.onboarding.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.dewfallapp.core.designsystem.R as DesignR
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing

/**
 * Where the battery step opened from, which decides its buttons: onboarding's first launch, with
 * "Skip for now" and Finish ([onEnd]), or Settings, with a back arrow ([onBack]) and no button once
 * Dewfall can run overnight.
 */
internal sealed interface StepMode {
    data class Onboarding(val onEnd: () -> Unit) : StepMode

    data class FromSettings(val onBack: () -> Unit) : StepMode
}

/**
 * The back arrow at the top left, as the "Onboarding 4, battery setup" frame places it, for the
 * step opened from Settings. A screen reader reads it as "Back".
 */
@Composable
internal fun BackRow(onBack: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = DewfallSpacing.xs)) {
        IconButton(onClick = onBack) {
            Icon(
                painter = painterResource(DesignR.drawable.ic_arrow_back),
                contentDescription = stringResource(R.string.onboarding_battery_back),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
