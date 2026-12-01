# Proposal

## Why

The inbox's cards and the Channels screen show each subscribed channel's picture only while the image cache still holds it. The cache keeps up to 64 MiB, drops the least recently used images first, and Android may clear it. Once it does, a card shows the emblem with the initial while the phone is offline, even though the card's videos may be downloaded and play offline ([#297](https://github.com/dewfallapp/dewfall/issues/297)). #256 solved the same problem for downloaded videos' thumbnails, and left channel pictures to this change.

## What Changes

- **A check keeps each subscribed channel's picture.** When a check for new videos, the user's or the app's own overnight one, saves a subscribed channel's uploads, it also saves one size of the channel's picture on the phone, unless the picture it saved before is still the one the channel's details name. So the first check after a subscription or a Takeout import saves the picture, and a later check saves it again only when YouTube gives the channel a new picture. Subscribing alone sends no new request: the screen the user subscribed from already loaded the picture into the cache, and the next check keeps it.
- **One size, for the cards.** The size is the one the inbox's card emblem asks for at twice the default font size on this phone, the largest font size Android offers, so the saved picture is sharp at any font size. The Channels screen's emblem is the same size.
- **Requested like the lists' images.** The request goes through the same image client as the rows' images and a download's thumbnail: HTTPS only, only YouTube's image hosts, no redirects, no cookies, British English, no country. It goes only to yt3.ggpht.com or yt3.googleusercontent.com, YouTube's hosts for channel pictures, for a link that the YouTube layer gave. The image hosts and these rules were approved on November 22 and 26, 2026, and ADR 0011 records them. What is new is that a check makes these requests, on the check's connection: any connection for the user's check, an unmetered one while charging for the app's own.
- **A picture never fails the check.** If a picture can't be saved, because the request fails or the answer isn't a 200 image of at most 1 MiB, the check goes on and counts nothing against it. The card then loads the links, as today, and the next check tries again. A cancelled check, such as when the phone is unplugged, cancels its picture request too.
- **Kept privately, and deleted with the subscription.** The pictures live in a folder of their own in the app's private storage, which Android doesn't back up or transfer, under random names, so no path holds a channel ID. Unsubscribing deletes the channel's picture. A new picture replaces the old one. Each check first deletes any file in the folder that no subscription names, such as after a channel moved to another ID.
- **Cards take the saved file first.** The inbox's cards and the Channels screen's rows show the saved picture, with or without a connection. When the file is missing or can't be read, they load the links as before, and show the emblem with the initial while they can't.
- **The image loader opens only those files too.** It still refuses every `file:`, `content:`, `data:` and `android.resource:` link and every other file. It opens a finished download's saved thumbnail, as before, and now a saved channel picture in its own folder.
- **The Channels screen's privacy text names its image requests.** "The Channels screen keeps channels private" says showing the screen sends no request to YouTube, which its pictures have contradicted since list-images. It now names them, as the inbox's text does.

Not in this change: saving a picture at the moment of subscribing, which would add a request on any connection while the cache already holds the picture; the channel page's header, the video screen's channel row and Search YouTube's channel rows, which need a connection to show a channel at all, or show channels the user may not subscribe to.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `subscriptions`: new requirements "A check keeps each subscribed channel's picture", "A channel's picture is requested like the lists' images" and "A saved channel picture goes with its subscription". "Unsubscribing removes only the subscription" now says it deletes the channel's saved picture. "The Channels screen keeps channels private" names the requests for the pictures it shows.
- `list-images`: a new requirement, "A subscribed channel shows its saved picture", for the inbox's cards and the Channels screen, with the fallback to the links. "Images load only from YouTube's image hosts" and "An image asks for the size it fills" name the saved channel pictures next to the saved thumbnails. The living spec's Purpose names them too, edited directly, because archiving doesn't rewrite a Purpose.
- `background-sync`: "The app's check works quietly" names the check's requests for channel pictures.
- `inbox`: "The inbox keeps videos private" names the check's requests for channel pictures in its scenario "Checking for new videos".

## Impact

- `:core:database`: two nullable columns on `channels`, the saved picture's file name and the link it came from, and queries to set them and to list the names. The database stays at version 1, so no migration, and the exported schema changes.
- `:core:model`: the card emblem's width and the saved picture's width; the hosts for channel pictures and a check of a link against them; SubscribedChannel carries the saved picture's path.
- `:core:data`: where the pictures live (ChannelPictureFiles, like DownloadFiles), the keeper that decides, names, records and cleans up, called by the check, by unsubscribe and by a move, and an interface for the request, which `:core:download` implements.
- `:core:download`: the request and the file write, shared with the thumbnail saver, so both keep one copy of the 200, `image/*`, 1 MiB, timeout and cancellation rules.
- `:app`: ImageLinkRule allows a saved channel picture's file too. An emulator test with the fake image client.
- `:core:ui`: ChannelAvatar takes the saved file, through RemoteImage's existing fallback.
- `:feature:inbox-logic`, `:feature:inbox-ui`, `:feature:channels-ui`: pass the saved picture to the emblem.
- No new dependency.
- Docs: ADR 0011 note, docs/architecture.md, PRIVACY.md, docs/testing.md, AGENTS.md (what the fake image calls answer), docs/roadmap.md.

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, given on December 2, 2026, in a cross-session message: "#297 (OpenSpec change offline-channel-pictures, commit d81bb5c1): approve?" Answer: "Approved." This is the approval that AGENTS.md's "Spec first" asks for. Its note that saved channel pictures don't count in the Downloads screen's space total is in design.md's Risks.
