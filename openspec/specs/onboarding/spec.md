# onboarding Specification

## Purpose
Defines what the app shows on its first launch before the inbox: the battery step, which explains why Android can stop overnight downloads, sends the user to Android's battery setting for Dewfall, and checks that setting.

## Requirements

### Requirement: Onboarding shows on first launch until it ends
On a launch while onboarding hasn't ended, the app SHALL show onboarding instead of the inbox and the navigation bar. Onboarding SHALL end only when the user taps "Finish" or "Skip for now". The app SHALL remember on the phone that it ended, and SHALL then show the inbox and never show onboarding at launch again.

#### Scenario: First launch
- **WHEN** the user opens the app for the first time
- **THEN** the battery step shows, with no navigation bar, and the inbox doesn't show

#### Scenario: Skipping
- **WHEN** the user taps "Skip for now"
- **THEN** the inbox shows with the navigation bar

#### Scenario: Launch after onboarding ended
- **WHEN** the user opens the app after tapping "Finish" or "Skip for now" on an earlier launch
- **THEN** the inbox shows, and the battery step doesn't

#### Scenario: Leaving before it ends
- **WHEN** the user leaves the app from the battery step with the back gesture, or the app's process ends, before tapping "Finish" or "Skip for now"
- **THEN** the battery step shows again at the next launch

#### Scenario: Rotating the phone
- **WHEN** the phone rotates or the window changes size while the battery step shows
- **THEN** the battery step stays, as it was

### Requirement: The battery step explains why the setting matters
Onboarding SHALL hold one step, the battery step, with no step counter and no back arrow. It SHALL show the heading "Let it run at night" and the text "Android pauses apps in the background to save battery, which can stop overnight downloads before they finish. Overnight downloads only run while your phone is charging."

#### Scenario: The step's text
- **WHEN** the battery step shows
- **THEN** it shows "Let it run at night" and the explanation, and no step counter or back arrow

### Requirement: The battery step lists what to do in Android's setting
While Android optimizes or restricts Dewfall's battery use, the battery step SHALL show a card headed "On the next screen" with numbered steps in the words of the phone's Android version, then the note "On some phones the wording is different.", and below the card the buttons "Open battery setting" and "Skip for now".

#### Scenario: Steps on Android 15 or later
- **WHEN** the battery step shows on Android 15 or later and Dewfall's battery use isn't Unrestricted
- **THEN** the card lists "Tap App battery usage.", "Tap Allow background usage. Tap the words, not the switch." and "Choose Unrestricted. If it’s greyed out, turn on Allow background usage first.", then the note, above "Open battery setting" and "Skip for now"

#### Scenario: Steps on Android 14
- **WHEN** the battery step shows on Android 14 and Dewfall's battery use isn't Unrestricted
- **THEN** the card lists "Tap App battery usage.", "If you see Allow background usage, tap the words, not the switch." and "Choose Unrestricted. If it’s greyed out, turn on Allow background usage first.", then the note, above the two buttons

#### Scenario: Steps on Android 13
- **WHEN** the battery step shows on Android 13 and Dewfall's battery use isn't Unrestricted
- **THEN** the card lists "Tap App battery usage." and "Choose Unrestricted.", then the note, above the two buttons

#### Scenario: Steps on Android 12
- **WHEN** the battery step shows on Android 12 or 12L and Dewfall's battery use isn't Unrestricted
- **THEN** the card lists "Tap Battery." and "Choose Unrestricted.", then the note, above the two buttons

#### Scenario: Steps on Android 10 or 11
- **WHEN** the battery step shows on Android 10 or 11 and Android optimizes or restricts Dewfall's battery use
- **THEN** the card lists "Tap Not optimized, then All apps.", "Tap Dewfall." and "Choose Don’t optimize, then Done.", then the note, above the two buttons

### Requirement: "Open battery setting" opens Android's page for Dewfall
"Open battery setting" SHALL open, in Android's Settings app, the page where the listed steps start: Android's App info page for Dewfall on Android 12 and later, and Android's list of battery optimization on Android 10 and 11. If the phone has no such page, it SHALL open the other one, and if it has neither, the battery step SHALL stay as it is. The app SHALL ask for no permission to do this.

#### Scenario: Opening the page
- **WHEN** the user taps "Open battery setting" on Android 12 or later
- **THEN** Android's App info page for Dewfall opens

#### Scenario: Opening the list on Android 10 or 11
- **WHEN** the user taps "Open battery setting" on Android 10 or 11
- **THEN** Android's list of battery optimization opens

#### Scenario: A phone without the page
- **WHEN** the user taps "Open battery setting" and the phone has neither page
- **THEN** the battery step stays as it is, and the app doesn't crash

### Requirement: The battery step shows when Dewfall can run overnight
The battery step SHALL read Dewfall's battery setting each time it shows, including when the user comes back from Android's Settings app. When Android neither optimizes nor restricts Dewfall's battery use, the step SHALL replace the card of steps with a card headed "Dewfall can run overnight", with a line in the words of the phone's Android version, and the two buttons with "Finish". When the setting changes back, the card of steps and its buttons SHALL show again.

#### Scenario: Coming back after choosing Unrestricted
- **WHEN** the user chooses Unrestricted in Android's setting on Android 12 or later and comes back to the app
- **THEN** the battery step shows "Dewfall can run overnight", "Battery use for Dewfall is set to Unrestricted." and "Finish"

#### Scenario: Coming back after choosing Don’t optimize on Android 10 or 11
- **WHEN** the user chooses Don’t optimize in Android's list on Android 10 or 11 and comes back to the app
- **THEN** the battery step shows "Dewfall can run overnight", "Android doesn’t optimize Dewfall’s battery use." and "Finish"

#### Scenario: Coming back without changing it
- **WHEN** the user comes back from Android's Settings app with Dewfall's battery use still optimized or restricted
- **THEN** the battery step still shows the card of steps, "Open battery setting" and "Skip for now"

#### Scenario: Already unrestricted
- **WHEN** the battery step first shows and Dewfall's battery use is already Unrestricted
- **THEN** it shows "Dewfall can run overnight" and "Finish" at once

#### Scenario: Finishing
- **WHEN** the user taps "Finish"
- **THEN** onboarding ends and the inbox shows

### Requirement: The battery step stays on the phone
The battery step SHALL send nothing anywhere and SHALL ask for no permission. Whether onboarding ended SHALL be kept only on the phone, out of Android's backups and device transfers like the app's other data.

#### Scenario: No network and no permission
- **WHEN** the battery step shows, opens Android's setting and checks it
- **THEN** the app makes no network request and shows no permission dialog

### Requirement: The battery step fits every screen
The battery step SHALL draw edge to edge with no text or button under the system bars or the display cutout, in light, dark and dynamic color, and its text and buttons SHALL scroll into view at the largest font size.

#### Scenario: Largest font
- **WHEN** the battery step shows at the largest font size
- **THEN** every line of its text and every button can be scrolled into view, and none is cut off
