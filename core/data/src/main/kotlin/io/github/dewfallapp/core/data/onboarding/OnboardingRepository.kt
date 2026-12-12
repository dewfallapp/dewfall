package io.github.dewfallapp.core.data.onboarding

import kotlinx.coroutines.flow.Flow

/**
 * Whether onboarding ended, kept on the phone in the settings store. See the onboarding spec in
 * openspec/ and ADR 0013.
 */
interface OnboardingRepository {
    /**
     * Whether the user tapped Finish or "Skip for now" on any launch. It is false until then, and
     * false when the settings can't be read, so the worst case is onboarding once more. Only an
     * IOException, which is how the settings store reports a read it can't do, counts as
     * unreadable, and any other exception is thrown to the collector.
     */
    val ended: Flow<Boolean>

    /**
     * Remembers that onboarding ended. The write runs in the app-wide scope, so it finishes after
     * its caller is cancelled. A write that fails is logged and not thrown: onboarding then shows
     * again at the next launch.
     */
    suspend fun end()
}
