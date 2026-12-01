## ADDED Requirements

### Requirement: A check keeps each subscribed channel's picture
When a check saves a subscribed channel's uploads, it SHALL then save one size of the channel's picture on the phone, from the channel's saved details, unless the picture already saved for the channel came from the same link. The size SHALL be the one that the inbox card's emblem asks for at twice the default font size on this phone, picked as the list-images spec's "An image asks for the size it fills" picks. A channel with no picture link SHALL get none.

#### Scenario: The first check after an import
- **WHEN** the user imports channels from a Takeout file, a check then saves their uploads, which bring their picture links on yt3.ggpht.com or yt3.googleusercontent.com, and each picture's request answers with a 200 image of at most 1 MiB
- **THEN** each of those channels has its picture saved on the phone

#### Scenario: The same picture
- **WHEN** a channel's picture was saved by an earlier check, its file is still on the phone, and a check saves its uploads with the same picture links
- **THEN** no request goes out for its picture, and the saved picture stays

#### Scenario: A new picture
- **WHEN** a channel changed its picture on YouTube, a check saves its uploads with the new links, and the new picture's request answers with a 200 image of at most 1 MiB
- **THEN** the new picture is saved, and the old one is deleted from the phone

#### Scenario: Subscribing
- **WHEN** the user subscribes to a channel from Search YouTube or its channel page
- **THEN** subscribing sends no request for its picture, and no picture is saved until a check saves the channel's uploads

#### Scenario: A channel the check skipped
- **WHEN** a check can't read the answer for a channel and skips it
- **THEN** no request goes out for that channel's picture in that check

### Requirement: A channel's picture is requested like the lists' images
A check SHALL request a channel's picture under the list-images spec's "Images load only from YouTube's image hosts" rules, only from yt3.ggpht.com or yt3.googleusercontent.com, on the check's connection, and keep only a 200 image answer of at most 1 MiB. A picture that can't be saved SHALL NOT stop, fail or delay the check beyond its request, and SHALL count toward none of its failures. A cancelled check SHALL cancel its picture request.

#### Scenario: The image host can't be reached
- **WHEN** a check saves a channel's uploads, and the request for its picture fails
- **THEN** the check goes on with the next channel, ends as it would have, and the channel's card loads its picture from the links while it can

#### Scenario: An answer that isn't kept
- **WHEN** the request for a channel's picture answers with a status other than 200, with something that isn't an image, or with more than 1 MiB
- **THEN** nothing is saved for that picture, and the check goes on

#### Scenario: A link to another host
- **WHEN** a channel's saved picture links point to a host other than yt3.ggpht.com and yt3.googleusercontent.com
- **THEN** no request goes out for its picture

#### Scenario: Unplugged during a picture request
- **WHEN** the app's own check is cancelled because the phone was unplugged while a picture's request is on its way
- **THEN** the request is cancelled, nothing is saved for that picture, and no request follows it

### Requirement: A check stops asking for pictures when the image host can't be reached
When a picture's request in a check can't reach the image host, or gets no whole answer within 30 seconds, the check SHALL send no more picture requests until it ends. It SHALL go on asking YouTube for the channels' uploads as before, and the next check SHALL ask for the pictures again.

#### Scenario: A network that blocks the image hosts
- **WHEN** a check runs on a network that lets YouTube's answers through but blocks yt3.ggpht.com and yt3.googleusercontent.com, and the user subscribes to 10 channels with no saved picture, each with a picture link on those hosts
- **THEN** the check sends one picture request, which fails, saves all 10 channels' uploads, and sends no other picture request

#### Scenario: A picture that isn't there
- **WHEN** the image host answers a channel's picture request with 404
- **THEN** the check goes on asking for the other channels' pictures

### Requirement: A saved channel picture goes with its subscription
A saved channel picture SHALL be kept in the app's own storage, which Android neither backs up nor transfers, under a name that holds no channel ID. Unsubscribing SHALL delete the channel's saved picture. When a check moves a subscription to another ID, the old ID's picture SHALL be deleted. Each check SHALL first delete every saved picture that no subscribed channel names.

#### Scenario: Unsubscribing
- **WHEN** the user unsubscribes from a channel whose picture is saved
- **THEN** the picture is deleted from the phone

#### Scenario: A moved channel
- **WHEN** a check moves a subscription to the ID that YouTube now answers for
- **THEN** the picture saved under the old ID is deleted, and the check asks for the picture of the new ID, unless an earlier picture request in that check couldn't reach the image host

#### Scenario: A file left behind
- **WHEN** the app's process ended between saving a picture and recording it
- **THEN** the next check deletes that file

## MODIFIED Requirements

### Requirement: Unsubscribing removes only the subscription
Unsubscribing SHALL remove the channel from the subscribed channels, and delete its saved picture, as "A saved channel picture goes with its subscription" says. It SHALL keep the channel's saved videos, and what the user watched of them, on the phone. Unsubscribing from a channel that isn't subscribed SHALL change nothing.

#### Scenario: Unsubscribing
- **WHEN** the user unsubscribes from a subscribed channel
- **THEN** the channel no longer counts as subscribed, and the list of subscribed channels doesn't hold it

#### Scenario: Watched videos stay
- **WHEN** the user unsubscribes from a channel whose saved videos include one they half watched and one they marked watched
- **THEN** both videos are still saved, the first keeps its position and the second stays marked watched

#### Scenario: Subscribing again later
- **WHEN** the user unsubscribes from a channel and later subscribes to it again
- **THEN** the time of subscribing is the new one

### Requirement: What Dewfall keeps stays on the phone
The subscriptions, the saved videos, the watch state and the ID and name of the channel where the app's own check stopped SHALL stay in the app's own storage. The app SHALL NOT log them, SHALL send them nowhere but YouTube, in the requests the YouTube layer makes, in the image requests to YouTube's image hosts that the list-images spec allows, and in a check's requests for the subscribed channels' pictures that "A check keeps each subscribed channel's picture" allows, all of whose links come from the YouTube layer, and SHALL NOT let Android copy them off the phone, neither in a backup to Google Drive nor in a transfer to a new Android phone or an iPhone.

#### Scenario: Backup to Google Drive
- **WHEN** the phone backs up its apps to Google Drive
- **THEN** none of Dewfall's files, its database included, is part of the backup

#### Scenario: Moving to a new phone
- **WHEN** the user moves to a new Android phone with a cable or over Wi-Fi, and the old phone offers to copy apps and their data
- **THEN** none of Dewfall's files, its database included, is copied

#### Scenario: Moving to an iPhone
- **WHEN** the user moves from an Android phone to an iPhone, and Android offers to copy apps' data
- **THEN** none of Dewfall's files is copied, because Dewfall doesn't opt in to that transfer

#### Scenario: Saving and reading
- **WHEN** a subscription, a video or a watch state is saved or read
- **THEN** nothing about it is written to the app's log, and no request leaves the phone because of the save or the read

### Requirement: The Channels screen keeps channels private
The Channels screen SHALL never log a channel's ID or name, and SHALL send nothing to any server, apart from the requests for the channel pictures it shows that aren't saved on the phone, as the list-images spec says. Showing it SHALL send no other request to YouTube.

#### Scenario: Opening the Channels screen offline
- **WHEN** the phone has no connection and the user opens the Channels screen
- **THEN** it lists the subscribed channels as the phone keeps them, and no request leaves the phone
