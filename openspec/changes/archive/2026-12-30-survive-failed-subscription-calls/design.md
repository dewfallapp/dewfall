# Design

## Context

- `ChannelViewModel.readSubscriptions()` collects `subscribedChannel(id)` for each of the page's IDs with no `catch`. `ChannelState.reads` holds the answers, and a missing one makes the subscription Unknown, which shows no card.
- `ChannelViewModel` has `writeFailed`, a CoroutineExceptionHandler that its subscribe and its save use. Its unsubscribe doesn't. `YouTubeSearchViewModel` has none.
- `ReaderTakeoutImportRepository.importFrom` turns a file's errors into `TakeoutImportResult.Failed`, but lets an error of `subscribeAll` through, and `TakeoutImportViewModel` doesn't catch it.
- `ChannelDao.subscribeAll` is one transaction: Room's generated code calls `performSuspending(__db, false, true)`, whose last argument is `inTransaction`. So a write that fails halfway leaves none of the file's channels, as "An import subscribes to all of its channels or none" asks.

## Goals / Non-Goals

**Goals:** none of these failures crashes the app, and no screen claims a subscription that the phone doesn't hold.

**Non-Goals:** telling the user why a single Subscribe or Unsubscribe did nothing, and retrying by itself.

## Decisions

- **A new intent, `SubscriptionsUnreadable`, on the channel page**, as Search YouTube has. The reducer forgets every answer in `reads` and closes the dialog. An answer of "not subscribed" would be wrong: the card would offer Subscribe for a channel the user may follow. The catch sits on the whole read, so when one of a moved channel's two IDs can't be read, the page forgets both, because the card covers both.
- **No new try while the page stays open**, as on Search YouTube. The next page has a new ViewModel.
- **`writeFailed` for the other writes.** The screens already change only when the database answers, so there is nothing to undo. The handler ignores cancellation by itself. Alternative: a message such as "Couldn't unsubscribe". The channel page's Subscribe, the inbox's and the Downloads screen's buttons show none, so one here would stand out, and the unchanged button already says that nothing happened.
- **The import catches in the repository, not in the ViewModel.** Its result already has a type for failures, and only the repository knows whether the file or the save failed. FileUserDataRepository, which imports Dewfall's own export, does the same: it passes CancellationException on, catches the rest and logs a warning. The new reason is `TakeoutImportFailure.NOT_SAVED`.
- **The import does say so**, unlike the two buttons: the screen is waiting for a result, and "Reading the file" would otherwise never end.
- **The banner says "may be full"**, because the repository can't tell a full disk from a damaged database.

## Risks / Trade-offs

- [A user on a full phone taps Unsubscribe and nothing seems to happen] -> The dialog closes and the button still says "Subscribed", which is true.
- [An unsubscribe can delete the row and then fail to delete the saved picture] -> The card follows the row and says "Not subscribed". A later cleanup of pictures deletes the file.
