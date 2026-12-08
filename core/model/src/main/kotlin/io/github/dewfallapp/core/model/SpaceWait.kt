package io.github.dewfallapp.core.model

/**
 * The app's own downloads wait for space: [videos] of them wait or run, and [room] says what holds
 * them. See the downloads spec. The limit is user data under ADR 0007, and so is toString: never
 * log it.
 */
data class SpaceWait(val videos: Int, val room: SpaceRoom)

/** What holds the app's own downloads that wait for space. */
sealed interface SpaceRoom {
    /** The downloads take [limit] or more. */
    data class AtLimit(val limit: StorageLimit) : SpaceRoom

    /** The downloads take less than [limit], but the next one doesn't fit under it. */
    data class BelowLimit(val limit: StorageLimit) : SpaceRoom

    /** The space in use or the limit can't be read. */
    data object Unreadable : SpaceRoom
}
