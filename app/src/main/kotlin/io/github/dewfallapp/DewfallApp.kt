package io.github.dewfallapp

import androidx.compose.runtime.Composable
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.feature.onboarding.ui.Onboarding
import io.github.dewfallapp.navigation.Destination
import io.github.dewfallapp.navigation.DewfallNavigation

/**
 * The root of the app's UI. It draws everything inside Dewfall's theme. Onboarding stands in front
 * of the app until it ends, and then the app opens on the inbox, and its navigation opens the other
 * screens on top. See docs/architecture.md#onboarding. [opening] is a destination that an intent
 * asked for, which the navigation shows once onboarding has ended, and then calls [onOpen].
 */
@Composable
internal fun DewfallApp(opening: Destination? = null, onOpen: () -> Unit = {}) {
    DewfallTheme { Onboarding { DewfallNavigation(opening = opening, onOpen = onOpen) } }
}
