package io.github.dewfallapp.core.data.debuginfo

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.dewfallapp.core.data.database.ApplicationScope
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** Binds the repository of the debug info. */
@Module
@InstallIn(SingletonComponent::class)
internal interface DebugInfoModule {
    @Binds fun bindDebugInfo(repository: PhoneDebugInfoRepository): DebugInfoRepository
}

/**
 * Provides the one [ErrorRecorder], whose files are in noBackupFilesDir, which backups and
 * transfers leave out.
 *
 * It is public so that the emulator tests' TestErrorRecorderModule can replace it with one whose
 * files are each test's own, because each test makes a new recorder in the same process.
 */
@Module
@InstallIn(SingletonComponent::class)
object ErrorRecorderModule {
    @Provides
    @Singleton
    fun provideErrorRecorder(
        @ApplicationContext context: Context,
        clock: Clock,
        @ApplicationScope scope: CoroutineScope,
    ): ErrorRecorder =
        ErrorRecorder(
            folder = { context.noBackupFilesDir },
            lastUpdate = { lastUpdate(context) },
            clock = clock,
            dispatcher = Dispatchers.IO,
            scope = scope,
        )
}

/** When this version of Dewfall was installed. */
private fun lastUpdate(context: Context): Instant {
    val app = context.packageManager.getPackageInfo(context.packageName, 0)
    return Instant.fromEpochMilliseconds(app.lastUpdateTime)
}
