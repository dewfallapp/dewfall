# Design

## Context

See proposal.md for why. What exists:

- `SubtitlesBadge` in `:core:ui` is the badge with its spoken words.
- `SubtitleSearch.savedVideoIds()` in `:core:data` is a Flow of the IDs of the videos whose subtitles are saved, watched or not. It sends the set again only when it changes, and throws when the database fails. The four lists read it.
- `PlayerViewModel` follows the watch mark, the Keep mark and the download of its one video from its creation until it is cleared. A read that throws ends, and hides its chip until the video is opened again.
- `Details` in PlayerScreen.kt draws YouTube's details and the ones saved with a download.

## Goals / Non-Goals

**Goals:** show the same mark as the rows, from the same source, so a row and the video screen never disagree.

**Non-Goals:** a way to show subtitles while a video plays, or a link from the badge to Search subtitles.

## Decisions

1. **The source.** The ViewModel maps `savedVideoIds()` to whether it holds this video, and drops repeats. Alternative: a new query for one video. Rejected: it would be a second definition of "saved" to keep the same as the rows', to save reading a short list of IDs.
2. **The state.** `subtitlesSaved: Boolean`, false until the database answers, and one intent, `SavedSubtitlesChanged(saved)`. A read that throws dispatches false. The watch and Keep marks have an Unreadable value because their chips would otherwise show a wrong answer that can be tapped. "Not read" and "not saved" look the same here, so a Boolean is enough, as in the lists.
3. **The layout (question 1).** A FlowRow with the design's 8dp gap, centered on the line, as VideoRowItem's meta line is. The badge comes first. When both don't fit, the line goes below it whole, and wraps by itself if it is still too long. Alternative: a Row that keeps the badge at the side and wraps the line beside it. Rejected: at the largest font it leaves the text a narrow column.
   With no badge, the line is where it is today, so existing reference images don't change.
4. **Screen readers (question 2).** The FlowRow merges its descendants, so TalkBack reads the badge's words and the line as one item. The same FlowRow holds the line with and without the badge, so the item stays the same one and a screen reader's focus on it stays when the badge appears or goes. It isn't a live region. The badge usually appears a few seconds after a video is marked watched, often by itself while it plays, and an announcement would talk over the video. The user did nothing that needs an answer.
5. **Not a button (question 3).** The design system calls badges non-interactive. A tap on "CC" could look like a switch for subtitles over the picture, which Dewfall doesn't have. So it has no click, ripple or tooltip.
6. **Only on the video screen (question 4).** No frame of the fullscreen player or the mini player has it. "CC" among fullscreen's controls would look like that same switch, and the mini player has room for a title and a channel only.
7. **Live streams.** No special case: beside "Live now" the badge shows if the phone keeps subtitles of that video.

## Risks / Trade-offs

- [A user takes "CC" for a subtitles switch] → It sits in the text under the title, away from the player's controls, and doesn't react to a tap. The frames draw it there.
- [The text below moves when the badge appears] → Only when there is no publish line, or when the line has to go under the badge. Otherwise only the line moves to the side.
- [After a failed read, the badge stays away until the video is opened again] → The chips do the same.
- [With no publish line, a badge that has a screen reader's focus and goes away can't keep it] → Nothing is left there to focus, so the screen reader picks the next place itself. It needs a video with no publish time and its subtitles deleted at that moment.
