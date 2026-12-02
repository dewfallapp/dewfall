# Tasks

One pull request on branch `feat/296-battery-setting-row`. It closes #296 and archives this change as its last commit.

## 1. The step from Settings

- [x] 1.1 Add BatterySettingState, BatterySettingIntent and BatterySettingReducer to `:feature:onboarding-logic`, with reducer tests for every intent; verify `./gradlew :feature:onboarding-logic:test` passes
- [x] 1.2 In `:feature:onboarding-ui`: StepMode for BatteryStepScreen (the back arrow row, no "Skip for now", no button when done), the shared opener file, the "Back" string, BatterySettingViewModel with tests (Shown reads the setting each time, the reading fills the state), and the public `BatterySetting(onBack)`; previews and screenshot tests of the step from Settings with steps and done, in light, dark, large font and dynamic color; onboarding's own screenshots unchanged; verify `./gradlew :feature:onboarding-ui:testDebugUnitTest :feature:onboarding-ui:testDebugScreenshotTestDefaultTestSuite` passes
- [x] 1.3 ADR 0002's dated note and AGENTS.md's Modules rule for the second public composable; docs/architecture.md's onboarding section and feature modules' table; verify the links resolve

## 2. Settings and navigation

- [x] 2.1 SettingsScreen's "Battery setting" row with its strings, its onClickLabel, and its chevron with a content description that clearAndSetSemantics hides, as the Channels rows do, `Settings(onOpenBatterySetting)`, previews recorded again with three rows; verify `./gradlew :feature:settings-ui:testDebugScreenshotTestDefaultTestSuite` passes after the images are looked at
- [x] 2.2 BatterySettingKey, `openBatterySetting`, the bar hidden on it, and AppNavigationTest cases (opens once over Settings, hides the bar, back returns to Settings, a second close never removes SettingsKey); verify `./gradlew :app:testDebugUnitTest` passes
- [x] 2.3 An emulator test with a fixed BatteryUseReader: the row opens the step with its back arrow and no "Skip for now", and the back arrow returns to Settings; docs/testing.md; verify it on an Android 10 AVD and an Android 17 AVD, one at a time on emulator-5556, or in CI's emulator jobs
- [x] 2.4 Hand check: the row, the step's buttons and Android's page, the done card after choosing Unrestricted, the back gesture and dark mode, on Android 10 and 17; record it in the pull request. The largest font is covered by the LargeFont screenshot tests, not by hand. BatterySettingTest checks "Above the mini player" with the fake layer's video on Android 10 and 17, and the row's click label and hidden chevron are as the Channels rows'.
- [ ] 2.5 Hand check, still open: with a real video minimized, "Open battery setting" fully above the mini player, which needs YouTube's stream links, blocked for this machine so far, and the largest font by hand in the same slot; and TalkBack on the row and the back arrow, on emulator-5556 in the same slot if the emulator can run TalkBack, or else on a phone as part of #316, as answer 7 says. The pull request lists them as open, and the merge desk holds it until the mini player check is done, as the coordinating session asked. Tick this after the real-video check, then archive the change as the last commit.

## 3. Checks

- [x] 3.1 Run every check of the pull request workflow: `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug` and `python3 scripts/scan_screenshot_tests.py`

## Workflow follow-up

- At the archive, the onboarding spec's Purpose stays as it is, as /opsx:archive keeps an established spec's Purpose untouched; the added requirements name the way back from Settings.
- Reviewer until Ready, the gate's PASS, the pull request, CodeRabbit, `/opsx:archive` as the last commit, the reviewer again, then the merge desk.
