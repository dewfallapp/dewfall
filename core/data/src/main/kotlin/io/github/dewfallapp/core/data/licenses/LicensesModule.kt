package io.github.dewfallapp.core.data.licenses

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** The dispatcher that the reads of the license files run on. Tests replace it. */
@Qualifier @Retention(AnnotationRetention.BINARY) internal annotation class LicensesDispatcher

/** Binds the licenses' repository to the files in the app's assets. */
@Module
@InstallIn(SingletonComponent::class)
internal interface LicensesModule {
    @Binds fun bindLicenses(repository: AssetLicensesRepository): LicensesRepository

    companion object {
        @Provides @LicensesDispatcher fun provideDispatcher(): CoroutineDispatcher = Dispatchers.IO

        /** This module's assets/licenses and :core:designsystem's, which the build merges. */
        @Provides
        fun provideFiles(@ApplicationContext context: Context): LicenseFiles =
            LicenseFiles { name ->
                context.assets.open("licenses/$name")
            }
    }
}
