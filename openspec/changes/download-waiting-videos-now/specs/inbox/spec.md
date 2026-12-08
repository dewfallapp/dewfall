## MODIFIED Requirements

### Requirement: Each inbox video shows its download
Each video row in the inbox SHALL end its meta line with the design system's download status, which follows the video's download as the downloads spec describes:

- Not downloaded: an outlined icon button with the `download` glyph, which a screen reader hears as "Download". A tap starts the download.
- Waiting: the `schedule` glyph and "Waiting to download". A download that the user asked for has no button. A download that the app queued by itself has the outlined icon button with the `download` glyph, which a screen reader hears as "Download now". A tap makes it the user's download, as the background-sync spec's "A download of the app's that the user touches becomes the user's" says.
- Waiting for space: a download that the app queued by itself and that waits while the app's own downloads wait for space, as the downloads spec says: the `pause_circle` glyph and "Waiting for space", and the download button, heard as "Download now", which does the same.
- Downloading: "Downloading, 42%" and a 40dp progress ring with the `pause` glyph, which a screen reader hears as "Pause download". A tap pauses it. While the size is unknown, the words are "Downloading" and the ring turns without a percentage.
- Paused: "Paused, 42%" and the download button, heard as "Go on downloading". A tap goes on.
- Failed: the `error` glyph in the error color, "Download failed" or "Not enough space on this phone", and the download button, heard as "Try downloading again". A tap tries again.
- Downloaded: the 32dp round `check` mark, which is not a button and which a screen reader hears as "Downloaded".

Tapping the row anywhere else SHALL still open the video. The row's text SHALL read as one node, and the status control SHALL be a focus target of its own. When the download states can't be read, the rows SHALL show no status control, and the inbox SHALL work as before.

#### Scenario: Downloading from the inbox
- **WHEN** the user taps a row's download button
- **THEN** the video doesn't open, and the row says "Waiting to download" or "Downloading", then shows the check mark once the download is done

#### Scenario: Pausing from the inbox
- **WHEN** the user taps the progress ring of a row that downloads
- **THEN** the row says "Paused" with its percentage and shows the download button again

#### Scenario: A screen reader
- **WHEN** a screen reader moves through a downloaded row
- **THEN** it reads the row's title, length and time ago as one item, then "Downloaded" as the next

#### Scenario: A large font
- **WHEN** the font size is at its largest
- **THEN** the status words wrap, and the button stays at the end of the meta line, at least 48dp square to touch

#### Scenario: Waiting for space
- **WHEN** the app's own downloads wait for space
- **THEN** each of the app's waiting downloads shows the `pause_circle` glyph and "Waiting for space" at the end of its meta line, with the download button, and a waiting download that the user asked for still says "Waiting to download", with no button


#### Scenario: A video the night missed
- **WHEN** a download that the app queued by itself still waits in the morning, and the user taps its row's download button
- **THEN** the video doesn't open, the button goes, and the video downloads on any connection, after any download that the user asked for earlier, and the row then shows the check mark

#### Scenario: A screen reader on a missed video
- **WHEN** a screen reader moves through the row of a download that the app queued by itself and that waits
- **THEN** it reads the row's title, length, time ago and "Waiting to download" as one item, then "Download now" as the next, a button

#### Scenario: The user's own waiting download
- **WHEN** a download that the user asked for waits for its turn
- **THEN** its row says "Waiting to download" with no button
