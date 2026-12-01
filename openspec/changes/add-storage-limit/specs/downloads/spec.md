# Spec Delta

## MODIFIED Requirements

### Requirement: The Downloads screen shows the space downloads take
The Downloads screen SHALL show a card at its top, under the top app bar and above the list of downloads, that says "Offline storage" and the space that downloads take on the phone against the storage limit, such as "3.6 GB / 10 GB", in kB, MB or GB, with 1,000 bytes to a kilobyte, and with the numbers in the phone's own number format, and under them a bar filled to the part of the limit in use. Above the limit the bar SHALL be full. Until the limit is read, the card SHALL show the space alone, with no bar. When the space can't be read, the card SHALL show its heading with no amount and no bar. A screen reader SHALL read the card as one item, with its heading, the space and the limit. The inbox SHALL NOT show the space.

#### Scenario: Opening the Downloads screen
- **WHEN** the user opens the Downloads screen with 3.6 GB of downloads on the phone and a limit of 10 GB
- **THEN** the first thing under the top app bar is a card that says "Offline storage" and "3.6 GB / 10 GB", with a bar filled to about a third

#### Scenario: Above the limit
- **WHEN** the downloads on the phone take 11.2 GB and the limit is 10 GB
- **THEN** the card says "11.2 GB / 10 GB" and its bar is full

#### Scenario: The limit changes
- **WHEN** the Downloads screen shows "3.6 GB / 10 GB" and the user chooses 20 GB in Settings, then comes back
- **THEN** the card says "3.6 GB / 20 GB", with a bar filled to about a fifth

#### Scenario: The space can't be read
- **WHEN** the limit is 10 GB and the phone can't read the space downloads take
- **THEN** the card shows "Offline storage" with no amount and no bar

#### Scenario: With a screen reader
- **WHEN** TalkBack moves to the card
- **THEN** it reads "Offline storage", the space and the limit as one item

## ADDED Requirements

### Requirement: The Downloads screen says when the limit is reached
When the space that downloads take is at or above the storage limit, the storage card SHALL add, under its bar, "New videos won't download overnight until there's room." and a "Raise limit" text button, which opens the Settings screen. Below the limit it SHALL show neither. The words SHALL be read with the card, and the button SHALL be a control of its own.

#### Scenario: At the limit
- **WHEN** downloads take 10.2 GB and the limit is 10 GB, and the user opens the Downloads screen
- **THEN** the card says "10.2 GB / 10 GB", its bar is full, and under it "New videos won't download overnight until there's room." and "Raise limit"

#### Scenario: Raising the limit
- **WHEN** the card says the limit is reached and the user taps "Raise limit", then chooses "20 GB"
- **THEN** Settings shows with "Settings" selected in the navigation bar, and when the user then taps "Downloads" in the navigation bar, the card says "10.2 GB / 20 GB" with no message

#### Scenario: Below the limit
- **WHEN** downloads take 3.6 GB and the limit is 10 GB
- **THEN** the card shows no message and no "Raise limit"

### Requirement: The storage limit stops the app's own downloads
A download that the app starts by itself SHALL NOT start a file, or a part of a file, that could take the space that downloads take, as the Downloads screen's card counts it, past the storage limit, counting what the download still needs of its files and its thumbnail. It SHALL keep the bytes it has and wait for space, until the app's next overnight run tries it again. The limit SHALL never delete a download to make room.

#### Scenario: The app's own download doesn't fit
- **WHEN** the limit is 10 GB, downloads take 9.5 GB, and a download that the app started by itself needs 800 MB more
- **THEN** it writes nothing more, keeps its bytes, and waits for space

#### Scenario: Waiting until the next night
- **WHEN** a download that the app started by itself waits for space during an overnight run
- **THEN** that run downloads none of the app's own downloads after it, and the next overnight run tries it again, from the bytes it has

#### Scenario: The app's own download fits
- **WHEN** the limit is 10 GB, downloads take 9.0 GB, and a download that the app started by itself needs 800 MB more
- **THEN** it downloads

#### Scenario: Lowering the limit
- **WHEN** downloads take 8 GB and the user chooses a limit of 5 GB
- **THEN** every download stays on the phone, the app's own downloads wait for space, and one of them that is writing a file just then stops before its next part of about 10 MB and keeps what it wrote

#### Scenario: The limit can't be read
- **WHEN** the user chose 5 GB, and the phone can't read the settings while a download that the app started by itself would start a file
- **THEN** it writes nothing more and waits for space, even though Settings shows the default of 10 GB, and once the settings can be read again, the user's 5 GB applies

#### Scenario: Its thumbnail counts too
- **WHEN** the limit is 10 GB, downloads take 9.6 GB, and a download that the app started by itself needs 399.5 MB more, which with its thumbnail could take up to 400.5 MB
- **THEN** it writes nothing more and waits for space

#### Scenario: Between two files of a download
- **WHEN** a download that the app started by itself has written its video file, and the user lowered the limit meanwhile, so its audio file would now take the space past the limit
- **THEN** it doesn't start the audio file, and keeps its video file

#### Scenario: A file whose size YouTube doesn't give
- **WHEN** a download that the app started by itself has a file whose size YouTube didn't give, and the space left under the limit is 25 MB
- **THEN** it writes that file in parts of at most about 10 MB while the next part still fits, keeps what it wrote, and waits for space before a part that could take the space past the limit

### Requirement: A tapped download ignores the limit but counts toward it
A download that the user taps SHALL run whatever the storage limit, even when it takes the space past the limit, because the user asked for it then and there. Its bytes SHALL count in the space, so the app's own downloads wait for space sooner.

#### Scenario: The user's own download past the limit
- **WHEN** the limit is 10 GB, downloads take 9.8 GB, and the user taps "Download" on a video of 800 MB
- **THEN** the video downloads, and the card then says "10.6 GB / 10 GB"

#### Scenario: The app's own download after it
- **WHEN** the user's own download took the space to 10.6 GB of a 10 GB limit, and a download that the app started by itself comes next
- **THEN** it writes nothing and waits for space
