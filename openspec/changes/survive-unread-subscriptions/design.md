# Design

## Context

`YouTubeSearchViewModel` collects `SubscriptionsRepository.subscribedChannels()` in `viewModelScope` for its whole life, with no `catch`. The state's `subscribedIds` is null until the first answer, and a channel row draws no button while it is null. The read of the saved subtitles beside it does have a `catch`.

## Goals / Non-Goals

**Goals:** a subscriptions read that throws leaves Search YouTube working, with no button that could be wrong.

**Non-Goals:** the same uncaught read on the channel page, and subscribe and unsubscribe writes that throw. They are listed for the coordinating session, for an issue of their own.

## Decisions

- **A new intent, `SubscriptionsUnreadable`.** The ViewModel catches the throw and dispatches it. The reducer sets `subscribedIds` back to null and closes the Unsubscribe dialog. `KeptUnreadable` and `WatchStateUnreadable` on the video screen follow the same pattern. An empty set, as the searchable mark uses, would be wrong here: every row would say "Subscribe", also for channels the user subscribes to.
- **No button, instead of a disabled button or an error text.** Null already means "not known", and the reducer and the ViewModel already refuse Subscribe and the dialog while it is null. The search itself works, so an error in its place would hide good results. A disabled button would still have to say "Subscribe" or "Subscribed".
- **No new try while the screen stays open.** A database that can't be read rarely recovers within a visit. The next Search YouTube has a new ViewModel, which reads again. The read of the saved subtitles behaves the same way.

## Risks / Trade-offs

- [The user isn't told why the buttons are missing] -> The inbox and the Channels screen, which read the same table, say that the phone's data can't be read and that a restart may help.
