# Proposal

## Why

Phase 7 brings overnight downloads, which run as background jobs while the phone charges on Wi-Fi. Android stops some of that work to save battery: an app whose battery use is set to Restricted, or that Android put in its Restricted standby bucket after days without use, gets its jobs run once a day at most, or not at all when the user restricted it. Charging doesn't lift either: for the Restricted bucket it only loosens the limits while the phone is also idle and on an unmetered network ([App Standby Buckets](https://developer.android.com/topic/performance/appstandby), [Power management restrictions](https://developer.android.com/topic/performance/power/power-details)), and some phone brands stop background apps harder still. Setting Dewfall's battery use to Unrestricted keeps it out of both. Only the user can change that setting, so the roadmap's Phase 7 task "Battery optimization setup screen in onboarding" ([#66](https://github.com/dewfallapp/dewfall/issues/66)) asks the app to explain it and send the user there. The app has no onboarding yet, so this change adds its first, smallest form.

## What Changes

- **An onboarding with one step, the battery step.** On the first launch, before the inbox, the app shows the design's step 4, "Let it run at night", as the maintainer chose (answer 1). It has no step counter and no back arrow, because it is the only step. #83, in Phase 9, adds the other steps of the design's onboarding.
- **The step explains and sends the user to Android's setting.** It says why Android pauses background apps, and lists what to do "On the next screen", in the words of the phone's Android version, as read on emulators of Android 10, 12L, 13, 14, 16 and 17 and in Android 15's source: "App battery usage", then "Allow background usage", then "Unrestricted" on Android 15 and later; "App battery usage", then "Allow background usage" if it shows, then "Unrestricted" on 14, whose page changed in a later update; "App battery usage", then "Unrestricted" on 13; "Battery", then "Unrestricted" on 12; and the list of battery optimization on 10 and 11. "Open battery setting" opens Android's App info page for Dewfall, or, on Android 10 and 11, that list. "On some phones the wording is different" covers other brands.
- **The step checks the setting when the user comes back.** When Android no longer optimizes or restricts Dewfall's battery use, the steps give way to the design's done card, "Dewfall can run overnight", and the buttons to "Finish". Its line says "Battery use for Dewfall is set to Unrestricted." on Android 12 and later, and "Android doesn’t optimize Dewfall’s battery use." on 10 and 11, whose setting has no Unrestricted. If the setting is already right when the step first shows, the done card shows at once.
- **Finish or "Skip for now" ends onboarding for good.** The app remembers it on the phone, and the inbox shows. Onboarding never shows at launch again. Leaving the app before either keeps it unfinished, so it shows at the next launch.
- **No way back yet.** Once Settings exists, its "Overnight downloads" card gets a row that opens the battery step again, as the maintainer chose (answer 2). A follow-up issue holds that row. Until then, the step shows only in onboarding.
- **No new permission.** The app doesn't declare REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, whose dialog Google Play allows only for a few kinds of apps, such as chat and safety apps ([Doze and App Standby](https://developer.android.com/training/monitoring-device-state/doze-standby#exemption-cases)). The pages it opens need none. Nothing is sent anywhere.
- **docs/breakage.md names the setting each phone brand needs**, in its "Phone brands and background limits" section, which the roadmap's guide for Phase 7 asks for.

## Capabilities

### New Capabilities

- `onboarding`: what the app shows on its first launch before the inbox, when it ends, and the battery step's explanation, its link to Android's battery setting and its check of that setting.

### Modified Capabilities

- `inbox`: "The app opens on the inbox" now holds once onboarding has ended. Before that, onboarding shows instead.

## Impact

- New feature modules `:feature:onboarding-logic` (state, intents, reducer and its tests) and `:feature:onboarding-ui` (the screen, its ViewModel, previews, screenshot tests and strings), as AGENTS.md's module rules ask.
- `:core:data`: a repository that remembers on the phone whether onboarding ended, and a reader of Dewfall's battery setting. `:core:model`: the setting's states.
- `:app`: shows onboarding instead of the app's navigation until it ends. No manifest change.
- One new dependency that ships: AndroidX DataStore Preferences, to remember that onboarding ended. It sends nothing anywhere. The pull request lists it and every artifact it brings.
- docs/architecture.md (modules, the new settings store, onboarding), docs/breakage.md (phone brands), docs/testing.md (the hand check), and an ADR for where the app keeps small settings.
- One pull request that closes #66 and archives this change as its last commit.

## Changes since approval

The maintainer approved the first version in answer 3. Before any code, two things changed it, and the maintainer approved the revised change in answer 4:

- The plan check found that the inbox spec's "The app opens on the inbox" says no screen comes before the inbox, which onboarding contradicts. The change now modifies that requirement.
- The emulators showed that Android 13 and 14 name the page "App battery usage" and open Unrestricted, Optimized and Restricted at once, with no "Allow background usage". That page arrived in Android 15. So the steps now have four sets instead of three, and the done card's line on Android 10 and 11 uses that version's own words.

A second plan check then found that Android 14's page changed in a later update of 14 (QPR2), which AOSP's later Android 14 tags confirm. Every Android 14 build reports the same version, so the Android 14 steps now cover both pages, with "If you see Allow background usage, tap the words, not the switch." as their second step. Android 13 keeps the two steps. The maintainer approved this in answer 5.

After answer 5, the "Why" was corrected to say that charging doesn't lift the Restricted bucket's limits and only loosens them while the phone is also idle and on an unmetered network. It changes no behavior. design.md also gained, after the third plan check, the gate's SavedStateHandle copy of "ended", so a process that Android ended draws the app in its first frame as before, and an injected dispatcher for the settings store. Neither changes the specs.

## The maintainer's answers

Given on November 30, 2026, in the coordinating session's question dialog.

1. Question: "#66: what should the first onboarding hold? (No new permission: the screen opens Android's App info page for Dewfall with steps to allow background use, then checks the setting when you come back. The full 4-step onboarding is #83 in Phase 9.)" Answer: "Battery step only (Recommended)", the option that said: "the design's step 4, "Let it run at night", shown on first launch before the inbox, with "Open battery setting" and "Skip for now". No step counter or back arrow. Finish or Skip ends onboarding for good; it never shows at launch again. #83 adds the other steps later."
2. Question: "#66: after onboarding ends, how does the user reach the battery step again?" Answer: "From Settings, when it exists (Recommended)", the option that said: "no way back until the Settings screen is built (#63/#64); then its "Overnight downloads" card gets a "Battery setting" row that opens the same step. I'd draft a follow-up issue for that row."
3. Question: "#66: approve the OpenSpec change battery-onboarding? First launch shows only "Let it run at night" before the inbox. A card lists the steps in your Android version's words (14+: App battery usage > Allow background usage > Unrestricted; 12-13: Battery > Unrestricted; 10-11: battery optimization list > All apps > Dewfall > Don't optimize), noting some phones word it differently. "Open battery setting" opens App info (no permission). Back in the app, if it's Unrestricted: "Dewfall can run overnight" + Finish. Finish or "Skip for now" ends onboarding for good, saved in a new on-device settings file (AndroidX DataStore, Apache 2.0, sends nothing; reused by #63/#64; ADR 0012). Going back before either shows it again next launch." Answer: "Approve (Recommended)".
4. Question: "#66: approve the revised battery-onboarding (commit 4dd15494)? Same design you approved; three changes found by the emulators and the plan check: (1) the inbox spec now opens on the inbox once onboarding has ended; (2) steps follow each Android version's real labels: 15+ App battery usage > Allow background usage > Unrestricted, 13-14 App battery usage > Unrestricted, 12 Battery > Unrestricted, 10-11 the battery optimization list; (3) on 10-11 the done line says "Android doesn’t optimize Dewfall’s battery use."" Answer: "Approve (Recommended)".
5. Question: "#66: on Android 14 some phones show Allow background usage and others show Unrestricted at once. Approve battery-onboarding at 24c26503, whose Android 14 steps cover both: "Tap App battery usage." "If you see Allow background usage, tap the words, not the switch." "Choose Unrestricted."?" Answer: "Approve (Recommended)".

The follow-up issue that answer 2 asks for is [#296](https://github.com/dewfallapp/dewfall/issues/296), "Settings: a "Battery setting" row".
