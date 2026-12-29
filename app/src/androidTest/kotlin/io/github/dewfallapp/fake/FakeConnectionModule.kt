package io.github.dewfallapp.fake

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import io.github.dewfallapp.core.data.connection.ConnectionModule
import io.github.dewfallapp.core.data.connection.ConnectionState
import io.github.dewfallapp.core.data.connection.PhoneConnection
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The phone's connection as a test sets it, so no test depends on the emulator's own network. It
 * starts CONFIRMED, as with a working network. It is apart from [FakeNetwork], because Android can
 * report a network while YouTube can't be reached. See docs/testing.md#the-fakes.
 */
class FakePhoneConnection : PhoneConnection {
    val state = MutableStateFlow(ConnectionState.CONFIRMED)

    override fun current(): ConnectionState = state.value

    override fun changes(): Flow<ConnectionState> = state
}

/** Replaces the reader of the phone's connection in every emulator test. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [ConnectionModule::class])
object FakeConnectionModule {
    @Provides @Singleton fun provideFakePhoneConnection() = FakePhoneConnection()

    @Provides fun providePhoneConnection(fake: FakePhoneConnection): PhoneConnection = fake
}
