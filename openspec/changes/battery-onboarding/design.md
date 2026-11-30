# Design

## Context

The app opens straight on the inbox today: MainActivity sets `DewfallApp`, which draws `DewfallNavigation` in DewfallTheme. The app keeps nothing outside its Room database, so it has no place yet for a flag such as "onboarding ended". Phase 7's storage limit (#63) and deletion settings (#64) will need such a place too.

The design's onboarding is four steps, and #83 builds the other three in Phase 9. This change builds the step 4 frames only: "Onboarding 4, battery setup", "Flow 1: battery setting done" and their skip-path copies, which look the same. The frames name every color, type and shape role:

- The heading in `display-medium` (45/52), the text in `body-large` on `on-surface-variant`, 24dp side padding and 24dp between blocks.
- The card of steps on `surface-container-low` with 16dp corners (`shape-large`) and 16dp padding: "On the next screen" in `title-small`, each step's number in a 24dp circle of `surface-container-highest` in `label-medium`, the step in `body-medium`, and the note in `body-small` on `on-surface-variant`.
- The done card in the same container, with the `check` glyph in `on-surface-variant`, "Dewfall can run overnight" in `title-small` and its line in `body-medium` on `on-surface-variant`.
- At the bottom, a full-width filled button with the `battery_charging_full` glyph, "Open battery setting", and a text button, "Skip for now". In the done state, one full-width filled button, "Finish".

The step's own header, with its back arrow, progress bars and "Step 4 of 4", is left out, as answer 1 says.

What Android offers, read on November 30, 2026 (the proposal names the pages for the standby limits):

- **No public intent opens the per-app battery page.** `android.provider.Settings` has `ACTION_APPLICATION_DETAILS_SETTINGS` (API 9, App info, `package:` data, no permission), `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` (API 23, the list of battery optimization, no input, no permission) and `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (API 23, a dialog that needs the REQUEST_IGNORE_BATTERY_OPTIMIZATIONS permission). Both pages "may not exist", so starting them can throw ActivityNotFoundException ([Settings](https://developer.android.com/reference/android/provider/Settings)).
- **Play's policy** allows the permission only when Doze or App Standby breaks an app's core function, such as chat apps that can't use Firebase Cloud Messaging, safety apps, task automation and device companion apps ([Doze and App Standby](https://developer.android.com/training/monitoring-device-state/doze-standby#exemption-cases)). Overnight downloads run while charging, which lifts Doze and the standby buckets' limits apart from the Restricted bucket's ([App Standby Buckets](https://developer.android.com/topic/performance/appstandby)), so Dewfall doesn't qualify.
- **Reading the setting.** `PowerManager.isIgnoringBatteryOptimizations(packageName)` (API 23) says whether the app is on the power allowlist, where "the system will not apply most power saving features" ([PowerManager](https://developer.android.com/reference/android/os/PowerManager)). `ActivityManager.isBackgroundRestricted()` (API 28) says whether the user restricted the app, whose jobs and alarms then don't run, "even when the device is charging" ([ActivityManager](https://developer.android.com/reference/android/app/ActivityManager)). Both are on every Android version Dewfall supports, from minSdk 29.
- **The labels by version.** Pixel's help names "App battery usage" and "Allow background usage" on Android 14 and later ([Pixel help](https://support.google.com/pixelphone/answer/7015477)), and the platform's docs name Unrestricted, Optimized and Restricted on the battery usage page ([Background optimization](https://developer.android.com/topic/performance/background-optimization)). No official page names the Android 12 and 13 path or the Android 10 and 11 list's labels, so tasks.md checks every step's wording on emulators of each version before the strings are final.

## Goals / Non-Goals

**Goals:**
- An onboarding that `:app` shows instead of its navigation until it ends, which #83 can grow into the design's four steps without moving it.
- A battery step that matches the frames in light, dark, dynamic color and large font, and reads the setting every time it shows.
- A place on the phone for small settings, which #63 and #64 can reuse.

**Non-Goals:**
- The other onboarding steps, the step counter and back arrow (#83).
- The Settings row that opens the step again (the follow-up issue that answer 2 asks for).
- Brand-specific screens or links, such as Samsung's "Never sleeping apps". docs/breakage.md names them, and the step's note says the wording can differ.
- Asking for the notification permission, which ADR 0010 leaves to Phase 7. The download notification's own change (#62) decides it.
- Watching the setting outside onboarding, such as a banner when Android restricts Dewfall later.

## Decisions

### Two feature modules, and a gate that wraps the app

`:feature:onboarding-logic` holds OnboardingState, OnboardingIntent and OnboardingReducer, plain Kotlin/JVM. `:feature:onboarding-ui` holds the screen, OnboardingViewModel, which extends MviViewModel, the previews, the screenshot tests and the strings. Their names follow AGENTS.md's module rules and leave room for #83's steps.

Onboarding isn't a screen on the back stack: it stands in front of the whole navigation, navigation bar and mini player included. So `:feature:onboarding-ui` exposes one public composable, `Onboarding(app: @Composable () -> Unit)`, and `DewfallApp` becomes `DewfallTheme { Onboarding { DewfallNavigation() } }`. While onboarding hasn't ended, it draws the battery step; once it has, it draws `app`. Before the first read of the flag it draws only the theme's surface, the launch window's own color ([app-launch spec](../../specs/app-launch/spec.md)), for the few milliseconds the read takes. Its ViewModel lives in the activity's ViewModelStore, through Hilt's default factory, so it survives rotation.

The feature still sees no other feature and no navigation library: `app` is a plain composable slot. Alternatives:

- A NavKey for onboarding on the inbox's back stack. Rejected: the inbox, the navigation bar and the mini player would build under it, and back would show the inbox, which counts as ending onboarding without Finish or Skip.
- A ViewModel in `:app` that reads the flag and picks the screen. Rejected: AGENTS.md puts every screen's ViewModel in its feature's `-ui` module, and the choice between onboarding and the app is onboarding's own rule.
- An activity of its own. Rejected: a second launcher path and its back stack for one screen, and #83's Takeout step would need the import screen inside it anyway.

### State, intents and reducer

```
OnboardingState: Reading | BatteryStep(canRunOvernight: Boolean?) | Ended
OnboardingIntent: EndedRead(ended) | StepShown | BatteryRead(canRunOvernight) | End
```

- `EndedRead(ended)`, from the stored flag: in Reading, true gives Ended and false gives `BatteryStep(null)`. In any other state it changes nothing, so the flag's later updates, such as the write that End makes, never bring the step back.
- `StepShown`, each time the step's lifecycle reaches RESUMED: no state change; the ViewModel reads the battery setting and dispatches `BatteryRead`. Coming back from Android's Settings app resumes the activity, so it reads again.
- `BatteryRead(canRunOvernight)`: in BatteryStep, stores it; elsewhere, changes nothing.
- `End`, for Finish and "Skip for now", which do the same: in BatteryStep, gives Ended; the ViewModel writes the flag. In Reading or Ended, changes nothing.

While `canRunOvernight` is null, before the first read, the step shows its heading and text without a card or buttons, so a phone that is already set right never flashes the card of steps. The read is a quick call into the system, so this lasts one frame. "Open battery setting" changes no state, so it has no intent, like the Takeout import's file picker. The screen has no effects, so its effect type is Nothing.

### Which steps and which page, by Android version

A pure function in `-logic`, `batterySetupFor(sdkInt)`, returns the steps to list and the pages to try, in order:

| Android | Steps | Pages, in order |
|---|---|---|
| 14 and later (API 34+) | "Tap App battery usage.", "Tap Allow background usage. Tap the words, not the switch.", "Choose Unrestricted." | App info, then the list |
| 12 and 13 (API 31 to 33) | "Tap Battery.", "Choose Unrestricted." | App info, then the list |
| 10 and 11 (API 29 and 30) | "Tap Not optimized, then All apps.", "Tap Dewfall.", "Choose Don't optimize, then Done." | the list, then App info |

On Android 10 and 11 App info hides its battery page under Advanced, and the battery entry there opens the same list, so the list comes first. The route starts the first page with `startActivity` and, on ActivityNotFoundException, the next. If none starts, it does nothing, as the spec says. App info gets `package:io.github.dewfallapp` from the context's package name. JVM tests cover the function at each version's edges. The wording is checked on emulators before it is final (tasks 2.2), and tasks.md says what to do if a page reads differently.

### Reading the setting

`:core:model` gets `BatteryUse { UNRESTRICTED, OPTIMIZED, RESTRICTED }`. `:core:data` gets `BatteryUseReader` with `read(): BatteryUse` and its implementation, SystemBatteryUseReader: RESTRICTED when `ActivityManager.isBackgroundRestricted()`, else UNRESTRICTED when `PowerManager.isIgnoringBatteryOptimizations(packageName)`, else OPTIMIZED. On Android 12 and later, Unrestricted puts the app on the allowlist and Restricted turns background restriction on; on 10 and 11, "Don't optimize" puts it on the allowlist. The emulator checks in tasks 2.2 confirm each mapping on each version. The step can run overnight when it reads UNRESTRICTED. A Robolectric test covers the three answers with ShadowPowerManager and ShadowActivityManager.

`read()` isn't a suspend function: both calls are short binder calls that apps make on the main thread, and the ViewModel makes it once per resume.

### Remembering that onboarding ended: DataStore Preferences

`:core:data` gets `OnboardingRepository` with `ended: Flow<Boolean>` and `suspend fun end()`, implemented with a Preferences DataStore in a file named `settings`, which a Hilt module provides as a singleton, so #63 and #64 add their keys to the same file. The key is `onboarding_ended`. `end()` writes in the `@ApplicationScope` scope, as the Room repositories' writes do, so a write finishes after its caller is cancelled. The file lives in the app's files folder, which the backup rules already exclude ([architecture.md](../../../docs/architecture.md)).

- A read that fails with an IOException counts as "not ended", and a corrupt file is replaced with empty preferences (ReplaceFileCorruptionHandler), so the worst case is onboarding once more.
- A write that fails is logged as a constant line and leaves the state Ended for this launch, so the inbox still shows; onboarding shows again at the next launch.

Android recommends DataStore over SharedPreferences for small key-value data, because it is asynchronous and reports errors ([DataStore](https://developer.android.com/topic/libraries/architecture/datastore)). Alternatives:

- SharedPreferences: no new dependency, but its synchronous API and silent failures are what Android's guide moves apps away from.
- A Room table: the database is still at version 1, but a single-row settings table is a poor fit, and #65 and #256 change the schema in parallel, so every settings change would also conflict there.

AndroidX DataStore Preferences 1.3.0 ships, is Apache 2.0, and sends nothing anywhere. The pull request lists every artifact it adds with its license and release date, and checks the 14-day rule. An ADR records where small settings live, because #68's export and #63 and #64 build on it.

### The screen

`OnboardingScreen(state, steps, onOpenBatterySetting, onEnd)` draws a Column with `safeDrawing` padding, so no text or button sits under the system bars or a cutout, centered and limited to the readable width on large screens. The heading, text and card scroll in their own Column with `weight(1f)`, and the buttons stay at the bottom, so at the largest font the user scrolls the text and the buttons stay in reach. The step rows merge their semantics, so a screen reader reads "1, Tap App battery usage." as one item. The `battery_charging_full` glyph is a vector drawable copied from Material Symbols Rounded into `:core:designsystem`, as the other glyphs are, and sits next to its button's word, so it has no content description of its own. The `check` glyph in the done card sits next to "Dewfall can run overnight" the same way.

### Emulator tests

`:app`'s emulator tests start MainActivity and expect the inbox. A test module, `@TestInstallIn` replacing the settings DataStore's Hilt module, gives them a DataStore in a temporary file where onboarding has ended, so they don't change. A new OnboardingTest starts with a file where it hasn't, checks that the step shows with no navigation bar, taps "Skip for now", checks the inbox shows, and recreates the activity to check it still does.

## Risks / Trade-offs

- [The steps' wording differs on other brands and future versions] → The note "On some phones the wording is different." stays under every list, docs/breakage.md names the brands' settings, and the emulator checks fix the wording for Pixel-like Android 10 to 17.
- [The App info page changes its battery entry's name] → The step names the entry as Pixel's help does; a change is a string change, which docs/breakage.md's section points to.
- [A user who skips never sees the step again until Settings exists] → Answer 2 accepts it; the follow-up issue adds the Settings row.
- [isIgnoringBatteryOptimizations doesn't match Unrestricted on some phone] → The done card then never shows on that phone, and the user taps "Skip for now", which ends onboarding the same way. The emulator checks confirm the mapping on Android 10, 12L, 14 and 17.
- [A new shipped dependency] → DataStore is an AndroidX library from Google, Apache 2.0, already the recommended store; the ADR names it.
