# Proposal

## Why

A downloaded video plays without a connection, but its row shows its thumbnail only while the image cache still holds it. The cache keeps up to 64 MiB and drops the least recently used images first, and Android may clear it. Once it does, an offline row shows the plain box, even though the video itself is on the phone ([#256](https://github.com/dewfallapp/dewfall/issues/256)).

## What Changes

- **A download keeps its thumbnail.** When a download's video and audio files are complete, the download job saves one size of the video's thumbnail into the download's own folder, next to its files, before it marks the download finished. The size is the one the row's thumbnail box asks for at twice the default font size on this phone, so the saved image is sharp at any font size Android offers.
- **Saved the same way rows load images.** The save is one request, to i.ytimg.com, for a link that the YouTube layer gave and that was saved with the download. It goes through the same image client as the rows' images: HTTPS only, only YouTube's three image hosts, no redirects, no cookies, British English, no country. It runs on whatever connection the download runs on. The image hosts and these rules were approved on November 22 and 26, 2026, and ADR 0011 records them. What is new is when the request happens: in the download job, without any screen open, once per download.
- **A failed save doesn't fail the download.** If the image can't be saved, for example because the connection drops at that moment, or the answer isn't an image, the download still finishes. Its row then falls back to the links, as today.
- **Deleted with the download.** The thumbnail lives in the download's folder, so cancelling or removing a download deletes it with the video's files, and the cleanup that deletes folders no download owns deletes it too. The space on the Downloads screen counts it, by its file's size, but the size the download records and its row shows stays the video and audio files', so a finished download still plays from its files.
- **Rows take the saved file first.** The inbox's rows and the Downloads screen's rows of a finished download show the saved thumbnail, with or without a connection. When the file is missing or can't be read, the row loads the links as before, and shows the plain box while it can't.
- **The image loader opens only those files.** The loader still refuses every `file:`, `content:`, `data:` and `android.resource:` link, and every other file. The one file it opens is a finished download's saved thumbnail, in the app's private downloads folder.

Not in this change: channel pictures of subscribed channels, which the inbox's cards show offline only while the cache holds them. They need their own trigger (when a channel's details are saved), their own place on the phone and their own cleanup on unsubscribe, and the new-uploads job of #59, being built now, is where they would be saved. [#297](https://github.com/dewfallapp/dewfall/issues/297) tracks them. The search results and the channel page also keep loading links only: they have no download status today, and they need a connection to list videos at all.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `downloads`: a new requirement, "A download keeps its thumbnail", which says when the thumbnail is saved, which size, that a failed save doesn't fail the download, that it is deleted with the download, and a second one, "A saved thumbnail doesn't count as the video", says that the download's recorded size leaves it out, so it never keeps the download from playing from its files, while the space downloads take counts it. "The space counts every byte downloads keep" now says where each part of the space comes from: the media bytes as recorded, and the thumbnails by their files' sizes. "A finished download's row" now says its size is its video and audio files'. "Downloads stay private" now also allows the one image request, under the list-images rules. "The Downloads screen keeps downloads private" names the saved thumbnails in its offline scenario.
- `inbox`: "The inbox keeps videos private" now names a download's one thumbnail request to i.ytimg.com next to the download's requests through the YouTube layer, as "Downloads stay private" does. "The inbox has a button that checks for new videos" now lets opening the app send the image requests and a download's requests that other requirements allow. "Videos are grouped by channel" names a finished download's saved thumbnail.
- `subscriptions`: "What Dewfall keeps stays on the phone" now names the image requests to YouTube's image hosts next to the YouTube layer's requests.
- The living list-images spec's Purpose names the saved thumbnail, because archiving doesn't rewrite a Purpose.
- `list-images`: a new requirement, "A downloaded video's row shows its saved thumbnail", for the inbox and the Downloads screen, with the fallback to the links. "Images load only from YouTube's image hosts" now names the saved thumbnail as the one file the app opens, and still refuses every other file and local link. "An image asks for the size it fills" now covers the images that screens load from links, and names the saved thumbnail's size as its one exception.

## Impact

- `:core:model`: DownloadStatus.Downloaded carries the saved thumbnail's path, as a String, which Compose treats as stable. The thumbnail box's width moves here, so the download job and the row agree on it.
- `:core:data`: DownloadFiles names a download's thumbnail file and says whether a file is one. The queue hands the download job the saved thumbnail links. The repository fills in the thumbnail's file for a finished download. A qualifier for the image client's Call.Factory.
- `:core:download`: a ThumbnailSaver that picks the size, checks the link, makes the request through the image client, checks the answer, and writes the file, with JVM tests. VideoDownloader calls it before it marks a download finished, and records the media files' bytes only.
- `:app`: provides the image client to Hilt. ImageLinkRule allows a saved thumbnail's file and still refuses every other file. JVM tests for both. An emulator test of the saved file, with a fake image client.
- `:core:ui`: VideoRowItem takes the saved file, shows it first and falls back to the links when it fails, with unit tests of the choice.
- `:feature:inbox-ui` and `:feature:downloads-ui`: pass the saved file from the download status to the row.
- No schema change, so nothing conflicts with #65's schema change. DownloadFolderDao gets one new query.
- No new dependency.
- Docs: ADR 0011 note (the saved files, and the image client in the download job), ADR 0010 note (the thumbnail in the download's folder), docs/architecture.md, PRIVACY.md (the thumbnail is kept with a download, and the download job makes one image request), and the downloads and list-images specs through this change.

## The maintainer's answers

On November 30, 2026, in the coordinating session's question dialog, the maintainer answered two questions:

1. "#256 (OpenSpec change offline-thumbnails): when a download finishes, Dewfall saves one thumbnail of the video in the download's own private folder (sized for the row at 2x font, some tens of KB). The download job makes that one request to i.ytimg.com, through the same image client and rules as the rows (HTTPS, 3 YouTube image hosts only, no redirects, no cookies, en-GB), on the download's connection, with no screen open. If it fails, the download still finishes and the row loads the links as today. The inbox and Downloads screen rows of a finished download show the saved file first, online or offline, and fall back to the links. Cancel/remove deletes it with the video. The loader opens no other file. No database change, no new dependency. PRIVACY.md says so. Approve?" Answer: "Approve (Recommended)". This is the approval that AGENTS.md's "Spec first" asks for.
2. "#256: channel pictures of subscribed channels (inbox cards offline) need their own save trigger, folder and cleanup on unsubscribe, and fit best with #59's new-uploads job. Keep them out of #256 and file a follow-up issue?" Answer: "Follow-up issue (Recommended)".

The plan checks then made the specs consistent with the living specs, which changed the text but not the behavior. On November 30, 2026, in the coordinating session's question dialog, the maintainer approved that text at commit a59622fc, answering "#256: approve the revised offline-thumbnails spec (commit a59622fc)? Same behavior you approved; the plan checks made the specs consistent: a saved thumbnail isn't part of a download's shown size ("940 MB") and never stops it playing offline, but the Downloads screen's total space does count it by file size; the image-size and image-host rules name the saved thumbnail as their one exception; the privacy scenario mentions saved thumbnails too." with "Approve (Recommended)".

The reviewer then found that the inbox's privacy spec still said a download from the inbox sends requests only through the YouTube layer. On November 30, 2026, in the coordinating session's question dialog, the maintainer approved the fix at commit 9c07fa19, answering "#256: approve one more consistency fix to offline-thumbnails (commit 9c07fa19)? The inbox's privacy spec now also names the download's one thumbnail request to YouTube's image host, which you already approved; no behavior change." with "Approve (Recommended)".

The reviewer's sweep of every living spec then found four more texts that saved thumbnails contradicted or left out, two of them already out of date since list-images. On November 30, 2026, in the coordinating session's question dialog, the maintainer approved the fixes at commit bc0c80bf, answering "#256: approve the last batch of spec consistency fixes for offline-thumbnails (commit bc0c80bf)? Four texts that saved thumbnails contradicted, two of them already out of date since list-images, plus naming i.ytimg.com as the one host for the thumbnail request. No behavior change." with "Approve (Recommended)". The list-images Purpose in that batch is edited in openspec/specs/list-images/spec.md directly, because OpenSpec ignores a delta's Purpose for an existing capability, and its instructions say to change one there.
