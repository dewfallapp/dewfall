package io.github.dewfallapp.core.data.onboarding

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Binds the repository that remembers whether onboarding ended. */
@Module
@InstallIn(SingletonComponent::class)
internal interface OnboardingModule {
    @Binds fun bindOnboarding(repository: DataStoreOnboardingRepository): OnboardingRepository
}
