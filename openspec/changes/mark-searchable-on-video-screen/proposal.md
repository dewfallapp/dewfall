# Proposal

## Why

Video rows show a "CC" badge, heard as "Searchable subtitles", while the phone keeps a video's saved subtitles (#72). The video screen doesn't, though the design's "Player" frames draw it beside the publish line. So a user who opens a video can't see whether they will be able to search what is said in it. [#376](https://github.com/dewfallapp/dewfall/issues/376) adds it.

## What Changes

- **The badge.** While the phone keeps the video's saved subtitles, the video screen shows the rows' "CC" badge before the publish line, or before "Live now". It comes and goes while the screen is open: the app saves subtitles right after a watch mark, and "Keep subtitles for" can delete them.
- **Where it sits (question 1).** On the publish line, as the frames draw it. When the two don't fit side by side, such as at the largest font, the line goes under the badge. With no publish line, the badge stands alone in its place.
- **Screen readers (question 2).** The badge and the line are one item, "Searchable subtitles", then "Published 7 hours ago", as in the rows. Nothing is announced when the badge appears or goes by itself.
- **Taps (question 3).** The badge does nothing when tapped, and isn't a button.
- **Other players (question 4).** The fullscreen player, the mini player and the media notification don't show it.
- **Failures.** While the saved subtitles haven't been read, or can't be, there is no badge, and the rest of the screen works as before.
- **Not in this change.** Showing subtitles over the picture, opening Search subtitles from the video, the video rows, #76, #372 and #390.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `player`: adds the requirement that the video screen marks a video whose subtitles are saved.

`transcript-search`'s "Video rows mark searchable subtitles" doesn't change, because it is about the rows.

## Impact

- `:feature:player-logic`: one more value in the state, and its intent.
- `:feature:player-ui`: the ViewModel follows the saved subtitles, and the screen shows `:core:ui`'s SubtitlesBadge, with previews and screenshot tests.
- docs/architecture.md and docs/testing.md.
- No new dependency, request, query, string, log line, saved state, stored data or permission.

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 30, 2026, in a cross-session message, about this change at e3b05f47. The pull request quotes the question whole; its choices are quoted here.

1. Where the badge sits. Options: "Accept (Recommended)" / "Keep the badge at the side and wrap the line beside it" / "No badge without a publish line". Answer: "Accept".
2. TalkBack. Options: "Accept, silent (Recommended)" / "Announce it when it appears". Answer: "Accept, silent".
3. Taps. Options: "Nothing (Recommended)" / "Open Search subtitles". Answer: "Nothing".
4. Other players. Options: "Leave it out (Recommended)" / "Show it in fullscreen too". Answer: "Leave it out".

"mark-searchable-on-video-screen is approved at e3b05f47. A later behavior change needs a new approval. Condition: the spec says a screen reader's focus stays where it was when the badge appears or goes. The badge joins the publish line's merged item, so check that by hand with TalkBack focused on that line while the badge appears."

Task 3.2 covers the condition.

A second question, also answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 30, 2026, in a cross-session message: "do you accept narrowing one scenario you approved, "Appearing under a screen reader"?" It now promises the focus only while a publish line shows, because a badge that stands alone and goes away leaves nothing to focus. Options: "Accept (Recommended)" / "Keep the old text". Answer: ""Accept". The narrowed scenario is right: an item that is gone can't keep the focus, and nothing in the app changes. Keep the edge case in design.md's Risks, and quote this answer in the PR."
