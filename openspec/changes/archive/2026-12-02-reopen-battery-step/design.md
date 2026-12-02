# Design

## Context

- `:feature:onboarding-ui` holds the battery step: BatteryStepScreen, stateless, which takes `canRunOvernight`, the version's BatterySetup, `onOpenSetting` and `onEnd`, and draws "Open battery setting" with "Skip for now", or Finish. OnboardingRoute reads the setting through OnboardingViewModel on each resume, and opens Android's pages through a private `Context.open(page)` and `openFirst` from `:feature:onboarding-logic`. The module exposes one public composable, `Onboarding(app)`, which wraps `:app`'s navigation, as ADR 0002's note of November 30, 2026 allows.
- `:feature:settings-ui` exposes `Settings()`, which takes no actions yet. `:app` holds the Settings destination's back stack, which holds only SettingsKey.
- AGENTS.md: a feature whose screen sits on `:app`'s back stack exposes one public composable from its `-ui` module, with named exceptions.

## Goals / Non-Goals

**Goals:**

- The battery step opened from Settings, the same screen and the same check, with a back arrow, without touching onboarding's own flow.

**Non-Goals:**

- Showing the battery setting's state on the Settings row. The step itself shows it; a state on the row would need the Settings screen to read the setting on each resume, and can come later if wanted.
- The design's other onboarding steps (#83).

## Decisions

### Where the screen lives

`:feature:onboarding-ui` exposes a second public composable, `BatterySetting(onBack: () -> Unit)`, which `:app` puts on the Settings destination's back stack under BatterySettingKey. The step's screen, strings, steps by version and pages stay in one feature.

- **Why not a new feature module:** a `:feature:battery-*` pair would have to move BatteryStepScreen, its strings and BatterySetup out of onboarding, which then depends on it, and features can't depend on each other. Or it would copy them, and the two would drift.
- **Why not `:core:ui`:** the step is a whole screen with its own ViewModel, which AGENTS.md keeps in feature modules.
- **The rule.** This is a third exception to "one public composable on the back stack", after the mini player and onboarding's gate, so ADR 0002 gets a dated note, which quotes answer 3 word for word with its delegation mark, as #66's note does, and AGENTS.md's Modules rule names it and points to that note.

### The state

`:feature:onboarding-logic` gets BatterySettingState (`canRunOvernight: Boolean?`, null before the first read), BatterySettingIntent (`Shown`, `BatteryRead(use)`), and BatterySettingReducer, apart from OnboardingState, whose Reading, BatteryStep and Ended don't fit a screen that never ends anything. `:feature:onboarding-ui` gets BatterySettingViewModel, which extends MviViewModel, as AGENTS.md asks, and reads BatteryUseReader on Shown, as OnboardingViewModel does on StepShown. It takes no dispatcher: the reader makes two short calls into the system, once per resume, as OnboardingViewModel's does.

### The screen

BatteryStepScreen takes a `mode`: `StepMode.Onboarding(onEnd)`, as today, or `StepMode.FromSettings(onBack)`. FromSettings adds a top row with the `arrow_back` IconButton, content description "Back", as the "Onboarding 4, battery setup" frame places it, drops "Skip for now", and draws no bottom area once Dewfall can run overnight. The heading, text and cards stay as they are. The private `Context.open(page)` moves to its own internal file so both routes use it. BatterySetting's route dispatches Shown on each resume with LifecycleResumeEffect, as OnboardingRoute does.

### Settings

SettingsScreen's card gets a third row, a `clickable` Row with `Role.Button` and an `onClickLabel`, "Open battery setting", merged, with "Battery setting" and "Lets Dewfall run at night.", and the `chevron_right` glyph at its end. The chevron doesn't sit next to its own word, so it has a content description, the same "Open battery setting", and `clearAndSetSemantics {}` keeps a screen reader from reading it, as the Channels screen's rows do with their chevron and `channels_open_channel` (ChannelsScreen.kt). `Settings(onOpenBatterySetting)` takes the action; the screen reports it with no intent, because opening a screen changes no state, as AGENTS.md's MVI rule says.

### Navigation

BatterySettingKey, a `@Serializable data class` with an `entryId`, a random UUID's text and the entry's content key, as SearchKey's and TakeoutImportKey's are, so a quick reopen during the exit animation gets a new entry with a new ViewModel, goes on the Settings stack through `openBatterySetting`, which adds it only while SettingsKey is on top, so a double tap opens one. `showsNavigationBar` is false for it, as for Search YouTube. Its back arrow calls `navigation.close(key)`, as the other back arrows do, and the back gesture `goBack()`; both return to Settings. `close` in BackStack.kt gains SettingsKey among the first keys it never removes, so a second tap can't remove Settings itself. The mini player shows under it while a video plays, as under any screen but the video screen, so the step keeps the mini player's height at its bottom, as every entry does.

## Risks / Trade-offs

- [A third exception to the module rule] → It is the same screen, and the alternatives copy it or move onboarding's code out; ADR 0002's note records it.
- ["The card of steps and its buttons SHALL show again" when the setting changes back] → the buttons are those of the step's mode: "Open battery setting" alone from Settings, as "Steps opened from Settings" says. A ViewModel test and the screenshot of the steps from Settings cover it.
- [The emulator's battery setting is whatever the AVD holds] → the emulator test binds a fixed BatteryUseReader with `@BindValue`, as OnboardingTest does.
