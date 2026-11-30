# Tasks

## 1. Where the thumbnail lives

- [x] 1.1 Move the video row's thumbnail width and `imageWidthPx` from `:core:ui` to `:core:model`, and add the saved thumbnail's width as `imageWidthPx` at a font scale of 2; verify with JVM tests of both, `:core:ui`'s existing tests, and the screenshot tests, which don't change.
- [x] 1.2 In `:core:data`, make DownloadFiles name a download's thumbnail file and its `.part`, and say whether a file's path is a saved thumbnail, by path only; move the downloads root to one public function that DownloadModule uses; verify with JVM tests that a thumbnail path passes, and that other names, other depths, paths with a `.` or `..` part, relative paths and paths outside the root don't.
- [x] 1.3 Add `savedThumbnail: String?`, the thumbnail's path, to DownloadStatus.Downloaded, and fill it in RoomDownloadsRepository for finished downloads; verify with the repository's unit tests.
- [x] 1.4 Add the saved thumbnail links to QueuedDownload, from the row's JSON, in RoomDownloadQueue; verify with the queue's unit tests or the DAO test that claims a download.
- [x] 1.5 Make `bytesInUse` add the saved thumbnails' file sizes to the recorded bytes, from a new DownloadFolderDao query of finished downloads' folders, with `distinctUntilChanged()` on that query before the files are read on the files dispatcher; verify with repository unit tests (a finished download with and without a thumbnail file, a removed one, and a fake DAO that sends the same folder list again on each progress write, as Room does, while a counting check shows no new file read), and the DAO test of the query on Android 10.

## 2. Saving the thumbnail

- [x] 2.1 Add the `@ImageCalls` qualifier in `:core:data`, and an `:app` Hilt module that provides it from one shared image client, the instance that Coil's network fetcher also uses; verify `./gradlew assembleDebug` builds the graph.
- [x] 2.2 Add ThumbnailSaver in `:core:download`: pick the size, check the link with `isYouTubeThumbnailLink`, which accepts i.ytimg.com only, request it through `@ImageCalls`, keep only a 200 `image/*` answer of at most 1 MiB, write the `.part` in buffers with cancellation checks, rename it, skip the request when `thumbnail` is already complete, and say whether it saved one; verify with JVM tests for a saved image, no links, a link to another host (no request), a 404, a non-image answer, an answer over 1 MiB, a failed connection, an already complete thumbnail (no request), and a cancellation that cancels the call.
- [x] 2.3 Call ThumbnailSaver in VideoDownloader before `finish`, record the media files' bytes only, and let a failed save finish the download; verify with runner tests that a download finishes with and without a saved thumbnail, that its recorded bytes are the media files' only, with a RoomPlayableDownloads JVM test that a finished download with a thumbnail in its folder is playable, and that a stop during the save leaves the download unfinished and the next run saves and finishes it.
- [x] 2.4 Add an emulator test with a fake `@ImageCalls` that answers a small made-up image, which starts the download through the repository while MainActivity shows only the empty inbox, and no screen lists the video, so Coil never sees the link, and checks that a finished download keeps its thumbnail in its folder, that PlayableDownloads plays it from its files, and that removing the download deletes it; verify with `:app:connectedDebugAndroidTest` on emulator-5556.

## 3. Showing it

- [x] 3.1 Make ImageLinkRule take the saved-thumbnail check and allow a File that passes it, while every string and URI keeps today's rule; verify with `:app`'s JVM tests that a saved thumbnail's File passes, and that other Files and `file:` links are refused.
- [x] 3.2 Give VideoRowItem and RemoteImage the saved file, with `imageModel` choosing the file first and the link after the file failed; verify with `:core:ui`'s unit tests of `imageModel`, and the screenshot tests, which don't change.
- [x] 3.3 Pass the saved file from the inbox's statuses and the Downloads screen's downloads to the row; verify with the inbox's and the Downloads screen's tests and screenshot tests.

## 4. Docs

- [x] 4.1 Add a dated note to ADR 0011 (the saved files that ImageLinkRule allows, and the image client in the download job) and to ADR 0010 (the thumbnail in the download's folder, saved before finish), update docs/architecture.md, PRIVACY.md, docs/testing.md#emulator-tests (its "Image links" bullet: which image calls the fake answers, and that no screen in the test lists the video, so Coil never loads its link) and AGENTS.md (the emulator tests replace the download job's image calls, not Coil's; the download job also fetches through the image client), update DownloadFiles' KDoc for the file with no extension, and add #256 as a Phase 7 task line in docs/roadmap.md; verify each sentence against the specs of this change.
- [x] 4.2 Draft the follow-up issue for channel pictures of subscribed channels in the shared notes folder, and tell the coordinating session its file name; the coordinating session filed it as #297.

## 5. Checks

- [x] 5.1 Run `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug` and `python3 scripts/scan_screenshot_tests.py`, and the hand check: download a video, turn off the connection, clear the app's cache, and see its thumbnail in the inbox and the Downloads screen.

## Workflow follow-up

- Run the reviewer, then the pre-push gate, then open the pull request that closes #256.
- Archive this change with /opsx:archive as the pull request's last commit, and run the reviewer again on it.
