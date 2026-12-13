# Design

## Context

#71 added `SubtitleSearch.search(query)` in `:core:data` ([SubtitleSearch.kt](../../../core/data/src/main/kotlin/io/github/dewfallapp/core/data/subtitles/SubtitleSearch.kt)). It is a one-shot, main-safe suspend function over the phone's database that returns `SubtitleSearchResults`: at most 500 lines of watched videos, videos newest watched first, lines by start, each line with its `lineId`, start, end, text and match ranges, and `hasMore` when more matched. A query with no letter or digit returns `SubtitleSearchResults.EMPTY` and reads nothing. It throws when the database fails. The archived change [search-saved-subtitles](../archive/2026-12-13-search-saved-subtitles/design.md) leaves two things to this change: `hasMore` is the only sign that the cap cut results, and the search is not a Flow, so the screen decides when to run it again.

`video_subtitles` holds one row per video with a save's `state`, and `watch_state.watched_at` is null unless the video is marked watched ([SubtitlesDao.kt](../../../core/database/src/main/kotlin/io/github/dewfallapp/core/database/SubtitlesDao.kt)). The four lists that show video rows, the inbox, a channel page, the Downloads screen and Search YouTube's results, all draw them with `VideoRowItem` from `:core:ui`, which has a `badges` slot at the start of the meta line, already used by `KeptBadge`. Each list's ViewModel collects Flows from `:core:data` and dispatches their values as intents, such as the inbox's `DownloadsChanged`.

The search buttons of the inbox, the Channels screen and the Downloads screen call an `onOpenSearch` action that `:app` turns into `openSearch(from)`, which pushes a `SearchKey` only while `from` is on top. The app's activity is locked to portrait on phones in the manifest, as every screen is.

See proposal.md for why, and the six delta specs (transcript-search, youtube-search, inbox, downloads, subscriptions and list-images) for the behavior.

## Goals / Non-Goals

**Goals:**

- A screen that shows `hasMore`, so the cap never hides results silently.
- A searchable mark that every list reads from one Flow, so it can't disagree between screens.
- `:app` owns the sheet. The three features' public composables change only for the mark and for the inbox's and Channels screen's `onOpenYouTubeSearch`, which keeps their "No channels yet" buttons on Search YouTube.
- No change to the search's matching rules, the database schema or the YouTube layer.

**Non-Goals:**

- Opening a moment at its time (#73), and the text around a moment (#74). The screen keeps each moment's `lineId` and start in its state so #73 and #74 can add the tap without a new read.
- Paging past 500 lines. The screen asks for more words instead.
- The mark on the video screen. The Player frame shows it, and [#376](https://github.com/dewfallapp/dewfall/issues/376) adds it.

## Decisions

### Two read queries, no schema change

`SubtitleSearchDao`, which `RoomSubtitleSearch` already uses, gets two Flow queries:

```sql
-- Videos whose subtitles are saved: the searchable mark.
SELECT video_id FROM video_subtitles WHERE state = 'SAVED'

-- Videos the search covers: saved and marked watched now.
SELECT s.video_id FROM video_subtitles AS s
JOIN watch_state AS w ON w.video_id = s.video_id
WHERE s.state = 'SAVED' AND w.watched_at IS NOT NULL
```

`SubtitleSearch` gets two functions that map them to `Flow<Set<VideoId>>` with `distinctUntilChanged`: `savedVideoIds()` for the mark and `coveredVideoIds()` for the screen's count line and for searching again. Room's Flows emit again on any write to the tables they read, so `coveredVideoIds()` reruns while a video plays and its position is written every 30 seconds while it plays; the query reads two small tables by primary key, and `distinctUntilChanged` keeps the screen from searching again unless the set changed. The mark's query doesn't read `watch_state`, so playback never reruns it. Neither query sorts, and neither needs an index beyond the primary keys.

Both count a video whose saved lines are all lone sound labels, such as "[Music]", which the search never returns. Such a video adds one to the count line and carries the mark, and a search finds nothing in it; that is rare and harmless.

A video's ID set, not a count, because the screen needs to know when the covered videos change, not only how many there are: one video marked unwatched while another is marked watched keeps the count.

**Alternative:** a Flow of the search itself, run again on every write to `subtitle_lines`, `video_subtitles` or `watch_state`. Playback writes `watch_state` every 30 seconds while a video plays, so that would run the full-text query again and again while a video plays under the screen.

### The mark

`:core:ui` gets `SubtitlesBadge`, after the design system's Badge: "CC" in `labelSmall` and `onSurfaceVariant` on `surfaceContainerHigh`, `MaterialTheme.shapes.extraSmall`, with the content description "Searchable subtitles", as `KeptBadge` is built. Each of the four lists' states gets `savedSubtitleIds: Set<VideoId>`, filled by an intent from its ViewModel, and its rows pass the badge when the row's ID is in the set. A read that fails leaves the set empty, so a failure only hides the mark: the lists already say when their own reads fail.

**Why the saved set and not the covered set.** The inbox shows only unwatched videos, so a mark for covered videos would never show there, where the design puts it most. The mark says the phone has the video's subtitles; the sheet and the screen say the search covers watched videos (question 2).

### The sheet lives in `:app`

The three features keep calling `onOpenSearch`. `:app` turns it into showing `SearchChoiceSheet`, a `ModalBottomSheet` from `:core:ui`, over the screen that asked, and remembers which destination asked with `rememberSaveable`, so the sheet survives a configuration change. Choosing a row hides the sheet, then, only if the hide finishes, calls `openSearch(from)` or the new `openSubtitleSearch(from)`. A hide cancelled because the sheet left the screen opens nothing, and so does a choice whose sheet an incoming destination already cleared, since `:app` opens a search only while `choosingSearch` still holds the sheet's destination. Each of those two pushes its key only while `from` is still on top, as `openSearch` does today. The "No channels yet" buttons call a new `onOpenYouTubeSearch` in the inbox and Channels composables, which goes straight to `openSearch(from)`. Only the content descriptions of the three search buttons change, to "Search".

**Alternative:** each feature shows the sheet itself. That puts the same sheet and its state in three features, and each would need a second action to open Search subtitles.

### Navigation keys

`SubtitleSearchKey(entryId)` is a new key on the destination's back stack, like `SearchKey`, with no navigation bar. `SearchKey` gets `startText: String?`, null by default. Search subtitles' `onSearchYouTube(text)` calls `openSearch(key, text)`. `YouTubeSearch` gets a `startText` parameter, which its route passes to `rememberTextFieldState` as the field's first text, with the cursor after it. Its ViewModel doesn't change and sends nothing: the spec's "A search runs only when the user sends it" is unchanged. The start text is a copy of the field's text in the saved state, which the youtube-search spec's privacy requirement now names.

### The screen: modules and MVI

`:feature:subtitle-search-logic` holds `SubtitleSearchState`, `SubtitleSearchIntent`, the reducer and the pure helpers: the count of moments and videos, the moment's clock text (`03:12`, `1:02:03`), and the watched words, which reuse `timeAgo` with the watched time as an approximate `PublishedTime`, so they count calendar days, weeks, months and years as Search YouTube's rows do. The reducer stays pure: the route passes the clock's now and the zone to the helpers when it draws, as the other lists do with `VideoRowItem`'s `now` and `zone`, and the reducer never reads a clock. `timeAgo` gives nothing for a time after now, such as after the phone's clock was set back; the card then says "Watched today", the nearest true words. `:feature:subtitle-search-ui` holds the ViewModel, the screen, its previews and `SubtitleSearch(onOpenVideo, onSearchYouTube, onBack)`, the one public composable.

The state holds the field's last text, a request number that grows with each search, the results area (`BeforeSearch`, `Results`, `NoResults`, `Failed`), the covered video count, which is unknown until the first set comes and after a read that fails, the download statuses and the kept IDs. As in Search YouTube, the field's text lives in a `rememberTextFieldState` in the route, which Android saves before ending the process. The route sends each text to the ViewModel from a `snapshotFlow`, so a text restored after the process ended is searched again by the same path as typing.

The ViewModel keeps a `MutableStateFlow` of requests. Typing sends `QueryChanged(text)`; the reducer stores the text, and the ViewModel debounces it by 300 ms. A `QueryChanged` with the text the state already holds changes nothing and starts no search, so a configuration change, after which the route's `snapshotFlow` sends the kept text again, never searches again. The search key sends `Submit`, which skips the wait. A new `coveredVideoIds()` value sends `CoveredChanged(ids)`. The ViewModel compares each set with the last set it saw, which it keeps for its whole life, across reads that stop while another screen, such as the video screen, covers it and start again when it shows. A set that differs searches the current text again at once; the very first set, with nothing to compare, and a set equal to the last start no search. So a video marked unwatched on the video screen leaves the results when the user comes back, however long they were away. Each search runs with `mapLatest`, so a newer request cancels an older one, and its answer comes back as `SearchFinished(number, results)` or `SearchFailed(number)`. The reducer drops any answer whose number isn't the latest. A read of the covered set that throws sends `CoveredUnreadable`: the count becomes unknown, the count line hides, "No moments found" uses its words without a number, and searching works as before; the last set the ViewModel kept stays, so a later set is still compared with it (question 12). A text with no letter or digit never reaches the search: the reducer shows `BeforeSearch`, using the same rule as #71's query builder, which `isLetterOrDigit` in `:core:model` holds for both: a code point whose Unicode category is a letter, a decimal digit, a letter number or another number. `Char.isLetterOrDigit` would differ from it, because it reads one UTF-16 unit, so it misses letters outside the Basic Multilingual Plane, and it doesn't count letter numbers or other numbers.

**Why typing searches.** The search runs on the phone's own index, returns at most 501 lines and sends nothing. Waiting for the search key would make the user press it after every word, and the design's prototype goes from the field straight to results.

### The results

A `LazyColumn` of cards in a centered column of the readable width, as Search YouTube does. Each card's top is `VideoRowItem` with `published = null`, `badges` for `KeptBadge`, `statusWords` for the watched words and "Not downloaded", and `statusControl` for a plain check glyph in the download control's circle, heard as "Downloaded", with no click action and no button role, so a screen reader hears only "Downloaded". A finished download's saved thumbnail shows before the links, so a card shows its thumbnail offline; other cards load their links through `:app`'s image loader, as the list-images delta says (question 11). No image request holds the query or a line's text: the links are the ones saved with the subtitles. A video with no saved title shows "Untitled video". The row is clickable and opens the video.

Each moment is a row of the clock text in a small chip, in `labelLarge`, and the line in `bodyLarge`, as the design system's README sets subtitle excerpts, an `AnnotatedString` whose match ranges carry `secondaryContainer` with `onSecondaryContainer` and a semibold weight, as the SubResults frame shows. The ranges come from #71 as string indices, sorted and not overlapping; the screen ignores a range past the text's end. A moment merges its children for a screen reader, which hears the spoken time, such as "3 minutes 12 seconds", then the text. The moment has no click action in #72.

The count line and the "more matched" line sit at the top of the list, so a screen reader hears them before the first card.

### Errors

A search that throws shows the error glyph, "Your subtitles can't be searched" and "Dewfall couldn't read what it keeps on this phone. Restarting the app may help.", as the inbox's read error does, and the next change of text searches again. The ViewModel logs only a constant message and the error's class name, never its message, which may hold the query (ADR 0007).

### Tests

- `:core:database` androidTest: both queries, with saved, waiting and none rows, watched and unwatched; both Flows emit again after a save and a delete, and `coveredVideoIds` after a watch mark.
- `:core:data` JVM tests: the two Flows map IDs and drop repeats.
- Reducer tests for every intent, the stale-answer rule, the letter-or-digit rule, the count and `hasMore` lines, and the clock and watched helpers.
- A ViewModel test with a fake `SubtitleSearch` and a test dispatcher: the 300 ms wait, `Submit` skipping it, a newer request cancelling an older one, a covered-set change searching again, a failure, a covered-set read that throws hiding the count while a search still runs, a `QueryChanged` with the current text starting no search, and a covered set that changed while the screen's reads were stopped for more than 5 seconds searching again once they start, while an unchanged set doesn't. A Compose UI test in `:app`'s androidTest checks that after a restore the field holds the text and the count of searches doesn't go up. It recreates the activity, which saves and restores its state, because `StateRestorationTester` needs a test's own `setContent` and MainActivity draws its own content, and it counts the searches that reach the in-memory database's SubtitleSearchDao; the hand check covers a real process end.
- Screenshot tests of the sheet, the screen before a search, with results, with `hasMore`, with no results for some and for no videos, and with a failure, and of a row with the mark, each in light, dark, large font and dynamic color.
- `:app` emulator tests, with the in-memory database and the YouTube fakes, and seeded rows with no image link on YouTube's image hosts (empty thumbnails and no channel picture link), as AGENTS.md's testing rules ask: the inbox's search button opens the sheet; "Search subtitles" opens the screen; a seeded watched video's line shows for a word; back returns to the inbox; "Search YouTube instead" opens Search YouTube with the text and sends nothing to the fake.

### The pull requests

1. **feat/72-searchable-mark**: this OpenSpec change, the saved query and `savedVideoIds()`, `SubtitlesBadge` and the mark in the four lists, with their tests and screenshot images.
2. **feat/72-subtitle-search-screen**: the covered query and `coveredVideoIds()` with their tests, the sheet, the two new modules, `:app`'s wiring and keys, Search YouTube's start text, AGENTS.md and docs/architecture.md, the emulator tests, and the archive of this change as its last commit. It closes #72.

Each Flow arrives with its first user, so neither pull request adds an unused function. The second builds on the first's changes to `SubtitleSearchDao` and `SubtitleSearch`, so it waits for the first to merge.

## Risks / Trade-offs

- [The cap leaves out a video saved long ago but watched today] → The "more matched" line asks for another word, as #71's design asks.
- [The count line counts covered videos, not all watched videos] → Its words say "with saved subtitles", so a watched video without subtitles isn't promised.
- [Square highlight corners] → `SpanStyle` has no corner radius. The frame's rounded corners would need a custom draw behind each range, which breaks with line wrapping. The color and weight carry the highlight.
- [Searching while typing on a slow Android 10 phone] → #71 measured under 250 ms on the Android 10 emulator, and `mapLatest` cancels a search the user has typed past.
- [`coveredVideoIds()` reruns during playback] → It reads two small tables by primary key, and the screen collects it only while it shows.
- ["CC" means saved, not covered] → An unwatched video with the mark isn't in results until it is watched. The sheet's and the screen's words say the search covers watched videos.
