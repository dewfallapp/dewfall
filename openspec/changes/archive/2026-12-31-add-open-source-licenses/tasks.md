# Tasks

One pull request, which closes #139 and archives this change as its last commit. It starts from main after #82 and #407 are merged: #82 also changes the end of the Settings screen, and #407 turns on R8 and adds the Release build job.

## 1. The list and its check

- [x] 1.1 `checkReleaseLicenses` in build-logic: first the two configurations and the POMs on the real project, with the configuration cache on, then the rules as a plain function. Tests for each rule, passing and failing: not covered, covers nothing, another license, an unknown license address, no license in the POM, another version, a missing text in each of the two folders, and an unused text. Prove that `./gradlew test` runs these tests and that detekt reads them, with a test that fails on purpose. Each failing test also checks that the message names the entry to add or change.
- [x] 1.2 The list and the texts, with everything in design.md's table, each text taken from the project at the shipped version, with its address in the pull request. Prove the check on the real build: remove an entry, then change Rhino's version, and see it fail both times.
- [x] 1.3 `:app`'s `lint` runs the check.
- [x] 1.4 `checkReleaseApkLicenses` in build-logic and the Release build job. Tests for a class, inlined code only, a file only, `j$` classes, a removed project that is back, a listed one that is gone, the three entries without artifacts, and the Public Suffix List's file. Each of jsr305's four CC BY 2.5 annotations fails, as a class and as inlined code only, also when the list has no `removed` mark for jsr305, and the message says to ask the maintainer. Then the marks from the real APK, and both failures proved on it. Prove the rule for the four on a real APK too: a local build that keeps one of them has to fail.

## 2. The app

- [x] 2.1 `:core:model` and `:core:data`: the types and LicensesRepository. Tests over the real files: every entry has a name, a license, a text and only https links; Rhino's texts hold the notices of the V8 authors, Giulietti and Lucent; Kotlin's hold ThreeTen's; a project marked as removed isn't returned; Dewfall is first.
- [x] 2.2 `:feature:licenses-logic`: state, intents and reducer, with tests.
- [x] 2.3 `:feature:licenses-ui`: the ViewModel with tests, both screens, previews and screenshot tests in light, dark, large font and dynamic color.
- [x] 2.4 The "About" card, the navigation key and the link opener, with back stack tests.
- [x] 2.5 An emulator test: Settings, the list, Rhino's notice, a link as an intent that the test catches, and back.

## 3. Docs

- [x] 3.1 AGENTS.md's module list, docs/architecture.md and docs/testing.md, with how to add an entry how to search a library for other people's code, and what to do when a check stops one of Renovate's pull requests. docs/testing.md also says that a trace of the four annotations stops the merge or the release until the maintainer answers, and that every published APK has to be the shrunken build, because debug builds hold them.

## 4. Checks

- [x] 4.1 The pull request workflow's checks pass locally, `./gradlew :app:assembleRelease :app:checkReleaseApkLicenses` too, and `./gradlew :app:assembleDebugAndroidTest` compiles.
- [x] 4.2 Hand checks on emulator-5556, on Android 10 and the newest Android: both screens in airplane mode, a link, the back gesture, a restart by Android, dark, the largest font, landscape in a tablet-sized window, because a phone keeps the app upright, and TalkBack. Both screens also in a shrunken release build.
- [x] 4.3 On the final release APK: no trace of jsr305, with the numbers in the pull request.

The pull request quotes the maintainer's answer about jsr305 word for word, without the delegation mark. If the final APK holds a trace of one of the four annotations, the merge stops and the maintainer is asked again.

## Workflow follow-up

- Run the reviewer, the gate and CodeRabbit's one review, and hand the pull request to the merge desk.
- Archive this change as the last commit, then run the reviewer again.
