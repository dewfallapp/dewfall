package io.github.dewfallapp.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalCursorBlinkEnabled
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import kotlinx.coroutines.awaitCancellation

/**
 * Holds every text input session and never passes it on, so none reaches Android. One value for
 * every preview, because Compose restarts the session when the interceptor changes.
 */
private val NoTextInput = PlatformTextInputInterceptor { _, _ -> awaitCancellation() }

/**
 * Shows [content] for a preview of a screen whose text field takes focus when it opens. The field
 * draws as focused, with two differences that keep screenshot tests from failing at random:
 * - Its cursor is steady. A blinking one follows the clock, so a screenshot would catch it on or
 *   off depending on how long the render took.
 * - It never asks for the keyboard. In a screenshot render that call reaches LatencyTracker, which
 *   layoutlib sometimes can't initialize, and then every later render in the same JVM fails too
 *   (https://github.com/dewfallapp/dewfall/issues/366).
 *
 * Only previews call it, never the app. See docs/testing.md#screenshot-tests.
 */
@Composable
fun PreviewTextInput(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalCursorBlinkEnabled provides false) {
        InterceptPlatformTextInput(interceptor = NoTextInput, content = content)
    }
}
