# Tasks

One pull request, which closes #82 and archives this change as its last commit.

## 1. What the phone keeps

- [x] 1.1 `:core:model`: DebugInfo and RecordedError, with the phone model's rule. Tests: a model that starts with the manufacturer in any case, and one that doesn't.
- [x] 1.2 `:core:data`: ErrorRecorder over two files. Tests with a real Logger and a temporary folder: a warning and an error are kept and INFO isn't; the sixth drops the oldest warning before any error, and never the newest line; a repeat takes the first one's place; the real pairs in order, a broken YouTube call and an unexpected answer each followed by "Download failed", keep the exception's class and frames and the status; a long text loses frames, says how many, and keeps the last cause's class name; a chain with more than ten causes, one that loops, and class names that alone pass the limit all stay within 8,000 characters; an error leaves the crash alone; a list from an earlier process and an error logged before it was read are both kept; an exception and its cause, whose messages hold a link, a title and a file path, leave none of them in either file; a record is read by a new recorder; 7 days, a time in the future and an update end it, and the start deletes its file; a list with an old and a new entry keeps the new one; making the recorder touches no disk; a damaged file and a folder that can't be written count as none and throw and log nothing. All with a clock of the test's own.
- [x] 1.3 `:core:data`: DebugInfoRepository, which reads the version, Android's version, the model and the records.
- [x] 1.4 `:app`: LoggingModule's writer for both, and the crash handler, set in DewfallApplication. Tests: each line reaches both writers; the handler records and then calls the one before it, also when recording throws an Error.

## 2. The screen

- [x] 2.1 `:feature:settings-logic`: the state, intents and effect, with reducer tests.
- [x] 2.2 `:feature:settings-ui`: SettingsViewModel reads the info on each tap, with tests, also for two quick taps.
- [x] 2.3 The "Help" card, the dialog, the text and the copy, with previews and screenshot tests: the card in the whole screen; the dialog with nothing recorded and with both, in light, dark, large font and dynamic color; and a long trace in a short window, with both buttons.
- [x] 2.4 Tests of the finished text: the order of its parts; "none" and "not set"; each age and its limits, "just now", "min", "h" and "d"; a locale with other digits; and no message, link, title or path from an exception and its cause. A test that a clipboard that throws gives "Couldn't copy. Try again."
- [x] 2.5 An emulator test in `:app`: the dialog shows the text, "Cancel" leaves the clipboard alone, "Copy" puts the shown text there, and the app's message shows only below Android 13. It doesn't expect "none", because a run can log a warning.

The emulator test runs with an Arabic default locale. Every emulator test gets a recorder with a folder of its own.

## 3. Docs

- [x] 3.1 PRIVACY.md says what is kept, that it stops showing after 7 days and is deleted at the app's next start, and who can read the clipboard. ADR 0007 gets a dated note with the coordinating session's answer: these lines now stay on the phone's disk, for how long, and that a second Logger writes the crash. docs/architecture.md follows, and docs/testing.md says that the emulator tests never set the crash handler, because they run in another Application class, so the hand check covers it.

- [x] 3.2 The bug report form's "Technical details" says where "Copy debug info" is, if #403 is on main by then. If not, tell the coordinating session, so the form gets it after both are merged.

## 4. Checks

- [x] 4.1 The pull request workflow's checks pass locally, and `./gradlew :app:assembleDebugAndroidTest` compiles.
- [x] 4.2 Hand checks on emulator-5556, on Android 10 and the newest Android, recorded in the pull request: a crash made with `adb shell am crash`, a request that fails, the copied text compared with the files, the app's end as before it, the crash in the debug info after a restart, an error after it, an update that clears both, the files' content, Android's own message and the app's, rotation, TalkBack, dark, and the largest font. If #407 is on main by then, the crash, the failed request and the comparison again in a shrunken release build.

## Workflow follow-up

- Run the reviewer, the gate and CodeRabbit's one review, and hand the pull request to the merge desk.
- Archive this change as the last commit, then run the reviewer again.
