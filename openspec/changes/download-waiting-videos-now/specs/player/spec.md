## MODIFIED Requirements

### Requirement: The video screen downloads the video
Once the details show, YouTube's or the ones saved with the video's download, unless the video is live or waiting to start, the video screen SHALL show a download chip in the chip row under the publish line, before the watched chip, following the video's download as the downloads spec describes:

- Not downloaded: "Download", with the `download` glyph. A tap starts the download.
- Waiting: "Waiting to download", with the `schedule` glyph, after the design system's Queued state. For a download that the user asked for, the chip isn't clickable, and a screen reader announces no action, as the inbox's row of such a download has no control. For a download that the app queued by itself, the chip is clickable, and a screen reader hears its words and the action "Download now". A tap makes it the user's download, as the background-sync spec's "A download of the app's that the user touches becomes the user's" says.
- Waiting for space: a download that the app queued by itself and that waits while the app's own downloads wait for space, as the downloads spec says: "Waiting for space", with the `pause_circle` glyph. The chip is clickable, as for the app's waiting download, with the action "Download now".
- Downloading: "Downloading, 42%", with a small progress ring, or "Downloading" while the size is unknown. A tap pauses it.
- Paused: "Paused, 42%", with the `download` glyph. A tap goes on.
- Failed: "Download failed", or "Not enough space on this phone", with the `error` glyph in the error color. A tap tries again.
- Downloaded: "Downloaded", selected, with a check. The chip isn't clickable, and a screen reader announces no action, because removing a download comes with the Downloads screen (#55).

A screen reader SHALL read the chip's words, and the glyph or ring SHALL add nothing. The chip SHALL show in the row even while the watch state can't be read. When the video's download state can't be read, no download chip SHALL show, and the rest of the screen SHALL work.

#### Scenario: Downloading from the video screen
- **WHEN** the user taps "Download" on a video's screen
- **THEN** the chip says "Waiting to download" or "Downloading, 0%", then counts up, and says "Downloaded", selected, with a check, when the download is done, even if the user left the screen and came back

#### Scenario: A live stream
- **WHEN** the video screen shows a live stream
- **THEN** no download chip shows

#### Scenario: Pausing from the video screen
- **WHEN** the user taps "Downloading, 42%"
- **THEN** the chip says "Paused, 42%", and a second tap goes on

#### Scenario: Fullscreen and the mini player
- **WHEN** the video shows in fullscreen or in the mini player
- **THEN** no download chip shows

#### Scenario: Large font
- **WHEN** the font size is at its largest
- **THEN** the chip's words show in full, wrapping if they need to, and the chips wrap onto a new line

#### Scenario: Waiting for space
- **WHEN** the app's own downloads wait for space, and the user opens one of the app's waiting videos
- **THEN** the chip says "Waiting for space" with the `pause_circle` glyph, and a tap on it makes the download the user's, which runs past the limit

#### Scenario: A video the night missed
- **WHEN** a download that the app queued by itself still waits in the morning, and the user opens the video from the inbox and taps "Waiting to download"
- **THEN** the video downloads at once on any connection, after any download that the user asked for earlier, and the chip says "Downloading" with its percentage, or "Waiting to download" until its turn, and then no longer reacts to a tap

#### Scenario: The user's own waiting download
- **WHEN** the user opens a video whose download the user asked for and that waits for its turn
- **THEN** the chip says "Waiting to download", and a tap on it does nothing
