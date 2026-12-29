package io.github.dewfallapp.core.data.connection

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * [PhoneConnection] from ConnectivityManager. ConnectionTracker and connectionState map its
 * answers, with JVM tests. The class is public only because ConnectionModule, which binds it, is
 * public for the emulator tests; nothing outside `:core:data` constructs it.
 */
class SystemPhoneConnection
@Inject
internal constructor(@ApplicationContext private val context: Context) : PhoneConnection {
    private val connectivity: ConnectivityManager
        get() = context.getSystemService(ConnectivityManager::class.java)

    // activeNetwork is null with no default network, and with one that Android blocks for the app.
    override fun current(): ConnectionState {
        val connectivity = connectivity
        val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
        return connectionState(
            hasNetwork = capabilities != null,
            internet = capabilities.has(NetworkCapabilities.NET_CAPABILITY_INTERNET),
            validated = capabilities.has(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
        )
    }

    override fun changes(): Flow<ConnectionState> = callbackFlow {
        val first = FirstRead()
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                private val tracker = ConnectionTracker()

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) =
                    report(
                        tracker.capabilitiesChanged(
                            network,
                            internet =
                                networkCapabilities.has(
                                    NetworkCapabilities.NET_CAPABILITY_INTERNET,
                                ),
                            validated =
                                networkCapabilities.has(
                                    NetworkCapabilities.NET_CAPABILITY_VALIDATED,
                                ),
                        ),
                    )

                override fun onBlockedStatusChanged(network: Network, blocked: Boolean) =
                    report(tracker.blockedChanged(network, blocked))

                override fun onLost(network: Network) = report(tracker.lost(network))

                private fun report(state: ConnectionState?) {
                    if (state != null) first.replace { trySend(state) }
                }
            }
        val connectivity = connectivity
        connectivity.registerDefaultNetworkCallback(callback)
        // With no default network Android may call nothing, so the first value is a read. The
        // callback is registered before it, and its values win, so no change in between is lost.
        // The finally also covers a read that throws, which would leave the callback registered.
        try {
            first.sendUnlessReplaced { trySend(current()) }
            awaitClose()
        } finally {
            connectivity.unregisterNetworkCallback(callback)
        }
    }
        .conflate()
        .distinctUntilChanged()
}

private fun NetworkCapabilities?.has(capability: Int): Boolean =
    this?.hasCapability(capability) == true

/** Keeps a first read from landing after a newer value that the callback's thread sent. */
internal class FirstRead {
    private var replaced = false

    /** Runs [send] for a newer value, so the first read isn't sent any more. */
    @Synchronized
    fun replace(send: () -> Unit) {
        replaced = true
        send()
    }

    /** Runs [send] for the first read, unless a newer value came first. */
    @Synchronized
    fun sendUnlessReplaced(send: () -> Unit) {
        if (!replaced) send()
    }
}
