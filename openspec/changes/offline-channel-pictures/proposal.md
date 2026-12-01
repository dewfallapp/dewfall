# Proposal

## Why

The inbox's cards and the Channels screen show each subscribed channel's picture only while the image cache still holds it. The cache keeps up to 64 MiB, drops the least recently used images first, and Android may clear it. Once it does, a card shows the emblem with the initial while the phone is offline, even though the card's videos may be downloaded and play offline ([#297](https://github.com/dewfallapp/dewfall/issues/297)). #256 solved the same problem for downloaded videos' thumbnails, and left channel pictures to this change.

## What Changes

- **A check keeps each subscribed channel's picture.** When a check for new videos, the user's or the app's own overnight one, saves a subscribed channel's uploads, it also saves one size of the channel's picture on the phone, unless the picture it saved before is still the one the channel's details name. So the first check after a subscription or a Takeout import saves the picture, and a later check saves it again only when YouTube gives the channel a new picture. Subscribing alone sends no new request: the screen the user subscribed from already loaded the picture into the cache, and the next check keeps it.
- **One size, for the cards.** The size is the one the inbox's card emblem asks for at twice the default font size on this phone, the largest font size Android offers, or the widest that YouTube gives when none is that wide. The Channels screen's emblem is the same size. A check's answer usually gives a channel's picture at 72, 120 and 160 pixels, so the saved picture is usually the 160-pixel one, a few kilobytes, as sharp as the cards' pictures loaded from the links at most font sizes.
- **Requested like the lists' images.** The request goes through the same image client as the rows' images and a download's thumbnail: HTTPS only, only YouTube's image hosts, no redirects, no cookies, British English, no country. It goes only to yt3.ggpht.com or yt3.googleusercontent.com, YouTube's hosts for channel pictures, for a link that the YouTube layer gave. The image hosts and these rules were approved on November 22 and 26, 2026, and ADR 0011 records them. What is new is that a check makes these requests, on the check's connection: any connection for the user's check, an unmetered one while charging for the app's own.
- **A picture never fails the check.** If a picture can't be saved, because the request fails or the answer isn't a 200 image of at most 1 MiB, the check goes on and counts nothing against it. The card then loads the links, as today, and the next check tries again. A cancelled check, such as when the phone is unplugged, cancels its picture request too. When a picture's request can't reach the image host or times out, the check sends no more picture requests, so a network that blocks the image hosts costs one request's wait, not one per channel.
- **Kept privately, and deleted with the subscription.** The pictures live in a folder of their own in the app's private storage, which Android doesn't back up or transfer, under random names, so no path holds a channel ID. Unsubscribing deletes the channel's picture. A new picture replaces the old one. Each check first deletes any file in the folder that no subscription names, such as after a channel moved to another ID.
- **Cards take the saved file first.** The inbox's cards and the Channels screen's rows show the saved picture, with or without a connection. When the file is missing or can't be read, they load the links as before, and show the emblem with the initial while they can't.
- **The image loader opens only those files too.** It still refuses every `file:`, `content:`, `data:` and `android.resource:` link and every other file. It opens a finished download's saved thumbnail, as before, and now a saved channel picture in its own folder.
- **The Channels screen's privacy text names its image requests.** "The Channels screen keeps channels private" says showing the screen sends no request to YouTube, which its pictures have contradicted since list-images. It now names them, as the inbox's text does.

Not in this change: saving a picture at the moment of subscribing, which would add a request on any connection while the cache already holds the picture; the channel page's header, the video screen's channel row and Search YouTube's channel rows, which need a connection to show a channel at all, or show channels the user may not subscribe to.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `subscriptions`: new requirements "A check keeps each subscribed channel's picture", "A channel's picture is requested like the lists' images", "A check stops asking for pictures when the image host can't be reached" and "A saved channel picture goes with its subscription". "Unsubscribing removes only the subscription" now says it deletes the channel's saved picture. "What Dewfall keeps stays on the phone" names the check's picture requests next to the YouTube layer's and the lists' image requests, and its scenario "Saving and reading" says that no request leaves the phone because of the save or the read. "The Channels screen keeps channels private" names the requests for the pictures it shows.
- `list-images`: a new requirement, "A subscribed channel shows its saved picture", for the inbox's cards and the Channels screen, with the fallback to the links. "Images load only from YouTube's image hosts" and "An image asks for the size it fills" name the saved channel pictures next to the saved thumbnails. The living spec's Purpose names them too, edited directly, because archiving doesn't rewrite a Purpose.
- `background-sync`: "The app's check works quietly" names the check's requests for channel pictures.
- `inbox`: "The inbox keeps videos private" names the check's requests for channel pictures, in its text, split into shorter sentences, and in its scenario "Checking for new videos".

## Impact

- `:core:database`: two nullable columns on `channels`, the saved picture's file name and the link it came from, and queries to set them and to list the names. The database stays at version 1, so no migration, and the exported schema changes.
- `:core:model`: the card emblem's width and the saved picture's width; the hosts for channel pictures and a check of a link against them; SubscribedChannel carries the saved picture's path.
- `:core:data`: where the pictures live (ChannelPictureFiles, like DownloadFiles), the keeper that decides, names, records and cleans up, called by the check, by unsubscribe and by a move, and an interface for the request, which `:core:download` implements.
- `:core:download`: the request and the file write, shared with the thumbnail saver, so both keep one copy of the 200, `image/*`, 1 MiB, timeout and cancellation rules.
- `:app`: ImageLinkRule allows a saved channel picture's file too. An emulator test with the fake image client.
- `:core:ui`: ChannelAvatar takes the saved file, through RemoteImage's existing fallback.
- `:feature:inbox-logic`, `:feature:inbox-ui`, `:feature:channels-ui`: pass the saved picture to the emblem.
- No new dependency.
- Docs: ADR 0011 note, ADR 0012 note (the overnight check now also requests channel pictures), docs/architecture.md, PRIVACY.md, docs/testing.md, AGENTS.md (the check uses the image client, and what the fake image calls answer), docs/roadmap.md.

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, given on December 2, 2026, in a cross-session message, to the question "#297 (OpenSpec change offline-channel-pictures, commit d81bb5c1): approve?" Its answer, word for word:

> #297: OpenSpec change offline-channel-pictures at d81bb5c1 is approved. Answered by the coordinating session under the maintainer's delegation of December 1, 2026.
>
> Quote it in the PR as: Q "#297 (OpenSpec change offline-channel-pictures, commit d81bb5c1): approve?" A "Approved." December 2, 2026, cross-session message from the coordinating session.
>
> I read the proposal and all four deltas. The new requests stay on ADR 0011's hosts and rules. The Channels-screen privacy fix is right. Not saving a picture on subscribe is right.
>
> Two notes. You can take them in the build, and neither needs a new approval unless the spec text changes:
> - Saved channel pictures don't count in the Downloads screen's space total, but #256's thumbnails do. That's fine at a few KB each. Say so in design.md, because #63 (storage limit) runs in parallel and measures with that total.
> - Your message says the worktree is 281-swipe-background-worker-77d916. That's the folder of the archived #299 session. Make sure you're working in your own worktree, and don't delete that folder without telling me.

This is the approval that AGENTS.md's "Spec first" asks for. Its first note is in design.md's Risks. Its second was answered in a cross-session reply, which said that the folder is the one the app gave this session, on a fresh branch from origin/main, and asked whether to move. The coordinating session's answer, on December 2, 2026, in a cross-session message, was about where the session works, not a decision on the change, word for word:

> #297: stay where you are. The app reused that folder after #299's session was archived, and your branch and tree are your own. Go on to the maintainer's plan check.

The maintainer subagent's plan check then asked for two spec text changes. Answered by the coordinating session under the maintainer's delegation of December 1, 2026, given on December 2, 2026, in a cross-session message, to this question, word for word:

> #297 (offline-channel-pictures, commit dea95d43): approve two spec text changes from the maintainer subagent's plan check?
> 1. New subscriptions requirement "A check stops asking for pictures when the image host can't be reached": when a picture's request can't reach the image host or gets no whole answer within 30 s, the check sends no more picture requests until it ends; uploads go on as before, and the next check asks again. A 404 etc. doesn't stop later picture requests. (Fewer requests than the approved text; avoids a 30 s wait per channel on a network that blocks yt3.)
> 2. "The inbox keeps videos private": same meaning, split into shorter sentences (check's requests and download's requests each get their own sentence).
> Also no spec change but design: the picture request now comes after the check's progress save, so a run stopped during it doesn't re-ask YouTube for that channel.

Its answer, word for word:

> #297: both spec text changes at dea95d43 are approved. Answered by the coordinating session under the maintainer's delegation of December 2, 2026... correction: under the maintainer's delegation of December 1, 2026 (that is the marking to quote).
>
> Quote: Q "#297 (offline-channel-pictures, commit dea95d43): approve two spec text changes from the maintainer subagent's plan check? 1. "A check stops asking for pictures when the image host can't be reached" 2. "The inbox keeps videos private" split into shorter sentences" A "Approved." December 2, 2026, cross-session message from the coordinating session.
>
> I read the diff. Item 1 only sends fewer requests. Item 2 has the same meaning. Moving the picture request after the progress save is fine as a design change.

The reviewer and the plan check then asked for two more spec text changes. Answered by the coordinating session under the maintainer's delegation of December 1, 2026, given on December 2, 2026, in a cross-session message, to this question, word for word:

> #297 (offline-channel-pictures, commit ae85f9df): approve two spec text changes from the reviewer and the plan check? No behavior change.
> 1. Subscriptions "What Dewfall keeps stays on the phone" (now a MODIFIED delta): the list of where data may go adds "in a check's requests for the subscribed channels' pictures that 'A check keeps each subscribed channel's picture' allows", next to the YouTube layer's and the lists' image requests; its scenario "Saving and reading" THEN becomes "...and no request leaves the phone because of the save or the read" (a check's picture request follows a save, so the old wording read as forbidding it).
> 2. Subscriptions scenario "A network that blocks the image hosts": WHEN names both avatar hosts, "blocks yt3.ggpht.com and yt3.googleusercontent.com", instead of only yt3.ggpht.com (the check's links are usually on the second).
> Also, no spec change: a picture file that can't be written now counts as refused (the check goes on), and only a request that fails before the whole answer stops later picture requests, matching the approved requirement's wording.

Its answer, word for word:

> #297: both spec text changes at ae85f9df are approved. Answered by the coordinating session under the maintainer's delegation of December 1, 2026. December 2, 2026, cross-session message from the coordinating session. Quote: "Yes to both: "What Dewfall keeps stays on the phone" names the check's picture requests, and its scenario says no request leaves the phone because of the save or the read; the blocked-network scenario names both yt3 hosts." The two code-only changes you listed need no approval.
