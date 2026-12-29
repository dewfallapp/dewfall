package io.github.dewfallapp.core.data.connection

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Binds the reader of the phone's connection. It is public so that the emulator tests can replace
 * it, so they don't depend on the emulator's own network.
 */
@Module
@InstallIn(SingletonComponent::class)
interface ConnectionModule {
    @Binds fun bindPhoneConnection(connection: SystemPhoneConnection): PhoneConnection
}
