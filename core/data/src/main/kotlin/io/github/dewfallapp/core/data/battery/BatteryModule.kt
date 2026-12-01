package io.github.dewfallapp.core.data.battery

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Binds the reader of Dewfall's battery setting. It is public so that OnboardingTest can replace it
 * with a reader of its own through Hilt's `@UninstallModules`, so the test doesn't depend on the
 * emulator's own battery setting.
 */
@Module
@InstallIn(SingletonComponent::class)
interface BatteryModule {
    @Binds fun bindReader(reader: SystemBatteryUseReader): BatteryUseReader
}
