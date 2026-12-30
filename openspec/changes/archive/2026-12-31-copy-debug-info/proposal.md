# Proposal

## Why

Strangers will soon install Dewfall and report bugs. The bug report form asks for the Dewfall version, the Android version, the phone model and, if they have them, technical details. Dewfall has no crash reporting and no server, on purpose, so today only someone with adb can read what went wrong. [#82](https://github.com/dewfallapp/dewfall/issues/82) adds the design's "Copy debug info" row to Settings, which shows those details and copies them.

## What the app records today

Nothing that a screen can read. Warnings and errors go to logcat only, which needs adb and which Android overwrites. A crash goes to logcat's crash buffer. So "the last error the app recorded", which the issue asks for, needs something new. ADR 0007 left that decision to this change.

## What Changes

- **The row.** Settings gets the design's last section, "Help", with "Copy debug info" and "Copies technical details to paste into a bug report."
- **Seen before copied (question 1).** Tapping it opens a dialog that shows the whole text, with "Cancel" and "Copy". Nothing is copied before "Copy".
- **The text.** The Dewfall version, the Android version and the phone model, in the form's order and words, then the last crash and the last few errors, each with how long ago it happened. It is in English in every language of the phone.
- **What is kept for it (question 2, privacy).** The phone keeps the text of the last crash, and of the last 5 errors that differ, in two small files in the app's own storage. The issue says "the last error", but Dewfall often logs one failure twice, first the cause and then a summary such as "Download failed", so one line alone would lose the cause. It is the text that the log already gets: constant words, counts, flags, durations, enum names, and class names with stack frames. It never holds an exception's message, and at most 8,000 characters of each, without losing a cause. A newer one replaces the oldest, and each goes after 7 days or when Dewfall is updated.
- **Crashes (question 3).** A crash is recorded as class names and stack frames, just before Android ends the app as it does today. Three kinds are not recorded: a crash before the app has finished setting itself up, a crash in native code, and a "not responding" end.
- **What counts as an error (question 4).** Every warning and error that Dewfall logs. When there are more than 5, warnings go first.
- **No version yet (question 5).** The build sets no version name until #78, so the text says "Dewfall version: not set".
- **After copying.** Android 13 and later show their own message, so the app shows none there. Below that, a short message says "Debug info copied."

### Without new stored data

Question 2 has three smaller versions. "One error" keeps only the newest line, which often lacks the cause. "Memory only" keeps both in memory: no file, but the last crash is always lost, and so is an overnight error once Android ends the process. "No errors" copies only the three lines about the app and the phone, which people can also read in Android's settings.

## Capabilities

### New Capabilities

- `debug-info`: what the text holds, what the phone keeps for it and for how long, and copying it.

### Modified Capabilities

- `settings`: adds the "Help" card.

## Impact

- `:core:model`: the debug info's types. `:core:data`: the recorder of the last errors and the last crash, and the repository that reads them with the versions and the model.
- `:app`: the Logger also writes to the recorder, and DewfallApplication records crashes.
- `:feature:settings-logic` and `:feature:settings-ui`: the card, the dialog and the copy.
- The bug report form of #81 says where the button is, once pull request #403 is on main. PRIVACY.md, a dated note in ADR 0007, docs/architecture.md and docs/testing.md.
- No new dependency, permission or network request. Nothing is sent anywhere. The data export doesn't hold it, and backups leave it out.
- Not in this change: sharing or sending the text, opening GitHub, a list of recent log lines, native crashes and "not responding" reports.

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 31, 2026, in a cross-session message, about this change at 95e59eb2. The pull request quotes the questions whole; their options are quoted here, in the order of that message.

1. What the phone keeps (question 2 above). Options: "Keep the last crash and 5 errors (Recommended)" / "One error and one crash: the cause is often lost" / "Memory only: no file, but crashes and most overnight errors are lost" / "No errors: only the version, Android and the model". Answer: ""Keep the last crash and 5 errors (Recommended)", for at most 7 days, as you describe it. It holds only while a kept record carries no exception message and no user data as ADR 0007 defines it, so a test must prove that: an exception, and its cause, whose messages hold a link, a title and a file path leave none of them in the files or the copied text."
2. Crashes (question 3). Options: "Record crashes (Recommended)" / "Leave crashes out". Answer: "Record crashes (Recommended)".
3. Warnings count as errors (question 4). Options: "Yes (Recommended)" / "Only the ERROR level". Answer: "Yes (Recommended)".
4. What users see (question 1). Options: "Accept (Recommended)" / "Other words". Answer: "Accept (Recommended)".
5. "Dewfall version: not set" until #78 (question 5). Options: "Accept (Recommended)" / "Leave the line out until #78". Answer: "Accept (Recommended)".

"Approval: the OpenSpec change copy-debug-info as a whole at 95e59eb2, as one PR. If the third plan check changes any of this, ask again."

Tasks 1.2 and 2.4 cover the condition. The message also asked: "In the hand check, force a real crash and a failed request, and compare what's copied with what's in the files. If #407 is on main by then, do that in a shrunken release build too." Task 4.2 covers that.

Two rules changed after that approval. The questions and answers, also from the coordinating session on December 31, 2026, in a cross-session message, under the same delegation, about 845c65df:

6. "Which entry goes when a sixth comes. Approved: the oldest. New: the oldest kept warning goes first, and the oldest error only when no warning is kept. The new one always stays." Options: "Warnings go first (Recommended)" / "Always the oldest". Answer: "Warnings go first (Recommended)".
7. "How a text over 8,000 characters is shortened. [...] New: it leaves out stack frames, the last ones of each exception, and keeps the class name of the exception and of every cause. The limit is now in the spec." Options: "Drop frames, keep every cause (Recommended)" / "Cut the end". Answer: "Drop frames, keep every cause (Recommended)", with "On Q7, cover a cause chain that is long or loops back on itself, so the 8,000 character limit always holds, and mark in the text where frames were left out, so a reader doesn't take a shortened trace for a whole one."

"Approval: copy-debug-info as a whole at 845c65df. My answers on Q1 to Q5 stand." And: "If the fourth round changes only tests, wording or how it's built, not what is kept, shown or copied, you needn't ask again."
