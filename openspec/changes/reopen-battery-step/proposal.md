# Proposal

## Why

Onboarding shows the battery step, "Let it run at night", once, on the first launch. Once the user taps Finish or "Skip for now", nothing in the app opens it again, so a user who skipped it, or whose phone set Dewfall's battery use back to Optimized, has no way back to it. The maintainer chose on November 30, 2026 that the way back is Settings, once it exists (#296, drafted by #66). #63 added the Settings screen and its "Overnight downloads" card, so the row can go there now.

## What Changes

- **A "Battery setting" row in Settings.** The "Overnight downloads" card gets a third row, after "Storage limit": "Battery setting" with "Lets Dewfall run at night." under it and the `chevron_right` glyph at its end. Tapping it opens the battery step. The design's "Settings" frames have no such row, so this change proposes its words.
- **The battery step, opened from Settings.** The same step as onboarding's, with its heading, its text, its card of steps in the words of the phone's Android version, its "Open battery setting" button and its check of the setting each time it shows. In place of onboarding's "Skip for now" and Finish, it has a back arrow at its top left, as the "Onboarding 4, battery setup" frame has one, with no step counter. Once Dewfall can run overnight it shows the done card and no button. The back arrow and the back gesture return to Settings. The navigation bar doesn't show on it, as on onboarding's step.
- **Onboarding stays as it is.** The first-launch step keeps "Skip for now" and Finish, and opening the step from Settings never ends or restarts onboarding.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `settings`: the "Overnight downloads" card holds three rows, and the "Battery setting" row opens the battery step.
- `onboarding`: the battery step can also open from Settings, with a back arrow instead of "Skip for now" and Finish.
- `inbox`: the navigation bar hides on the battery step opened from Settings.

## Impact

- `:feature:onboarding-ui` exposes a second public composable, `BatterySetting(onBack)`, for `:app`'s back stack, beside `Onboarding(app)`. AGENTS.md's Modules rule and ADR 0002's notes allow a feature's `-ui` module one public composable on the back stack, with named exceptions, so ADR 0002 gets a dated note and AGENTS.md the matching sentence.
- `:feature:onboarding-logic`: the state, intents and reducer of the step opened from Settings, with tests.
- `:feature:settings-ui`: the row, its string, `Settings(onOpenBatterySetting)`, previews and screenshots.
- `:app`: BatterySettingKey on the Settings destination's back stack, which hides the navigation bar.
- docs/architecture.md (onboarding, navigation, the Settings card), AGENTS.md, docs/testing.md (the hand check and an emulator test).
- No new dependency, no schema change, no permission. Nothing is sent anywhere.
- One pull request that closes #296 and archives this change as its last commit.
