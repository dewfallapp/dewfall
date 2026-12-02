# Design

## Context

See proposal.md for why. What this change builds on:

- The `channels` table keeps each subscription's ID, name, description, avatar links as JSON, and time of subscribing. `saveChannelUploads` merges a save's details into a subscribed channel's row in one transaction, and `moveSubscription` replaces a moved channel's row with a new one under the new ID. The database is still at version 1, so a schema change needs no migration, only the exported schema file that the build writes.
- RepositoriesUploadsChecker in `:core:data` runs every check, the user's and the app's own, one channel after another: it asks the YouTube layer for the channel's uploads, moves the subscription when YouTube answered under another ID, and saves the uploads. Cancelling a check cancels its coroutine, and a save in flight finishes in the app-wide scope.
- #256 added `@ImageCalls`, the image loader's own OkHttp client, which `:app` provides, and ThumbnailSaver in `:core:download`, which saves a download's thumbnail through it: one link checked against its host, a 30-second call timeout, only a 200 `image/*` answer of at most 1 MiB, written in buffers with cancellation checks to a `.part` file, then renamed. ScreenDensity, in `:core:download`, gives the screen's density.
- The image loader's first interceptor, ImageLinkRule in `:app`, lets a File through only when DownloadFiles says, by its path, that it is a download's saved thumbnail. RemoteImage in `:core:ui` shows a saved file first and falls back to the links when Coil reports an error for it.
- The inbox's cards and the Channels screen's rows draw ChannelAvatar at 40dp, grown with the font size. The inbox reads each channel's avatars from SubscriptionsRepository's `subscribedChannels()`, and the Channels screen from `channelOverviews()`, whose rows hold a SubscribedChannel.

## Goals / Non-Goals

**Goals:**

- A subscribed channel's card and row show its picture offline, whatever the image cache holds.
- No request that a check wouldn't need: one per channel whose picture changed or isn't saved.
- One copy of the image request's rules, shared with the thumbnail saver.
- A loader that opens no file beyond the saved thumbnails and the saved channel pictures.

**Non-Goals:**

- Saving at the moment of subscribing, or when the channel page saves a subscribed channel's uploads. The next check saves the picture.
- Pictures on the channel page, the video screen and Search YouTube.
- Retrying a failed picture before the next check.

## Decisions

### Two columns on `channels` record the saved picture

ChannelEntity gets `picture_file`, the saved file's name, and `picture_link`, the link it was saved from, both nullable and null for a new subscription. The link lets a check see that the picture it would save is the one already saved, so it sends nothing. The name is a random UUID, made anew for each save, so no path holds a channel ID, and a new picture gets a new path, which Coil's memory cache doesn't confuse with the old one. Both columns go with the row: unsubscribing deletes them, and a moved channel's new row starts without them. `saveChannelUploads` copies the whole row, so it keeps them, and it runs in a transaction, so a picture written meanwhile isn't lost.

ChannelDao gets `setPicture(id, file, link)`, an UPDATE that returns how many rows it changed, and `pictureFiles()`, the names that rows hold. The database stays at version 1, and the build rewrites `core/database/schemas/.../1.json`.

Alternatives: a table of its own, joined to `channels` on every read, with its own cleanup when a channel goes; or no record at all, with the file named after a hash of the channel's ID, which still ties a path to a channel, and can't say which link the file came from.

### Each check saves the pictures, after each channel's uploads

In RepositoriesUploadsChecker, after a channel's uploads are saved, under the ID that YouTube answered for, and after the check's progress records that channel, the check calls ChannelPictures `keep` for that ID and waits for it. Calling it after the progress save matters: a run that stops during a picture request has already kept the channel's answer and its place, so the next run starts after that channel, as the background-sync spec's "A check that goes on asks for each channel about once" asks. The picture then waits for the next check that reaches the channel. So the picture request goes out only after YouTube answered for the channel, on the check's connection, and is cancelled with the check, as the background-sync spec's "The app's check stops when its conditions end" asks. A channel that the check skipped or didn't reach gets no request. The first check after a Takeout import, whose channels have no avatars until then, saves their pictures, because the save brings the avatars first.

`keep` reads the channel's row. It asks ChannelPictureSaver for the link to save from its avatars: the size `forWidth` picks for the card emblem's width at a font scale of 2, on this screen, and only when that link is on yt3.ggpht.com or yt3.googleusercontent.com. It does nothing when there is no link, or when the row's `picture_link` is that link and its file exists. Otherwise it saves the image under a new name, records it with `setPicture`, and deletes the old file. When `setPicture` changed no row, because the user unsubscribed meanwhile, it deletes the new file. It says whether it saved one, whether it couldn't save it, or whether the image host couldn't be reached, and the check counts the saved pictures in its log line, as a count only.

### A check stops asking for pictures after the image host can't be reached

Each picture request may take up to 30 seconds, and a failed picture doesn't stop the check. On a network that lets YouTube's answers through but drops traffic to yt3.ggpht.com, every channel would then cost a 30-second wait, again at every check, while the inbox's button stays disabled. So when `keep` reports that the request failed before the whole answer came, the check sends no more picture requests until it ends. A 404, a non-image, an answer over 1 MiB or a file that can't be written is one picture's problem, and the check goes on asking for the others. The next check starts afresh.

Alternatives: saving at subscribe, which sends a request on any connection for a picture that the screen the user subscribed from has just loaded into the cache; or a separate pass after the check, which the overnight work would have to wait for, and which could run after the check's conditions ended.

### One lock, and a cleanup that runs under it

ChannelPictures is a singleton with a Mutex that `keep` and `cleanUp` take, so a cleanup never deletes a `.part` that a save is writing. `cleanUp` lists the folder and deletes every file whose name no row's `picture_file` holds, `.part` files included. It runs at the start of each check, after an unsubscribe, and after a move, the last two from RoomSubscriptionsRepository, in the app-wide scope after the row's change, as its other writes run. So unsubscribing deletes the picture at once, and a file left by a process that ended between the rename and `setPicture` goes at the next check. `unsubscribe` therefore returns only after a picture save in progress ends, up to about 30 seconds. Its callers, the channel page and Search YouTube, launch it and don't wait, so nothing on screen waits; its KDoc says so.

### The request reuses the thumbnail saver's code, in `:core:download`

`:core:data` gets an interface, ChannelPictureSaver, with `linkToSave(avatars)` and `save(link, part, target)`, which returns SAVED, REFUSED for an answer it doesn't keep (a status other than 200, not an image, over 1 MiB) or a file it can't write, or UNREACHABLE for a request that failed before the whole answer came (a host that can't be reached, a dropped connection, the 30-second limit), so the check can tell the two failures apart. `:core:download` implements it, because the image request already lives there: ThumbnailSaver's request and write move into one internal ImageFileFetch, which both savers call, so the 200, `image/*`, 1 MiB, 30-second timeout, buffered write, cancellation and rename rules stay in one place, as does ScreenDensity. ImageFileFetch never logs. Each saver logs its own warning with constant text and the reason's name. This follows DownloadScheduler, an interface in `:core:data` that `:core:download` binds.

`:core:model` gets the hosts for channel pictures, `YouTubeAvatarHosts`, with `isYouTubeAvatarLink`, next to `isYouTubeThumbnailLink`, and the card emblem's width, `CHANNEL_CARD_EMBLEM_DP`, 40, which the inbox and the Channels screen draw their emblems at, with `savedChannelPictureWidthPx(density)`. On a phone of 2.625 pixels per dp, that is 210 pixels, so the saver picks the smallest size at least that wide, or YouTube's widest. The check's answer comes from NewPipeExtractor v0.27.1's `YoutubeChannelExtractor.getAvatars()`, which reads the channel page header's `decoratedAvatarViewModel` sources, and the saved response `core/youtube/src/test/resources/youtube/uploads-nasa/02-browse.json` gives them at 72, 120 and 160 pixels. So the saved picture is usually 160 pixels wide, a few kilobytes: sharp up to about one and a half times the default font size on that phone, and as sharp as the card's picture loaded from the same links at any size. The 88 and 176 sizes appear in search and video-page answers, which the check doesn't read.

Alternatives: moving the request into `:core:data`, which would copy FormatWriter's call helpers or move them out of `:core:download`; or a client of its own, which would copy the host rule.

### Where the files live, and how the loader knows them

ChannelPictureFiles in `:core:data`, like DownloadFiles, has `root`, `noBackupFilesDir/channel-pictures`, `file(name)`, `part(name)`, `names()` and `isPicture(file)`. `isPicture` reads only the path: an absolute path with no `.` or `..` part, whose parent is exactly the root, and whose name is a UUID in its canonical lower-case form, so a `.part` file, or any other name, isn't one. One public function, `channelPictureFiles(context)`, gives the folder to Hilt and to `:app`'s image loader. ImageLinkRule's File check becomes "a saved thumbnail or a saved channel picture".

### The subscription carries the path, and the emblem falls back on failure

SubscribedChannel gets `savedPicture: String?`, the file's absolute path, which RoomSubscriptionsRepository fills from `picture_file` without touching the disk. ChannelOverview holds a SubscribedChannel, so the Channels screen gets it too. The inbox's Loaded intent carries the saved pictures with the avatars, and its card group gets `channelSavedPicture`. ChannelAvatar takes `savedPicture` and passes it to RemoteImage, whose `savedThumbnail` parameter becomes `savedImage`, with the same fallback to the links. The inbox and the Channels screen pass it. Other callers pass none.

## Risks / Trade-offs

- [A channel subscribed from Search YouTube has no saved picture until the next check] → the screen it was subscribed from loaded the picture into the cache, and the overnight check saves it the same night.
- [A user's check on mobile data now also fetches pictures] → only for channels whose picture changed or isn't saved, a few kilobytes each. The cards would load the same pictures as they show.
- [A check takes longer by one image request per new picture] → the request has a 30-second limit, most answers come in well under a second, after the first check few channels need one, and a host that can't be reached costs one wait per check, as "A check stops asking for pictures after the image host can't be reached" says.
- [YouTube's avatar links change between checks with no new picture] → every check would fetch every picture again. The hand check runs two checks in a row and expects the second's log line to count 0 pictures.
- [The schema changes while other branches may change it too] → the database stays at version 1, and the branch that merges second rebases and lets the build write the schema file again.
- [The Downloads screen's space total counts saved thumbnails but not saved channel pictures, and #63's storage limit measures with that total] → the pictures aren't downloads, and the folder holds one picture per subscribed channel, a few kilobytes each, so even hundreds of channels add well under the rounding of the total.
- [The user makes the display size larger after a save] → the picture was picked for twice the default font size, which leaves room, and it still fills its circle.

## Migration Plan

No migration: the database stays at version 1, as AGENTS.md allows before the first public release. A phone that ran an older build can't open the database after installing this one, because Room finds a different schema under the same version number, so clear the app's data after installing it, as docs/architecture.md's "Schema changes" says. No public release exists, so no user has such a database. On a fresh install, every subscription starts with no picture, and the first check saves them.
