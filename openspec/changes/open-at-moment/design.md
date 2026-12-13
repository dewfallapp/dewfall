# Design

## Context

See proposal.md for why. What exists today:

- Search subtitles (`:feature:subtitle-search-ui`) draws each moment in `MomentRow`, one semantics node with `clearAndSetSemantics { contentDescription = "<time in words>. <line>" }` and no click action. The moment's `start` is in `SubtitleMoment`.
- The card's video part calls `onOpenVideo(videoId)`, which `:app` turns into `navigation.openVideo(videoId)`. `openVideo` adds a `PlayerKey(videoId, entryId)` unless a PlayerKey is already on top, so a second tap opens nothing.
- `PlayerRoute(videoId, onMinimize, onOpenChannel)` decides what to do on its first composition with the pure `startAction(started, playbackIdKnown, playsThisVideo)`: PLAY calls `PlayerViewModel.startPlayback(C.TIME_UNSET)`, GO_ON follows the mini player's playback. `recordStart(id, positionMs)` keeps the start position in the route's saved state, so "Try again" goes on from it.
- `PlaybackConnection.prepare(videoId, play, startPositionMs)` sends the start position with the media item. The service's `onSetMediaItems` reads the stored position only when the start asks for `C.TIME_UNSET`, resolves the item (files when the download is done and matches, the stream otherwise), and `startPositionFor(requestedMs, saved, live)` picks the start: an explicit position wins, even for a live item.
- Media3's MediaSessionStub queues each controller's player commands and runs them in order, waiting for an asynchronous `onSetMediaItems` before the next command (`queueSessionTaskWithPlayerCommand` and `addToCommandQueue` in media3-session 1.11.1). The app has one MediaController, so a seek sent while the session still resolves the item lands on that item, not the one before it.

## Goals / Non-Goals

**Goals:**

- A moment's tap reaches the player as a start position, through plain values only, as ADR 0002's navigation rules ask.
- Reuse the player's existing choice between files and stream, its failure handling and its saves. No new path in the service apart from the live rule.

**Non-Goals:**

- Detecting that the phone is offline before opening (that is #74's offline text view).
- A lead-in before the line, or a highlight of the line on the video screen.

## Decisions

1. **No intent, effect or state in Search subtitles.** Opening a screen is a UI action that changes no state, so it goes straight to `:app`'s navigation, as AGENTS.md's MVI rule and ADR 0002 say, the same way the card's `onOpenVideo` does today. `SubtitleSearch` gains `onOpenMoment: (VideoId, Duration) -> Unit`. The reducer is untouched, so this change adds no reducer test; the ViewModel is untouched too. Alternative: an `OpenMoment` intent and effect. Rejected: it would hold a one-time navigation in state for no business logic.

2. **The moment rides in PlayerKey.** `PlayerKey` gains `startAtMs: Long? = null`, serialized with the back stack, and `openVideo(videoId, startAt: Duration? = null)` passes it. `PlayerRoute` gains `startAt: Duration? = null`. It is a plain value, like `SearchKey`'s `startText`. Milliseconds as a Long keep the serializer trivial; `:app` converts. `toString` already hides the key's contents. Alternative: a separate `MomentKey`. Rejected: the video screen is the same screen, and `showsMiniPlayer`, `openChannel` and `close` already know PlayerKey.

3. **The start action learns the moment.** `startAction` gains `atMoment: Boolean` and `playbackFailed: Boolean`, and a new `StartAction.GO_ON_AT_MOMENT`:
   - not started, the player plays this video, at a moment, not failed: GO_ON_AT_MOMENT. The route follows that playback ID, records the moment as its start position, keeps the moment pending, with a seek to send, in its saved state, and sends `play()` at once. Then, as soon as the player's item is this playback and the pure `momentSeek(isLive, durationMs, failed)` in `:feature:player-logic` can decide, it sends `seekTo(startAtMs)` once, or nothing, and clears the pending seek:
     - the item is live: no seek, so it stays at its live edge, as "A live stream plays live" says;
     - the item's length is known: seek to the moment;
     - otherwise, the item is still loading (the controller's masked item, or the session still resolving it): wait for the next change of the player's state.
     A live item's length is unknown, and it reports itself live only once it is prepared, so neither a live item nor a loading one gets a seek into its live window.
     - the item failed before the seek was sent: no seek, and the pending seek stays, so "Try again" starts a new playback from the moment, not from the failed item's position. The pure `retryFrom(pendingMomentMs, playingMs)` in `:feature:player-logic` gives the pending moment first, then the playing position, and the route hands it to `withLastPosition` in place of the playing position. The new start records the moment and clears the pending seek.
   - not started, at a moment, and the player plays this video but failed, or doesn't play it: PLAY from `startAtMs`, through `startPlayback(startAtMs)`, so the route's saved state keeps it for "Try again", and the service's `startPositionFor` keeps a live item at its live edge (decision 5). The moment stays pending here too, with no seek to send, until the new playback reaches it. A start that fails while it loads drops its playback ID, so the screen counts as waiting, and the pending moment is what "Try again" starts from and where the waiting screen stands; the database's stored position would otherwise win.
   - every other case is as today. `started` is in the route's saved state, so after a rotation or process death the moment is never applied again.
   **The pending moment.** The route's `ScreenPlayback`, in its own file, holds what the screen saves about its playback, two flags for the moment among it: whether the moment is still pending, and whether it still needs a seek. They are saved because Android makes a new activity, and with it a new screen, on a theme change, for example, and a moment that playback hasn't reached must still get its seek, or be what "Try again" starts from. The moment's time itself is saved in the back stack's key, which needs it to open the screen, so the flags hold no second copy. The screen's own saved position, which every playback has, still begins at the moment, until a later position replaces it. Its `ReachMoment` listener clears both flags once the player's item is this playback and `momentSeek` can decide, so a playback that has reached the moment stands where it leaves it, as any other. A pending moment survives a rotation and a failure. When the screen comes back with the playback ID gone and no failure, as after process death or after the session was gone, the pure `keepsMoment(started, playbackIdKnown, playbackFailed)` in `:feature:player-logic` drops it, so the screen waits at the saved position, as the player spec's "The moment SHALL apply only when the video screen first opens" asks. The time that Android restores with the back stack doesn't change that: `started` is restored too, so `startAction` never starts at the moment again. When the database holds no position for the video, the screen waits where its own playback last stood, as for any video, and for a playback that began at the moment and got no further, that is the moment.
   **Play before the seek.** The playback service saves the position on a seek only while play is off (`savesOn(POSITION_JUMP)` needs `!playWhenReady`). Sending `play()` first means the moment's seek is never saved by itself, so opening a moment doesn't change the saved position, as the player delta says; the playback's own saves then follow. The route asks `momentSeek` once right after `play()`, in the same block, so for an item that is already loaded the two commands go out together and Media3 runs them in order; only a still-loading item gets its seek later, from the listener, before it has rendered anything at its old start or soon after.
   Alternative: always start anew at the moment, even for the mini player's video. Rejected: it fetches new stream links for a video that already plays, and breaks the player spec's "goes on with it" for no gain. The seek is safe while the item still loads, because of Media3's command queue above, and because the route waits for the item's length before it sends it.

4. **Exactly at the line's start (question 3).** The roadmap asks to "land on the exact moment", and the chip shows that time. ExoPlayer's default seek parameters are exact. Alternative: a 2-second lead-in. Recommended against: the time on the screen and the start would differ, and the "Done when" asks for the exact moment.

5. **A live item ignores the moment.** `startPositionFor` checks `live` before the requested position. Today no caller asks for a position for a live item: the route's saved and playing positions are `C.TIME_UNSET` for a live stream, so the swap changes nothing else. A unit test covers both orders' cases.

6. **Offline, not downloaded (question 4).** The tap opens the video screen as for any stream, which already says once that YouTube can't be reached, with one "Try again" that retries the details and the video from the recorded start, the moment. Alternatives: a short message on Search subtitles, which needs a connection check that #74 will bring anyway; or ignoring the tap offline, which looks broken. #74 swaps this path for the offline text view.

7. **TalkBack (question 5).** The row keeps `clearAndSetSemantics` with its content description, and gains `role = Role.Button` and `onClick(label = "Play from here")` inside it, so TalkBack reads "3 minutes 12 seconds. <line>, Button, double-tap to play from here". The play glyph has no content description: the row's cleared semantics replace its children's, and the action label names the play.

8. **The glyph.** `ic_play_arrow` from `:core:designsystem`, sized to the chip's `labelLarge` line, tinted `onSurface`, before the time, as the SubResults frame shows. The chip keeps tabular figures.

## Risks / Trade-offs

- [A pending seek is lost when the route leaves first] If the user minimizes the video screen or goes back while the mini player's item still loads, the route and its pending seek go, and the mini player plays on from the old start. → Accepted: it needs a minimize within the second or two the item loads, the video still plays, and the moment is one tap away again. Keeping the pending seek outside the route would put screen state in the playback service.

- [The stored position can be older than the moment after process death] If the process ends before the moment's playback saves anything (no pause, less than 30 s of play), the screen waits at the old stored position, because the database wins over the screen's own. → The player saves on every pause and every 30 s while playing, and the service keeps the process alive while it plays, so this needs a process death within seconds of opening. Accepted, as for any start today.
- [Seek requests reveal where playback starts] A streamed moment fetches bytes from the moment's offset, so googlevideo.com can tell roughly where playback starts, as with any seek today. No query, line text or search reaches YouTube.
- [Screenshot references change] Every SubResults preview gains the glyph. → Re-record and look at each changed image.

## Migration Plan

None. PlayerKey's new field has a default, so a back stack saved before the update restores with no moment.
