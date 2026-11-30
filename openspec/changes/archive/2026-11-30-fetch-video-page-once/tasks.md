# Tasks

One pull request covers every section, closes #181, and archives this change as its last commit.

## 1. Sharing the page

- [x] 1.1 Add SharedPages in `:core:youtube`'s newpipe package, as design.md's decision 2 says, with its timer in the given scope and its entry under a lock
- [x] 1.2 Add SharedPagesTest: the other call takes the page once; the fetching call and a second take of the same kind miss; another video or country misses; dropped once every sharing call read it, at a minute and not before, and when another page is kept, with the new page's own timer; a page a minute old is gone even when its timer never runs; a request that doesn't read the page drops it; verify `./gradlew :core:youtube:test --tests '*SharedPagesTest'` passes, and that each test fails with its rule taken out
- [x] 1.3 NewPipeVideoDetails and NewPipeStreamLinks get their extractor through `SharedPages?.page(...)`, which logs "Video page shared" at DEBUG with the call; NewPipeYouTube takes a CoroutineScope and builds one SharedPages for both; YouTubeModule passes `@ApplicationScope`; YouTubeLayer takes `pages` with null as the default; NewPipeYouTubeTest passes a TestScope

## 2. Replay tests

- [x] 2.1 Let SavedYouTube take a SharedPages and seed the nonce generator again on request; add PageSharingReplayTest against VIDEO_BIG_BUCK_BUNNY: details then links and links then details send the page's requests once, with the same values as separate calls; a second links call fetches again; a links call after a minute fetches again; no SharedPages fetches twice; verify `./gradlew :core:youtube:test` passes

## 3. Docs and checks

- [x] 3.1 Update docs/architecture.md: "Network access" (the table and the player's paragraph), "Stream links", "How a call runs", "What each function sends" and "How Hilt provides the layer"; add dated notes to ADR 0008 (what a links call may return) and ADR 0009 (calls under the Mutex share a page); update docs/testing.md's saved responses and live check; add #181 to Phase 7 in docs/roadmap.md; update the KDoc of StreamLinksRemoteDataSource, VideoDetailsRemoteDataSource and their repositories
- [x] 3.2 Run `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug` and `python3 scripts/scan_screenshot_tests.py`
- [x] 3.3 Hand check on the emulator, with the coordinating session's yes for emulator-5556: open a video that streams and read logcat for one "Video page shared" line and no failure; if YouTube blocks the emulator's video calls, say so in the pull request
- [x] 3.4 Run the reviewer, then archive this change with `openspec archive fetch-video-page-once --yes` as the last commit, and run the reviewer again
