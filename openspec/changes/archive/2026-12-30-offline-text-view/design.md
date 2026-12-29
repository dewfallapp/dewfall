# Design

## Context

See proposal.md for why. What exists:

- A moment's tap calls `onOpenMoment(videoId, start)`, which goes straight to `:app`'s `openVideo`.
- `PlayableDownloads.playable(videoId)` in `:core:data` is the check the player uses to choose files over the stream. It is main-safe and never throws an exception for a failed read.
- `SubtitleMoment` holds `lineId`. `subtitle_lines.id` is AUTOINCREMENT, so SQLite never gives a deleted line's ID to another line.
- `subtitle_lines` has an index on (`video_id`, `start_ms`).
- The only connectivity code is `:core:playback`'s internal NetworkCheck, which reads whether the network is metered.

## Goals / Non-Goals

**Goals:** decide from what the phone knows, make a wrong decision cheap, and reuse the search feature's time, watched and highlight code.

**Non-Goals:** testing whether YouTube itself can be reached, retrying by itself, or showing the whole transcript.

## Decisions

1. **What counts as offline.** `PhoneConnection` in `:core:data` gives one of three values: NONE, no default network that is set up for internet, or one that Android blocks for the app; UNCONFIRMED, such a network without `NET_CAPABILITY_VALIDATED`; CONFIRMED, with it. Android's [Read network state](https://developer.android.com/develop/connectivity/network-ops/reading-network-state) guide says that `NET_CAPABILITY_INTERNET` is about setup, that VALIDATED means the network gave access to the public internet when probed, and that a captive portal's network lacks it. A tap opens text unless the value is CONFIRMED. The screen offers "Play from" unless it is NONE.
   So a tap errs toward text, which always works, and the button errs toward offering the player. A network where Android's probe is blocked but YouTube works costs one more tap. Alternatives: "any network is online" sends hotel and train Wi-Fi to the player's error; trying YouTube first makes an offline user wait for a timeout and sends a request.
2. **Reading it.** `current()` reads `activeNetwork` and its capabilities at the tap. `activeNetwork` is null with no default network or a blocked one ([ConnectivityManager](https://developer.android.com/reference/android/net/ConnectivityManager#getActiveNetwork())). `changes` is a callbackFlow over `registerDefaultNetworkCallback` that first emits `current()`, because the docs don't promise a callback when there is no default network. Its callback then uses only the values it is given: `onCapabilitiesChanged`, `onBlockedStatusChanged` (API 29, Dewfall's minimum) and `onLost`. The guide warns against the synchronous calls inside a callback. The mapping is a pure function with unit tests.
   The callback is registered before `current()` is read, and its values win over that first read, so a change between the two isn't lost.
3. **The tap is an intent.** It now needs business logic, so by ADR 0002 it goes through MVI. `MomentTapped` marks the tap as pending in the state, and a second tap while one is pending changes nothing. The ViewModel reads the connection and, only when it isn't CONFIRMED, asks PlayableDownloads. A connection read that throws counts as UNCONFIRMED and a file check that throws as no files, so every tap that isn't cancelled with its ViewModel ends in one result. The result intent clears the pending tap and gives one effect: open the video, or open the text. The screen handles it with HandleEffects, as others do. Both navigation calls take the calling screen's key and do nothing unless it is on top, so a tap followed by back opens nothing. Opening a card's video or "Search YouTube instead" during the check sends `OpenedElsewhere`, which cancels the check and drops the tap, so nothing opens when the user comes back.
4. **The key.** `SubtitleTextKey(videoId, lineId, startAtMs, matches, entryId)`. `matches` holds the matched places as numbers. Without them the highlight would go at every rotation, because Navigation 3's back stack is restored from its serialized form, and searching the line again would need the query in the key. `toString` hides the contents. The start time lets the card, the button and the "gone" message work without the line.
5. **One query, as a Flow.** It returns the match, 3 lines on each side by (`start_ms`, `id`), and on each row the video's title, channel and `watched_at` through a LEFT JOIN, so lines and details are always from one moment. It returns nothing unless the line exists and belongs to that video, which is "gone". It uses the existing index, runs again after writes to its tables, which includes playback's position writes, and the repository drops repeats with `distinctUntilChanged`. The number of lines is a parameter, so the constant lives in `:core:data`. Alternative: reading every line of the video with `lines()`. Rejected: it would load thousands of lines to show seven.
6. **Three lines on each side (question 3).** The frame draws 2, about 15 seconds apart. Real lines are closer: in the saved YouTube responses, the median gap is 4.7 seconds for Tears of Steel's auto-generated track and 2.7 to 5.1 for the written tracks of "Me at the zoo". Three on each side is about 20 to 35 seconds of speech, and the match still shows without scrolling at the normal font size.
7. **The screen's own ViewModel.** `SubtitleTextViewModel` gets the key's values through Hilt assisted injection, reads the lines and the connection while the screen shows, with the 5 second grace the search screen has, and reduces them into one state: whether there is a network, and loading, lines, gone or failed. A failed read is logged with a constant message and the error's class, as the search's failure is.
8. **The same feature modules.** The screen shares the time words, watched words, highlight and message layout with Search subtitles, and features can't see each other's modules. So it joins `:feature:subtitle-search-*` and exposes `SubtitleText(...)`, a fourth exception to one public composable, recorded in ADR 0002 and AGENTS.md as `BatterySetting`'s was. Alternative: two new modules, with the shared parts moved to core for a single extra user.
9. **Direction.** The title and the lines use `TextDirection.Content`, so each paragraph takes its direction from its own first strong letter. Compose's default follows the layout, which is left to right. The time column stays where it is.
10. **Tests.** The emulator has a real network, so `:app`'s tests replace PhoneConnection's binding with a fake that a test sets, CONFIRMED by default. OpenMomentTest's failed start stays valid: the fake says CONFIRMED while the fake YouTube can't be reached.

## Risks / Trade-offs

- [A watched line disappears while the user reads] → It happens only when subtitles are deleted, and the living spec already makes search follow deletes at once.
- [The card says the video isn't on the phone after a download finished meanwhile] → It needs the network to come back, a queued download to finish and the network to go, all with this screen open. Back and a second tap open the player from the files.
- [At the largest font the match can be below the first screenful] → The screen starts at the card, which explains why there is no video, and scrolls.
- [A tap on the mini player during the check opens its video, and the moment then opens when the user comes back to the results] → `:app` draws the mini player, so the search screen can't see that tap. It needs a second tap within the time of a file check. On an emulator with Android 17 and a debug build, 1,000 checks in five groups of 200 had medians of 3 to 6 ms. The first check after each tap took 8 to 36 ms, and the slowest of all took 215 ms.
- [A tap now waits for a file check when offline] → It reads one row and the sizes of at most two files.
