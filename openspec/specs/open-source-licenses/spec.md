# open-source-licenses Specification

## Purpose
The open-source licenses, which Settings opens: the projects that the release app holds something of, each with its copyright lines, notices, license text and links, readable without a connection. It also covers the checks that keep that list true to what the app ships.

## Requirements

### Requirement: The licenses screen lists everything the app ships
The app SHALL have a screen titled "Open-source licenses" with one row for each project of which the release APK holds a class, a file or inlined code: its name, and its license's name under it. Dewfall SHALL come first, and the others SHALL follow by name. The list SHALL hold the Manrope font, the Material Symbols icons, those libraries, and the Public Suffix List, which is inside a library. A project that the release build uses but of which nothing is left in the APK SHALL NOT be listed.

#### Scenario: Opening the list
- **WHEN** the user opens "Open-source licenses"
- **THEN** Dewfall is the first row, with "GNU General Public License 3.0", and Manrope, Material Symbols, NewPipeExtractor, Rhino and the other projects follow by name

#### Scenario: A library that is partly kept
- **WHEN** the release APK holds only some classes of a library
- **THEN** the library is listed, with its full license and all its notices

### Requirement: Each project shows its license
Tapping a row SHALL open a screen with the project's name, its copyright lines, every notice it asks to pass on, and the full text of its license, unchanged and in its original language.

#### Scenario: Rhino
- **WHEN** the user opens Rhino
- **THEN** the screen shows Rhino's whole NOTICE, with the notices of the V8 project authors and of Raffaello Giulietti, the whole notice of Lucent Technologies, the Mozilla Public License 2.0, and a link to the source of the version that the app ships

#### Scenario: Code inside a library
- **WHEN** the user opens Kotlin
- **THEN** the screen shows the Apache License 2.0, and the notice and the BSD license of ThreeTen, which a part of Kotlin comes from

#### Scenario: The font
- **WHEN** the user opens Manrope
- **THEN** the screen shows its copyright line and the SIL Open Font License 1.1

### Requirement: The licenses work offline
Both screens SHALL read only files inside the app, and SHALL send nothing.

#### Scenario: Airplane mode
- **WHEN** the phone has no connection and the user opens a project
- **THEN** the whole license text shows

### Requirement: Links open only on a tap
A project's links SHALL show their address, and SHALL open in the app that Android picks only when the user taps them. If no app can open a link, the screen SHALL say "No app can open this link."

#### Scenario: Opening the source
- **WHEN** the user taps Rhino's "Source code"
- **THEN** its address opens outside Dewfall

#### Scenario: No browser
- **WHEN** the user taps a link and no app can open it
- **THEN** "No app can open this link." shows, and the address stays on the screen

### Requirement: The list matches the release build
The project's checks SHALL fail when the release build ships a library that the list doesn't cover, when the list covers a library that the release build no longer ships, when a library's own license isn't the one in the list, when the version of Rhino differs from the one whose notices and source link the list holds, when a license text is missing or belongs to no project, and when a listed project has nothing left in the release APK or one that is marked as removed has something in it.

#### Scenario: A new library
- **WHEN** a pull request adds a library that no entry covers
- **THEN** the checks fail and name the library and the file to change

#### Scenario: A removed library comes back
- **WHEN** a change makes the release APK hold a class of a library that is marked as removed
- **THEN** the checks fail and name the library

#### Scenario: A new Rhino version
- **WHEN** an update of NewPipeExtractor brings another version of Rhino
- **THEN** the checks fail until the notice and the source link are taken from that version

### Requirement: The licenses screens fit any window
Both screens SHALL scroll, SHALL keep text and controls clear of the system bars and the display cutout, and SHALL show their whole words with the phone's largest font. A screen reader SHALL read each row's name and license as one item.

#### Scenario: Largest font
- **WHEN** the phone uses its largest font
- **THEN** every row and text shows its whole words, and the last line can be scrolled above the navigation bar

### Requirement: Four annotations of jsr305 never ship
The project's checks SHALL fail when the release APK holds a trace of the annotations GuardedBy, Immutable, NotThreadSafe or ThreadSafe of the jsr305 library, whatever the list says.

#### Scenario: An annotation that may never ship
- **WHEN** the release APK holds jsr305's GuardedBy
- **THEN** the checks fail, name it, and say to ask the maintainer before a merge or a release, also when the list doesn't mark jsr305 as removed
