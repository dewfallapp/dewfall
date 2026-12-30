# Design

## Context

`overnightRun` runs the subtitle step unless the downloads ended `AppRunOutcome.YOUTUBE` or the run was relaunched. Each of the app's own downloads saves its subtitles inside its attempt, through `SubtitleSaves.afterDownload`, which returns nothing. When that save ends `YOUTUBE_FAILED`, the download stays done and the downloads can end `DONE`. `RoomSubtitleSaves` is a singleton and runs every try in the process one at a time, under one Mutex.

`YOUTUBE_FAILED` stands for the YouTube layer's NETWORK, BLOCKED and BROKEN, and is the outcome that already stops `retryWaiting` at a try.

## Goals / Non-Goals

**Goals:** after a subtitle save failed with `YOUTUBE_FAILED` during an overnight run, that run tries no waiting save.

**Non-Goals:** ending the night's downloads after a blocked save, which may still work; skipping the next download's own save; changing the save after a watch mark; remembering a block across runs.

## Decisions

- **A count, not a time.** `RoomSubtitleSaves` counts the tries that ended `YOUTUBE_FAILED` since the process started. The run reads the count first of all, and the step sends nothing once the count differs. Issue #372 suggests the time of the last such failure, compared with the run's start. The phone's clock can move during a run, which would hide a failure or invent one. A count has no clock.
- **In memory only.** A run never outlives its process. When the process ends, WorkManager starts a new run in a new process, with a count from 0, and that run tries the saves. A stored count would need a file or a column for no gain.
- **The same run** is one call of `overnightRun`, from its start to the step's end, in one process. A try that began before the run and failed during it counts, because the block was met during the run. A failure before the run started doesn't count. A run that WorkManager stopped, one of the work's tries and the run after a relaunch are each a new run.
- **Any save counts.** The count goes up in `trySave`, which every save goes through, so a save after a watch mark, or after a download the user tapped, counts when it fails during the run.
- **The check is inside the lock, before each try.** A save after a watch mark can hold the lock when the step starts, or take it between two of the step's tries. The step's try then waits for it, and must see its failure. So the check sits with the one that skips a save that no longer waits. The count goes up before the failure is written to the database, so a write that throws doesn't hide it.
- **Nothing is written for a skipped save.** Its tries and the time of its last try stay, so it keeps its place in the next run's order.
- **A later save that works doesn't clear the failure.** After a block, sending less is the safe side, and the waiting saves lose only one night. Alternative: only the newest save's outcome decides. That tries the waiting saves after a short loss of the connection early in the night, but also after a bot check that let one request through.
- **The log** says "Waiting subtitle saves skipped", with the count `waiting`, when a failure stopped the step before its first try. Otherwise the line "Waiting subtitle saves tried" stays as it is.

## Risks / Trade-offs

- [One short failure early in a long night skips the step for that run] -> The saves wait for the next run, with the same tries left.
- [A video whose answer the YouTube layer can't read also skips the step] -> That outcome already stops the step at a try today, for the same reason: it usually means that YouTube changed something.
