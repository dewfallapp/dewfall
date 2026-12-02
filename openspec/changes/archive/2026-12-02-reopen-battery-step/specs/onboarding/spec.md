# Spec Delta

## MODIFIED Requirements

### Requirement: The battery step explains why the setting matters
Onboarding SHALL hold one step, the battery step, with no step counter, and, on the first launch, no back arrow; opened from Settings it has the back arrow that "The battery step from Settings has a back arrow" says. It SHALL show the heading "Let it run at night" and the text "Android pauses apps in the background to save battery, which can stop overnight downloads before they finish. Overnight downloads only run while your phone is charging."

#### Scenario: The step's text
- **WHEN** the battery step shows on the first launch
- **THEN** it shows "Let it run at night" and the explanation, and no step counter or back arrow

### Requirement: The battery step lists what to do in Android's setting
While Android optimizes or restricts Dewfall's battery use, the battery step SHALL show a card headed "On the next screen" with numbered steps in the words of the phone's Android version, then the note "On some phones the wording is different.", and below the card the button "Open battery setting", with "Skip for now" under it on the first launch. Opened from Settings, the step SHALL show "Open battery setting" alone.

#### Scenario: Steps on Android 15 or later
- **WHEN** on the first launch, the battery step shows on Android 15 or later and Dewfall's battery use isn't Unrestricted
- **THEN** the card lists "Tap App battery usage.", "Tap Allow background usage. Tap the words, not the switch." and "Choose Unrestricted. If it’s greyed out, turn on Allow background usage first.", then the note, above "Open battery setting" and "Skip for now"

#### Scenario: Steps on Android 14
- **WHEN** on the first launch, the battery step shows on Android 14 and Dewfall's battery use isn't Unrestricted
- **THEN** the card lists "Tap App battery usage.", "If you see Allow background usage, tap the words, not the switch." and "Choose Unrestricted. If it’s greyed out, turn on Allow background usage first.", then the note, above the two buttons

#### Scenario: Steps on Android 13
- **WHEN** on the first launch, the battery step shows on Android 13 and Dewfall's battery use isn't Unrestricted
- **THEN** the card lists "Tap App battery usage." and "Choose Unrestricted.", then the note, above the two buttons

#### Scenario: Steps on Android 12
- **WHEN** on the first launch, the battery step shows on Android 12 or 12L and Dewfall's battery use isn't Unrestricted
- **THEN** the card lists "Tap Battery." and "Choose Unrestricted.", then the note, above the two buttons

#### Scenario: Steps on Android 10 or 11
- **WHEN** on the first launch, the battery step shows on Android 10 or 11 and Android optimizes or restricts Dewfall's battery use
- **THEN** the card lists "Tap Not optimized, then All apps.", "Tap Dewfall." and "Choose Don’t optimize, then Done.", then the note, above the two buttons

#### Scenario: Steps opened from Settings
- **WHEN** the battery step opened from Settings shows and Dewfall's battery use isn't Unrestricted
- **THEN** the card lists the version's steps and the note, above "Open battery setting" alone, with no "Skip for now"

### Requirement: The battery step shows when Dewfall can run overnight
The battery step SHALL read Dewfall's battery setting each time it shows, including when the user comes back from Android's Settings app. When Android neither optimizes nor restricts Dewfall's battery use, the step SHALL replace the card of steps with a card headed "Dewfall can run overnight", with a line in the words of the phone's Android version, and, on the first launch, the two buttons with "Finish"; opened from Settings, the step SHALL then show no button. When the setting changes back, the card of steps and its buttons SHALL show again.

#### Scenario: Coming back after choosing Unrestricted
- **WHEN** on the first launch, the user chooses Unrestricted in Android's setting on Android 12 or later and comes back to the app
- **THEN** the battery step shows "Dewfall can run overnight", "Battery use for Dewfall is set to Unrestricted." and "Finish"

#### Scenario: Coming back after choosing Don’t optimize on Android 10 or 11
- **WHEN** on the first launch, the user chooses Don’t optimize in Android's list on Android 10 or 11 and comes back to the app
- **THEN** the battery step shows "Dewfall can run overnight", "Android doesn’t optimize Dewfall’s battery use." and "Finish"

#### Scenario: Coming back without changing it
- **WHEN** on the first launch, the user comes back from Android's Settings app with Dewfall's battery use still optimized or restricted
- **THEN** the battery step still shows the card of steps, "Open battery setting" and "Skip for now"

#### Scenario: Already unrestricted
- **WHEN** on the first launch, the battery step first shows and Dewfall's battery use is already Unrestricted
- **THEN** it shows "Dewfall can run overnight" and "Finish" at once

#### Scenario: Finishing
- **WHEN** the user taps "Finish"
- **THEN** onboarding ends and the inbox shows

## ADDED Requirements

### Requirement: The battery step opens again from Settings
The battery step SHALL also open from Settings' "Battery setting" row, with the same heading, text, cards, "Open battery setting" button and check of the setting as onboarding's step. Opening it from Settings SHALL NOT end or restart onboarding.

#### Scenario: Onboarding unchanged
- **WHEN** onboarding has ended and the user opens the battery step from Settings and leaves it
- **THEN** the next launch shows the inbox, not onboarding

### Requirement: The battery step from Settings has a back arrow
Opened from Settings, the battery step SHALL show a back arrow at its top left, with no step counter, in place of "Skip for now" and "Finish", and no button once Dewfall can run overnight. The back arrow and the back gesture SHALL return to Settings.

#### Scenario: From Settings while optimized
- **WHEN** Dewfall's battery use is optimized and the user taps "Battery setting" in Settings
- **THEN** the step shows the back arrow, the card of steps and "Open battery setting", and no "Skip for now"

#### Scenario: From Settings once unrestricted
- **WHEN** the user taps "Battery setting" in Settings, opens the battery setting, chooses Unrestricted and comes back
- **THEN** the step shows "Dewfall can run overnight" with the version's line, and no button

#### Scenario: Going back
- **WHEN** the battery step opened from Settings shows and the user taps the back arrow or makes the back gesture
- **THEN** Settings shows, with "Settings" selected in the navigation bar

#### Scenario: With a screen reader
- **WHEN** TalkBack moves to the back arrow
- **THEN** it reads "Back" as a button

#### Scenario: Above the mini player
- **WHEN** a video plays in the mini player and the user opens the battery step from Settings
- **THEN** the mini player shows under the step, and "Open battery setting" sits fully above it
