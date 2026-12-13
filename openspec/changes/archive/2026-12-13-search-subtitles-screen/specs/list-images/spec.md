## MODIFIED Requirements

### Requirement: Video rows show the thumbnail
The video rows of Search YouTube, the inbox, the channel page and the Downloads screen, and the cards of Search subtitles' results, SHALL show the video's thumbnail in the thumbnail box, filling it and cut to its 16:9 shape and rounded corners. The length tag, "Live" or "Upcoming" SHALL stay in the box's lower right corner, over the image. The image SHALL be hidden from screen readers, which read the row's text as before.

#### Scenario: A search result with a thumbnail
- **WHEN** a search returns a video with thumbnails, and the image loads
- **THEN** its row shows the image in the box, with the video's length over its lower right corner

#### Scenario: A screen reader on a video row
- **WHEN** a screen reader reads a video row that shows a thumbnail
- **THEN** it reads the title, the length and the rest of the row's text, and nothing for the image

#### Scenario: A row of the Downloads screen
- **WHEN** the Downloads screen lists a download whose saved summary has thumbnails, and the image loads
- **THEN** its row shows the image in the box, with the video's length over its lower right corner

#### Scenario: A card of Search subtitles
- **WHEN** a subtitle search matches a watched video that isn't downloaded, the phone has a connection, and the image loads
- **THEN** its card shows the image in the box, with the video's length over its lower right corner

### Requirement: A downloaded video's row shows its saved thumbnail
The inbox's video rows, the Downloads screen's rows and the cards of Search subtitles' results SHALL show a finished download's saved thumbnail, with or without a connection, in place of loading the thumbnail's links. When the saved thumbnail is missing or can't be read, the row SHALL load the links as any other row does, and keep its placeholder while they can't load. Rows of unfinished downloads SHALL load the links.

#### Scenario: Offline after the cache was cleared
- **WHEN** the phone has no connection, the image cache holds none of the inbox's images, and the inbox lists a video whose download finished and kept its thumbnail
- **THEN** that video's row shows its thumbnail, and the rows of videos that aren't downloaded show the plain box

#### Scenario: The Downloads screen offline
- **WHEN** the user opens the Downloads screen without a connection
- **THEN** every finished download that kept its thumbnail shows it in its row

#### Scenario: No saved thumbnail
- **WHEN** a finished download kept no thumbnail, and the phone has a connection
- **THEN** its row loads the thumbnail from its links, as before

#### Scenario: Search subtitles offline
- **WHEN** the phone has no connection, the image cache holds none of the cards' images, and a subtitle search matches a finished download that kept its thumbnail and a video that was only streamed
- **THEN** the download's card shows its saved thumbnail, and the streamed video's card shows the plain box
