# Tasks

## 1. The launcher icon

- [x] 1.1 Add AppIconTest in `:app`'s unit tests, with the inputs that LaunchThemeTest already has. It checks that the manifest names an adaptive icon with a background, a foreground and a monochrome layer, that each layer is 108 x 108 dp with a 108 x 108 viewport, that the background is one `primary` light fill and the foreground one `primary-fixed` fill from tokens.json, that the monochrome layer has the foreground's path and only opaque black, and that both use the even-odd fill rule. Verify that it fails before the icon exists.
- [x] 1.2 Add `drawable/ic_launcher_background.xml`, `drawable/ic_launcher_foreground.xml`, `drawable/ic_launcher_monochrome.xml` and `mipmap-anydpi/ic_launcher.xml`, set `android:icon` in the manifest, and remove the `MissingApplicationIcon` suppression with its comment. Verify that AppIconTest passes, that it fails against a wrong color, a missing layer, a changed monochrome path and a missing fill rule, and that `./gradlew :app:lintDebug` passes.

## 2. The media notification

- [x] 2.1 Add `drawable/ic_notification_playback.xml` in `:core:playback`, and call `setSmallIcon` on PlaybackService's provider. Verify with `./gradlew :core:playback:testDebugUnitTest :core:playback:lintDebug` and in task 4.2.

## 3. Docs

- [x] 3.1 Add docs/design/app-icon/ with the SVG sources and a README, which says that an SVG and its vector drawable change together, and link it from docs/design/README.md. Verify that the SVGs' paths and colors match the vector drawables.
- [x] 3.2 Update AGENTS.md's color rule with the second exception and its record, docs/architecture.md's lint paragraph, the LaunchThemeTest item (AppIconTest reads the same inputs), "The launch window" (how the splash screen draws the icon, and the new reason for no core-splashscreen) and the media notification's "What it shows", and docs/testing.md's hand checks. Date the new splash screen facts December 30, 2026, and leave the older facts' date. Once the coordinating session says yes, because #146 owns the file, name AppIconTest in app/build.gradle.kts's comment on the test inputs. Verify that `git grep -n "#120"` finds no living text that still waits for the icon.

## 4. Checks

- [x] 4.1 Run `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug`, `./gradlew :app:assembleDebugAndroidTest` on its own, and `python3 scripts/scan_screenshot_tests.py`. Verify that all pass.
- [x] 4.2 Check by hand, opening the app from the launcher each time: on Android 10 (API 29) and API 37, the icon on the home screen and in the app drawer, a cold start in light and dark, and the media notification's icon in the status bar and the shade in light and dark. On API 37 also the themed icon in light and dark, and the splash screen, noting the wallpaper: the whole icon in light mode, and in dark mode the whole icon or the drop alone, because the contrast there is close to the limit. On API 32, a cold start in dark mode, where the splash screen should show the drop alone, and in light mode, where it should show the whole icon. Verify with screenshots, and restore the emulators' settings.
  - Done on December 31, 2026, with a debug build of this change, on read-only boots, so nothing on the emulators changed. Screen recordings showed each launch frame by frame.
  - Android 10 (API 29): the home screen and the app drawer showed the icon in a circle. Cold starts in light and dark mode went from the launcher's open animation to the plain surface color and then the app, with no splash icon. While a video played, the drop and its moon could be read in the status bar, and in the notification in light and dark mode.
  - Android 17 (API 37), with the default blue palette: the home screen and the app drawer showed the icon, and the drop stayed whole in the five shapes checked. Themed icons, which the settings call "Minimal", showed the drop in the wallpaper's two colors in light and dark mode. The splash screen showed the whole icon in light and in dark mode. While a video played, the media player in the shade showed the drop. The status bar showed no icon for it.
  - Android 12L (API 32): the splash screen showed the whole icon in light mode, and in dark mode the drop alone, larger, with the dark surface showing through the moon.

## Workflow follow-up

- Run the reviewer, archive the change as the pull request's last commit, and run the reviewer again on that commit.
