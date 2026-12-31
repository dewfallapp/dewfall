# inbox Specification

## Purpose
The inbox is Dewfall's home screen: a calm list of the new videos from the channels the user subscribes to, which the user can finish. It shows only what the user chose, with no suggestions and no Shorts.

## Requirements

### Requirement: The app opens on the inbox
The app SHALL open on the inbox once onboarding has ended, as the onboarding spec says. Its top bar SHALL show "Dewfall", "Inbox" under it, or "Checking for new videos" while a check runs, and a search button, which a screen reader SHALL hear as "Search". The inbox SHALL have no back arrow, because no screen sits under it, and the back gesture on it SHALL leave the app as Android does.

#### Scenario: Opening the app
- **WHEN** the user opens the app after onboarding has ended
- **THEN** the inbox shows "Dewfall", "Inbox", or "Checking for new videos" while the app's own check runs, and the search button

#### Scenario: Opening the app before onboarding has ended
- **WHEN** the user opens the app while onboarding hasn't ended
- **THEN** onboarding shows instead of the inbox

#### Scenario: Choosing a search
- **WHEN** the user taps the search button
- **THEN** the "Choosing a search" sheet opens over the inbox, as the transcript-search spec's "The search button offers both searches" says

#### Scenario: Opening Search YouTube
- **WHEN** the user taps the search button, then "Search YouTube" in the sheet
- **THEN** Search YouTube opens over the inbox

### Requirement: The inbox shows only unwatched videos of subscribed channels
The inbox SHALL show only saved videos whose channel the user subscribes to, that can be watched from start to end, so no Short, live stream on air or premiere that hasn't started, and that aren't marked watched. Among those, it SHALL show the ones that are new, as the next two requirements say, and the ones the user started, as "A video started since subscribing stays" says.

#### Scenario: Live streams, premieres and Shorts
- **WHEN** a subscribed channel's saved uploads hold a live stream on air, a premiere that hasn't started and a video, all published after subscribing
- **THEN** the inbox shows only the video, and shows the stream or the premiere once a later save holds it as a video that can be watched from start to end

#### Scenario: Marked watched
- **WHEN** the inbox shows a video and the user marks it watched
- **THEN** the video leaves the inbox, and no older video of the channel takes its place

#### Scenario: Unsubscribing
- **WHEN** the user unsubscribes from a channel whose videos are in the inbox
- **THEN** its videos leave the inbox, and come back with the same rules if the user subscribes again

#### Scenario: A channel never subscribed to
- **WHEN** Dewfall keeps videos of a channel the user doesn't subscribe to
- **THEN** none of them is in the inbox

### Requirement: A video started since subscribing stays
The inbox SHALL also show every unwatched video of a subscribed channel that the user started, resumed or marked unwatched since subscribing, which has a saved position past its start, even when it no longer counts as new, until it is marked watched. A video the user started only before subscribing, such as from Search YouTube, SHALL be in the inbox only if it is new.

#### Scenario: Partly watched
- **WHEN** the user watched half of a video in the inbox and left it
- **THEN** the video is still in the inbox

#### Scenario: An old video started after subscribing
- **WHEN** after subscribing, the user opens an old video from the channel's page, watches a few minutes and leaves it
- **THEN** the video is in the inbox until it is marked watched

#### Scenario: Marked unwatched after subscribing
- **WHEN** after subscribing, the user marks unwatched an old video of the channel that they had half watched before
- **THEN** the video is in the inbox

#### Scenario: Started before subscribing
- **WHEN** the user half watched 5 videos of a channel from Search YouTube, then subscribed to it, and none of them is among its 2 latest
- **THEN** none of the 5 is in the inbox

#### Scenario: A started video that is no longer new
- **WHEN** after subscribing, the user watched half of one of the channel's 2 latest videos from before subscribing, and a later save brings 2 newer videos
- **THEN** the started video stays in the inbox with the 2 new ones, and the other older video leaves

### Requirement: A channel's 2 latest videos are new
A video SHALL count as new when it is one of its channel's 2 latest saved videos that can be watched from start to end, watched or not, in the order the subscriptions spec's "Saved videos keep YouTube's order" gives. So a new subscription starts with up to 2 videos, and a newer video pushes the older of them out.

#### Scenario: A new subscription
- **WHEN** the user subscribes to a channel, and its saved uploads hold 30 videos published before that
- **THEN** the inbox shows the channel's 2 latest videos, and none of the other 28

#### Scenario: An older video gives way
- **WHEN** the inbox shows a channel's 2 latest videos from before the user subscribed, and a later save holds 2 videos published after subscribing
- **THEN** the inbox shows the 2 new videos, and the older 2 no longer show, unless the user started one of them

### Requirement: A video that came out after subscribing is new
A video SHALL count as new when its publish time is at or after the time the user subscribed to its channel, or when a save of the channel's uploads first saved it later than the first video such a save saved for that channel since the user subscribed. So the videos of the first save since subscribing that brings any new to Dewfall are new only by the publish time or as the 2 latest, and a video that a later save of uploads brings for the first time is new whatever its publish time.

#### Scenario: A video that came out later
- **WHEN** the user subscribed to a channel last week, and a later save holds a video published yesterday
- **THEN** the inbox shows that video along with the channel's earlier ones that it shows

#### Scenario: A video kept another way
- **WHEN** after subscribing, Dewfall keeps an older video of the channel another way than a save of its uploads, after the first such save
- **THEN** only a save of uploads counts for the first-save test, so the video is in the inbox only if it is new by its publish time or as one of the 2 latest

#### Scenario: Subscribing again
- **WHEN** the user subscribes to a channel again, the first save after that brings no video Dewfall didn't already keep, and the next save brings 3 videos published before subscribing again
- **THEN** the inbox shows the channel's 2 latest videos, not the third of those 3

#### Scenario: An estimated time from before subscribing
- **WHEN** a video came out after the user subscribed, YouTube gave only an estimate such as "2 days ago", the estimate falls before the time of subscribing, and a save after the one that first brought the channel's videos since subscribing first saved it
- **THEN** the inbox shows it

### Requirement: The inbox updates on its own
The inbox SHALL show the change at once when a save of uploads, a subscription, an unsubscription or a watched mark changes what it holds, with no action from the user.

#### Scenario: A change while the inbox shows
- **WHEN** the inbox shows, and a video it shows gets marked watched, or a save brings a new video of a subscribed channel
- **THEN** the inbox drops the watched video, or shows the new one, without the user doing anything

### Requirement: Videos are grouped by channel
The inbox SHALL show one card for each channel that has videos in it. A card SHALL show the channel's emblem with its initial or its picture, its name, and "1 video" or the number of its videos, such as "3 videos", then its videos newest first, in the order the subscriptions spec's "Saved videos keep YouTube's order" gives. Each video row SHALL show what the channel page's rows show: a thumbnail box or its image, with the length, the title, and how long ago the video was published. A finished download's row SHALL show its saved thumbnail as its image, as the list-images spec's "A downloaded video's row shows its saved thumbnail" says.

#### Scenario: A card
- **WHEN** a channel has new videos published 2 hours and 3 days ago
- **THEN** its card says "2 videos" and lists both, the newer first, without the channel's name on the rows

### Requirement: The newest card comes first
The card with the newest video SHALL come first, and the others SHALL follow in the order of their newest videos. Below the last card, the inbox SHALL say "That's everything for now."

#### Scenario: Two channels
- **WHEN** channel A has a new video published 2 hours ago, and channel B has one published yesterday
- **THEN** A's card comes first, then B's card, which says "1 video"

#### Scenario: The end of the list
- **WHEN** the inbox shows videos and the user scrolls to the end
- **THEN** "That's everything for now." shows below the last card

### Requirement: The inbox's taps open the video or the channel
Tapping a video row SHALL open that video's video screen, with the inbox underneath, so going back shows the inbox as it was. Tapping a card's channel row SHALL open that channel's page. Tapping a second time while a screen opens SHALL NOT open it twice.

#### Scenario: Opening a video
- **WHEN** the user taps a video in the inbox
- **THEN** its video screen opens, and one back gesture returns to the inbox at the same scroll position

#### Scenario: Opening a channel
- **WHEN** the user taps the channel row of a card
- **THEN** that channel's page opens

### Requirement: The inbox says when it is empty
When the user subscribes to no channel, the inbox SHALL say "No channels yet", then "Find channels with Search YouTube. Their new videos download overnight and wait for you here.", with a "Search YouTube" button that opens Search YouTube. When the user subscribes to at least one channel and no video is in the inbox, it SHALL say "You're all caught up", then "Nothing new from your channel." for one channel, or the number of channels, such as "Nothing new from your 4 channels." Neither state SHALL suggest videos or channels.

#### Scenario: No channels yet
- **WHEN** the user subscribes to no channel
- **THEN** the inbox says "No channels yet" and "Find channels with Search YouTube. Their new videos download overnight and wait for you here.", and offers "Search YouTube", and tapping it opens Search YouTube

#### Scenario: All caught up
- **WHEN** the user subscribes to 4 channels and has marked every video in the inbox watched
- **THEN** the inbox says "You're all caught up" and "Nothing new from your 4 channels."

#### Scenario: Subscribed, nothing saved yet
- **WHEN** the user subscribes to channels whose uploads were never saved, such as after an import
- **THEN** the inbox says "You're all caught up" with the number of channels

### Requirement: The inbox says when it can't be read
When the app can't read what it keeps on the phone for the inbox, the inbox SHALL show the error glyph, "Your inbox can't be shown" and "Dewfall couldn't read what it keeps on this phone. Restarting the app may help.", and SHALL NOT crash. Its search button SHALL still work. When the inbox shows again after its reads stopped, it SHALL read again.

#### Scenario: A database that can't be read
- **WHEN** the user opens the app and the inbox's read fails
- **THEN** the inbox says "Your inbox can't be shown", the app stays open, and the search button opens the "Choosing a search" sheet

### Requirement: The inbox fits any window
On a phone the inbox SHALL stay in portrait. In any window wider than a phone in portrait, such as a tablet, an unfolded foldable, landscape on a large screen or split screen, it SHALL keep its content in one column of readable width, centered, and its background SHALL fill the window. No text or control SHALL sit under the navigation bar.

#### Scenario: A tablet
- **WHEN** the inbox shows on a tablet in landscape
- **THEN** the cards sit in one centered column of readable width, and the background fills the window

#### Scenario: The navigation bar
- **WHEN** the user scrolls the inbox to the end
- **THEN** "That's everything for now." sits fully above the navigation bar

### Requirement: The inbox draws edge to edge and reads at any size
The inbox's background SHALL draw under the system bars, and no text or control SHALL sit under the system bars, the display cutout or the mini player. Text SHALL wrap at large font sizes and never be cut off. The inbox SHALL work in light, dark and dynamic color.

#### Scenario: A large font
- **WHEN** the font size is at its largest
- **THEN** every title, channel name and message wraps, and none is cut off

#### Scenario: The mini player
- **WHEN** a video plays in the mini player and the user scrolls the inbox to the end
- **THEN** "That's everything for now." sits fully above the mini player

### Requirement: The inbox keeps its state
A configuration change, such as a theme change, a fold or a resized window, SHALL keep the inbox's scroll position. After the system ends the app's process in the background, the inbox SHALL come back with what the phone keeps, and its scroll position. The inbox SHALL keep no copy of the videos or channels outside the screen beyond what the subscriptions spec's "What Dewfall keeps stays on the phone" covers.

#### Scenario: A theme change
- **WHEN** the user scrolled down the inbox and the theme changes
- **THEN** the inbox shows the same videos at the same scroll position

#### Scenario: Process death
- **WHEN** the system ends the app's process in the background while the inbox shows, and the user comes back
- **THEN** the inbox shows the same videos, and the state Android saved holds no video title or channel name, and no video ID, channel ID or search text beyond those of open video screens, open channel pages, open Search YouTube screens, with the start text that Search subtitles gave one, and open Search subtitles screens, and beyond the video ID, line ID, time and places of an open saved subtitles screen, in any destination, as the player, subscriptions, youtube-search and transcript-search specs allow

#### Scenario: Process death on a page opened from the inbox
- **WHEN** the system ends the app's process while a video screen or channel page opened from the inbox shows
- **THEN** the state Android saved holds that page's own video or channel ID, as the player spec and the subscriptions spec allow, nothing from the inbox, and from the Channels and Downloads destinations only the IDs of their open channel pages, the text of their open Search YouTube screens, with the start text that Search subtitles gave one, the text of their open Search subtitles screens, and the video ID, line ID, time and places of their open saved subtitles screens. Those destinations hold no video screen then, because the navigation bar hides on the video screen, so a video screen is only ever the last screen of the destination that shows

### Requirement: The inbox keeps videos private
The inbox SHALL never log a video's ID or title, or a channel's ID or name, and SHALL send nothing to any server, apart from the requests for the images it shows, as the list-images spec says, the requests of a check for new videos that the user started or that the app runs by itself, as the background-sync spec says, and the requests of a download that the user started. A check's requests SHALL go only to YouTube, through the YouTube layer, and to YouTube's image hosts for the subscribed channels' pictures, as the subscriptions spec's "A check keeps each subscribed channel's picture" says. A download's requests SHALL go only to YouTube, through the YouTube layer, and to i.ytimg.com, YouTube's image host for thumbnails, for the download's one thumbnail request, as the downloads spec's "Downloads stay private" says, which also allows the requests that save a finished download's subtitles. Showing the inbox SHALL send no request to YouTube, apart from the requests for its images, as the list-images spec says, and from going on with a download the user started that Android couldn't schedule while the app didn't show, as the downloads spec says, and from the app's own check when it is due.

#### Scenario: Opening the inbox offline
- **WHEN** the phone has no connection and the user opens the app
- **THEN** the inbox shows the new videos as the phone keeps them, and no request leaves the phone

#### Scenario: Checking for new videos
- **WHEN** the user taps "Check for new videos"
- **THEN** the check's requests go to YouTube, for the subscribed channels' uploads, and, for the channel pictures that the subscriptions spec's "A check keeps each subscribed channel's picture" asks for, to yt3.ggpht.com or yt3.googleusercontent.com, YouTube's image hosts for channel pictures, no request leaves the phone for anywhere but YouTube, and the app's log holds no channel or video ID, name or title

#### Scenario: Downloading a video
- **WHEN** the user taps a row's download button
- **THEN** the only requests that leave the phone go to YouTube, for that video's stream links and files, and, once it finishes, for its page and subtitle track, to save its subtitles, and to i.ytimg.com, for its thumbnail, and the app's log holds no video ID or title

### Requirement: A navigation bar switches between the app's destinations
The app SHALL show a navigation bar at the bottom with four destinations, "Inbox", "Channels", "Downloads" and "Settings", in that order, each with its icon and label, and no count badges. The destination that shows SHALL be marked as selected, by a filled icon and an indicator behind it, and a screen reader SHALL hear it as selected. Tapping another destination SHALL show it.

#### Scenario: Opening Channels
- **WHEN** the inbox shows and the user taps "Channels" in the navigation bar
- **THEN** the Channels screen shows, and "Channels" is selected

#### Scenario: Opening Downloads
- **WHEN** the Channels screen shows and the user taps "Downloads" in the navigation bar
- **THEN** the Downloads screen shows, and "Downloads" is selected

#### Scenario: Opening Settings
- **WHEN** the Downloads screen shows and the user taps "Settings" in the navigation bar
- **THEN** the Settings screen shows, and "Settings" is selected

#### Scenario: Opening the app
- **WHEN** the user opens the app after onboarding has ended
- **THEN** the inbox shows, and "Inbox" is selected

### Requirement: The navigation bar shows only where it leads
The navigation bar SHALL show on the inbox, the Channels screen, the Downloads screen, the Settings screen and a channel page. It SHALL hide on Search YouTube, Search subtitles, the saved subtitles screen, the video screen and the battery step opened from Settings. While a channel page shows, the destination it was opened from SHALL be selected.

#### Scenario: A channel page from the Channels screen
- **WHEN** the user opens a channel from the Channels screen
- **THEN** the navigation bar shows under the channel page, with "Channels" selected

#### Scenario: A channel page from the Downloads screen
- **WHEN** the user opens a video from the Downloads screen, then its channel
- **THEN** the navigation bar shows under the channel page, with "Downloads" selected

#### Scenario: Search YouTube
- **WHEN** the user opens Search YouTube from the inbox
- **THEN** no navigation bar shows

#### Scenario: Search subtitles
- **WHEN** the user opens Search subtitles from the inbox
- **THEN** no navigation bar shows

#### Scenario: Settings
- **WHEN** the user taps "Settings"
- **THEN** the navigation bar shows under the Settings screen, with "Settings" selected

#### Scenario: The battery step from Settings
- **WHEN** the user taps "Battery setting" in Settings
- **THEN** no navigation bar shows

#### Scenario: Saved subtitles
- **WHEN** the phone is offline and the user taps a moment of a video that isn't on the phone, in Search subtitles
- **THEN** the saved subtitles show, and no navigation bar shows

### Requirement: Each destination keeps its own history
Each destination SHALL keep the screens opened from it and their state, such as a channel page opened from the Channels screen, while another destination shows, and across configuration changes and process death. Showing a destination again SHALL show its last screen as it was.

#### Scenario: Switching and coming back
- **WHEN** the user opens a channel from the Channels screen, taps "Inbox", then taps "Channels"
- **THEN** the same channel page shows, and one back gesture returns to the Channels screen

#### Scenario: Search YouTube in both destinations
- **WHEN** the user searches "bread" from the inbox and opens a video, then its channel, taps "Channels", searches "tea" there and opens a video, then its channel, taps "Inbox" and makes the back gesture
- **THEN** Search YouTube shows "bread" and its results; after one more back gesture to the inbox, tapping "Channels" and making the back gesture, Search YouTube shows "tea" and its results

#### Scenario: Three destinations
- **WHEN** the user opens a channel from the Channels screen, taps "Downloads", opens a video's channel from there, then taps "Channels"
- **THEN** the channel page opened from the Channels screen shows; tapping "Downloads" then shows the channel page opened from the Downloads screen

#### Scenario: Process death
- **WHEN** the system ends the app's process in the background while a channel page opened from the Channels screen shows, and the user comes back
- **THEN** that channel page shows with "Channels" selected, and one back gesture returns to the Channels screen

### Requirement: The user leaves the app through the inbox
The back gesture on the Channels screen, the Downloads screen or the Settings screen SHALL show the Inbox destination as it was, its last screen included, with "Inbox" selected. The back gesture on the inbox SHALL leave the app as Android does.

#### Scenario: Back from the Channels screen
- **WHEN** the Channels screen shows and the user makes the back gesture
- **THEN** the Inbox destination shows as it was, and when that is the inbox itself, a second back gesture leaves the app

#### Scenario: Back from the Downloads screen
- **WHEN** the user taps "Channels", then "Downloads", and makes the back gesture on the Downloads screen
- **THEN** the Inbox destination shows as it was, with "Inbox" selected

#### Scenario: Back from the Settings screen
- **WHEN** the user taps "Settings" and makes the back gesture on the Settings screen, with no dialog open
- **THEN** the Inbox destination shows as it was, with "Inbox" selected

### Requirement: Tapping the selected destination returns to its first screen
Tapping the destination that is already selected SHALL close the screens opened from it and show its first screen, the inbox, the Channels screen, the Downloads screen or the Settings screen. On its first screen, tapping it SHALL change nothing.

#### Scenario: Reselecting Channels
- **WHEN** a channel page opened from the Channels screen shows and the user taps "Channels"
- **THEN** the Channels screen shows

#### Scenario: Reselecting Downloads
- **WHEN** a channel page opened from the Downloads screen shows and the user taps "Downloads"
- **THEN** the Downloads screen shows

#### Scenario: Reselecting Settings
- **WHEN** the Settings screen shows and the user taps "Settings"
- **THEN** the Settings screen stays as it is

### Requirement: The mini player sits above the navigation bar
While both show, the mini player SHALL sit directly above the navigation bar, and no screen's text or control SHALL sit under either. Tapping a destination SHALL leave playback as it is.

#### Scenario: Switching while a video plays
- **WHEN** a video plays in the mini player and the user taps "Channels"
- **THEN** the video plays on in the mini player, above the navigation bar, over the Channels screen

### Requirement: The empty inbox offers the import
When the inbox says "No channels yet", it SHALL show an "Import from Google Takeout" button under "Search YouTube", which opens the Takeout import screen. The "You're all caught up" state SHALL NOT show it.

#### Scenario: Opening the import
- **WHEN** the user subscribes to no channel and taps "Import from Google Takeout" on the inbox
- **THEN** the Takeout import screen opens

#### Scenario: Subscribed to a channel
- **WHEN** the user subscribes to one channel and the inbox says "You're all caught up"
- **THEN** the inbox shows no "Import from Google Takeout" button

### Requirement: The import returns to where it opened from
The Takeout import screen SHALL have a back button that returns to where it opened from, and after an import, a Done button that does the same. The system back gesture SHALL do the same as the back button.

#### Scenario: Going back without importing
- **WHEN** the user opened the import from the inbox and taps the back button before choosing a file
- **THEN** the inbox shows again, still saying "No channels yet"

#### Scenario: After the import
- **WHEN** an import of 12 channels finished, and the user taps Done
- **THEN** the inbox shows again, and says "You're all caught up" and "Nothing new from your 12 channels."

### Requirement: The inbox has a button that checks for new videos
While the user subscribes to at least one channel and the inbox could be read, its top bar SHALL show a button before the search button, which a screen reader SHALL hear as "Check for new videos". The search button SHALL keep its place whether or not this button shows. A tap SHALL start a check for new videos, as the subscriptions spec's "A check for new videos saves every subscribed channel's uploads" says. Besides the check that the app runs by itself, as the background-sync spec says, nothing else SHALL start one: not opening the app, and not pulling the list.

#### Scenario: Checking from the inbox
- **WHEN** the user subscribes to a channel whose uploads were never saved, and taps "Check for new videos"
- **THEN** the inbox shows that channel's new videos once the check has saved them, without the user doing anything else

#### Scenario: No channels yet
- **WHEN** the user subscribes to no channel
- **THEN** the top bar has no "Check for new videos" button

#### Scenario: An inbox that can't be read
- **WHEN** the inbox says "Your inbox can't be shown"
- **THEN** the top bar has no "Check for new videos" button, and the search button still works

#### Scenario: Opening the app sends nothing
- **WHEN** the user opens the app and doesn't tap "Check for new videos"
- **THEN** no request leaves the phone because of the opening, apart from the app's own check when it is already due, as the background-sync spec's "Opening the app doesn't start the app's own check" says, and the only other requests that may leave it are for the images that the inbox shows, as the list-images spec says, and for a download the user started that goes on, as "The inbox keeps videos private" says

#### Scenario: Tapping search as the inbox opens
- **WHEN** the user taps the search button while the inbox's read answers, or right after subscribing to a first channel
- **THEN** the "Choosing a search" sheet opens, and no check for new videos starts

### Requirement: The inbox shows a running check
While a check runs, whether the user or the app started it, the line under "Dewfall" SHALL read "Checking for new videos", the button's glyph SHALL turn slowly, and the button SHALL NOT start another check. When the phone's animations are off, the glyph SHALL stay still and the words SHALL still change. The inbox SHALL show a check that is still running whenever it shows again, such as after the user opened a video.

#### Scenario: A tap while checking
- **WHEN** a check runs and the user taps the button again
- **THEN** no second check starts, and the line still reads "Checking for new videos"

#### Scenario: Coming back during a check
- **WHEN** the user starts a check, opens a video while it runs, and goes back to the inbox
- **THEN** the inbox reads "Checking for new videos" until the check ends, then "Inbox"

#### Scenario: Animations off
- **WHEN** the phone's animations are off and a check runs
- **THEN** the glyph doesn't turn, and the line reads "Checking for new videos"

#### Scenario: The app's own check
- **WHEN** the inbox shows while the phone charges on Wi-Fi, and the app starts its own check
- **THEN** the line reads "Checking for new videos" until the check ends, then "Inbox"

### Requirement: The inbox says when a check can't reach YouTube
When the last check stopped because YouTube couldn't be reached, and the user asked for that check, the inbox SHALL show a banner above its cards with the wifi_off glyph and "Couldn't check for new videos. YouTube can't be reached. Check your connection." When it stopped because YouTube isn't loading, and the user asked for it, the banner SHALL show the error glyph and "Couldn't check for new videos because YouTube isn't loading." Both SHALL offer "Try again", which starts a check. The banner SHALL go when the next check starts. A check that only the app asked for SHALL show no check's banner. While the phone is offline, the check's banner SHALL wait, as "The offline banner comes first" says.

#### Scenario: No connection
- **WHEN** the phone has a network that doesn't reach YouTube, and the user taps "Check for new videos"
- **THEN** the inbox still shows the videos it had, with the banner "Couldn't check for new videos. YouTube can't be reached. Check your connection." and "Try again"

#### Scenario: A check while offline
- **WHEN** the phone is offline and the user taps "Check for new videos"
- **THEN** the line reads "Checking for new videos", then "Inbox" again, and the inbox shows the offline banner and no check's banner until the phone has a network again

#### Scenario: YouTube isn't loading
- **WHEN** YouTube refuses the check's requests
- **THEN** the inbox shows the banner "Couldn't check for new videos because YouTube isn't loading." and "Try again"

#### Scenario: Trying again
- **WHEN** the banner shows and the user taps "Try again"
- **THEN** the banner goes, and the line reads "Checking for new videos"

#### Scenario: All caught up
- **WHEN** the inbox says "You're all caught up" and a check can't reach YouTube
- **THEN** the banner shows above "You're all caught up"

#### Scenario: The app's own check fails
- **WHEN** the app's own check stops because the Wi-Fi's internet is down
- **THEN** the line reads "Inbox" again, with no check's banner, and the inbox shows what it showed before

### Requirement: The inbox says nothing about a channel that fails on its own
When a check skips a channel that YouTube closed or can't show, as the subscriptions spec says, and the check goes on, the inbox SHALL show no check's banner or message about it. When a check ends with no new video, the inbox SHALL say nothing more than it did before the check.

#### Scenario: One closed channel
- **WHEN** the user subscribes to 3 channels, YouTube closed one of them, and the user taps "Check for new videos"
- **THEN** the check ends with no check's banner, and the other two channels' new videos show

#### Scenario: Nothing new
- **WHEN** a check finds no new video
- **THEN** the line reads "Inbox" again and the inbox shows what it showed before

### Requirement: A check leaves no trace after the app's process ends
A check SHALL keep its state only while the app's process lives, apart from where the app's own check stopped, which the background-sync spec keeps on the phone. After the system ends the process, the inbox SHALL show no check's banner, and no running check unless the app's own check runs again, as the background-sync spec says, and SHALL keep no copy of the check's state in what Android saves for the screen.

#### Scenario: Process death during a check
- **WHEN** a check that the user started runs, and the system ends the app's process in the background
- **THEN** the user comes back to an inbox that reads "Inbox", with no check's banner, and the videos the check saved before the process ended

#### Scenario: Process death during the app's own check
- **WHEN** the app's own check runs, and the system ends the app's process
- **THEN** the inbox shows no check's banner, and reads "Checking for new videos" only while the app's own check goes on where it stopped

### Requirement: Each inbox video shows its download
Each video row in the inbox SHALL end its meta line with the design system's download status, which follows the video's download as the downloads spec describes:

- Not downloaded: an outlined icon button with the `download` glyph, which a screen reader hears as "Download". A tap starts the download.
- Waiting: the `schedule` glyph and "Waiting to download". A download that the user asked for has no button. A download that the app queued by itself has the outlined icon button with the `download` glyph, which a screen reader hears as "Download now". A tap makes it the user's download, as the background-sync spec's "A download of the app's that the user touches becomes the user's" says.
- Waiting for space: a download that the app queued by itself and that waits while the app's own downloads wait for space, as the downloads spec says: the `pause_circle` glyph and "Waiting for space", and the download button, heard as "Download now", which does the same.
- Downloading: "Downloading, 42%" and a 40dp progress ring with the `pause` glyph, which a screen reader hears as "Pause download". A tap pauses it. While the size is unknown, the words are "Downloading" and the ring turns without a percentage.
- Paused: "Paused, 42%" and the download button, heard as "Go on downloading". A tap goes on.
- Failed: the `error` glyph in the error color, "Download failed" or "Not enough space on this phone", and the download button, heard as "Try downloading again". A tap tries again.
- Downloaded: the 32dp round `check` mark, which is not a button and which a screen reader hears as "Downloaded".

Tapping the row anywhere else SHALL still open the video. The row's text SHALL read as one node, and the status control SHALL be a focus target of its own. When the download states can't be read, the rows SHALL show no status control, and the inbox SHALL work as before. While the phone is offline, some rows show other words and no control, as "An offline row says that it can't stream" says.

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

### Requirement: The inbox says when the app's own downloads wait for space
While the app's own downloads wait for space, as the downloads spec's "The app says when its own downloads wait for space" says, the inbox SHALL show a banner above its cards, or above "You're all caught up", with the `pause_circle` glyph in the neutral color and, with the count of the app's own downloads that wait:
- "Downloads paused at your 10 GB limit. 3 new videos are waiting for space." when the space that downloads take is at or above the storage limit;
- "Downloads paused near your 10 GB limit. 3 new videos are waiting for space." when it is below the limit;
- "Downloads paused because Dewfall can't check its storage right now. 3 new videos are waiting." while the space or the limit can't be read.

With one video, the sentence SHALL be "1 new video is waiting for space." or "1 new video is waiting.". The first two SHALL offer "Raise limit", a text button that opens the Settings screen, and "Manage downloads", a tonal button that opens the Downloads screen. The third SHALL offer only "Manage downloads". The banner SHALL have no close button, and SHALL go by itself when the wait ends. The inbox SHALL show one banner at a time: while the offline banner or the banner of a check that stopped early shows, the storage banner SHALL wait, and it SHALL show once that banner goes. A screen reader SHALL read the banner when it appears, and each button SHALL be a control of its own. The banner SHALL NOT show in the "No channels yet" state or when the inbox can't be read. When the app can't read whether its downloads wait for space, the inbox SHALL show no storage banner and work as before.

#### Scenario: Paused at the limit
- **WHEN** the limit is 10 GB, downloads take 10.2 GB, and 3 of the app's own downloads wait for space
- **THEN** the inbox shows, above its cards, the `pause_circle` glyph, "Downloads paused at your 10 GB limit. 3 new videos are waiting for space.", "Raise limit" and "Manage downloads"

#### Scenario: Paused below the limit
- **WHEN** the limit is 10 GB, downloads take 9.5 GB, and one of the app's own downloads waits for space because it needs 800 MB more
- **THEN** the banner says "Downloads paused near your 10 GB limit. 1 new video is waiting for space."

#### Scenario: The storage can't be checked
- **WHEN** the app's own downloads wait for space and the phone can't read the space that downloads take
- **THEN** the banner says "Downloads paused because Dewfall can't check its storage right now. 3 new videos are waiting." with only "Manage downloads"

#### Scenario: Raise limit
- **WHEN** the banner shows and the user taps "Raise limit"
- **THEN** the Settings screen shows, with "Settings" selected in the navigation bar

#### Scenario: Manage downloads
- **WHEN** the banner shows and the user taps "Manage downloads"
- **THEN** the Downloads screen shows, with "Downloads" selected in the navigation bar

#### Scenario: The wait ends
- **WHEN** the banner shows after the app's downloads met a 10 GB limit, the user chooses 20 GB in Settings, then goes back to the inbox
- **THEN** the banner is gone

#### Scenario: A check's banner first
- **WHEN** the storage banner shows and the user's check can't reach YouTube
- **THEN** the inbox shows the check's banner instead, and the storage banner again once the next check starts

### Requirement: The inbox says when the phone is offline
While the phone is offline, the inbox SHALL show a banner above its cards, or above "You're all caught up", with the `wifi_off` glyph in the neutral color and "You're offline. Downloaded videos still play." The banner SHALL have no button and no close button, and SHALL go by itself when the phone has a network again. It SHALL NOT show in the "No channels yet" state or when the inbox can't be read.

#### Scenario: Going offline
- **WHEN** the inbox shows its cards and the user turns airplane mode on, with Wi-Fi off
- **THEN** after about a second the inbox shows, above its cards, the `wifi_off` glyph and "You're offline. Downloaded videos still play.", and a screen reader reads it

#### Scenario: Coming back online
- **WHEN** the offline banner shows and the phone connects to a network
- **THEN** the banner goes, and the rows show their download status as before

#### Scenario: All caught up offline
- **WHEN** the inbox says "You're all caught up" and the phone is offline
- **THEN** the banner shows above "You're all caught up"

### Requirement: Offline means that the phone has no network
For the inbox, the phone is offline when Android reports no network that is set up for the internet, or blocks the network for the app. A network without confirmed internet access, and a connection that the app can't read, SHALL count as online. The first answer after the inbox starts to read the connection SHALL count at once, a network lost after that only once the loss has lasted 1 second, and a network that returns at once.

#### Scenario: Opening the app offline
- **WHEN** the phone is offline and the user opens the app
- **THEN** the banner shows with the cards, without waiting a second

#### Scenario: From Wi-Fi to mobile data
- **WHEN** the phone leaves Wi-Fi and mobile data takes over within a second
- **THEN** no offline banner shows

#### Scenario: A network without confirmed internet
- **WHEN** the phone is on a Wi-Fi that needs a sign-in page
- **THEN** the inbox shows no offline banner, and its rows look as they do online

### Requirement: Reading the connection stays on the phone
The inbox SHALL ask only Android whether the phone is offline. It SHALL send no request to find out, and SHALL NOT log or keep the answer.

#### Scenario: Finding out sends nothing
- **WHEN** the inbox shows and the phone goes offline and online again
- **THEN** no request leaves the phone to find out whether it is offline, and the app's log holds no line about it

### Requirement: The offline banner comes first
The inbox SHALL show one banner at a time: the offline banner first, then the banner of a check that stopped early, then the storage banner.

#### Scenario: Several banners
- **WHEN** the phone is offline, the user's last check couldn't reach YouTube, and the app's own downloads wait for space
- **THEN** only the offline banner shows; once the phone has a network, the check's banner shows; and once the next check starts, the storage banner shows

### Requirement: An offline row says that it can't stream
While the phone is offline, the row of a video with no download, or with a waiting download that the app queued by itself, for space or not, SHALL show the `cloud_off` glyph and "Can't stream right now" on its meta line, in place of its download words, and no download button. Every other row SHALL keep its words and control: a downloaded video, the user's own waiting download, and one that runs, is paused or failed.

#### Scenario: A video that isn't downloaded
- **WHEN** the phone is offline and a video in the inbox has no download
- **THEN** its row shows the `cloud_off` glyph and "Can't stream right now", with no download button

#### Scenario: A video the night missed, offline
- **WHEN** a download that the app queued by itself still waits in the morning, and the phone is offline
- **THEN** its row says "Can't stream right now" with no button, and "Waiting to download" with its "Download now" button again once the phone has a network

#### Scenario: A downloaded video offline
- **WHEN** the phone is offline and a video in the inbox is downloaded
- **THEN** its row shows its check mark, as it does online, and a tap opens the video, which plays from the phone

#### Scenario: The user's own waiting download offline
- **WHEN** the user tapped a row's download button, and the phone went offline before the download was done
- **THEN** the row says "Waiting to download" once the download stopped, with no button, and the download goes on by itself once the phone is connected

#### Scenario: Paused and failed downloads offline
- **WHEN** the phone is offline, and one video's download is paused at 42 percent and another's failed
- **THEN** their rows say "Paused, 42%" and "Download failed", with their buttons

#### Scenario: Download states that can't be read
- **WHEN** the phone is offline and the app can't read the download states
- **THEN** the rows show no status, as they do online

### Requirement: The offline inbox still opens videos and stays quiet
Tapping a row that says "Can't stream right now" SHALL open the video's screen, as any row does. A screen reader SHALL read the offline banner when it appears, and nothing about the connection when it returns. It SHALL read a row's words with its title, length and time ago as one item, and SHALL NOT announce the rows' change by itself.

#### Scenario: Tapping a row that can't stream
- **WHEN** the user taps a row that says "Can't stream right now"
- **THEN** the video's screen opens, and one back gesture returns to the inbox

#### Scenario: A screen reader while the phone goes offline
- **WHEN** a screen reader is on and the phone goes offline while the inbox shows
- **THEN** it reads the banner once and nothing from the rows, and a row that the user reaches reads its title, length, time ago and "Can't stream right now" as one item

### Requirement: A check while offline has the banner read again
When a check that the user started while the offline banner showed ends, and the phone has been offline since, a screen reader SHALL read the offline banner again, after each such check, unless the user has scrolled the banner off the screen. Nothing SHALL change on the screen. A check that only the app started SHALL stay silent, and a check during which the phone goes offline SHALL NOT have the banner read a second time.

#### Scenario: Checking while offline with a screen reader
- **WHEN** a screen reader is on, the offline banner shows, and the user taps "Check for new videos"
- **THEN** once the check has ended, the screen reader reads "You're offline. Downloaded videos still play." again, and it does so again after a second check

#### Scenario: Going offline during a check
- **WHEN** a screen reader is on and the phone goes offline while a check that the user started runs
- **THEN** the screen reader reads the offline banner once, when it appears

#### Scenario: The app's own check while offline
- **WHEN** a screen reader is on, the offline banner shows, and a check that only the app started ends
- **THEN** the screen reader reads nothing about it
