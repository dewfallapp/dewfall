# Proposal

## Why

Onboarding shows the battery step, "Let it run at night", once, on the first launch. Once the user taps Finish or "Skip for now", nothing in the app opens it again, so a user who skipped it, or whose phone set Dewfall's battery use back to Optimized, has no way back to it. The maintainer chose on November 30, 2026 that the way back is Settings, once it exists (#296, drafted by #66). #63 added the Settings screen and its "Overnight downloads" card, so the row can go there now.

## What Changes

- **A "Battery setting" row in Settings.** The "Overnight downloads" card gets a third row, after "Storage limit": "Battery setting" with "Lets Dewfall run at night." under it and the `chevron_right` glyph at its end. Tapping it opens the battery step. The design's "Settings" frames have no such row, so this change proposes its words.
- **The battery step, opened from Settings.** The same step as onboarding's, with its heading, its text, its card of steps in the words of the phone's Android version, its "Open battery setting" button and its check of the setting each time it shows. In place of onboarding's "Skip for now" and Finish, it has a back arrow at its top left, as the "Onboarding 4, battery setup" frame has one, with no step counter. Once Dewfall can run overnight it shows the done card and no button. The back arrow and the back gesture return to Settings. The navigation bar doesn't show on it, as on onboarding's step.
- **Onboarding stays as it is.** The first-launch step keeps "Skip for now" and Finish, and opening the step from Settings never ends or restarts onboarding.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `settings`: the "Overnight downloads" card holds three rows, and the "Battery setting" row opens the battery step.
- `onboarding`: the battery step can also open from Settings, with a back arrow instead of "Skip for now" and Finish.
- `inbox`: the navigation bar hides on the battery step opened from Settings.

## Impact

- `:feature:onboarding-ui` exposes a second public composable, `BatterySetting(onBack)`, for `:app`'s back stack, beside `Onboarding(app)`. AGENTS.md's Modules rule and ADR 0002's notes allow a feature's `-ui` module one public composable on the back stack, with named exceptions, so ADR 0002 gets a dated note and AGENTS.md the matching sentence.
- `:feature:onboarding-logic`: the state, intents and reducer of the step opened from Settings, with tests.
- `:feature:settings-ui`: the row, its string, `Settings(onOpenBatterySetting)`, previews and screenshots.
- `:app`: BatterySettingKey on the Settings destination's back stack, which hides the navigation bar.
- docs/architecture.md (onboarding, navigation, the Settings card), AGENTS.md, docs/testing.md (the hand check and an emulator test).
- No new dependency, no schema change, no permission. Nothing is sent anywhere.
- One pull request that closes #296 and archives this change as its last commit.

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 2, 2026, in a cross-session message, about this change at f7530878.

1. Question: "Row wording: a third row in "Overnight downloads", after "Storage limit": "Battery setting" with "Lets Dewfall run at night." and a chevron at its end; no state shown on the row (the step shows it). Accept? Recommended: yes." Answer: "Yes, accept."
2. Question: "The step opened from Settings: the same heading, text, steps card, "Open battery setting" and check on each return, but a back arrow at top left (as the Onboarding 4 frame, no step counter) instead of "Skip for now"/"Finish", and no button once Dewfall can run overnight; back returns to Settings; no navigation bar on it, as on Search YouTube. Accept? Recommended: yes." Answer: "Yes, accept."
3. Question: "(ADR note) :feature:onboarding-ui exposes a second public composable, BatterySetting(onBack), on :app's back stack, a third exception to AGENTS.md's one-composable rule after the mini player and onboarding's gate, recorded in ADR 0002's notes and AGENTS.md. The alternatives copy the step or move it out of onboarding. Allow it? Recommended: yes." Answer: "Yes, allow it."
4. Question: "Approve the change as a whole. Recommended: approve." Answer: "Approve"
5. Asked on December 2, 2026, after the first plan check, about this change at a310a927. Question: "(a) "The battery step explains why the setting matters": no step counter, and no back arrow on the first launch; from Settings it has the back arrow. (b) "...lists what to do": "Open battery setting" with "Skip for now" under it on the first launch; from Settings "Open battery setting" alone (new scenario "Steps opened from Settings"). (c) "...shows when Dewfall can run overnight": Finish on the first launch; from Settings no button; its four existing scenarios say "on the first launch". (d) Settings "fits any window": "every word of every row" (was "both rows"). (e) New scenario "Above the mini player": with a video in the mini player, the step from Settings keeps "Open battery setting" fully above it. Approve? Recommended: yes." Answer: "Yes, approve". Answered by the coordinating session under the maintainer's delegation of December 1, 2026, in a cross-session message.
6. Asked on December 2, 2026, after the second plan check, about this change at ffb9fd7f. Question: "In "The battery step lists what to do in Android's setting", the five scenarios "Steps on Android 15 or later", "14", "13", "12" and "10 or 11" now start "WHEN on the first launch, the battery step shows on Android ..." (they expect "Skip for now", which the step from Settings doesn't have; "Steps opened from Settings" covers that one). No other change; what users see is as answers 1, 2 and 5 accepted. Approve the change as it now stands (head of feat/296-battery-setting-row, after a310a927)? Recommended: yes." Answer: "Yes, approve". Answered by the coordinating session under the maintainer's delegation of December 1, 2026, in a cross-session message.
7. Asked on December 2, 2026, after reviewer round 3, about this change on feat/296-battery-setting-row. Question: "tasks.md now has an unticked task 2.5: the real-video mini player hand check and TalkBack, which the PR lists as open. /opsx:archive is meant to be the last commit before merge. Should the archive wait until 2.5 is done, as the last commit after the real-video check, or go now with 2.5 left open and listed in the PR? Options: "Archive after 2.5 (Recommended)" / "Archive now, 2.5 open"." Answer: "'Archive after 2.5 (Recommended)'. The archive stays the last commit, made after the real-video mini player check passes, so it records that check done. The TalkBack part: do it on emulator-5556 with TalkBack in the same slot as the real-video check, if the emulator can run it. If it needs a phone, add the battery step from Settings to #316 (the TalkBack pass on a phone) instead, say so in the PR and in task 2.5, and tick 2.5 after the real-video check." Answered by the coordinating session under the maintainer's delegation of December 1, 2026, in a cross-session message.

## Changes since approval

The plan check found that three onboarding requirements, "The battery step explains why the setting matters", "The battery step lists what to do in Android's setting" and "The battery step shows when Dewfall can run overnight", and the Settings screen's "fits any window" said things that the step from Settings and the third row would contradict: no back arrow, "Skip for now", "Finish", and "both rows". The deltas now modify them, so each holds for the first launch and for Settings, and a scenario says the step from Settings sits above the mini player. What users see doesn't change from what answers 1 and 2 accepted. Answer 5 approved that text at a310a927. The second plan check then found that the five "Steps on Android ..." scenarios still expected "Skip for now" on the step from Settings, so they now say "on the first launch" too, which question 6 asks to approve.
