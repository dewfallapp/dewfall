# Privacy

Dewfall collects no data about you.

- There are no accounts. You never sign in.
- There are no analytics, no ads and no tracking.
- Everything the app stores stays on your device, unless you export it to a file, as below. This includes your channels, watch history, the videos you keep, downloaded videos, saved subtitles and your settings, such as whether you finished the setup the app shows on its first launch and the storage limit you chose.
- Android's backups to Google Drive and transfers to a new phone leave all of it out.
- A video you download is kept in the app's own storage, where no other app can read it, with its title, channel, length, publish time and thumbnail links in the app's database, and one copy of its thumbnail image in its folder, so its row shows the image without a connection. Its folder's name is random, not the video's ID. Removing the download deletes the image with the video.
- For each channel you subscribe to, the app keeps one copy of the channel's picture in its own storage, so the channel's card shows it without a connection. The file's name is random, not the channel's ID. Unsubscribing deletes it.
- Dewfall also keeps a list of the videos that ever had a download in it, whether you started it or Dewfall did, so it never downloads one of them again by itself. The list stays on your phone. Removing or cancelling a download and unsubscribing from a channel leave it as it is. Only clearing Dewfall's data in Android's settings empties it. Your data export carries it, as the next point says.
- If you export your data on the Settings screen, it goes to one file in the place you pick in Android's file picker, which may be a folder on your phone or a cloud drive app you chose. The app sends it nowhere else. The file holds your channels, with when you subscribed, which videos you watched or started, with how far and when, the videos you keep, the list of videos that had a download, except those whose download is on your phone, waiting or running, and your settings. So a phone that imports the file may still download those by itself. It holds no downloaded video, thumbnail, channel picture or video title. The file is plain text and isn't encrypted, so anyone who has it can read your channels and history. Keep it somewhere only you can open.
- If you import your data, the app reads the file you pick once, on your device, only when you pick it, and adds what it holds to what the phone has. It keeps no copy of the file and sends it nowhere.
- During the setup the app shows on its first launch, it asks Android whether it limits Dewfall's battery use, only to show whether overnight downloads can run. It keeps nothing of the answer and sends it nowhere.
- If you import your channels from a Google Takeout file, the app reads the file you pick once, on your device, and keeps only the channels' IDs and names. It keeps no copy of the file and sends it nowhere.

## The media notification

While a video plays or is paused, until its notification goes away, Android shows the video's title and channel name in the media notification and on the lock screen, even when you hide sensitive notification content. Android also shares them with Bluetooth devices you connect, such as a car or a watch, and with apps that may read your notifications or control media, such as apps you gave notification access and some of the phone's own apps. The video's ID and links stay in the app.

## The download notification

While a video downloads, Android shows a notification that says "Downloading a video" with its progress. It never names the video. On Android 13 and later, Dewfall doesn't ask for permission to show notifications, so until you allow them in the system settings, Android shows the download only in its list of active apps. On Android 14 and later, a download that goes on by itself after the app's process ended may run where Android shows it nowhere, neither in the notifications nor in the list of active apps, until you open the app or, if you allow notifications by then, until the download's next run. Like any download you started, it may use any connection, mobile data included.

While the downloads that Dewfall starts by itself run, as your phone charges, Dewfall shows one silent notification that says "Downloading new videos", with which video of how many is downloading and how far it is, such as "Video 3 of 6, 45%". It never names a video or a channel. Tapping it opens the Downloads screen, and you can swipe it away, after which it stays away until the next night's downloads, or the next try. Android's list of active apps doesn't list these downloads. Dewfall doesn't ask for permission to show notifications, so Android shows the notification only if you allow them.

By default, Android may show the whole notification on the lock screen, the numbers included, so anyone who sees your locked phone may read them. If you hide sensitive notification content on the lock screen, the lock screen shows only "Downloading new videos". Android also has a setting that hides silent notifications from the lock screen, which can hide this one there entirely. Apps that may read your notifications, such as apps you gave notification access and some of the phone's own apps, can always read it, and the companion apps of watches and cars may show it on those devices. Dewfall keeps the numbers only in memory while the downloads run, and sends them nowhere.

## The "Downloads paused" notification

When the downloads that Dewfall starts by itself stop because they reached your storage limit, or the next video doesn't fit under it, Dewfall shows one silent notification that says "Downloads paused", with your storage limit and the number of new videos that wait, such as "Storage is full at your 10 GB limit. 3 new videos are waiting for space." It never names a video or a channel. Dewfall doesn't ask for permission to show notifications, so Android shows it only if you allow them.

By default, Android may show the whole notification on the lock screen, the limit and the number included, so anyone who sees your locked phone may read them. If you hide sensitive notification content on the lock screen, the lock screen shows only "Downloads paused". Android also has a setting that hides silent notifications from the lock screen, which can hide this one there entirely. Apps that may read your notifications, such as apps you gave notification access and some of the phone's own apps, can always read it, and the companion apps of watches and cars may show it on those devices. Dewfall keeps on your phone only that the downloads wait for space, whether it showed the notification, and how much the downloads that reached the limit had downloaded then. It sends none of it anywhere.

## Network connections

Dewfall connects directly to YouTube to search, fetch channel and video details, download videos, stream them, and fetch subtitles. While your phone charges on an unmetered network, such as home Wi-Fi or a mobile plan that your carrier marks unmetered, Dewfall also checks your channels for new videos by itself, at most once every 12 hours, even when the app isn't open. After that check, on the same conditions, it also downloads by itself the videos your inbox shows that never had a download in Dewfall, with the same requests as a download you start, including each one's thumbnail from i.ytimg.com. These requests go from your phone to YouTube with no Dewfall server in between. YouTube can see them, as it can for any app or browser that loads YouTube videos.

To show video thumbnails and channel pictures, Dewfall also loads images straight from YouTube's image servers, i.ytimg.com, yt3.ggpht.com and yt3.googleusercontent.com, and from no other server. It loads only the image links that YouTube's answers gave. These requests carry no cookies and no account. Like any request, they show YouTube your IP address and which images you load, so YouTube can see which videos and channels appear in your lists. Dewfall loads images on any connection, mobile data included. When a download finishes, Dewfall also asks i.ytimg.com once for that video's thumbnail, on the connection the download uses, even with no screen open, and keeps it with the download. When a check for new videos, yours or the app's own overnight one, reads a channel's latest uploads, Dewfall also asks yt3.ggpht.com or yt3.googleusercontent.com for that channel's picture, unless it already keeps the same picture, on the connection the check uses, and keeps it on your device.

Loaded images are kept in Dewfall's cache on your device, up to 64 MiB, so a list you open again doesn't load them again. Other apps can't read that cache, Android may clear it at any time, and backups leave it out.

## Changes to this policy

Dewfall is in early development. This policy will be finalized before the first release, and any change will appear in this file.
