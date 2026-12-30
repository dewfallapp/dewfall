# Design

## Context

See proposal.md for why. What exists:

- `PhoneConnection` in `:core:data` (#74) gives NONE, UNCONFIRMED or CONFIRMED from ConnectivityManager and sends nothing. `changes()` sends the connection of that moment first, then every change, and may throw. The emulator tests replace it with FakePhoneConnection.
- InboxState picks one banner: the check's `banner`, else the `storageBanner`. Both show only on the cards and on "You're all caught up". The banner's slot is always the list's first item, so a banner that comes or goes doesn't move the saved scroll position.
- The design system's Banner README orders the banners: offline, YouTube not loading, storage limit. Its VideoRow README has the row "Offline, not downloaded": `cloud_off` and "Can't stream right now", no control, "Replaces 'Missed last night' and the download button while the phone is offline. Downloaded rows don't change."

## Goals / Non-Goals

**Goals:** say what plays now, never claim "offline" wrongly for long, and send nothing to find out.

**Non-Goals:** testing whether YouTube answers, retrying anything when the connection returns, and other screens.

## Decisions

1. **One banner, offline first (question 1).** The design system decides it, and it is right for the user: with no network the check's banner repeats the cause, and "Raise limit" helps nothing until there is one. Neither is lost. The check's banner shows again once the phone is online, with "Try again", because the check the user asked for still hasn't happened. The storage banner shows after it. While offline, the Downloads screen's card still says that downloads wait for space.
   A check that the user starts offline runs and fails as today. The line under "Dewfall" changes and changes back, and the offline banner already says why. The button stays, because Android can be wrong.
   The banner doesn't show with "No channels yet" or when the inbox can't be read, like the other two. #83 looks at those states.
2. **A tap opens the video screen, as today (question 2).** Android can be wrong or a second late, and the screen has "Try again". It is also the way to the video's saved position and its "Mark watched". The row says "Can't stream right now", so nobody is surprised. Alternatives: a tap that does nothing looks broken and is a dead end for a screen reader; a message in place needs new words and a new component for the same information.
3. **Offline means NONE (question 3).** UNCONFIRMED counts as online: YouTube may work where Android's probe is blocked, every new network is unconfirmed for a moment, and a wrong "Can't stream" would keep the user from a video that plays. Behind a hotel's sign-in page the inbox then says nothing, and the video screen says that YouTube can't be reached, as today. The saved subtitles screen makes the same choice for its "Offline" card. A connection that can't be read counts as online too.
   **One second.** When a network goes, the phone can be without one for a moment before the next takes over. So a change to NONE after another answer counts once it has lasted 1 second. The first answer each time the inbox starts to read counts at once, so an inbox opened offline doesn't change under the user's finger. A change to online counts at once. The wait is in InboxViewModel, with `transformLatest`, because PhoneConnection's other users want the plain answer. The 1 second is a choice, not a measurement: Android's guide says only that a move to mobile data has "a short additional delay" when mobile data isn't always active ([Read network state](https://developer.android.com/develop/connectivity/network-ops/reading-network-state)). Task 4.3 measures the gap, and the pull request records it. Alternative: no wait. It is simpler, but a switch of networks would push the cards down and up again, and a screen reader would say "You're offline" when it isn't true.
4. **A screen reader (question 4).** The Banner is already a polite live region, so its words are read when it appears, once. The rows are not live regions: ten rows that change at once would talk over everything. A row reads "Can't stream right now" with its title, length and time ago when the user reaches it. When the connection returns, the banner goes and nothing is said about it. A check's banner or storage banner that waited then appears and is read, as it is today. If the list is scrolled away from the banner, nothing is said either, and the rows still tell. The glyph beside the row's words has no description, and the banner's says "No connection", as the check's banner does with the same glyph.
5. **Downloads that run or wait (question 5).** `InboxState.cantStream(videoId)` is true while the phone is offline and the status is NotDownloaded, or Waiting with `byApp`, for space or not. The app queues every new inbox video by itself, so without the second case almost no row would ever say it. This is also what the design's table asks: its "Missed last night" row, with the "Download now" button, is the app's waiting download here.
   The others keep their words and control. A download the user asked for says "Waiting to download", which promises more: it goes on by itself once the phone is connected. "Downloading" is true until the job notices, then becomes one of the waiting ones. "Paused, 42%" and "Download failed" say what the user did or must do next, and their buttons still queue the download offline.
   When the statuses can't be read, the rows show no status, as today, because the app doesn't know which are downloaded.
6. **Where the parts live.** `CantStreamWords()` goes in `:core:ui`'s DownloadStatusControl.kt beside DownloadStatusWords and shares its private glyph-and-words row, so both look the same. The state's functions are pure and in `:feature:inbox-logic`. `ConnectionChanged(offline)` is the intent.
7. **Nothing kept.** The state isn't saved, so after process death the first answer sets it again. Nothing is logged.

## Risks / Trade-offs

- [The inbox comes back online after more than 5 seconds away, with a state that still says offline] → The banner may show for the moment until the first answer, and the other way round.
- [Android blocks an app's network in the background, since Android 15 for requests outside a valid process lifecycle ([Background network access restrictions](https://developer.android.com/about/versions/15/behavior-changes-all#background-network-access)). That page speaks only of failing requests. That Android reports it as a blocked network, that Battery Saver does the same on Android 10, and that the block may end a moment after the app shows are this plan's assumptions, which task 4.2 checks. Then the first answer could be a wrong NONE] → `changes()` reports the unblocking at once, so the banner would flash for that moment. The block may come only some time after the app leaves the screen, so task 4.2 stays away for a minute and checks that the block is there first. If the banner flashes, a first NONE waits the 1 second too. Question 3 asks for that now, so it needs no second approval.
- [A row's button goes while a screen reader's focus is on it] → The focus moves as it does today when a tap turns the button into nothing. The row itself keeps its place.
- [The banner pushes the cards down when it appears at the top of the list] → As the other banners do. The 1 second keeps short gaps from doing it.
- [Offline, the user can't queue a new download from the inbox] → The design asks for it, and the video screen's chip still can.
- [A video streams for a few seconds after "Can't stream right now" goes, or fails to] → #406.
