# app-launch Specification

## Purpose

Defines the app's launcher icon, and how the launch window and Android 12+ splash screen look before the first frame draws, so startup matches Dewfall's light, dark, and dynamic colors.

## Requirements

### Requirement: Launch window matches Dewfall's surface on Android 10 and 11
On Android 10 and 11, where dynamic color is not available, the launch window background before the first frame SHALL match Dewfall's `surface` color token: `#F5FBF2` in light mode and `#101411` in dark mode.

#### Scenario: Opening in light mode on Android 10 or 11
- **WHEN** the user launches the app in light mode on Android 10 or 11
- **THEN** the launch window before the first frame uses `#F5FBF2`

#### Scenario: Opening in dark mode on Android 10 or 11
- **WHEN** the user launches the app in dark mode on Android 10 or 11
- **THEN** the launch window before the first frame uses `#101411`

### Requirement: Launch window follows dynamic color on Android 12 and later
On Android 12 and later, the launch window background before the first frame SHALL follow the device's dynamic color palette in light and dark mode. On Android 14 and later it SHALL match the system dynamic `surface` color exactly. On Android 12 and 13 it SHALL use the closest platform dynamic neutral-variant tone.

#### Scenario: Opening in light mode on Android 14 or later
- **WHEN** the user launches the app in light mode on Android 14 or later
- **THEN** the launch window background uses the device's light dynamic surface color

#### Scenario: Opening in dark mode on Android 14 or later
- **WHEN** the user launches the app in dark mode on Android 14 or later
- **THEN** the launch window background uses the device's dark dynamic surface color

#### Scenario: Opening on Android 12 or 13
- **WHEN** the user launches the app on Android 12 or 13 in light or dark mode
- **THEN** the launch window background follows the wallpaper's dynamic neutral-variant palette rather than platform grey or Dewfall's static palette

#### Scenario: Changing the wallpaper
- **WHEN** the user changes the device wallpaper on Android 12 or later and cold-starts the app
- **THEN** the launch window background reflects the new wallpaper's palette

### Requirement: Android 12+ splash screen background matches the launch window
On Android 12 and later, the system splash screen background SHALL match the launch window's dynamic surface color in light and dark mode. When the user opens the app from a launcher, the splash screen SHALL show Dewfall's drop and its moon, on the icon's own green or, where Android leaves that out, on the dark surface color. The app SHALL add no branding image and no artificial launch delay.

#### Scenario: Cold start in light mode on Android 12 or later
- **WHEN** the user cold-starts the app from a launcher in light mode on Android 12 or later
- **THEN** the system splash screen shows Dewfall's drop and moon on the icon's green, fills its background with the light dynamic surface color and transitions into the first screen without flashing platform grey

#### Scenario: Cold start in dark mode on Android 12 or later
- **WHEN** the user cold-starts the app from a launcher in dark mode on Android 12 or later
- **THEN** the system splash screen shows Dewfall's drop and moon, with or without the icon's green, fills its background with the dark dynamic surface color and transitions into the first screen without flashing platform grey

### Requirement: Launch window status bar matches the theme on Android 10 and 11
Before the app draws its first frame on Android 10 and 11, the launch window's status bar background SHALL match Dewfall's `surface` color instead of the platform's default grey or black, with dark status bar icons in light mode and light status bar icons in dark mode. The launch window SHALL NOT request dark navigation bar icons over a black navigation bar.

#### Scenario: Launch window bar contrast in light mode on Android 10 or 11
- **WHEN** the user launches the app in light mode on Android 10 or 11
- **THEN** the launch window shows dark status bar icons on `#F5FBF2`, and navigation bar icons stay light on the platform's black navigation bar until edge-to-edge takes over

#### Scenario: Launch window bar contrast in dark mode on Android 10 or 11
- **WHEN** the user launches the app in dark mode on Android 10 or 11
- **THEN** the launch window shows light status bar icons on `#101411`

### Requirement: Window fallback and task background match the launch surface
The application window theme's background color SHALL match the launch surface color across all supported Android versions and light, dark, and dynamic themes, so multi-window resizing and Recents use the same surface color instead of platform grey.

#### Scenario: Resizing in multi-window
- **WHEN** the user resizes the app window in split screen or freeform mode
- **THEN** any unfilled window area behind the resizing surface shows the theme's surface color instead of platform grey

#### Scenario: Viewing the app in Recents
- **WHEN** the user views or reopens the app from Recents
- **THEN** the task's background color matches the light, dark, or dynamic surface color instead of platform grey

### Requirement: The app has its own launcher icon
The app SHALL give launchers an icon of its own: a pale dewdrop on deep green, with a crescent moon cut out of the drop. The drop SHALL stay whole under every icon shape that Android allows. The icon SHALL hold no text, no YouTube name and no YouTube logo. On Android 13 and later, the icon SHALL offer a one-color version, which a launcher with themed icons tints with the wallpaper's colors.

#### Scenario: Finding the app
- **WHEN** the user looks at the home screen or the app drawer
- **THEN** Dewfall shows its dewdrop icon, not Android's default icon, in the launcher's icon shape with the drop whole

#### Scenario: Themed icons
- **WHEN** the user turns on themed icons in a launcher that supports them, on Android 13 or later
- **THEN** Dewfall's icon shows the drop and the moon in the launcher's two theme colors
