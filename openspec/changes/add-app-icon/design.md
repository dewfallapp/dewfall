# Design

## Context

See proposal.md for why. The facts below were checked on December 30, 2026.

- Android's [adaptive icon page](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive) asks for layers of 108 x 108 dp and a logo of at least 48 x 48 dp and at most 66 x 66 dp, because a mask never clips the inner 66 x 66 dp. Vector layers are preferred. Themed icons start with Android 13.
- On Android 12 and later, the splash screen draws the launcher icon by default ([splash screen](https://developer.android.com/develop/ui/views/launch/splash-screen)). It draws only the icon's foreground, and larger, when the icon's background is plain and similar to the splash background: a contrast below 2, or close in HSV ([SplashscreenContentDrawer.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android16-release/libs/WindowManager/Shell/src/com/android/wm/shell/startingsurface/SplashscreenContentDrawer.java#653), with the same rule in android12L-release and android13-release). The deep green has a contrast of 8 or more on the light splash backgrounds, so Android draws the whole icon there. In dark mode it is about 2.1 on Android 14 and later, just enough for the whole icon, and about 1.9 on Android 12 and 13, so Android draws the drop alone there. These numbers are computed from the splash backgrounds that #138's hand check measured on API 32 and API 37, with two wallpaper palettes. The drop alone has a contrast of 13 or more on the dark backgrounds. On a light one it would have only about 1.2, but the rule never draws it alone there.
- Media3 1.11.1's [DefaultMediaNotificationProvider](https://github.com/androidx/media/blob/1.11.1/libraries/session/src/main/java/androidx/media3/session/DefaultMediaNotificationProvider.java#L422) has `setSmallIcon(int)`, on the provider and not on its builder.

## Goals / Non-Goals

**Goals:** one drawing that reads at 48 dp, tinted, on the splash screen and, simplified, at 24 dp. A test that ties its colors to the design tokens.

**Non-Goals:** an animated icon, core-splashscreen, a mark inside the app's screens.

## Decisions

- **The drawing.** The maintainer picked "Night drop" from four concepts: dew, and the night it forms in. The drop is 38 dp wide and about 51 dp high in the 108 dp layer, inside the 66 dp safe circle. Its width is below the 48 dp that Android's page asks for, because a drop is narrow. Its height is above it, and the maintainer picked the drawing from a picture that showed it at 48 dp.
- **Colors.** The background is `primary`'s light value, `#26503c`, and the drop is `primary-fixed`, `#bfedd2`. The launcher draws the icon outside the app, so the layers can't read MaterialTheme. AGENTS.md's color rule gets a second exception for these two layers, and AppIconTest checks the copy.
- **The moon is a hole.** The drop is one path with the even-odd fill rule, so the moon shows whatever is behind it. A moon painted in the background's green would be a second shape to keep in step, and wrong where Android draws the foreground alone, as in dark mode on Android 12 and 13.
- **A monochrome layer of its own.** It has the foreground's path in black. Pointing `<monochrome>` at the foreground would work too, because Android tints it, but a separate file carries no brand color. AppIconTest checks that both paths are the same.
- **`mipmap-anydpi`, without `-v26`.** Android's page uses `mipmap-anydpi-v26`. minSdk is 29, so the version qualifier changes nothing. No PNG fallbacks, for the same reason, and no `android:roundIcon`, which the page calls optional.
- **The notification glyph is its own drawable.** Android draws it at 24 dp from the alpha channel only. The launcher's layer has wide margins, so its drop would be tiny there. The glyph fills the 24 dp box with about 2 dp of margin, has a larger moon for its size, and is white. It lives in `:core:playback`, which shows the notification. Overriding Media3's `media3_notification_small_icon` resource was the alternative. The call is explicit and the compiler checks it.
- **The theme stays.** Android picks the launcher icon by default, so `windowSplashScreenAnimatedIcon` isn't needed. core-splashscreen would only add an icon splash screen on Android 10 and 11, which Dewfall doesn't need, since it does no work before the first frame. `windowSplashScreenBehavior` stays unset, so Android may show a splash screen with no icon when something other than the launcher opens the app.
- **Sources.** The SVGs are in docs/design/app-icon/, with a README that says how the vector drawables follow them.

## Risks / Trade-offs

- [The deep green stands out less on a dark wallpaper] → The pale drop carries the icon. The maintainer picked from a picture that showed it on light and dark.
- [The moon fills in at 24 dp] → The hand check looks at the status bar on Android 10 and on API 37.
- [Android's splash rule or a wallpaper's dark surface moves over the limit] → Dark mode then switches between the whole icon and the drop alone, and both read well there.
- [A launcher caches the old icon] → The hand check installs the app fresh.
