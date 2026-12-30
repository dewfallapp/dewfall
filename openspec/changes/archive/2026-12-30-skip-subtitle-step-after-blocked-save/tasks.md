# Tasks

One pull request, which closes #372 and archives this change as its last commit.

## 1. The saves

- [x] 1.1 RoomSubtitleSaves tests first: a download's save that fails with BLOCKED, NETWORK or BROKEN, then a retry with the count from before it, sends nothing and changes no row; verify that they fail without the check
- [x] 1.2 `SubtitleSaves.youTubeFailures()` and `retryWaiting(failuresAtStart)`, with the check inside the lock before each try and the count raised before the failure is recorded
- [x] 1.3 Tests of the other cases: a failure before the run, a failure about the video or on the phone, a watch mark's save that fails while the step waits for the lock, one that fails between two of the step's tries, a clock that moves back, a new instance as after the process ended, a failure whose write throws, and the next run trying the skipped saves with their tries unchanged

## 2. The overnight run

- [x] 2.1 `overnightRun` reads the count first of all and passes it to the step, through `AppDownloads`
- [x] 2.2 A test of an overnight run whose real download runner ends DONE after a blocked save, and which then tries no waiting save; verify that it fails without the change
- [x] 2.3 The androidTest fakes compile: `./gradlew :app:assembleDebugAndroidTest :core:download:assembleDebugAndroidTest`

## 3. Docs and checks

- [x] 3.1 docs/architecture.md's "The overnight retry" and "The overnight work", docs/testing.md's hand check, and a dated note in ADR 0012
- [x] 3.2 The hand check of docs/testing.md's "Checking saved subtitles by hand" on emulators of Android 10 and Android 17
