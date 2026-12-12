package io.github.dewfallapp.core.data.subtitles

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Binds the saves of subtitles and the phone's languages they pick a track by. */
@Module
@InstallIn(SingletonComponent::class)
internal interface SubtitlesModule {
    @Binds fun bindSubtitleSaves(saves: RoomSubtitleSaves): SubtitleSaves

    @Binds fun bindPhoneLanguages(languages: SystemPhoneLanguages): PhoneLanguages
}
