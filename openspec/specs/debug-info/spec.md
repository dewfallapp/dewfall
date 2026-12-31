# debug-info Specification

## Purpose
The technical details that a user can copy from Settings into a bug report: what the text holds, which warnings, errors and crashes the phone keeps for it and for how long, and how it is copied. It never holds user data, and Dewfall sends it nowhere.

## Requirements

### Requirement: The debug info describes the app and the phone
The debug info SHALL start with three lines, in this order: "Dewfall version:" with the app's version name, "Android version:" with the version and its API level, and "Phone model:" with the phone's manufacturer and its model. When the build has no version name, the first line SHALL say "not set". The debug info SHALL be in English with the digits 0 to 9, whatever the phone's language.

#### Scenario: A phone
- **WHEN** Dewfall 1.0.0 runs on a Google Pixel 9 with Android 16
- **THEN** the text starts with "Dewfall version: 1.0.0", "Android version: 16 (API 36)" and "Phone model: Google Pixel 9"

#### Scenario: A build with no version name
- **WHEN** the build sets no version name
- **THEN** the first line says "Dewfall version: not set"

#### Scenario: A model that starts with the manufacturer
- **WHEN** the phone says that its manufacturer is "Acme" and its model is "Acme One"
- **THEN** the line says "Phone model: Acme One"

#### Scenario: A phone in Arabic
- **WHEN** the phone's language writes numbers with other digits
- **THEN** the debug info is in English with the digits 0 to 9

### Requirement: The debug info shows the last crash and the last errors
After the three lines and an empty line, the debug info SHALL say "Last crash:" with how long ago the last crash was, and the crash's text under it, in the same form. After another empty line it SHALL say "Last errors:", and under it each kept error, the newest first, with how long ago it was, the log's name for the part of the app, such as "Dewfall.YouTube", and its text. When there is none, the line SHALL say "none".

#### Scenario: A new install
- **WHEN** nothing has gone wrong since Dewfall was installed, and the user opens the debug info
- **THEN** it shows the three lines about the app and the phone, then "Last crash: none" and "Last errors: none"

#### Scenario: After a failed download
- **WHEN** a call to YouTube broke three hours ago, and the download that needed it then failed
- **THEN** "Last errors:" shows "3 h ago" with the failed download and its reason, and "3 h ago" with the broken call, its exception's class name and its stack frames

### Requirement: The phone keeps the last errors and the last crash
The app SHALL keep on the phone the last 5 warnings or errors that it logged and, apart from them, the last crash, each with its time. An error SHALL NOT replace a crash. A record that can't be read SHALL count as none, and one that can't be written SHALL change nothing else in the app.

#### Scenario: A crash, then a failed request
- **WHEN** the app crashes, and the user opens it again without a connection and a request fails
- **THEN** the debug info shows the crash under "Last crash" and the request under "Last errors"

#### Scenario: An error at night
- **WHEN** an overnight download fails, Android ends the app's process, and the user opens the debug info in the morning
- **THEN** it shows that error

### Requirement: Warnings make room before errors
When a sixth warning or error comes, the app SHALL drop the oldest of the kept warnings, or the oldest kept error when no warning is kept. It SHALL always keep the new one. One with the same part of the app and the same text as a kept one SHALL take that one's place.

#### Scenario: Offline after a broken call
- **WHEN** a call to YouTube breaks, and five different requests then fail because there is no connection
- **THEN** the debug info still shows the broken call, and the four newest of the others

#### Scenario: The same error again
- **WHEN** a request fails the same way three times
- **THEN** the debug info shows it once, with how long ago the last one was

### Requirement: A long error keeps its causes
The app SHALL keep at most 8,000 characters of an error's or a crash's text. When the text is longer, it SHALL leave out stack frames, the last ones of each exception, and keep the class name of the exception and of every cause it names. Where it leaves frames out, the text SHALL say how many. When the class names alone are longer than the limit, it SHALL cut the end, and the last line SHALL say "... shortened".

#### Scenario: A crash with many causes
- **WHEN** a crash has ten causes with 30 stack frames each
- **THEN** its text holds at most 8,000 characters, names the crash and all ten causes, and says under each how many frames were left out

#### Scenario: Causes that loop
- **WHEN** a crash's causes are longer than the limit and lead back to the first one
- **THEN** its text holds at most 8,000 characters, and says that the repeated cause is shown above

### Requirement: Recording a crash changes nothing about it
A crash SHALL end the app as Android does without the record, also when the record can't be written. The app SHALL record an uncaught exception once it has finished setting itself up. It doesn't record a crash before that, a crash in native code, or an end because the app didn't respond, so "Last crash" SHALL NOT be taken to cover those.

#### Scenario: A full disk
- **WHEN** the app crashes and the record can't be written
- **THEN** Android ends the app and shows its own dialog, as for any crash

### Requirement: What the phone keeps goes away by itself
A kept error or crash SHALL show for at most 7 days, and SHALL NOT show once Dewfall was updated after it, or while its time is in the future by the phone's clock. The app SHALL delete each one that no longer shows when its process next starts, and keep the others. The data export SHALL NOT hold them, and Android's backups and phone transfers SHALL leave them out.

#### Scenario: After a week
- **WHEN** the only kept error is 8 days old, and the user opens the debug info
- **THEN** it says "Last errors: none"

#### Scenario: An old error and a new one
- **WHEN** one kept error is 8 days old and another is from today, and the app's process starts
- **THEN** the phone keeps only today's error

#### Scenario: After an update
- **WHEN** the app crashed, and the user then updates Dewfall
- **THEN** the debug info says "Last crash: none"

#### Scenario: The clock goes back
- **WHEN** an error is kept, and the phone's clock is then set back to a day before it
- **THEN** the debug info says "Last errors: none"

### Requirement: The debug info holds no user data
The debug info, and what the phone keeps for it, SHALL hold no user data as ADR 0007 defines it, and no error's message. They SHALL hold no serial number and no name that the user gave the phone. The debug info SHALL show a time only as how long ago it was. The app SHALL send none of it anywhere.

#### Scenario: An error whose message holds a link
- **WHEN** the app crashes or logs an error, and the messages of the exception and of its cause hold a link, a title and a file path
- **THEN** neither the kept record nor the debug info holds any of them, only the class names and stack frames

### Requirement: The user sees the debug info before copying it
The app SHALL show the whole debug info in a dialog before anything is copied. The dialog SHALL be titled "Copy debug info" and SHALL say "This is all that gets copied. Bug reports on GitHub are public, so read it first." above the text. "Copy" SHALL put exactly the shown text on Android's clipboard and close the dialog. "Cancel", the back gesture or a tap outside SHALL close it and copy nothing.

#### Scenario: Copying
- **WHEN** the user taps "Copy"
- **THEN** the dialog closes, and the clipboard holds the text that the dialog showed

#### Scenario: Cancelling
- **WHEN** the user taps "Cancel"
- **THEN** the dialog closes, and the clipboard holds what it held before

### Requirement: The debug info dialog fits any window
The dialog's text SHALL scroll when it doesn't fit, and "Cancel" and "Copy" SHALL stay on the screen under it. The dialog SHALL stay open when the window is rotated.

#### Scenario: A long crash at the largest font
- **WHEN** the crash's text is longer than the screen and the phone uses its largest font
- **THEN** the text scrolls to its last line, and "Cancel" and "Copy" show all the time

#### Scenario: Rotation
- **WHEN** the dialog is open and the user rotates a tablet
- **THEN** the dialog stays open with the same text

### Requirement: The user learns that the copy worked
On Android 12L and earlier, the app SHALL show the short message "Debug info copied." after a copy. On Android 13 and later it SHALL show none, because Android shows its own. When Android refuses the copy, the app SHALL show "Couldn't copy. Try again." and SHALL NOT crash.

#### Scenario: Android 13 and later
- **WHEN** the user copies the debug info on Android 13 or later
- **THEN** only Android's own message about the clipboard shows

#### Scenario: Android 10
- **WHEN** the user copies the debug info on Android 10
- **THEN** "Debug info copied." shows at the bottom of Settings for a few seconds, and a screen reader reads it
