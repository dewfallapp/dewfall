# Proposal

## Why

Phase 7 downloads new videos overnight without asking, so the app needs a ceiling on the space those downloads take. docs/roadmap.md's "Decisions already made", item 6, says: "When the storage limit is reached, the app stops downloading instead of deleting unwatched videos." The roadmap's Phase 7 task "Storage limit setting" ([#63](https://github.com/dewfallapp/dewfall/issues/63)) asks for that setting. The app has no Settings screen yet, so this change also adds its first, smallest form, the one the design brief and the "Settings" frames place in the navigation bar.

## What Changes

- **A Settings screen, the navigation bar's fourth destination.** "Settings" joins "Inbox", "Channels" and "Downloads", with the `settings` glyph, as the design brief and every frame's navigation bar show. It has the design's "Dewfall" and "Settings" top bar, no search button, as the brief says, and only the "Overnight downloads" card of the "Settings" frames for now. #64 adds the Cleanup card, and later tasks the others.
- **The "Overnight downloads" card.** Its first row says, with the battery glyph, "Downloads wait for Wi-Fi and charging" and "Every night, Dewfall waits until your phone is charging on Wi-Fi. It never uses mobile data that counts against your plan." The frames end with "It never uses mobile data.", which isn't true since ADR 0012 chose unmetered networks, not only Wi-Fi: a mobile plan that the carrier marks unmetered counts (answer 3). It is information, not a control. Its second row is "Storage limit", "Downloads pause when it is full." and the chosen limit, such as "10 GB".
- **Choosing the limit.** Tapping "Storage limit" opens a dialog with the brief's choices, 5, 10, 20 and 50 GB, the chosen one marked, and "Cancel". Choosing one saves it and closes the dialog. Until the user chooses, the limit is 10 GB, the brief's preselected choice. The setting stays on the phone, in the settings file that onboarding started (ADR 0013).
- **The Downloads screen's card shows the limit.** "Offline storage" now says "3.6 GB / 10 GB", with a bar of the part in use, as the "Downloads" frame has it, which the maintainer's answer for #57 left to Phase 7. Above the limit the bar is full and the text says how much, such as "12 GB / 10 GB". At or above the limit the card adds "New videos won't download overnight until there's room." and a "Raise limit" button that opens Settings, as the design system's StorageMeter notes ask (answer 2). A download of the app's own that waits while the space is still below the limit goes untold until #310, as answer 7 accepts.
- **The limit stops the app's own downloads, never the user's.** A download that the app starts by itself, which #60 brings, doesn't write a file that would take the space in use past the limit, counting what the download still needs. It keeps the bytes it has and waits for space. That night's run downloads none of the app's own downloads after it, and the next overnight run tries it again (answer 4). A download the user taps always runs, even past the limit, because the user asked for it then and there, and its bytes count in the space, so the app's own downloads wait sooner. Nothing is ever deleted to make room, and lowering the limit below the space in use deletes nothing. ADR 0005 says "When the limit is reached, the app stops downloading", which a tapped download now bends, so ADR 0005 gets a dated note (answer 1).
- **The measure is the card's number**, the space that the Downloads screen already shows (#57, #256): every byte that downloads keep, finished or not, plus the saved thumbnails.

Left for other changes:

- The design's "Waiting for space" words on a waiting row, the inbox's "Downloads paused at your 10 GB limit" banner and the notification of the same ("Inbox, downloads paused at the limit" and "Download notification, paused at the limit" frames), whose "Raise limit" opens this change's Settings screen. They need #60's downloads, and [#310](https://github.com/dewfallapp/dewfall/issues/310) holds them. Until then, the Downloads card tells the user.
- Marking a download as the app's own. #60 adds that, and fills in the mark that this change adds to the engine, as design.md's seam with #60 says.
- The "Battery setting" row that opens onboarding's battery step again (#296), which needs the onboarding feature to expose its step as a screen of its own. It goes in its own pull request, after this one, into the card this change adds.

## Capabilities

### New Capabilities

- `settings`: the Settings screen, what it shows and how the user changes a setting there. Today its "Overnight downloads" card and the storage limit. The roadmap's list of spec areas had no settings area. The Settings screen gathers settings from several areas, and its own behavior, the card, the rows and the dialog, fits none of them, so it gets an area of its own, which this change adds to the roadmap's list. Each setting's effect stays in its own area's spec, such as the limit's in downloads.

### Modified Capabilities

- `downloads`: the storage card shows the limit, a bar and, at the limit, a message with "Raise limit", and new requirements say what the limit does to downloads the app starts by itself and to the ones the user taps.
- `inbox`: the navigation bar's requirements name four destinations, Settings included, where they say three.

## Impact

- New feature modules `:feature:settings-logic` (state, intents, reducer and its tests) and `:feature:settings-ui` (the screen, its ViewModel, previews, screenshot tests and strings), as AGENTS.md's module rules ask.
- `:core:data`: a repository for the storage limit in the settings store, and the check that a download fits under the limit. `:core:model`: the limit's choices.
- `:core:download`: QueuedDownload's `byApp` mark, and VideoDownloader asks the check before each file of a download that has it. #60 sets the mark. Until it does, no download is the app's, so the limit stops nothing, and the "Overnight downloads" card describes downloads that don't run yet.
- `:feature:downloads-logic` and `-ui`: the card reads the limit too.
- `:app`: the fourth destination, its back stack and its glyph. `:core:designsystem`: the `settings` glyphs, outlined and filled.
- No new dependency and no schema change. Nothing is sent anywhere.
- docs/architecture.md (modules, navigation, the settings store's keys, the limit in the engine), AGENTS.md's module list, docs/testing.md's hand check, and a dated note in ADR 0005.
- One pull request that closes #63 and archives this change as its last commit.

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 2, 2026, in a cross-session message, about this change at b803c105.

1. Question: "(Changing an ADR's decision) ADR 0005 says "When the limit is reached, the app stops downloading." May a download the user taps run past the limit, counting toward it, with a dated note in ADR 0005? Recommended: yes." Answer: "Yes. A download the user taps may run past the limit and counts toward it; add a dated note to ADR 0005 that says why (the user asked for it then and there) and that the app's own downloads still never pass it."
2. Question: "(Users would see; ADR 0005's "always tells the user") Until #310's banner and notification, the Downloads card tells it: at or above the limit it adds "New videos won't download overnight until there's room." and a "Raise limit" button that opens Settings (the StorageMeter notes ask for a message + Raise limit). Accept the wording? Recommended: yes." Answer: "Yes, accept the wording, as a stopgap until #310. #310 stays in Phase 7, so the inbox banner and the notification ship before release."
3. Question: "(Users would see) The Wi-Fi row says "Every night, Dewfall waits until your phone is charging on Wi-Fi. It never uses mobile data that counts against your plan." instead of the frames' "It never uses mobile data.", which ADR 0012's UNMETERED choice makes untrue on a carrier-unmetered plan. Accept? Recommended: yes." Answer: "Yes, accept."
4. Question: "A download the app started that doesn't fit goes back to WAITING with its bytes, that night's run downloads none of the app's own downloads after it, and the next overnight run tries it again (agreed with #60). Accept? Recommended: yes." Answer: "Yes, accept."
5. Question: "Approve the change as a whole: Settings as the 4th destination with only the "Overnight downloads" card (Wi-Fi row + Storage limit row, dialog 5/10/20/50 GB, default 10 GB, in the settings DataStore); Downloads card "3.6 GB / 10 GB" with a bar; app downloads stop before a file that would cross the limit; tapped ones run (own requirement); nothing deleted. Recommended: approve." Answer: "Approved."

With the approval, the coordinating session added a note for the build that needs no new approval: ADR 0005's note also says that the Downloads card is where the user is told until #310 lands.

## Changes since approval

The third plan check found two things that the approved answers don't match:

- Answer 1 says "the app's own downloads still never pass it", but the approved spec let a file whose size YouTube didn't give pass the limit by its own size. The engine now writes such a file in parts while the next part fits, and waits for space before one that could pass, so the promise holds. The scenario "A file whose size YouTube doesn't give" changes, which question 6 asks to approve.
- The card speaks only at or above the limit, so a download of the app's own that waits while the space is still below the limit goes untold until #310. Question 7 names that gap.

The scenario "Between two files of a download" now has the user lower the limit meanwhile, because downloads run one at a time, so no download of the user's can grow during it.

## Answers after approval

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 2, 2026, in a cross-session message, about this change at 9af8ef62.

6. Question: "The scenario "A file whose size YouTube doesn't give" becomes: "WHEN a download that the app started by itself has a file whose size YouTube didn't give, and the space left under the limit is 25 MB, THEN it writes that file in parts of at most about 10 MB while the next part still fits, keeps what it wrote, and waits for space before a part that could take the space past the limit." Approve? Recommended: yes." Answer: "Yes, approve: a file of unknown size is written in parts of at most about 10 MB while the next part fits, and waits before a part that could pass the limit."
7. Question: "Until #310 lands, a download of the app's own that waits for space while the space is still below the limit, because its rest doesn't fit, goes untold: the card speaks only at or above the limit. That bends ADR 0005's "never fails silently" for that time, and ADR 0005's note says so. Accept it, with #310 in Phase 7 before release? Recommended: yes, and #60 may merge before #310." Answer: "Yes, accept as a stopgap: until #310, a download waiting for space below the limit goes untold, ADR 0005's note says so, #310 stays in Phase 7 and must merge before any release, and #60 may merge before #310."

The coordinating session added that the "Between two files" rewording needs no approval, and that #310 now also tells the user when a download of the app's own waits for space below the limit.
8. Asked on December 2, 2026, after the fourth plan check, about this change at 3d21f852. Question: "In "The storage limit stops the app's own downloads": (a) the requirement now says it "SHALL NOT start a file, or a part of a file, that could take the space ... past the storage limit, counting what the download still needs of its files and its thumbnail"; (b) "Lowering the limit" THEN: "every download stays on the phone, the app's own downloads wait for space, and one of them that is writing a file just then stops before its next part of about 10 MB and keeps what it wrote"; (c) new scenario "Its thumbnail counts too": limit 10 GB, 9.6 GB used, an app download needs 399.5 MB more, up to 400.5 MB with its thumbnail -> it writes nothing more and waits. Approve? Recommended: yes." Answer: "Yes: the app's own downloads start no file or part that could pass the limit, counting the rest of their files and their thumbnail; a file being written when the limit is lowered stops before its next part of about 10 MB." Answered by the coordinating session under the maintainer's delegation of December 1, 2026, in a cross-session message. It also added the wait while the space can't be read to #310.
9. Asked on December 2, 2026, after the fifth plan check, about this change at 247e2306. Question: "(a) New scenario "The limit can't be read": "WHEN the user chose 5 GB, and the phone can't read the settings while a download that the app started by itself would start a file THEN it writes nothing more and waits for space, even though Settings shows the default of 10 GB, and once the settings can be read again, the user's 5 GB applies". (b) "Raising the limit" THEN reworded (the back gesture from Settings goes to the inbox): "Settings shows with "Settings" selected in the navigation bar, and when the user then taps "Downloads" in the navigation bar, the card says "10.2 GB / 20 GB" with no message". Approve? Recommended: yes." Answer: "Yes: when the settings can't be read, the app's own downloads write nothing more and wait for space, and the user's chosen limit applies once they can be read again; and the "Raising the limit" scenario goes back to Downloads through the navigation bar." Answered by the coordinating session under the maintainer's delegation of December 1, 2026, in a cross-session message.
10. Asked on December 2, 2026, during the build, about this change at a17c3ee1. Question: "(a) The card rounds sizes of 10 GB and more to whole numbers (existing fileSize rule from #57), so scenario numbers change: "Above the limit" 12 GB -> "12 GB / 10 GB" (was 11.2); "At the limit" 10.2 GB -> card says "10 GB / 10 GB"; "Raising the limit" -> "10 GB / 20 GB"; "The user's own download past the limit" -> "11 GB / 10 GB" (was 10.6). (b) Settings spec privacy line: "the app's log SHALL hold no limit value and no other user data" instead of "no more than that the limit changed" (the repository also logs failed reads/writes, with no value; maintainer plan check nit). Approve? Recommended: yes." Answer: "Yes: the scenarios use #57's rounding to whole numbers at 10 GB and more, and the settings log holds no limit value and no other user data." Answered by the coordinating session under the maintainer's delegation of December 1, 2026, in a cross-session message.
