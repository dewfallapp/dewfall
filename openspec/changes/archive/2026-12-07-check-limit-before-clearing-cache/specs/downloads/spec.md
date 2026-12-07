# Spec Delta

## MODIFIED Requirements

### Requirement: A download that can't finish says why
A download SHALL fail, keep no partial files, and say "Download failed" when YouTube says the video can't be watched, or when the phone decodes none of its formats. It SHALL say "Download failed" and keep its partial files when YouTube can't be read for it after three tries in a row, because that may pass. It SHALL say "Not enough space on this phone" and keep its partial files when the phone's free storage can't hold the rest of the files, unless the storage limit already stops it, as "The storage limit stops the app's own downloads" says. A failed download SHALL show the download button, and a tap SHALL try again, from the kept bytes when there are any. A link that YouTube refuses because it expired SHALL be fetched again without failing the download.

#### Scenario: A private video
- **WHEN** the user downloads a video that becomes private before its download starts
- **THEN** the video says "Download failed" and the phone keeps none of its files

#### Scenario: A full phone
- **WHEN** the phone has less free space than the rest of the video's files, and the storage limit doesn't already stop the download
- **THEN** the video says "Not enough space on this phone", and a tap on the download button after space was freed goes on from the bytes it had

#### Scenario: An expired link
- **WHEN** a paused download goes on the next day, after its links expired
- **THEN** the app fetches new links and goes on from where it stopped

### Requirement: The storage limit stops the app's own downloads
A download that the app starts by itself SHALL NOT start a file, or a part of a file, that could take the space that downloads take, as the Downloads screen's card counts it, past the storage limit, counting what the download still needs of its files and its thumbnail. It SHALL keep the bytes it has and wait for space, until the app's next overnight run tries it again. The limit SHALL never delete a download to make room. The limit SHALL be checked before the phone's free storage: a download that the limit doesn't let start its next file, or the first part of a file whose size YouTube didn't give, SHALL wait for space even when the phone's free storage can't hold the rest of its files either, and the app SHALL NOT ask Android to clear cache for it.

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

#### Scenario: A full phone with the limit reached too
- **WHEN** the limit is 10 GB, downloads take 9.9 GB, the phone has 100 MB free, and a download that the app started by itself needs 800 MB more
- **THEN** it writes nothing more, keeps its bytes, waits for space, doesn't say "Not enough space on this phone", and the app doesn't ask Android to clear cache for it

#### Scenario: Less than a part left for a file whose size YouTube doesn't give
- **WHEN** a download that the app started by itself has a file whose size YouTube didn't give, and the space left under the limit is 5 MB
- **THEN** it writes nothing of that file, keeps its bytes, waits for space, and the app doesn't ask Android to clear cache for it

#### Scenario: A full phone under the limit
- **WHEN** the limit is 10 GB, downloads take 5 GB, the phone has 100 MB free, and a download that the app started by itself needs 800 MB more
- **THEN** the app asks Android to make room, and when Android can't, the download says "Not enough space on this phone" and keeps its bytes
