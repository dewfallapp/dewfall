# Design

## Context

See proposal.md for why. What this change builds on:

- Each download has its own folder under `noBackupFilesDir/downloads`, named by a random UUID, which DownloadFiles in `:core:data` manages. Cancelling or removing a download deletes the folder, and each run of the queue deletes every folder there that no download names (ADR 0010). The `downloads` table keeps the summary's thumbnail links as JSON.
- VideoDownloader in `:core:download` writes the chosen formats' files, then calls `finish`, which records the bytes on the phone and marks the row DOWNLOADED. A pause, a stop or a remove cancels the attempt, and the next run skips the files already complete.
- The image loader lives in `:app` (ADR 0011). Its first interceptor, ImageLinkRule, refuses every data that isn't a YouTube image link, a `java.io.File` included. Its HTTP client, `imageClient()`, is internal to `:app`: it checks the host again in ImageHostRule, follows no redirect, keeps no cookies and asks for `en-GB`.
- Coil 3.6.3 maps a `java.io.File` to a `file:` URI and reads it with FileUriFetcher, which its common components add even with the service loader off, after the interceptors run. A file that doesn't exist fails the request, which AsyncImage reports through `onError`.
- VideoRowItem in `:core:ui` draws its thumbnail box 72dp wide at the default font size, scaled up with the font size, and asks RemoteImage for the size that fits, through `imageLink`, one function.
- Rows that know a video's download status: the inbox's rows, through the statuses map, and the Downloads screen's rows. Search YouTube's and the channel page's rows don't.

## Goals / Non-Goals

**Goals:**

- A finished download's row shows its thumbnail offline, whatever the image cache holds.
- One image client and one host rule for every image request, the download job's included.
- No database change, so #65's schema change and this one don't collide.
- A loader that opens no file beyond a download's saved thumbnail.

**Non-Goals:**

- Channel pictures of subscribed channels ([#297](https://github.com/dewfallapp/dewfall/issues/297)).
- Saving a thumbnail again later for a download whose save failed. Its rows load the links, as before this change.
- Thumbnails for downloads that finished before this change. No public release exists, so no user has any.
- Search YouTube's and the channel page's rows, which have no download status.
- A thumbnail on the video screen or in the media notification.

## Decisions

### The thumbnail is a file in the download's folder

DownloadFiles names it `thumbnail`, next to `video.mp4` or `media.mp4`, written first to `thumbnail.part` and then renamed, as the media files are. It has no extension: i.ytimg.com serves JPEG or WebP, and Coil reads an image by its bytes, not its name. In the folder, it goes wherever the folder goes: cancel, remove, the files starting again from an empty folder, and the cleanup of folders that no download names all delete it with no new code. No column records it, so the database doesn't change.

Alternatives: a folder of its own for thumbnails, which needs its own cleanup and a link from each row to its file; or Coil's disk cache with a longer life, which is the cache that drops them now, and which Android may clear.

### The download job saves it before it marks the download finished

In VideoDownloader, after the last media file is complete and before `finish`, a new ThumbnailSaver writes the thumbnail. `finish` records the media files' bytes only, as today. RoomPlayableDownloads checks that the media files add up to exactly the recorded bytes before it plays a download from its files, so counting the thumbnail there would make every download with a thumbnail Incomplete, and it would stream instead of playing offline. The space on the Downloads screen still counts every byte, as "The space counts every byte downloads keep" says: `bytesInUse` adds the saved thumbnails' file sizes to the recorded bytes. A new DownloadFolderDao query lists the folders of finished downloads as a Flow. Room runs a Flow's query again after any write to the table, progress writes included ([Room's guide to async queries](https://developer.android.com/training/data-storage/room/async-queries), checked on November 30, 2026), so `distinctUntilChanged()` sits on that Flow, before anything reads a file. The repository then maps each new list, on the files dispatcher, to the sum of their thumbnail files' lengths (0 for a missing file), and combines it with the recorded sum. The list changes only when a download finishes or goes, so the files are read then, not at each progress write. No schema change. When `thumbnail` is already complete, such as after a crash between its rename and `finish`, the saver makes no request, as `write` skips complete media files. A stop or a pause during the save cancels it like any other part of the attempt: the `.part` stays or goes with the folder, and the next run, which finds every media file complete, saves the thumbnail again and finishes. A remove deletes the folder after the attempt ends, as it does today.

A failed save, for any reason but cancellation, logs one warning with constant text and lets the download finish without a thumbnail. Failing the download, or retrying it later, would hold a playable video back for an image that the links can still load online.

### Which size

The saver picks with `forWidth`, the same function the rows use, for a width of `ceil(72 * 2 * density)` pixels: the row's box at twice the default font size, on this phone's screen density. Android's font size setting goes up to 200%, so no font size stretches the saved image when YouTube gives a size that wide; a larger display size later still can, as Risks says. On a phone of 2.625 pixels per dp, that is 378 pixels, which picks a 480-pixel-wide size where YouTube offers one, some tens of kilobytes. The 72dp width and `:core:ui`'s `imageWidthPx` move to `:core:model`, and the saver calls `imageWidthPx` with a font scale of 2, so the box and the saver can't drift apart. The screen density comes from `Resources.displayMetrics` through a small interface in `:core:download`, ScreenDensity, which DownloadEngineModule binds to an implementation over the application Context, so tests set it.

Alternative: the size the row asks for at the current font size, which would be blurry after the user makes the text larger.

### The request goes through the rows' image client

`:core:data` gets a qualifier, `@ImageCalls`, for an OkHttp `Call.Factory`. `:app` provides it in a Hilt module from one shared client, the same instance that Coil's network fetcher uses, so the download job's request passes ImageHostRule, follows no redirect, keeps no cookies and asks for `en-GB`, exactly as the rows' requests do, and nothing else in the app builds a client for images. The saver also checks `isYouTubeThumbnailLink` before it makes a call, which accepts an `isYouTubeImageLink` link only on i.ytimg.com, so a link to another host, YouTube's two hosts for channel pictures included, sends nothing.

The saver keeps the answer only when its status is 200, its Content-Type is `image/*`, and its body is at most 1 MiB. It sets a 30-second timeout on the whole call, so a host that trickles bytes can't hold a playable download back for long. It reads the body in buffers and checks for cancellation between them, and it cancels the call when its coroutine is cancelled, as FormatWriter does. Blocking work runs on the download dispatcher.

Alternatives: Coil's ImageLoader in the download job, which would decode the image to a bitmap only to encode it again, and whose disk cache is the thing that drops images; or a client of the download engine's own, which would copy the host rule into a second place.

### The row's status carries the file, and the row falls back on failure

DownloadStatus.Downloaded gets `savedThumbnail: String?`, the file's absolute path, null by default, which the repository fills with the download's thumbnail path. A String, not a `java.io.File`, because Compose treats a String as stable, so a row with an unchanged status can skip recomposition. RemoteImage turns it into a File for Coil. The repository fills it for every finished download. It doesn't check that the file exists, because the status Flows are main-safe and come straight from the database. The inbox and the Downloads screen pass it to VideoRowItem.

RemoteImage takes the file and keeps a remembered flag, "the file failed". It shows the file first. When Coil reports an error for it, such as a missing or unreadable file, the flag flips and RemoteImage loads the link that fits, as it does today. A pure function, `imageModel`, decides between the file and the link, so a unit test covers every case. The flag resets when the file changes.

Alternative: a column that records a saved thumbnail, which needs a schema change and still needs the fallback, because a file can go missing.

### The loader allows a saved thumbnail's file, and nothing else

ImageLinkRule takes a check for files, which `:app` builds from DownloadFiles' root: a `java.io.File` passes only when its path is absolute, has no `.` or `..` part, and is exactly `<root>/<one folder>/thumbnail`. The check reads only the path, never the disk, because Coil may run interceptors on the main thread. Strings and URIs are judged as before, so a `file:` link is still refused. The downloads root moves to one public function in `:core:data`, which both DownloadModule and `:app`'s loader call.

## Risks / Trade-offs

- [The connection drops just as a download ends, so its thumbnail isn't saved] → its rows load the links as before, and show the thumbnail while the cache holds it. A later change can save missing thumbnails when downloads run again.
- [YouTube serves a larger image than expected] → the saver refuses any answer over 1 MiB, many times the size it picks, so a strange answer can't fill the phone.
- [The download job now makes a request that isn't to googlevideo.com] → it goes to the image host that the rows already load from, through the same client and rules, once per download, and the downloads spec says so. PRIVACY.md says so too.
- [The user makes the display size larger after a download] → the saved image was picked for the density at download time, so it can be slightly stretched. It is sized for twice the default font, which leaves room, and the row still fills its box.
- [A row tries a file that doesn't exist, for a download whose save failed] → one failed file open, then the links, as before this change.

## Migration Plan

No migration: no database change, and downloads that finished before this change have no thumbnail file, so their rows load the links as before.
