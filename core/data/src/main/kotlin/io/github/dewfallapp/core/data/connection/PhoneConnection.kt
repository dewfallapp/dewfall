package io.github.dewfallapp.core.data.connection

import kotlinx.coroutines.flow.Flow

/** What Android says about the phone's connection to the internet. */
enum class ConnectionState {
    /** The app has no network that is set up for the internet, or Android blocks it for the app. */
    NONE,

    /**
     * There is a network, but Android hasn't confirmed that it reaches the internet: it still
     * checks, the network needs a sign-in page, or its check failed.
     */
    UNCONFIRMED,

    /** Android reached the internet through the network. YouTube may still not answer. */
    CONFIRMED,
}

/**
 * Reads the phone's connection as Android reports it, and sends nothing to find out. See
 * docs/architecture.md#the-phones-connection.
 */
interface PhoneConnection {
    /**
     * The connection now. It makes two short calls into the system, so call it once per need, and
     * it throws when one of them fails.
     */
    fun current(): ConnectionState

    /**
     * The connection now, then again whenever it changes, never the same twice in a row. The Flow
     * throws when Android refuses another listener or the first read fails.
     */
    fun changes(): Flow<ConnectionState>
}
