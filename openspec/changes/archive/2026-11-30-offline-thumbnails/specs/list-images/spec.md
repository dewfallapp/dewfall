# Spec Delta

## ADDED Requirements

### Requirement: A downloaded video's row shows its saved thumbnail
The inbox's video rows and the Downloads screen's rows SHALL show a finished download's saved thumbnail, with or without a connection, in place of loading the thumbnail's links. When the saved thumbnail is missing or can't be read, the row SHALL load the links as any other row does, and keep its placeholder while they can't load. Rows of unfinished downloads SHALL load the links.

#### Scenario: Offline after the cache was cleared
- **WHEN** the phone has no connection, the image cache holds none of the inbox's images, and the inbox lists a video whose download finished and kept its thumbnail
- **THEN** that video's row shows its thumbnail, and the rows of videos that aren't downloaded show the plain box

#### Scenario: The Downloads screen offline
- **WHEN** the user opens the Downloads screen without a connection
- **THEN** every finished download that kept its thumbnail shows it in its row

#### Scenario: No saved thumbnail
- **WHEN** a finished download kept no thumbnail, and the phone has a connection
- **THEN** its row loads the thumbnail from its links, as before

## MODIFIED Requirements

### Requirement: An image asks for the size it fills
For each image that a screen loads from its links, the app SHALL ask for the smallest size that YouTube gave that is at least as wide, in pixels, as the space the image fills on the screen. When none is that wide, it SHALL ask for the widest. Sizes whose width YouTube didn't give SHALL count only when no size has a width, and then the first of them SHALL be asked for. A download's saved thumbnail SHALL be the one exception: its size is the one the downloads spec's "A download keeps its thumbnail" names, and a row shows it whatever space it fills.

#### Scenario: Several sizes
- **WHEN** a thumbnail comes in 120, 320 and 480 pixels wide, and the box is 189 pixels wide on the phone
- **THEN** the app asks for the 320-pixel one

#### Scenario: Larger text
- **WHEN** the user's font size makes the box 600 pixels wide, and the widest size is 480
- **THEN** the app asks for the 480-pixel one

#### Scenario: A saved thumbnail
- **WHEN** a finished download kept its thumbnail, and its row shows in the inbox
- **THEN** the row shows the saved image, scaled to fill its box, and asks for no size from the links

### Requirement: Images load only from YouTube's image hosts
Apart from a download's saved thumbnail, the app SHALL load an image only from a link that the YouTube layer gave, only over HTTPS, and only from i.ytimg.com, yt3.ggpht.com or yt3.googleusercontent.com. It SHALL ask for British English, name no country, send no cookies, follow no redirect, and load nothing from any other host, which leaves the placeholder. Image requests SHALL go straight to those hosts, with no Dewfall server between. The saved thumbnail is the one image that the app SHALL load from the phone, and the app saved it itself from such a link.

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
- **WHEN** the image loader is asked for a file on the phone that isn't a download's saved thumbnail
- **THEN** it loads nothing, and the row keeps its placeholder
