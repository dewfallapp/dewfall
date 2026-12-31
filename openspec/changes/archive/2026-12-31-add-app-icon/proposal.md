# Proposal

## Why

Dewfall has no icon, so launchers and the Android 12+ splash screen show Android's default one, and the media notification shows Media3's generic play icon. The first public release needs an icon that people can find and recognize. Issue [#120](https://github.com/dewfallapp/dewfall/issues/120) asks for it.

## What Changes

- The app gets an adaptive launcher icon, "Night drop": a pale dewdrop on deep green, with a crescent moon cut out of the drop. It is original vector art. It holds no text, no YouTube name and no YouTube logo.
- The icon has a monochrome layer, so launchers with themed icons can tint it with the wallpaper's colors.
- The Android 12+ splash screen shows this icon, in light and dark. Its background stays the launch surface, and nothing delays the launch.
- The media notification shows a small drop with the same moon, instead of Media3's play icon. The download notifications keep Android's download icon.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `app-launch`: adds the launcher icon and its themed version, and the splash screen shows Dewfall's icon.
- `player`: adds the media notification's small icon.

## Impact

- `:app`: three vector drawables, the adaptive icon, `android:icon` in the manifest, the `MissingApplicationIcon` suppression removed, and a unit test, AppIconTest.
- `:core:playback`: one vector drawable and one call in PlaybackService.
- Docs: AGENTS.md's color rule, docs/architecture.md, docs/testing.md's hand checks, docs/design/README.md, and a new folder, docs/design/app-icon/, with the vector sources.
- No new dependency, permission, network call, log line or stored data.
- Out of scope: the 512 px picture for a store listing, which belongs to [#87](https://github.com/dewfallapp/dewfall/issues/87), a mark inside the app's screens, an animated splash icon, and a splash screen icon on Android 10 and 11.
