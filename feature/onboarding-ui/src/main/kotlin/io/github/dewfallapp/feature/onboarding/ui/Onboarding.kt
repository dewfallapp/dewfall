package io.github.dewfallapp.feature.onboarding.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.dewfallapp.feature.onboarding.logic.BatteryPage
import io.github.dewfallapp.feature.onboarding.logic.OnboardingIntent
import io.github.dewfallapp.feature.onboarding.logic.OnboardingState
import io.github.dewfallapp.feature.onboarding.logic.batterySetupFor
import io.github.dewfallapp.feature.onboarding.logic.openFirst

/**
 * Onboarding, which stands in front of the whole [app] until it ends: the battery step on a launch
 * before the user tapped Finish or "Skip for now", and [app] after. Before the first read of
 * whether it ended, it draws only the theme's surface, the launch window's own color. `:app` wraps
 * its navigation in it. See openspec/specs/onboarding/spec.md and docs/architecture.md#onboarding.
 */
@Composable
fun Onboarding(modifier: Modifier = Modifier, app: @Composable () -> Unit) {
    OnboardingRoute(modifier = modifier, app = app)
}

/**
 * Connects onboarding to its ViewModel, which lives in the activity's ViewModelStore, and to
 * Android's Settings app. The battery step reports each resume, so the setting is read again when
 * the user comes back from Settings.
 */
@Composable
internal fun OnboardingRoute(
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = viewModel(),
    app: @Composable () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (val current = state) {
        OnboardingState.Reading -> {
            Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
        }
        is OnboardingState.BatteryStep -> {
            val context = LocalContext.current
            val setup = remember { batterySetupFor(Build.VERSION.SDK_INT) }
            LifecycleResumeEffect(Unit) {
                viewModel.dispatch(OnboardingIntent.StepShown)
                onPauseOrDispose {}
            }
            BatteryStepScreen(
                canRunOvernight = current.canRunOvernight,
                setup = setup,
                onOpenSetting = { openFirst(setup.pages) { page -> context.open(page) } },
                onEnd = { viewModel.dispatch(OnboardingIntent.End) },
                modifier = modifier,
            )
        }
        OnboardingState.Ended -> app()
    }
}

/**
 * Opens [page] in Android's Settings app, and returns false when the phone has no such page.
 * Neither page needs a permission.
 */
private fun Context.open(page: BatteryPage): Boolean {
    val intent =
        when (page) {
            BatteryPage.APP_INFO -> {
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    ("package:$packageName").toUri(),
                )
            }
            BatteryPage.OPTIMIZATION_LIST -> {
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            }
        }
    return try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
