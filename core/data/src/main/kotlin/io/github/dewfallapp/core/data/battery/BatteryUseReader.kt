package io.github.dewfallapp.core.data.battery

import io.github.dewfallapp.core.model.BatteryUse

/** Reads how Android treats Dewfall's battery use now. See docs/architecture.md#onboarding. */
interface BatteryUseReader {
    /**
     * The battery use the user set in Android's Settings app. It makes two short calls into the
     * system, which apps make on the main thread, so callers make it once per need, such as each
     * time a screen resumes.
     */
    fun read(): BatteryUse
}
