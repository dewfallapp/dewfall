# Design

## Context

See proposal.md for why. What exists on main at 9b91694b:

- **Two calls, one page.** NewPipeVideoDetails and NewPipeStreamLinks in `:core:youtube` each run `fetchedStreamExtractor`, which builds NewPipeExtractor's stream extractor for the video and calls `fetchPage()`, then read their own parts from it: `videoDetailsOf` reads the title, channel, description, length, publish time, thumbnails and stream type, and `streamLinksOf` reads the audio, video and video-only formats and the HLS manifest. The saved set VIDEO_BIG_BUCK_BUNNY serves both, because they send the same requests.
- **Where the requests happen.** In NewPipeExtractor v0.27.1, `Extractor.fetchPage()` calls `onFetchPage` once and sets `pageFetched` ([Extractor.java L59-L67](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/main/java/org/schabi/newpipe/extractor/Extractor.java#L59-L67)). YoutubeStreamExtractor's `onFetchPage` sends the visionOS client's requests, the web client's requests and the `next` request, and keeps their answers in fields ([YoutubeStreamExtractor.java L827-L850](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/main/java/org/schabi/newpipe/extractor/services/youtube/extractors/YoutubeStreamExtractor.java#L827-L850)). The getters that the layer calls read those fields after `assertPageFetched()`. The only getter work that can send a request is decoding a link with a cipher or the `n` parameter, which fetches YouTube's player code once per process, as docs/architecture.md's static state table says; it happens in whichever call reads the links, today and after this change.
- **Who calls.** PlayerViewModel asks VideoDetailsRepository for the details when the screen opens. `startPlayback`, which the route calls when the screen opens, prepares the player, whose PlaybackResolver asks StreamLinksRepository for the links unless the video plays from its files. Both repositories pass the call to the layer unchanged. The two calls wait for each other on the layer's Mutex, so the second starts only after the first's page arrived. The player asks again for links once after YouTube refuses one (PlaybackService.refreshLinks). Downloads ask for links through the same repository.

## Goals / Non-Goals

**Goals:**

- Opening a video that streams fetches its page once, for the details and the first stream links.
- A second call of the same kind, such as "Try again" or the player's fetch after a refused link, never reads the page that answered the first call. It reads a page that a call of the other kind fetched in between, or it fetches a new page.
- No change to the layer's interfaces, the repositories, the player or the screens.

**Non-Goals:**

- Sharing the page with the subtitle tracks call. Nothing asks for a video's tracks when it opens today. A later task can add SUBTITLE_TRACKS to the calls that share a page.
- Keeping pages longer, or more than one, as a cache of videos the user may open later.
- One combined layer function that returns the details and the links together. See decision 1.

## Decisions

### 1. Share the page inside the layer, not through a new interface

The layer keeps the last fetched page for the other call. Alternatives:

- A new function, such as `videoPage(videoId)` returning details and links, would need a caller that holds both: the video screen would hand links to the player, which makes the screen depend on the player, or the player would read details, the other way round. Or a repository in `:core:data` would have to keep the combined answer for the second caller, which is this same sharing, one module further from the page, with a new interface and new failure rules for "details failed but links didn't". The issue asks for neither dependency.
- Fetching once per call but in parallel doesn't cut the data, and NewPipeExtractor's static state forbids parallel calls (the Mutex).

Inside the layer, the two calls already run one after the other under one Mutex, so the second finds the page that the first kept without any new type outside `:core:youtube`.

### 2. SharedPages keeps one page, read once by each kind of call

A new internal class in `:core:youtube`'s newpipe package:

```kotlin
internal class SharedPages<P : Any>(
    private val scope: CoroutineScope,
    private val sharedBy: Set<YouTubeCall>,
    private val lifetime: Duration = SHARED_PAGE_LIFETIME, // 1 minute
    private val timeSource: TimeSource = TimeSource.Monotonic, // the app passes ElapsedRealtime
) {
    /** The page kept for [videoId] and [country], if [call] hasn't read it yet. Marks it read. */
    fun take(videoId: VideoId, country: String, call: YouTubeCall): P?
    /** Keeps [page], which [call] fetched and reads, in place of any other. */
    fun keep(videoId: VideoId, country: String, call: YouTubeCall, page: P)
}
```

- One entry: the video ID, the country code that the page was asked for, the page, and the calls that read it. `keep` replaces any entry, with only the fetching call as reader.
- `take` returns the page only when the video ID and the country match and `call` isn't among the readers, then adds `call`. Once every call in `sharedBy` has read it, the entry is dropped. Any details or stream links request that doesn't read it drops it too, and a call that doesn't share pages leaves it, whether its own fetch then works or fails, so the page answers only the request right after its fetch, as the spec's "with no other request for details or stream links in between" says (CodeRabbit on PR #298). A different country, such as after the user changed the phone's region, misses, so every request still names the call's country (ADR 0009).
- `keep` starts a timer, a coroutine in `scope` that `delay`s what is left of `lifetime`, counted from when the page was kept, and then drops that entry if it is still the one kept. A new `keep` cancels the last timer. So a page leaves memory a minute of awake time after it was kept, even when no call comes after it; the coroutine timer doesn't count while the phone sleeps. `take` also checks the page's age, under the same lock, on Android's elapsed realtime (`SystemClock.elapsedRealtimeNanos`), a monotonic clock that keeps counting while the phone sleeps and that the user can't set, and treats a page a minute old as gone. So no call reads a page more than a minute old, even if the timer runs late or never runs (CodeRabbit and the reviewer on PR #298). NewPipeYouTube takes that TimeSource, and YouTubeModule passes ElapsedRealtime, a small TimeSource over it in `:core:data`, so `:core:youtube` stays plain Kotlin/JVM. ElapsedRealtime has no unit test, because `:core:data`'s JVM tests can't call SystemClock; SharedPagesTest checks the age rule with TestTimeSource.
- The entry is read and written under a plain lock (`synchronized`), because the timer runs outside the layer's Mutex. The page itself is only used inside a call, which holds the Mutex, as today.
- Generic in the page type, so its unit tests use strings and need no NewPipeExtractor.

The calls: NewPipeVideoDetails and NewPipeStreamLinks take a `SharedPages<StreamExtractor>?` and get their extractor from one function:

```kotlin
internal fun SharedPages<StreamExtractor>?.page(
    videoId: VideoId,
    settings: RequestSettings,
    call: YouTubeCall,
    log: Logger,
): StreamExtractor {
    val country = settings.contentCountry.countryCode
    val kept = this?.take(videoId, country, call)
    if (kept != null) log.debug("Video page shared", LogField.state("call", call))
    return kept
        ?: fetchedStreamExtractor(videoId, settings).also { this?.keep(videoId, country, call, it) }
}
```

It runs inside `calls.run`, so under the Mutex, on the layer's dispatcher, with cancellation and failure mapping as today. A failed or cancelled fetch keeps nothing. A page whose fetch worked is kept before its parts are read, so if the details fail with BROKEN for a missing title, the stream links call still reads the same page instead of fetching it again, as it would get the same answer. A shared page logs one DEBUG line, "Video page shared", with the call, so a hand check can see it; it holds no user data (ADR 0007).

Why the extractor, not the parts it gives: the call that reads a kept page then runs exactly the code it runs today, from `videoDetailsOf` or `streamLinksOf`, so its failures, its "read in part" warning, the visionOS User-Agent that MediaRequests needs, and any decoding of links happen in that call, as today. A details call never reads links that nobody asks for, such as for a video that plays from its files. The cost is memory: the extractor keeps the parsed answers of the page's requests until a minute of awake time has passed, or less, usually only until the player's call a second or two later. No call reads it after a minute, asleep or not.

### 3. One minute

The player's call comes right after the details call when a video opens: both start when the screen opens, and the second waits only for the first's page. A minute leaves room for a slow network or a slow start of the playback service, and is far shorter than a link's life: Big Buck Bunny's saved player answer says `"expiresInSeconds":"21540"`, about six hours, recorded on November 18, 2026. So a shared page's links are at most a minute older than new ones. When the links call comes a minute or more after the fetch, it fetches the page as today. A video restored after process death fetches no links until the user presses play, so it fetches the page again if play comes a minute or more after the details' fetch.

### 4. Refused links and "Try again"

Each kind reads a page once. The player's first links call reads the kept page; its fetch after a refused link is a second STREAM_LINKS call, which misses and fetches a new page. "Try again" on the details is a second VIDEO_DETAILS call, which fetches a new page. That new page is kept for a links call that hasn't read it, so the player's refetch right after a details retry can read it: its links are new.

### 5. Wiring

- NewPipeYouTube's public constructor gains `scope: CoroutineScope`, and builds one `SharedPages<StreamExtractor>(scope, setOf(VIDEO_DETAILS, STREAM_LINKS))` for both calls. NewPipeYouTubeTest, which builds NewPipeYouTube, passes a TestScope, so the timer stays in virtual time.
- YouTubeModule passes ElapsedRealtime as the TimeSource, and the `@ApplicationScope` CoroutineScope that DatabaseModule provides (SupervisorJob with Dispatchers.Default). The timer only waits and drops a reference.
- The tests' YouTubeLayer, which builds the five functions as NewPipeYouTube does, takes `pages: SharedPages<StreamExtractor>? = null`. The recorder and the live check keep null, so each of their calls still sends its own requests: the live check's STREAM_LINKS_BIG_BUCK_BUNNY kind expects the page's requests, which a shared page would skip. Sharing is local logic, which the replay tests check.

## Risks / Trade-offs

- [A call for another video between the two, such as a download's links call, replaces the kept page] → the player's call fetches the page as today. Nothing breaks; only the saving is lost for that open.
- [A download's links call for the same video fetched the page just before the video opens] → the details read that page, and the player's links call fetches again, because the download's call already read the links. Still one fetch fewer than before.
- [The page's parsed answers held until a minute of awake time has passed, longer in real time if the phone sleeps, though never read after a minute] → one page at a time, dropped as soon as both calls read it.
- [A refetch after a refused link can read a page fetched on another network] → YouTube's links name the address that asked for them (the `ip` parameter in the saved player answer), so links from a page fetched on Wi-Fi may be refused on mobile data. That needs three things together: the video screen reopened on a video that already plays, which fetches a page for the details and leaves its links unread; the phone then changes network; and YouTube refuses a link within the minute. The player's one refetch then reads that page and may be refused again, so playback stops with its message and "Try again", which fetches the page anew, as before #181 after any second refusal. The layer can't tell a refetch or a network change from a first call without a new interface, which this change avoids, so it accepts the rare extra "Try again".
- [The live check no longer runs with sharing] → sharing sends no request and can't break with YouTube; the replay tests cover it.

## Testing

- SharedPagesTest (JVM, virtual time): a page fetched by one call is taken by the other once; the fetching call and a second take of the same kind miss; another video or another country misses; it is dropped once both read it, after a minute (not before), and when another page is kept, whose timer is its own. With a TestTimeSource: a page a minute old is gone and one a millisecond younger is read, with a timer that never runs; a timer that starts late, as after a sleep, still drops the page a minute after it was kept. A request that doesn't read the page, for another video or country or a second of the same kind, drops it; a call that doesn't share pages leaves it; a replaced page is gone.
- PageSharingReplayTest, against VIDEO_BIG_BUCK_BUNNY: details then links, and links then details, send the page's requests once, and give the same values as separate calls; a second links call after both read the page fetches it again; a links call more than a minute after the details call fetches again; a details call whose fetch failed, for a private video, keeps nothing, so the links call fetches again; with no SharedPages, each call fetches (today's behavior). To replay a second fetch, the test seeds NewPipeExtractor's nonce generator again before it, so the second page's requests match the saved ones.
- Every existing test stays as it is.
