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

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 30, 2026, in a cross-session message, about this change at 2ff28211. The pull requests quote the question whole; its choices are quoted here.

1. When a tap opens the text. Options: "Unconfirmed counts as offline (Recommended)" / "Only no network at all counts as offline". Answer: "Unconfirmed counts as offline".
2. What it offers next. Options: "Button whenever there is a network (Recommended)" / "No button, as the frame". Answer: ""Button whenever there is a network". It adds to the frame, so say so in docs/design/screens.md."
3. How many lines. Options: "3 each side (Recommended)" / "2, as the frame" / "5". Answer: "3 each side".
4. Gone or unreadable. Options: "Accept (Recommended)" / "Keep the lines until the screen closes". Answer: "Accept".
5. Saved state. Options: "Allow the places (Recommended)" / "IDs and times only, highlight lost on rotation and restore". Answer: ""Allow the places", as numbers only, with the video's ID, the line's ID and the time. Never the query, a line's text, a title or a channel name. My brief's "IDs and times only" is widened by this answer. Check whether PRIVACY.md describes saved state, and update it if it does."
6. Accessibility. Options: "Accept (Recommended)" / "Change". Answer: "Accept".
7. ADR 0002 and AGENTS.md. Options: "Accept the exception (Recommended)" / "Two new modules, shared parts moved to core". Answer: ""Accept the exception", with a dated note in ADR 0002 and in AGENTS.md that quotes this question and answer."

"The change offline-text-view is approved at 2ff28211, and so is the split into two PRs. A later behavior change needs a new approval. Conditions: (a) A tap must never stay pending: if the connection or file check fails, the tap still ends in one effect. Test it. (b) Test that the saved state holds none of the line's text and none of the query. (c) By hand, check a network without confirmed internet as well as airplane mode. If the emulator can't make one, tell me before the merge desk hand-off."

Tasks 2.2, 2.3 and 4.2 cover conditions (a), (b) and (c). PRIVACY.md doesn't describe the state Android saves, so it doesn't change.
