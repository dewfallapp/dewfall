# Proposal

## Why

Search subtitles works offline, but since #73 a moment of a video that isn't on the phone ends offline in the player's "YouTube can't be reached". The words the user looked for are already saved. The roadmap's fifth Phase 8 task, "Offline text view with a few lines before and after the match" ([#74](https://github.com/dewfallapp/dewfall/issues/74)), shows them, as the design's "Saved subtitles, offline" frames (SubOffline) do.

## What Changes

- **A tap offline opens text (question 1).** When Android hasn't confirmed internet access and the video can't play from its files, a moment opens "Saved subtitles" instead of the player. The files check is the player's own.
- **A wrong or changing answer (question 2).** With any network at all, the screen offers "Play from 12:30", so a wrong "offline" costs one tap. The card follows the network while the screen shows, and nothing opens by itself. When Android says online but YouTube can't be reached, the player says so, as today.
- **The lines (question 3).** The match, with up to 3 lines before and 3 after. At the start or end of the video, only the lines there are.
- **Gone or unreadable (question 4).** Subtitles deleted while the screen shows go at once, with a message. A failed read shows an error, never a crash.
- **Restore and privacy (question 5).** The saved state holds the video's ID, the line's ID, the time, and the places of the matched words as numbers. No text, no query, no new log line, no request.
- **Accessibility.** One item per line for a screen reader, text that wraps and scrolls at the largest font, and right-to-left lines that read right to left (question 6 has the words).
- **A second screen in the feature (question 7).** `:feature:subtitle-search-ui` exposes a second public composable, which needs a dated note in ADR 0002 and AGENTS.md.
- **Not in this change.** The broad test pass (#76), #372, #376, Search YouTube, the whole transcript, and a tap on a card's video part, which opens the video screen as before.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `transcript-search`: adds the saved subtitles screen and when a moment opens it, and removes the requirement that held until this screen existed.
- `inbox`: the navigation bar hides on the new screen, and the saved state may hold its IDs, time and places.
- `subscriptions`: the Channels screen's saved state scenario names the same.
- `player`: "Video details stay private" points to the new screen's saved copies.

## Impact

- `:core:database`: one read query. No schema change.
- `:core:data`: the lines around a match, and the phone's connection as Android reports it. It declares ACCESS_NETWORK_STATE, which the app already has through `:core:playback`.
- `:core:model`: the lines around a match as a model.
- `:feature:subtitle-search-logic` and `-ui`: the tap's decision, and the new screen with its state, reducer, ViewModel, previews and screenshot tests.
- `:app`: a new back stack key, and emulator tests with a fake connection.
- AGENTS.md, ADR 0002, docs/architecture.md, docs/testing.md and docs/design/screens.md.
- No new dependency, request, setting, stored data or permission in the app.
