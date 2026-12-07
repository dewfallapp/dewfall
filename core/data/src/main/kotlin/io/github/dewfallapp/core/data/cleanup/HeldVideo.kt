package io.github.dewfallapp.core.data.cleanup

import io.github.dewfallapp.core.model.VideoId
import kotlinx.coroutines.flow.StateFlow

/**
 * The video the player holds now, which cleanup never deletes. `:core:playback` binds it to the
 * player's current item: it is that item's video while the player has one, and null once the player
 * lets go, such as after the mini player is closed or when Android stops the player. Its value is
 * user data under ADR 0007, so never log it.
 */
interface HeldVideo {
    val video: StateFlow<VideoId?>
}
