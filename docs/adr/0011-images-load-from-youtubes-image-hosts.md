# 0011. Images load with Coil from YouTube's image hosts

## Status

Accepted

## Context

Lists showed a plain box where a video's thumbnail goes, and a circle with the channel's initial where its picture goes (#176). The YouTube layer already returns every size of each image, as links. Compose has no image loader of its own.

The images live on YouTube's image hosts, not on the hosts that the YouTube layer's client allows. AGENTS.md said that network calls go to YouTube through the YouTube layer, and that features reach YouTube only through `:core:data`'s repositories. ADR 0009 says that changing the HTTP client needs a new ADR, and that every request to YouTube asks for British English.

On November 22, 2026, in the coordinating session, the maintainer answered "no I agree with you" to this recommendation: "#176, thumbnails, moves to Phase 6. Thumbnails may load from i.ytimg.com, counted as "YouTube" under the product rule, as long as the YouTube layer supplies the links." On November 26, 2026, in the question dialog of #176's session, the maintainer approved the OpenSpec change list-images, which names the three hosts below, the 64 MiB cache and Coil 3.6.3, and answered that images load on any connection.

## Decision

**Coil 3 loads every image.** Coil is one of the two loaders that Android's guidance names for Compose ([Loading images](https://developer.android.com/develop/ui/compose/graphics/images/loading), checked on November 26, 2026). It is written in Kotlin with coroutines, and it loads links and files through one API. Coil 3.6.3 came out on September 18, 2026, under Apache 2.0. Its only change since 3.6.2 fixes builds with AGP 9.4's R8 ([CHANGELOG at 3.6.3](https://github.com/coil-kt/coil/blob/3.6.3/CHANGELOG.md), checked on November 26, 2026), and the app builds with AGP 9.5.1. The alternatives were Glide, whose Compose artifact has only pre-releases ([Maven Central](https://repo1.maven.org/maven2/com/github/bumptech/glide/compose/), newest 1.0.0-beta11, checked on November 26, 2026), Landscapist, which wraps Coil or Glide or offers a newer engine of its own ([its README](https://github.com/skydoves/landscapist), checked on November 26, 2026), and a hand-written loader, which would have to solve sizing, caching and cancellation again.

**Only YouTube's image hosts.** The app loads an image only from an `https` link with no user info and the default port, whose host is exactly i.ytimg.com, yt3.ggpht.com or yt3.googleusercontent.com. `isYouTubeImageLink` in `:core:model` decides it, next to the list of the three hosts. Exact names, because the saved YouTube responses hold image links on these three only, and a suffix rule would let a forged link reach other Google hosts.

**Two checks.** In `:app`, ImageLinkRule, a Coil interceptor, runs before anything else for every request. It lets a request through only when its data is a link that `isYouTubeImageLink` allows, and fails a `java.io.File` too. So a `file:`, `content:`, `data:` or `android.resource:` link never reaches Coil's own fetchers. It fails any other request with RefusedImageLink, whose message is constant text. Behind it, the image client's ImageHostRule checks each request's URL again, before DNS or a connection.

**A second HTTP client, outside the YouTube layer.** The image client is Dewfall's own OkHttpClient, apart from the layer's: it follows no redirects, keeps no cookies and no cache of its own, sends OkHttp's own User-Agent, and asks for British English with `Accept-Language: en-GB`. It names no country: an image's bytes hold no text, and the image links need no country. OkHttp's User-Agent was kept on purpose: the image hosts don't need the layer's headers, and a client that looks like a browser would claim to be something it isn't. The layer's own client, and ADR 0009's decision about it, stay as they are. The layer's interfaces don't change: it gives the links, and the screens pass them to `:core:ui`.

**The loader.** An App Startup initializer in `:app`, ImageLoaderInitializer, sets Coil's singleton, so the emulator tests, which run under HiltTestApplication, use the same loader as the app. The loader finds no fetcher on its own (`serviceLoaderEnabled(false)`), has only the network fetcher with the image client, keeps up to 64 MiB of images in the app's cache folder, and sets no logger, so no image link reaches a log (ADR 0007).

**The exception to the architecture rule.** Image loads are the one way a feature reaches YouTube without a `:core:data` repository: a screen hands `:core:ui` the links that the layer gave, and `:app`'s loader fetches them. Coil makes no request of its own.

**Previews.** Screenshot references are public, so they never show a real image. Previews give image links on a made-up host, and `:core:ui`'s PreviewImages draws every image as a plain fill of the theme's `primary` color, where the design's public frames show the initial or the plain box. Coil uses that handler only in previews. Screenshots stay off the network for a second reason too: only `:app` has a network fetcher, so `:core:ui` and the feature modules have none on their classpath. A change that moves coil-network-okhttp into another module has to keep it that way.

## Consequences

- Rows show real thumbnails and channel pictures. While an image loads, when it can't, and when there is none, the design's placeholders show.
- If YouTube moves images to another host, rows show placeholders. The live YouTube check fails with IMAGE_HOST_UNKNOWN, and the fix is a host in `:core:model`'s list with its test.
- The app sends image requests straight to the three hosts. PRIVACY.md says what they carry, and that the cache stays on the phone.
- Coil 3.6.3 asks for OkHttp 4.12.0, and the app ships OkHttp 5.5.1. The build resolves one OkHttp, and the hand check loads real images through it.
- Thumbnails of downloaded videos stay on the phone only while the cache holds them. #256 tracks keeping them, and the image files it saves will need ImageLinkRule to allow them, with a note here.
- Changing the hosts, the loader or the image client needs a note here or a new ADR.

## Note, November 30, 2026: saved thumbnails, #256

The maintainer approved the OpenSpec change offline-thumbnails on November 30, 2026, in the coordinating session's question dialog. A finished download now keeps one size of its thumbnail in its folder, as ADR 0010's note of today says, and the inbox's and the Downloads screen's rows show it first. Two rules above change, and the rest stay:

- **One kind of File passes ImageLinkRule.** A `java.io.File` passes only when its path is absolute, has no `.` or `..` part, and is exactly `<downloads root>/<one folder>/thumbnail`, as DownloadFiles' `isThumbnail` decides from the path alone, never the disk. Every other File fails, and every string or URI is judged as before, so a `file:` link fails even when it names a saved thumbnail: only a row's File opens one. The rule finds the downloads' folder lazily, on Dispatchers.IO, and only for a File request, because reading `noBackupFilesDir` creates it. Coil reads the file with FileUriFetcher, which `addCommonComponents` adds in [RealImageLoader.kt at 3.6.3](https://github.com/coil-kt/coil/blob/3.6.3/coil-core/src/commonMain/kotlin/coil3/RealImageLoader.kt), after FileMapper, which the JVM components add in [RealImageLoader.jvmCommon.kt at 3.6.3](https://github.com/coil-kt/coil/blob/3.6.3/coil-core/src/jvmCommonMain/kotlin/coil3/RealImageLoader.jvmCommon.kt). Neither depends on the service loader, and mapping happens inside EngineInterceptor, after ImageLinkRule (checked on November 30, 2026).
- **The image client also serves the download job.** `:app` keeps one image client, `sharedImageClient`, which Coil's network fetcher uses and which ImageCallsModule provides to Hilt as `@ImageCalls`, a qualifier in `:core:data`. `:core:download`'s ThumbnailSaver makes its one request per download through it, only to i.ytimg.com, the thumbnails' host, as `isYouTubeThumbnailLink` in `:core:model` decides, so the request passes ImageHostRule, follows no redirect, keeps no cookies and asks for `en-GB`, with a 30-second limit on the whole call. It is still the one way to YouTube outside the YouTube layer, and it still loads only links that the layer gave.
- **Which size.** ThumbnailSaver picks with `forWidth`, the rows' function, for `imageWidthPx(72, 2, density)`: the row's box at twice the default font size, because "Starting in Android 14, the system supports font scaling up to 200%" ([Android 14 features](https://developer.android.com/about/versions/14/features#non-linear-font-scaling), checked on November 30, 2026). `imageWidthPx` and the box's width moved to `:core:model`, so the row and the saver share them. A saved image picked for the screen's density at download time may look slightly stretched if the user later makes the display size larger.
- **Falling back.** RemoteImage shows the saved file first, and when Coil reports an error for it, such as a save that failed and left no file, it loads the links as any other row does.
- **The emulator tests.** FakeImageCallsModule replaces the download job's image calls, never Coil's, so no emulator test may show a screen with an image link on YouTube's hosts.
