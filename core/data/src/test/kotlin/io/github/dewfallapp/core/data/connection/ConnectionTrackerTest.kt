package io.github.dewfallapp.core.data.connection

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val WIFI = "wifi"
private const val MOBILE = "mobile"

class ConnectionTrackerTest {
    private val tracker = ConnectionTracker()

    @Test
    fun `only an unblocked, validated internet network is confirmed`() {
        val flags = listOf(true, false)
        val networks = flags.flatMap { internet ->
            flags.map { validated -> internet to validated }
        }
        for ((internet, validated) in networks) {
            val open = connectionState(hasNetwork = true, internet, validated, blocked = false)
            val expected =
                when {
                    !internet -> ConnectionState.NONE
                    validated -> ConnectionState.CONFIRMED
                    else -> ConnectionState.UNCONFIRMED
                }
            assertEquals(expected, open, "internet=$internet validated=$validated")

            val unusable =
                listOf(
                    connectionState(hasNetwork = true, internet, validated, blocked = true),
                    connectionState(hasNetwork = false, internet, validated, blocked = false),
                    connectionState(hasNetwork = false, internet, validated, blocked = true),
                )
            assertEquals(
                List(3) { ConnectionState.NONE },
                unusable,
                "internet=$internet validated=$validated",
            )
        }
    }

    @Test
    fun `a new network says nothing until its blocked status is known`() {
        assertNull(tracker.capabilitiesChanged(WIFI, internet = true, validated = false))
        assertEquals(ConnectionState.UNCONFIRMED, tracker.blockedChanged(WIFI, blocked = false))
        assertEquals(
            ConnectionState.CONFIRMED,
            tracker.capabilitiesChanged(WIFI, internet = true, validated = true),
        )
    }

    @Test
    fun `a blocked network never looks usable`() {
        assertNull(tracker.capabilitiesChanged(WIFI, internet = true, validated = true))
        assertEquals(ConnectionState.NONE, tracker.blockedChanged(WIFI, blocked = true))
        assertEquals(ConnectionState.CONFIRMED, tracker.blockedChanged(WIFI, blocked = false))
    }

    @Test
    fun `a network that takes over doesn't reuse the old one's blocked status`() {
        tracker.capabilitiesChanged(WIFI, internet = true, validated = true)
        tracker.blockedChanged(WIFI, blocked = false)

        assertNull(tracker.capabilitiesChanged(MOBILE, internet = true, validated = true))
        assertEquals(ConnectionState.NONE, tracker.blockedChanged(MOBILE, blocked = true))
    }

    @Test
    fun `losing the default network is no connection, and losing an older one says nothing`() {
        tracker.capabilitiesChanged(WIFI, internet = true, validated = true)
        tracker.blockedChanged(WIFI, blocked = false)
        tracker.capabilitiesChanged(MOBILE, internet = true, validated = true)
        tracker.blockedChanged(MOBILE, blocked = false)

        assertNull(tracker.lost(WIFI))
        assertEquals(ConnectionState.NONE, tracker.lost(MOBILE))
        assertNull(tracker.capabilitiesChanged(MOBILE, internet = true, validated = true))
    }

    @Test
    fun `the first read is dropped once a newer value was sent`() {
        val sent = mutableListOf<String>()
        val first = FirstRead()
        first.replace { sent += "newer" }
        first.sendUnlessReplaced { sent += "first" }
        assertEquals(listOf("newer"), sent)

        val alone = mutableListOf<String>()
        FirstRead().sendUnlessReplaced { alone += "first" }
        assertEquals(listOf("first"), alone)
    }
}
