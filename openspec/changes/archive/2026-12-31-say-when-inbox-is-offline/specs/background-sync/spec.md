# Spec Delta

## MODIFIED Requirements

### Requirement: The app's downloads stop when the conditions end
When the phone is unplugged or leaves the unmetered network during one of the app's downloads, it SHALL stop and keep its bytes. When Android stopped the app's work first, the app's downloads SHALL go on the next time the phone charges on an unmetered network, with no new check, other than going on with a check that failed. When the download saw its connection drop first, they SHALL go on at the app's next try, or, after the fifth try, at the app's next time, 12 hours or more later. The scenarios below give the words that the video has while the phone has a network. In the inbox, a waiting download that the app queued by itself says "Can't stream right now" instead while the phone is offline, as the inbox spec's "An offline row says that it can't stream" says.

#### Scenario: Unplugged in the morning
- **WHEN** the app's download is at 40 percent and the user unplugs the phone
- **THEN** no more of it downloads, the video says "Waiting to download", and the next time the phone charges on Wi-Fi it goes on from about 40 percent

#### Scenario: Leaving home Wi-Fi
- **WHEN** the app's download is at 40 percent and the phone, still plugged in, leaves home Wi-Fi
- **THEN** no more of it downloads, the video says "Waiting to download", and it goes on from about 40 percent the next time the phone charges on an unmetered network, or, if the download saw the connection drop before Android stopped the app's work, at the app's next try, once the phone charges on an unmetered network

#### Scenario: Android ends a long run
- **WHEN** the app has 10 videos to download, and Android ends its background run after 3 of them
- **THEN** the next run downloads the other 7 without checking every channel again

### Requirement: A download of the app's that the user touches becomes the user's
A download that the app queued SHALL say "Waiting to download" while it waits, as any waiting download does, or "Waiting for space" while the app's own downloads wait for space, as the downloads spec says, and the user SHALL be able to pause or cancel it on the Downloads screen. While it waits, its row in the inbox and its chip on the video screen SHALL offer to download it now, as the inbox and player specs say, and the user SHALL be able to stream it by opening it, as any video. While the phone is offline, its row in the inbox SHALL say "Can't stream right now" and offer nothing instead, as the inbox spec's "An offline row says that it can't stream" says. When the user taps "Download now" on a waiting one, goes on with a paused one, or tries a failed one again, it SHALL become the user's download, which goes after the user's other downloads and starts right away on any connection, charging or not, keeps the bytes it has, and ignores the storage limit, as the downloads spec says. A waiting one that becomes the user's SHALL no longer count among the app's own downloads that wait for space. A tap that comes after the app's own run started the download SHALL NOT make it the user's: the app's download MAY stop for a moment and wait, keeping its bytes, and SHALL then go on as the app's while the app's conditions hold. Streaming the video SHALL leave its download as it is.

The rows keep their own words rather than the design's "Missed last night", because the app's check, which queues its downloads, also runs during a daytime charge on an unmetered network, so "last night" isn't always true.

#### Scenario: Going on with a paused one
- **WHEN** the user paused one of the app's downloads at 20 percent, and later taps its download button on mobile data
- **THEN** it goes on from about 20 percent at once, on mobile data

#### Scenario: A failed one
- **WHEN** one of the app's downloads failed, and the user taps "Try downloading again"
- **THEN** it downloads at once on any connection

#### Scenario: Missed in the night
- **WHEN** the phone was unplugged at 07:00 while 3 of the app's downloads still waited, and at 08:00 on mobile data the user taps "Download now" on one of their rows in the inbox
- **THEN** that video downloads at once on mobile data, without the phone charging, and the other 2 still say "Waiting to download" and wait for the app's next time

#### Scenario: Partly downloaded
- **WHEN** one of the app's downloads stopped at 40 percent when the phone was unplugged, and the user taps "Download now" on its row
- **THEN** it goes on from about 40 percent at once

#### Scenario: Waiting for space
- **WHEN** the limit is 10 GB, downloads take 10.2 GB, 3 of the app's downloads wait for space, and the user taps "Download now" on one of them
- **THEN** that video downloads past the limit, its row no longer says "Waiting for space", and the inbox's banner says "2 new videos are waiting for space."

#### Scenario: The last one waiting for space
- **WHEN** one of the app's downloads waits for space, no other of the app's downloads waits or runs, and the user taps "Download now" on it
- **THEN** it downloads past the limit, and the inbox's banner and the "Downloads paused" notification go

#### Scenario: Streaming instead
- **WHEN** one of the app's downloads waits, and the user taps its row in the inbox
- **THEN** the video screen opens and streams the video, and the row still says "Waiting to download" when the user goes back

#### Scenario: The app's run starts it first
- **WHEN** the app's own run starts one of its waiting downloads just before the user taps "Download now" on its row
- **THEN** the download stays the app's: it may stop for a moment, while the row says "Waiting to download" with its button, and then goes on from its bytes as the app's, with its progress ring; if the app's run then stops, such as when the phone is unplugged, the row says "Waiting to download" with its "Download now" button again, so the user can tap it again
