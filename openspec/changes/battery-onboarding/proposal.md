# Proposal

## Why

Phase 7 brings overnight downloads, which run as background jobs while the phone charges on Wi-Fi. Android stops some of that work to save battery: an app whose battery use is set to Restricted, or that Android put in its Restricted standby bucket after days without use, gets its jobs run once a day at most, even while charging ([App Standby Buckets](https://developer.android.com/topic/performance/appstandby), [Power management restrictions](https://developer.android.com/topic/performance/power/power-details)), and some phone brands stop background apps harder still. Setting Dewfall's battery use to Unrestricted keeps it out of both. Only the user can change that setting, so the roadmap's Phase 7 task "Battery optimization setup screen in onboarding" ([#66](https://github.com/dewfallapp/dewfall/issues/66)) asks the app to explain it and send the user there. The app has no onboarding yet, so this change adds its first, smallest form.

## What Changes

- **An onboarding with one step, the battery step.** On the first launch, before the inbox, the app shows the design's step 4, "Let it run at night", as the maintainer chose (answer 1). It has no step counter and no back arrow, because it is the only step. #83, in Phase 9, adds the other steps of the design's onboarding.
- **The step explains and sends the user to Android's setting.** It says why Android pauses background apps, and lists what to do "On the next screen", in the words of the phone's Android version. "Open battery setting" opens Android's App info page for Dewfall, or, on Android 10 and 11, Android's list of battery optimization. "On some phones the wording is different" covers other brands.
- **The step checks the setting when the user comes back.** When Android no longer optimizes or restricts Dewfall's battery use, the steps give way to the design's done card, "Dewfall can run overnight", and the buttons to "Finish". If the setting is already right when the step first shows, the done card shows at once.
- **Finish or "Skip for now" ends onboarding for good.** The app remembers it on the phone, and the inbox shows. Onboarding never shows at launch again. Leaving the app before either keeps it unfinished, so it shows at the next launch.
- **No way back yet.** Once Settings exists, its "Overnight downloads" card gets a row that opens the battery step again, as the maintainer chose (answer 2). A follow-up issue holds that row. Until then, the step shows only in onboarding.
- **No new permission.** The app doesn't declare REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, whose dialog Google Play allows only for a few kinds of apps, such as chat and safety apps ([Doze and App Standby](https://developer.android.com/training/monitoring-device-state/doze-standby#exemption-cases)). The pages it opens need none. Nothing is sent anywhere.
- **docs/breakage.md names the setting each phone brand needs**, in its "Phone brands and background limits" section, which the roadmap's guide for Phase 7 asks for.

## Capabilities

### New Capabilities

- `onboarding`: what the app shows on its first launch before the inbox, when it ends, and the battery step's explanation, its link to Android's battery setting and its check of that setting.

### Modified Capabilities

None. The inbox spec doesn't say it is the first screen, so it doesn't change.

## Impact

- New feature modules `:feature:onboarding-logic` (state, intents, reducer and its tests) and `:feature:onboarding-ui` (the screen, its ViewModel, previews, screenshot tests and strings), as AGENTS.md's module rules ask.
- `:core:data`: a repository that remembers on the phone whether onboarding ended, and a reader of Dewfall's battery setting. `:core:model`: the setting's states.
- `:app`: shows onboarding instead of the app's navigation until it ends. No manifest change.
- One new dependency that ships: AndroidX DataStore Preferences, to remember that onboarding ended. It sends nothing anywhere. The pull request lists it and every artifact it brings.
- docs/architecture.md (modules, the new settings store, onboarding), docs/breakage.md (phone brands), docs/testing.md (the hand check), and an ADR for where the app keeps small settings.
- One pull request that closes #66 and archives this change as its last commit.

## The maintainer's answers

Given on November 30, 2026, in the coordinating session's question dialog.

1. Question: "#66: what should the first onboarding hold? (No new permission: the screen opens Android's App info page for Dewfall with steps to allow background use, then checks the setting when you come back. The full 4-step onboarding is #83 in Phase 9.)" Answer: "Battery step only (Recommended)", the option that said: "the design's step 4, "Let it run at night", shown on first launch before the inbox, with "Open battery setting" and "Skip for now". No step counter or back arrow. Finish or Skip ends onboarding for good; it never shows at launch again. #83 adds the other steps later."
2. Question: "#66: after onboarding ends, how does the user reach the battery step again?" Answer: "From Settings, when it exists (Recommended)", the option that said: "no way back until the Settings screen is built (#63/#64); then its "Overnight downloads" card gets a "Battery setting" row that opens the same step. I'd draft a follow-up issue for that row."
3. Question: "#66: approve the OpenSpec change battery-onboarding? First launch shows only "Let it run at night" before the inbox. A card lists the steps in your Android version's words (14+: App battery usage > Allow background usage > Unrestricted; 12-13: Battery > Unrestricted; 10-11: battery optimization list > All apps > Dewfall > Don't optimize), noting some phones word it differently. "Open battery setting" opens App info (no permission). Back in the app, if it's Unrestricted: "Dewfall can run overnight" + Finish. Finish or "Skip for now" ends onboarding for good, saved in a new on-device settings file (AndroidX DataStore, Apache 2.0, sends nothing; reused by #63/#64; ADR 0012). Going back before either shows it again next launch." Answer: "Approve (Recommended)".

The follow-up issue that answer 2 asks for is [#296](https://github.com/dewfallapp/dewfall/issues/296), "Settings: a "Battery setting" row".
