# Design

## Context

- Small settings live in the Preferences DataStore file `settings`, which `:core:data`'s SettingsModule provides as `@SettingsStore` (ADR 0013). OnboardingRepository's `onboarding_ended` is its only key so far. Each setting gets its key in the repository that owns it.
- DownloadsRepository's `bytesInUse()` is the space that downloads take: the sum of every row's `downloaded_bytes` plus the saved thumbnails of finished downloads (#57, #256). The Downloads screen's "Offline storage" card shows it, with no limit and no bar, as the maintainer's answer for #57 left them to Phase 7.
- Every download today is one the user tapped. #60 adds the downloads that the app starts by itself, overnight, in a parallel session, and owns how its queue marks them.
- VideoDownloader's `writeAll` already asks, before each file, whether the phone's storage can hold the rest of the download's files (`outOfSpace`), and fails it with NO_SPACE when it can't.
- The navigation bar has three destinations, each with its own back stack in AppNavigation, after Navigation 3's multiple back stacks recipe.

## Goals / Non-Goals

**Goals:**

- The setting, its screen and its effect on the space count, as the specs say.
- One read, in `:core:data`, of the room the limit leaves, which the download engine asks for every download the app starts by itself, so #60 needs no knowledge of how the limit is stored.

**Non-Goals:**

- Marking a download as the app's own, and how #60's run claims such downloads (#60).
- What a waiting row and the inbox say, and the notification (#310).
- Settings' other cards: Cleanup (#64), Subtitles (Phase 8), Your data (#68), Updates and Help (after release).
- The "Battery setting" row (#296).
- Onboarding's storage step (#83, Phase 9), which will write the same setting.

## Decisions

### The limit's model

`StorageLimit` in `:core:model` is an enum of the four choices, GB_5, GB_10, GB_20 and GB_50, each with its `gigabytes` and its `bytes`, `gigabytes * 1_000_000_000`, the same 1,000 to a kilobyte that `fileSize` in `:core:ui` counts with, so "10 GB" on the card is exactly the limit. `StorageLimit.DEFAULT` is GB_10, the brief's preselected choice.

- **Why an enum, not any number:** the brief and the onboarding frame offer four choices, and a closed set makes every stored value checkable. A later change that offers other values changes the enum.

### Where the limit is stored

StorageLimitRepository in `:core:data`, with its DataStore implementation, keeps the limit under the key `storage_limit_gb`, an Int, the choice's gigabytes. It has two reads of the same key:

- `limit: Flow<StorageLimit>`, for the screens, maps a missing key, or a value that matches no choice, to the default, and an IOException on read to the default with a warning, as DataStoreOnboardingRepository does, so Settings and the card show 10 GB, as the settings spec asks.
- `limitForDownloads: Flow<StorageLimit?>`, for the engine, maps a missing or unknown value to the default as well, but an IOException to null, "unreadable", and then, instead of ending as a `catch` would, collects the store again after 30 seconds through `retryWhen`, emitting null meanwhile, so a later read or a later change of the user's still reaches the engine. Only DownloadSpace reads it. `set(limit)` writes in the `@ApplicationScope` scope and awaits it, logs "Storage limit changed" with no value, and logs a failed write as a warning without throwing.

- **Why gigabytes, not bytes or the enum's name:** the number is what the user chose, it survives a rename of the enum's constants, and #68's export carries it plainly.
- **DataStore.Builder:** the maintainer check of PR #305 (#66), after its merge, noted it for when #63 or #64 add a setting. [Android's DataStore guide](https://developer.android.com/topic/libraries/architecture/datastore) (checked December 2, 2026) still creates a Preferences DataStore with the `preferencesDataStore` delegate, and [PreferenceDataStoreFactory's reference](https://developer.android.com/reference/kotlin/androidx/datastore/preferences/core/PreferenceDataStoreFactory) (checked the same day) doesn't deprecate `create` in 1.3.0, so SettingsModule stays as it is. A second key needs no change there.

### The check

`DownloadSpace` in `:core:data`, an interface with one call, `suspend fun budgetFor(videoId, reserve): SpaceBudget`, described under the engine. Its budget is the limit's bytes minus the space that every download but that one takes, the current value of `bytesInUse()` minus the video's recorded `downloaded_bytes`, from DownloadDao's `row`, minus the reserve, and is negative when the space already passes the limit. It reads the same Flow as the card, so the engine and the card count the same bytes. A limit that `limitForDownloads` says is unreadable, and a read of the space that throws anything but CancellationException, which is logged as a warning, both leave no room, 0: a download the app starts by itself then waits instead of passing an unknown limit, and nothing is deleted either way. (The plan named a second call, `roomBesides`; the build found that a budget with a reserve says the same, so it has the one.)

- **Why in `:core:data`:** the engine in `:core:download` already reaches the queue and the files through `:core:data`, and #60's queue can ask the same check before it queues a video, if it wants to, without reading the settings store.

### The engine

For a download the app started by itself, `writeAll` does two things before each file, next to `outOfSpace`. A tapped download does neither.

- **What it counts.** The budget starts from the limit's bytes minus the space that every other download takes: `bytesInUse` minus this download's own recorded bytes, read from its row in the same call. This download is then counted by its files on disk, `bytesOnDisk`, not by its last record, which can be up to about a second of downloading behind after an abrupt stop (the downloads spec's "A download stops between two records of its bytes"). Nothing else writes meanwhile, because runs never overlap, as the seam below records, and the download is between two files.
- **The thumbnail.** A finished download's saved thumbnail counts in the space, and `finish` saves it after the last file, so every check reserves ThumbnailSaver's cap, MAX_THUMBNAIL_BYTES, 1 MiB.
- **The file check.** The download fits when `bytesOnDisk + needed + MAX_THUMBNAIL_BYTES` fits in that room, that is, when a budget with the reserve `bytesOnDisk + (known rest of the later files) + MAX_THUMBNAIL_BYTES` leaves at least the next file's known rest, with `needed` the bytes still to come of the rest of its files, as `outOfSpace` counts them from the disk, but with a file of unknown size counted as 0 instead of a megabyte. Checking before each file, not once, covers a limit the user lowered meanwhile.
- **The budget.** For the file about to be written, the download takes a Budget from `space.budgetFor(videoId, reserve)`, with `reserve = bytesOnDisk + (needed of the later files) + MAX_THUMBNAIL_BYTES`. Its `left()` is the limit's bytes now minus the space the other downloads took at the file's start minus the reserve. FormatWriter's `write` takes it, and before each range checks that the bytes it wrote in this call plus the range it is about to ask for, `rangeBytes`, or less at a known end, stay within `left()`. Otherwise it throws `BudgetReached`, an internal exception, before it sends the request, and `writeAll` waits for space, keeping the part. A 200 with the whole file, the answer FormatWriter accepts for a range from byte 0, can be longer than the range asked, so its copy stops at what the budget leaves and throws `BudgetReached` when the answer has more (CodeRabbit's review of PR #314). `left()` reads the limit from memory: DownloadSpace keeps `limitForDownloads` as a StateFlow in the app-wide scope, and `budgetFor` awaits its first read from the store before it answers. While it holds null, `left()` is 0, so the file stops before its next range. So a limit the user lowers during a file stops it before its next range, and a file of unknown size stops before a range that could pass the limit. The app's own downloads, their thumbnails included, never pass it, as ADR 0005 promises.
- **Why the other downloads' space is read once per file and the rest counted in memory:** it reads the database and the thumbnails' sizes, too costly before every 10 MiB, while one download runs at a time, so nothing but this file's own bytes adds to the space during a file, and the writer counts those. Only the limit can change meanwhile, and it is in memory.
- **Why after the links call:** the sizes come only with the links. A download that waits for space has spent one links call; #60's run ends at it for that night, so that is at most one call a night.

### The seam with #60

Agreed with #60's session through cross-session messages on December 2, 2026. #60 wrote: "OK with your split, as you wrote it. Name: let's settle on yours, `QueuedDownload.byApp: Boolean = false`, column `by_app`, entity field `byApp`". And: "Ending the app's run at the first row that doesn't fit is right: no claim filter for smaller ones. My app run (`runForApp`, a separate function in DownloadRunner) will treat WAIT_FOR_SPACE as the end of its run for that night." And: "I won't touch VideoDownloader, FormatWriter or DownloadOutcomes." The coordinating session confirmed the name `byApp` the same day.

- **This change adds** `QueuedDownload.byApp`, false by default, the check in `writeAll` for a download whose `byApp` is true, `Step.WAIT_FOR_SPACE`, and `DownloadOutcomes.waitForSpace`, which logs "Download waits for space", puts the row back to WAITING with its bytes and its YouTube tries, through `backToWaiting`, and returns WAIT_FOR_SPACE. DownloadRunner's `runQueue` already ends a run as done on any step other than NEXT and RETRY, so a run that meets WAIT_FOR_SPACE ends with no backoff. That run must be the app's own: if a row of the app's ever reached the run of tapped downloads, the tapped downloads after it would wait with no run scheduled. Only #60's claim filter keeps it out, so a comment at the step says so, and #60 tests that a tapped run never claims a row of the app's. No new row state and no new failure.
- **#60 adds** the `by_app` column, its entity field, the mapping into `QueuedDownload.byApp` in RoomDownloadQueue, the filters that keep tapped runs from claiming such rows, and `runForApp`, which ends that night's run on WAIT_FOR_SPACE. The next overnight run claims the row again.
- **Runs never overlap.** #60 confirmed it for the budget: "they never overlap. runForApp and run() both download only while holding runLock, so one at a time in the process. Yielding means the app's attempt is cancelled and joined first ... and only then does the app run release the lock that the tapped run waits for. So reading the room once per file is safe."
- **Whoever merges second rebases.** If #60 merges first, it adds the same field with the same default, and this change rebases onto it.
- **Until #60 lands,** no row is the app's, so the limit stops nothing, and every test of the check builds its QueuedDownload with `byApp = true` itself.
- **#310** holds the "Waiting for space" words, the inbox banner and the notification. Until it lands, the Downloads card tells the user, as below.

### Settings, the fourth destination

`:feature:settings-logic` holds SettingsState (`limit: StorageLimit?`, null until read, and `choosing: Boolean`, whether the dialog shows), SettingsIntent (`LimitRead`, `OpenLimit`, `CloseLimit`, `ChooseLimit`), and SettingsReducer. `:feature:settings-ui` holds SettingsViewModel, which reads `limit` while the screen collects its state, with `WhileSubscribed(5_000)` as the inbox does, and calls `set` for ChooseLimit, the screen, previews, screenshot tests and strings, and one public composable, `Settings()`, which takes no actions, because nothing on it leads to another screen yet.

- **The dialog's state is screen state,** in SettingsState, not `rememberSaveable`, so the reducer's tests cover opening, choosing and cancelling. ChooseLimit closes the dialog at once and the row shows the new limit when the Flow answers, so a failed write leaves the row as the phone holds it, as the spec asks. The ViewModel survives a configuration change, so the dialog stays open across one. After process death it doesn't, which the spec allows.
- **The dialog** is Material 3's AlertDialog with the title, a column of `selectable` rows with `Role.RadioButton` and `RadioButton(onClick = null)` in a `selectableGroup()`, as [Compose's radio button guide](https://developer.android.com/develop/ui/compose/components/radio-button) has it (checked December 2, 2026), and a "Cancel" TextButton.
- **The Wi-Fi row** is a Row with `semantics(mergeDescendants = true)` and no click. The storage row is a `clickable` Row with `Role.Button`, merged.
- **The navigation.** `Downloads` gains `onOpenSettings`, for "Raise limit", which `:app` turns into `navigation.select(Destination.SETTINGS)`. `Destination.SETTINGS`, `SettingsKey`, a fourth back stack in AppNavigation and DewfallNavigation, the bar's label "Settings" and the `settings` glyphs, outlined and filled, copied from Material Symbols Rounded at the commit the other glyphs came from, as the design system's Iconography asks. `shown`, `stackOf`, `goBack` and the bar's glyphs gain the fourth case; the entry has `SHOWS_NAVIGATION_BAR`. Settings' back stack holds only SettingsKey today.

### The Downloads screen's card

DownloadsState gains `limit: StorageLimit?`, null until read, and DownloadsIntent `LimitRead`. DownloadsViewModel reads the limit with its other reads. A limit read never fails, because the repository maps errors to the default. StorageCard follows the design system's StorageMeter notes (docs/design/claude-design/design-system/components/StorageMeter/README.md):

- The amount, `fileSizeText(bytes) / fileSizeText(limit.bytes)`, through a new string with two arguments, in `label-large`.
- Under it, the bar: `LinearProgressIndicator(progress = { (bytes / limit).coerceAtMost(1f) })`, 6dp tall, `StrokeCap.Round`, `primary` on `surfaceContainerHighest`, with the gap and the stop dot that newer Material 3 versions draw turned off (`gapSize = 0.dp`, `drawStopIndicator = {}`).
- At or above the limit, the message "New videos won't download overnight until there's room." in `body-medium`, inside the card's merged node, and a "Raise limit" TextButton outside it, a focus target of its own, as the Downloads screen's other buttons are. No `error` color, as the notes ask.
- **The bar's semantics are cleared,** a departure from the notes, which put `stateDescription` "6.1 of 10 GB used" on the bar. Instead the card's merged node gets a content description that says the heading, the amount in words, "6.1 GB of 10 GB used", and at the limit the message, because TalkBack reads a merged node's description in place of its text, and would read the slash in "6.1 GB / 10 GB" aloud. A state description on the bar would say the amount twice. The Android 10 hand check found that a description on the amount alone would have hidden the heading.
- The at-limit message is shown from the space and the limit alone, so it shows also when no download of the app's waits, such as after the user lowered the limit. It says what will happen, not what happened, so it is true either way.

## Risks / Trade-offs

- [The check after the links call spends a call on a download that then waits] → #60's run ends at the first one that waits, so at most one call a night.
- [The space can't be read, so DownloadSpace answers no room, and the app's own downloads wait while the card shows no amount and no message] → ADR 0005's note names it with the gap below the limit, and #310 covers telling the user.
- [A row of the app's own that the user resumes from the Downloads screen keeps its mark and may wait until the next night] → #60 defines what a resume does to the mark; #310 what the user sees. The pull request says so.
- [A fourth destination makes each label narrower] → the labels already hyphenate at the largest font, as the maintainer chose on November 28, 2026. NavigationBarLargeFontTest, an emulator test, covers the bar with four items.
- [Until #60 lands, the limit gates nothing] → the setting, the card and the check ship and are tested, and the check is wired, so #60's downloads meet it from their first build.
- [A download of the app's own can wait while the space is below the limit, when its rest doesn't fit, and the card then shows no message] → the user sees the space close to the limit on the card, and #310's words on the waiting row and the banner say it exactly. Until #310 lands, this gap bends ADR 0005's "never fails silently", which answer 7 accepts as a stopgap; #310 must merge before any release.
- [The Wi-Fi row's words differ from the frames] → question 3 in the proposal.
