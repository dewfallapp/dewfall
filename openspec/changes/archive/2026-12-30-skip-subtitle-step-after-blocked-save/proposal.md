# Proposal

## Why

The overnight work skips its step that tries waiting subtitle saves when YouTube blocked one of the night's downloads, so it doesn't send more requests right after a block. It doesn't skip the step when YouTube blocked a download's own subtitle save instead. The download itself is done by then, so the downloads can still end well, and the step then sends one more save's requests a few seconds after the block (#372).

## What Changes

- **The step is skipped after such a save.** When any subtitle save failed during the run because nothing from YouTube loads, the run tries no waiting save from then on.
- **The same failures count as today.** They are the ones that already stop the step at its first try: no connection, YouTube's bot check, or an answer the YouTube layer can't read. A failure about one video, or a problem on the phone, doesn't count.
- **Every save in the run counts**, not only a download's: a save after the user marked a video watched meets the same block.
- **The skipped saves lose nothing.** They wait for the next overnight run, and their count of tries stays the same.
- The downloads, the save after a watch mark, and the overnight work's own tries don't change.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `background-sync`: "The overnight subtitle step skips a run that YouTube blocked or that has no job" also names a subtitle save that failed during the run.

## Impact

- `:core:data`: SubtitleSaves counts these failures in memory, and `retryWaiting` takes the count from the run's start.
- `:core:download`: the overnight run reads the count as it starts and passes it to the step.
- docs/architecture.md, docs/testing.md and a dated note in ADR 0012.
- No change to the database, the settings, the strings or the screens. The app sends fewer requests, never more. One new log line, with no user data.
- One pull request, which closes #372.
