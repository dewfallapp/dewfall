# App icon

Dewfall's icon is "Night drop": a pale dewdrop on deep green, with a crescent moon cut out of it. Dew forms quietly overnight and is there in the morning, the same way new videos arrive in the app. The maintainer picked it from four concepts on December 30, 2026 ([#120](https://github.com/dewfallapp/dewfall/issues/120)).

It is original vector art. It holds no text, no YouTube name and no YouTube logo, and never may.

## Files

These SVGs are the sources. Each one has an Android vector drawable with the same path and color. When you change one, change the other in the same pull request.

| Source | Drawable | Color |
|---|---|---|
| background.svg | app/src/main/res/drawable/ic_launcher_background.xml | `primary`, light |
| foreground.svg | app/src/main/res/drawable/ic_launcher_foreground.xml | `primary-fixed` |
| monochrome.svg | app/src/main/res/drawable/ic_launcher_monochrome.xml | Black. The launcher tints it |
| notification.svg | core/playback/src/main/res/drawable/ic_notification_playback.xml | White. Android uses only its alpha |

notification.svg is white on transparent, so open it on a dark background.

app/src/main/res/mipmap-anydpi/ic_launcher.xml puts the first three together. AppIconTest, in `:app`'s unit tests, checks the two colors against the [design tokens](../claude-design/design-system/tokens.json).

## Rules of the drawing

- The three launcher layers are 108 x 108 dp. Launchers cut them into their own shape, and only the middle 66 x 66 dp is always safe ([Adaptive icons](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive), checked on December 30, 2026). The drop stays inside a circle of that size.
- The drop is 38 dp wide and about 51 dp high. Android asks for at least 48 x 48 dp. The width is below that, because a drop is narrow.
- The moon is a hole, not a green shape. Android's splash screen sometimes draws the foreground without the background, as [architecture.md](../../architecture.md#the-theme) explains.
- The notification's drop is a separate drawing for 24 dp, with a smaller margin and a larger moon.
