package io.github.dewfallapp.images

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.dewfallapp.core.data.media.ImageCalls
import okhttp3.Call

/**
 * Gives the download job's thumbnail saver the image loader's own client, [sharedImageClient], so a
 * saved thumbnail's request follows the same rules as the rows' images. The emulator tests replace
 * it with a fake that answers every request itself. See ADR 0011.
 */
@Module
@InstallIn(SingletonComponent::class)
object ImageCallsModule {
    @Provides @ImageCalls fun provideImageCalls(): Call.Factory = sharedImageClient
}
