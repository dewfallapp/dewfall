package io.github.dewfallapp.core.data.database

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.dewfallapp.core.database.AppDownloadDao
import io.github.dewfallapp.core.database.ChannelDao
import io.github.dewfallapp.core.database.DewfallDatabase
import io.github.dewfallapp.core.database.DownloadDao
import io.github.dewfallapp.core.database.DownloadFolderDao
import io.github.dewfallapp.core.database.DownloadQueueDao
import io.github.dewfallapp.core.database.KeptVideoDao
import io.github.dewfallapp.core.database.SubtitleExcerptDao
import io.github.dewfallapp.core.database.SubtitleSearchDao
import io.github.dewfallapp.core.database.SubtitlesDao
import io.github.dewfallapp.core.database.UserDataDao
import io.github.dewfallapp.core.database.VideoDao
import io.github.dewfallapp.core.database.WatchStateDao
import io.github.dewfallapp.core.database.buildDewfallDatabase
import javax.inject.Singleton
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Provides the database, one for the whole app, its DAOs, the clock the repositories read "now"
 * from, and the [ApplicationScope] their writes run in. See docs/architecture.md#database-tables.
 *
 * It is public so that the emulator tests' TestDatabaseModule can replace it with an in-memory
 * database through Hilt's `@TestInstallIn`, which names the module it replaces, as the tests do
 * with YouTubeModule.
 */
// One provider for the database and one for each of its DAOs.
@Suppress("TooManyFunctions")
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): DewfallDatabase =
        buildDewfallDatabase(context)

    @Provides fun provideChannelDao(database: DewfallDatabase): ChannelDao = database.channelDao()

    @Provides fun provideVideoDao(database: DewfallDatabase): VideoDao = database.videoDao()

    @Provides
    fun provideWatchStateDao(database: DewfallDatabase): WatchStateDao = database.watchStateDao()

    @Provides
    fun provideDownloadDao(database: DewfallDatabase): DownloadDao = database.downloadDao()

    @Provides
    fun provideDownloadQueueDao(database: DewfallDatabase): DownloadQueueDao =
        database.downloadQueueDao()

    @Provides
    fun provideDownloadFolderDao(database: DewfallDatabase): DownloadFolderDao =
        database.downloadFolderDao()

    @Provides
    fun provideKeptVideoDao(database: DewfallDatabase): KeptVideoDao = database.keptVideoDao()

    @Provides
    fun provideAppDownloadDao(database: DewfallDatabase): AppDownloadDao = database.appDownloadDao()

    @Provides
    fun provideUserDataDao(database: DewfallDatabase): UserDataDao = database.userDataDao()

    @Provides
    fun provideSubtitlesDao(database: DewfallDatabase): SubtitlesDao = database.subtitlesDao()

    @Provides
    fun provideSubtitleSearchDao(database: DewfallDatabase): SubtitleSearchDao =
        database.subtitleSearchDao()

    @Provides
    fun provideSubtitleExcerptDao(database: DewfallDatabase): SubtitleExcerptDao =
        database.subtitleExcerptDao()

    @Provides fun provideClock(): Clock = Clock.System

    /**
     * Its SupervisorJob keeps one failed write from cancelling the others. Room moves each query to
     * its own context, so the dispatcher only runs the coroutines' start.
     */
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
