# list-images Specification

## Purpose
Shows each video's thumbnail and each channel's picture where Dewfall's screens list videos and channels, loaded only from YouTube's image hosts, or, for a finished download and for a subscribed channel, from the thumbnail or picture saved on the phone, with the design's plain placeholders while an image loads or when it can't.

## Requirements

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

### Requirement: Channel rows show the avatar
The channel rows of Search YouTube, the inbox's cards, the Channels screen, the channel page's header and the video screen's channel row SHALL show the channel's picture in the round emblem, filling the circle, with the emblem's ring around it. The picture SHALL be hidden from screen readers, which read the channel's name next to it.

#### Scenario: A subscribed channel with a picture
- **WHEN** the Channels screen lists a channel whose saved details have a picture, and the image loads
- **THEN** its row shows the picture in the circle, in place of the initial

#### Scenario: The channel page's header
- **WHEN** the channel page opens for a channel whose picture YouTube gave, and the image loads
- **THEN** the header shows the picture in its large circle above the name

### Requirement: Placeholders show until an image loads
While an image loads, and when it can't load, a video row SHALL show the plain thumbnail box, and a channel SHALL show its emblem with its initial. Nothing SHALL mark a failed image. A row whose video or channel has no image link SHALL keep its placeholder and never ask for one.

#### Scenario: No connection
- **WHEN** the inbox shows saved videos while the phone has no connection, and no image of them is on the phone
- **THEN** each row shows the plain box with its length, each card shows the emblem with the initial, and the rows open videos as before

#### Scenario: A channel imported from a file
- **WHEN** a channel subscribed from a Takeout file has no saved picture yet
- **THEN** it shows its emblem with its initial, and its picture once a save of its uploads brings one

### Requirement: An image asks for the size it fills
For each image that a screen loads from its links, the app SHALL ask for the smallest size that YouTube gave that is at least as wide, in pixels, as the space the image fills on the screen. When none is that wide, it SHALL ask for the widest. Sizes whose width YouTube didn't give SHALL count only when no size has a width, and then the first of them SHALL be asked for. A download's saved thumbnail and a subscribed channel's saved picture SHALL be the exceptions: their sizes are the ones that the downloads spec's "A download keeps its thumbnail" and the subscriptions spec's "A check keeps each subscribed channel's picture" name, and a row shows them whatever space they fill.

#### Scenario: Several sizes
- **WHEN** a thumbnail comes in 120, 320 and 480 pixels wide, and the box is 189 pixels wide on the phone
- **THEN** the app asks for the 320-pixel one

#### Scenario: Larger text
- **WHEN** the user's font size makes the box 600 pixels wide, and the widest size is 480
- **THEN** the app asks for the 480-pixel one

#### Scenario: A saved thumbnail
- **WHEN** a finished download kept its thumbnail, and its row shows in the inbox
- **THEN** the row shows the saved image, scaled to fill its box, and asks for no size from the links

#### Scenario: A saved channel picture
- **WHEN** a check saved a channel's picture, its file is still on the phone and can be read, and the channel's card shows in the inbox
- **THEN** the card shows the saved picture, scaled to fill its circle, and asks for no size from the links

### Requirement: Images load only from YouTube's image hosts
Apart from a download's saved thumbnail and a subscribed channel's saved picture, the app SHALL load an image only from a link that the YouTube layer gave, only over HTTPS, and only from i.ytimg.com, yt3.ggpht.com or yt3.googleusercontent.com. It SHALL ask for British English, name no country, send no cookies, follow no redirect, and load nothing from any other host, which leaves the placeholder. Image requests SHALL go straight to those hosts, with no Dewfall server between. The saved thumbnails and the saved channel pictures are the only images that the app SHALL load from the phone, and the app saved each of them itself from such a link.

#### Scenario: A link to another host
- **WHEN** an image link points to any host other than the three, or uses plain HTTP
- **THEN** the app sends no request for it, and the row keeps its placeholder

#### Scenario: A link to something on the phone
- **WHEN** an image link is a `file://`, `content://`, `data:` or `android.resource://` link
- **THEN** the app loads nothing for it, and the row keeps its placeholder

#### Scenario: A redirect
- **WHEN** an image host answers with a redirect
- **THEN** the app doesn't follow it, and the row keeps its placeholder

#### Scenario: A file that isn't a saved thumbnail
- **WHEN** the image loader is asked for a file on the phone that is neither a download's saved thumbnail nor a saved channel picture
- **THEN** it loads nothing, and the row keeps its placeholder

### Requirement: Loaded images stay in the app's cache
The app SHALL keep loaded images in its own cache folder on the phone, up to a fixed size, dropping the least recently used first, so a list shown again doesn't load its images again. Nothing else SHALL read or send that cache.

#### Scenario: Returning to a list
- **WHEN** the user opens the inbox, closes the app, and opens the inbox again later without a connection
- **THEN** the thumbnails and channel pictures that loaded the first time show again, if the cache still holds them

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

### Requirement: A subscribed channel shows its saved picture
The inbox's cards and the Channels screen's rows SHALL show a subscribed channel's saved picture, with or without a connection, in place of loading the picture's links. When the saved picture is missing or can't be read, they SHALL load the links as any other channel row does, and keep the emblem with the initial while they can't.

#### Scenario: Offline after the cache was cleared
- **WHEN** the phone has no connection, the image cache holds no channel picture, and the inbox shows a card of a channel whose picture a check saved, and whose saved file is still on the phone and can be read
- **THEN** the card shows the channel's picture

#### Scenario: The Channels screen offline
- **WHEN** the user opens the Channels screen without a connection, and the image cache holds no channel picture
- **THEN** every channel whose picture a check saved, with its file still on the phone and readable, shows it in its row, and the others show the emblem with the initial

#### Scenario: No saved picture yet
- **WHEN** a channel subscribed from Search YouTube has picture links and no saved picture yet, and the phone has a connection
- **THEN** its card and its row ask for the picture from its links, as before, and show it once it loads
