package io.github.dewfallapp.core.data.connection

/**
 * The connection of a network, or of none when [hasNetwork] is false, that is set up for the
 * [internet], that Android [validated], and that Android [blocked] for the app.
 */
internal fun connectionState(
    hasNetwork: Boolean,
    internet: Boolean,
    validated: Boolean,
    blocked: Boolean = false,
): ConnectionState =
    when {
        !hasNetwork || !internet || blocked -> ConnectionState.NONE
        validated -> ConnectionState.CONFIRMED
        else -> ConnectionState.UNCONFIRMED
    }

/**
 * Turns the calls of Android's default network callback into connections. For a new default
 * network, Android calls onCapabilitiesChanged first and onBlockedStatusChanged last, so a network
 * gives no connection until both are known for it, and a blocked one never looks usable. Networks
 * are compared with equals. Not thread-safe: the callback calls it on one thread.
 */
internal class ConnectionTracker {
    private var network: Any? = null
    private var capabilities: Capabilities? = null
    private var blocked: Boolean? = null

    /** The connection after [network]'s capabilities changed, or null while it isn't known. */
    fun capabilitiesChanged(network: Any, internet: Boolean, validated: Boolean): ConnectionState? {
        follow(network)
        capabilities = Capabilities(internet, validated)
        return known()
    }

    /** The connection after Android blocked or unblocked [network], or null while not known. */
    fun blockedChanged(network: Any, blocked: Boolean): ConnectionState? {
        follow(network)
        this.blocked = blocked
        return known()
    }

    /** The connection after [network] stopped being the default, or null if it wasn't it. */
    fun lost(network: Any): ConnectionState? {
        if (network != this.network) return null
        forget()
        return ConnectionState.NONE
    }

    private fun follow(network: Any) {
        if (network != this.network) {
            forget()
            this.network = network
        }
    }

    private fun forget() {
        network = null
        capabilities = null
        blocked = null
    }

    private fun known(): ConnectionState? {
        val capabilities = capabilities
        val blocked = blocked
        if (capabilities == null || blocked == null) return null
        return connectionState(
            hasNetwork = true,
            internet = capabilities.internet,
            validated = capabilities.validated,
            blocked = blocked,
        )
    }

    private class Capabilities(val internet: Boolean, val validated: Boolean)
}
