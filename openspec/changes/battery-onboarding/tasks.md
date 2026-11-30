# Tasks

One pull request on branch `feat/66-battery-onboarding`. It closes #66 and archives this change as its last commit.

## 1. Settings store and battery reader

- [ ] 1.1 Add AndroidX DataStore Preferences to gradle/libs.versions.toml and `:core:data`, after checking every new artifact's license and release date (14-day rule) with `./gradlew :app:dependencies --configuration releaseRuntimeClasspath`; verify `./gradlew :core:data:assembleDebug` passes and record the artifacts for the pull request's "New dependencies"
- [ ] 1.2 Add the settings DataStore's Hilt module (file `settings`, corruption handler, `@ApplicationScope`) and OnboardingRepository with its DataStore implementation (`ended` Flow, IOException read as not ended, `end()` in the app-wide scope, a failed write logged as a constant line); JVM tests with a DataStore in a temporary file: false at first, true after `end()`, false for a corrupt file, a write that finishes after its caller is cancelled; verify `./gradlew :core:data:testDebugUnitTest` passes
- [ ] 1.3 Add `BatteryUse` to `:core:model`, and BatteryUseReader with SystemBatteryUseReader to `:core:data` with its Hilt binding; Robolectric tests for RESTRICTED, UNRESTRICTED and OPTIMIZED; verify `./gradlew :core:data:testDebugUnitTest` passes
- [ ] 1.4 Write ADR 0012 for where small settings live (DataStore Preferences, the `settings` file, why not SharedPreferences or Room, what export (#68) must include), and add the store and both classes to docs/architecture.md's repositories; verify the ADR follows docs/adr/0000-template.md

## 2. The onboarding feature

- [ ] 2.1 Create `:feature:onboarding-logic` with OnboardingState, OnboardingIntent, OnboardingReducer and `batterySetupFor(sdkInt)`, with reducer tests for every intent in every state and tests of `batterySetupFor` at API 29, 30, 31, 33, 34 and 37; verify `./gradlew :feature:onboarding-logic:test` passes
- [ ] 2.2 Check the steps' wording and the pages on emulator-5556, after asking the coordinating session for the slot: Dewfall_Pixel_4_API_29_GA (Android 10), Dewfall_Pixel_6_API_32 (12L), Dewfall_Pixel_6_API_34 (14) and Dewfall_Pixel_6_API_37 (17). On each, open the page the table in design.md names, follow the listed steps, and read `isIgnoringBatteryOptimizations` and `isBackgroundRestricted` (`dumpsys deviceidle whitelist`, `cmd appops get io.github.dewfallapp RUN_ANY_IN_BACKGROUND`) after choosing each option. If a label differs, change the step to the emulator's words in spec.md, design.md and the strings, and tell the coordinating session before building on it. Restore each AVD's settings and uninstall the app; record the results in the pull request
- [ ] 2.3 Create `:feature:onboarding-ui` with the `battery_charging_full` glyph in `:core:designsystem` (copied from Material Symbols Rounded at the same commit as the other glyphs), the strings, OnboardingScreen for the Reading, steps and done states, the route that reads the steps for `Build.VERSION.SDK_INT`, dispatches StepShown on resume and opens the pages in order catching ActivityNotFoundException, and the public `Onboarding(app)`; verify `./gradlew :feature:onboarding-ui:lint detekt` passes
- [ ] 2.4 Add OnboardingViewModel tests with fakes of OnboardingRepository and BatteryUseReader: the flag's first value picks the state, StepShown reads the setting each time, End writes once and gives Ended, a later flag value doesn't bring the step back, and a failing write leaves Ended without a crash; verify `./gradlew :feature:onboarding-ui:testDebugUnitTest` passes
- [ ] 2.5 Add previews and screenshot tests of the steps for each Android version, the done state and the Reading state, in light, dark, large font and dynamic color, plus a tablet preview; record the reference images and look at every one; verify `./gradlew :feature:onboarding-ui:testDebugScreenshotTestDefaultTestSuite` and `python3 scripts/scan_screenshot_tests.py` pass

## 3. The app

- [ ] 3.1 Wrap `DewfallNavigation` in `Onboarding` in DewfallApp, and add both modules to settings.gradle.kts and `:app`; verify `./gradlew assembleDebug` passes
- [ ] 3.2 Add the test module that gives the emulator tests a settings DataStore where onboarding ended, and OnboardingTest (the step shows with no navigation bar, "Skip for now" shows the inbox, which stays after the activity is recreated); verify `ANDROID_SERIAL=emulator-5556 ./gradlew :app:connectedDebugAndroidTest` passes on Android 10 and Android 17
- [ ] 3.3 Hand check on emulator-5556, Android 10 and Android 17: first launch shows the step; "Open battery setting", the steps, and coming back shows "Dewfall can run overnight"; changing it back shows the steps again; Finish shows the inbox; the next launch shows the inbox; the step at the largest font and in dark mode. Restore the AVDs and record the results in the pull request

## 4. Docs

- [ ] 4.1 docs/architecture.md: the onboarding modules in the module graph and the feature modules' tables, a section on onboarding (the gate, the steps by version, the pages, reading the setting); AGENTS.md's module list and "Where things are"; docs/breakage.md's "Phone brands and background limits" with each brand's setting from dontkillmyapp.com, its link, and that only emulators were tested; docs/testing.md's hand check; verify every new link resolves and `git grep -n "TODO: Phase 7 adds the overnight"` shows nothing
- [ ] 4.2 Run every check of the pull request workflow: `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug` and `python3 scripts/scan_screenshot_tests.py`; verify all pass

## Workflow follow-up

- Run the reviewer until it says Ready, run `python3 scripts/pre_push_gate.py` and push only on PASS, open the pull request with "closes #66", archive this change with /opsx:archive as the last commit, run the reviewer again on it, and hand the pull request to the merge desk.
