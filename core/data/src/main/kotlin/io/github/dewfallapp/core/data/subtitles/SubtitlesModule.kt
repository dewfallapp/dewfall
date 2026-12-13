package io.github.dewfallapp.core.data.subtitles

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Binds the saves of subtitles, the phone's languages they pick a track by, the setting of how long
 * they are kept, the deletion of the old ones, and their search.
 */
@Module
@InstallIn(SingletonComponent::class)
internal interface SubtitlesModule {
    @Binds fun bindSubtitleSaves(saves: RoomSubtitleSaves): SubtitleSaves

    @Binds fun bindPhoneLanguages(languages: SystemPhoneLanguages): PhoneLanguages

    @Binds
    fun bindSubtitleRetention(
        repository: DataStoreSubtitleRetentionRepository,
    ): SubtitleRetentionRepository

    @Binds fun bindOldSubtitles(oldSubtitles: RoomOldSubtitles): OldSubtitles

    @Binds fun bindSubtitleSearch(search: RoomSubtitleSearch): SubtitleSearch
}
