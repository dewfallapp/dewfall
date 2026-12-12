# Design

## Context

SpaceWaitNotice follows SpaceWaitRecord's `state()` for the life of the process. It posts "Downloads paused" (ID 2002) when the wait holds and isn't notified, records `notified`, and from then on does nothing until the wait ends, when it cancels the notification. The record holds `notified` only, not whether the notification still shows, because the user can swipe it away without the app hearing of it. The change end-space-wait-by-its-limit (#331, #340) gives each wait an ID, which SpaceWaitState carries.

The progress notification (#62, OvernightProgress) already updates a notification in place and stops after a swipe. It reads `NotificationManager.getActiveNotifications()` before an update and counts a swipe only from a read made a second or more after its own last post, because NotificationManagerService adds a post to that list on its own handler, a little after `notify` returns (docs/architecture.md's "The progress notification").

## Goals / Non-Goals

Goals: the notification's count, limit and sentence match the banner while it shows; a swiped notification never comes back during the wait.

Non-goals: telling the app of a swipe through a delete intent, which needs a receiver and a stored flag; the progress notification.

## Decisions

### When to update

The notice remembers, in memory, `shown`: the wait's ID and the SpaceWait it last posted or updated. When the wait holds, is notified, and its ID or SpaceWait differs from `shown`, the notice asks AndroidSpaceWaitNotifications whether the notification still shows. If it shows, the notice posts the new SpaceWait under the same ID; either way it sets `shown`, so it asks again only at the next change. After a process start `shown` is empty, so the first state of a notified wait asks once; an update with the same words changes nothing the user sees.

### Whether it still shows

`shows()` reads `getActiveNotifications()` for ID 2002 (API 23, below the app's minSdk 29). As in #62, a read within one second of the notice's post for a new wait counts as showing, because the post may not be on the list yet. An update starts no such second, since it replaces a notification that Android already lists. A read that throws counts as not showing here, unlike #62's notice: the spec says a swiped "Downloads paused" SHALL NOT show again during the wait, and updating after a failed read could bring a swiped one back. The cost: after such a read the notification can keep a stale count until the wait's next change, which reads again. The failure is logged as "Wait for space notification not changed".

### Keeping its place

`notify` with an ID that is still active updates that notification (NotificationManager's reference). The update keeps the posted notification's `when`, read from the active notification, so the shown time and the place in the shade stay. `setOnlyAlertOnce(true)` and the silent "Downloads" channel keep it from sounding.

## Risks / Trade-offs

- A swipe between the read and the update brings the notification back once, the same window as the progress notification's. It needs the swipe within the few milliseconds between two calls.
- After a failed read, the notification keeps its old words until the wait changes again.

## Migration Plan

None.
