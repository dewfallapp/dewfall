## ADDED Requirements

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

## MODIFIED Requirements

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
