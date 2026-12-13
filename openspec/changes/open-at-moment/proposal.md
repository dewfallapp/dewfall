# Proposal

## Why

Phase 8 is done when "you search for a word from a video you watched last week and land on the exact moment". #72 shipped Search subtitles, but its moments don't respond to taps yet, as its question 5 decided. The roadmap's fourth Phase 8 task, "Tapping a result opens the video at that moment, from the file if it exists, otherwise by streaming" ([#73](https://github.com/dewfallapp/dewfall/issues/73)), makes a moment open the video there, as the "Search inside videos" prototype opens the Player frame from the line at 18:24.

## What Changes

- **A moment opens the video at its time.** Tapping a moment opens that video's video screen, with Search subtitles underneath, and starts playback at the line's start time, exactly, with no lead-in (question 3). The player chooses the downloaded files when the download is done and its files match it, and streams otherwise, as for any opening. Tapping twice opens one screen.
- **The time chip shows a play glyph.** As the SubResults frame shows, each moment's time chip starts with the `play_arrow` glyph. The glyph sits inside the moment's one button, which a screen reader hears as its time in words and its line, as today, then "Button" and the action "Play from here" (question 5).
- **Saved progress and the watched mark (question 1).** A moment's playback is an ordinary playback: it saves its position as any playback does, so the position the user leaves it at replaces the one saved before. Opening a moment never marks or unmarks the video, and the 90 percent rule stays as it is: starting at or past 90 percent marks nothing, and playing on to the end marks it, which keeps the first time it was marked.
- **The same video in the mini player (question 2).** When the mini player already holds the video, playing or paused, the video screen goes on with that playback, which jumps to the moment and plays, with no new request for its stream links. When that playback failed, the moment starts it again at the moment, as "Try again" would.
- **Offline, not downloaded (question 4).** For #73, a tap opens the video screen as for any video that streams. With no connection, it says once that YouTube can't be reached, with "Try again", which tries again from the moment. #74 replaces this with the offline text view.
- **A live stream.** A video that is live when it opens plays from its live edge, as every live stream does, whatever moment was tapped.
- **The video card's own tap.** Unchanged: the video's part of a card opens the video from its saved position, as a row in any other list does.
- **Not in this change.** The offline text view (#74), the broad test pass (#76), and the CC mark on the video screen (#376).

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `transcript-search`: a moment opens the video at its time, with a play glyph and a button for screen readers, instead of doing nothing.
- `player`: opening a video can start at a moment, which wins over the saved position; the same video in the mini player jumps to the moment; a live stream ignores the moment.

## Impact

- `:feature:subtitle-search-ui`: the moment row becomes a button with the play glyph; `SubtitleSearch` gains `onOpenMoment(videoId, start)`. Screenshot references of the results change. No reducer or state change: opening a screen goes straight to `:app`'s navigation, as ADR 0002 says.
- `:feature:player-logic`: `startAction` learns about a moment.
- `:feature:player-ui`: `PlayerRoute` gains a start position, used only the first time the entry opens.
- `:core:playback`: a live item starts from its live edge even when a start position is asked for.
- `:core:designsystem`: the `play_arrow` glyph, if it isn't there yet.
- `:app`: PlayerKey holds an optional start position; `openVideo` takes one; Search subtitles' entry passes it.
- docs/architecture.md: the navigation keys, `SubtitleSearch` and `PlayerRoute`'s signatures, the start action and the resume rule.
- Emulator tests: a moment of a streamed video, of a downloaded one, and of the video that the mini player holds.
- No new dependency, request, permission, setting or stored data. The start position sits in the back stack's saved state on the phone, beside the video ID that is already there.

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 13, 2026, in a cross-session message, about this change at ac1c7055. The pull request quotes the question whole; its six choices and options were: Q1 "Ordinary playback (Recommended)" / "Don't save position from a moment's playback"; Q2 "Seek the same playback (Recommended)" / "Always start a new playback at the moment (refetches links)"; Q3 "Exact start (Recommended)" / "2 s lead-in"; Q4 "Player's error as for any stream (Recommended)" / "Short message on Search subtitles" / "Tap does nothing offline until #74"; Q5 "Accept (Recommended)" / "Other label"; Q6 "Accept (Recommended)" / "Leave out".

Answer: "#73: "Approve open-at-moment at ac1c7055 with every recommended answer: Q1 Ordinary playback; Q2 Seek the same playback; Q3 Exact start; Q4 Player's error as for any stream; Q5 Accept; Q6 Accept. One PR." Quote it under "The maintainer's answers": 2026-12-13, cross-session message, "Answered by the coordinating session under the maintainer's delegation of December 1, 2026". Conditions: (a) Q1: add a test or scenario showing the saved position of a watched video is replaced by where a moment's playback stops, and the watched mark stays. (b) Q2: cover "same video in the mini player, paused" with an emulator test or a hand check, including the case where the item is still loading. (c) Any later spec change that changes behavior needs a new approval; wording-only fixes get listed in the PR. Go ahead with the plan check."

For condition (a), the player delta's scenario "A watched video opened at a moment" says it, and the emulator test of task 3.2 checks it. For condition (b), tasks 3.4 and 3.5 are emulator tests of the mini player's video paused and still loading.

After ac1c7055, with no change of behavior: the player delta's scenario "A moment past 90 percent" uses a watched video instead of one the user marked unwatched, which Search subtitles can't list; the pull request lists it as wording.

Question, about design.md's risk "A pending seek is lost when the route leaves first" (minimize the video screen while the mini player's video still loads, and the moment's seek is lost, so the video plays from where it was), which the coordinating session raised itself on reading the change at 380f66e6. Answer: "Accept the risk; name it in the PR under Decisions." Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 14, 2026, in a cross-session message.

Question to the coordinating session, December 29, 2026, cross-session message:

> #73 question, for an answer under the delegation: may the approved change open-at-moment also modify the player spec's requirement "Video details stay private", so it names the moment's time?
> Why: that living requirement says "The only copies kept outside the screen SHALL be the video's ID and its paused position ... in the state Android saves". #73 also saves the moment's start time there, in the back stack's saved state and in the video screen's saved state. Your approval of December 13 (Q5) and the approved transcript-search delta already allow that, but I missed this requirement, so after the archive the two specs would contradict each other. The reviewer found it.
> What changes: only the requirement's text, which would add "and, when the video was opened at a moment, the moment's start time" to those saved copies, and to what is never logged. The app's behavior doesn't change, and nothing leaves the device.
> Options: "Yes, accept (Recommended)" / "No, keep the time out of the saved state", which would lose the moment when Android restores the screen.

Answer, December 29, 2026, cross-session message: "#73: "Yes, accept". Modify the player spec's "Video details stay private" as you propose, for the saved copies and for what is never logged. Quote it with your question: 2026-12-29, cross-session message, "Answered by the coordinating session under the maintainer's delegation of December 1, 2026". Two corrections for the record: (a) My December 13 approval covered this through your message's privacy paragraph, not Q5 (Q5 was TalkBack), and that paragraph named only the back stack's saved state. The copy in the video screen's own saved state is new, and this answer covers it. (b) The approved spec says that after process death the screen waits at the saved position, not at the moment. Make sure the restored time doesn't break that. Say in design.md what the saved copy is for, and drop the video screen's copy if nothing needs it."

Answered by the coordinating session under the maintainer's delegation of December 1, 2026.

So the player delta also modifies "Video details stay private", in wording only.
