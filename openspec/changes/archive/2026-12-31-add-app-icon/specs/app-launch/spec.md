# Spec Delta

## ADDED Requirements

### Requirement: The app has its own launcher icon
The app SHALL give launchers an icon of its own: a pale dewdrop on deep green, with a crescent moon cut out of the drop. The drop SHALL stay whole under every icon shape that Android allows. The icon SHALL hold no text, no YouTube name and no YouTube logo. On Android 13 and later, the icon SHALL offer a one-color version, which a launcher with themed icons tints with the wallpaper's colors.

#### Scenario: Finding the app
- **WHEN** the user looks at the home screen or the app drawer
- **THEN** Dewfall shows its dewdrop icon, not Android's default icon, in the launcher's icon shape with the drop whole

#### Scenario: Themed icons
- **WHEN** the user turns on themed icons in a launcher that supports them, on Android 13 or later
- **THEN** Dewfall's icon shows the drop and the moon in the launcher's two theme colors

## MODIFIED Requirements

### Requirement: Android 12+ splash screen background matches the launch window
On Android 12 and later, the system splash screen background SHALL match the launch window's dynamic surface color in light and dark mode. When the user opens the app from a launcher, the splash screen SHALL show Dewfall's drop and its moon, on the icon's own green or, where Android leaves that out, on the dark surface color. The app SHALL add no branding image and no artificial launch delay.

#### Scenario: Cold start in light mode on Android 12 or later
- **WHEN** the user cold-starts the app from a launcher in light mode on Android 12 or later
- **THEN** the system splash screen shows Dewfall's drop and moon on the icon's green, fills its background with the light dynamic surface color and transitions into the first screen without flashing platform grey

#### Scenario: Cold start in dark mode on Android 12 or later
- **WHEN** the user cold-starts the app from a launcher in dark mode on Android 12 or later
- **THEN** the system splash screen shows Dewfall's drop and moon, with or without the icon's green, fills its background with the dark dynamic surface color and transitions into the first screen without flashing platform grey
