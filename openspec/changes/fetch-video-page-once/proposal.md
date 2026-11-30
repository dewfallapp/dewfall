# Proposal

## Why

Opening a video that streams sends two calls to the YouTube layer: the video details call, for the video screen, and the stream links call, for the player. Each makes NewPipeExtractor fetch the video's page, five requests of about 0.5 to 0.7 MB in all, as docs/architecture.md's "Network access" says. So opening a video spends 1 to 1.4 MB before the video's own bytes, and because the layer runs one call at a time behind its Mutex, the picture starts only after both pages arrived. docs/vision.md names people with slow or expensive mobile data, so [#181](https://github.com/dewfallapp/dewfall/issues/181) asks that opening a video fetch its page once.

## What Changes

- **One page for both calls.** When the details call or the stream links call fetches a video's page, the YouTube layer keeps that page in memory for a short time. The other of the two calls, for the same video and the same country, reads its answer from the kept page instead of fetching it again. So opening a video that streams fetches its page once: five requests instead of ten, and the picture no longer waits for a second page.
- **Each kind of call reads a page once.** A kept page answers at most one details call and one stream links call, counting the call that fetched it. A second call of the same kind never reads the page that answered the first: it reads a page that only the other call has read, or fetches one. So "Try again" on the details, and the player's fetch of new links after YouTube refuses one, never get an old answer.
- **A short time.** The layer keeps one page at a time, and drops it once both calls read it, when it keeps another video's page, or one minute after it fetched it. A stream links call that comes later, such as when a video restored after process death waits for the user to press play, fetches the page as today.
- **Stream links' expiry.** A kept page's links are at most a minute older than new ones would be. YouTube's links last hours (Big Buck Bunny's links in the saved responses expire about six hours after they were recorded), so this changes nothing for the player or downloads, which read `expiresAt` as before.
- **No interface change.** The layer's five interfaces, the repositories, the video screen and the player stay as they are. The screen doesn't depend on the player, nor the player on the screen: they share the page only inside the YouTube layer, which already runs both calls.
- **Privacy.** The kept page holds the video's details and stream links in the app's memory for at most a minute. Nothing is written to disk, logged or sent anywhere new. The player spec's list of copies gains this one.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `player`: a new requirement, "Opening a video fetches its page once", which also says that asking again for the details or the links, such as after YouTube refused a link, fetches the page again; and the list of copies that "Video details stay private" allows gains the kept page.

## Impact

- `:core:youtube`: a new internal class, SharedPages, which keeps the last fetched page with the calls that read it, and drops it on a timer. NewPipeVideoDetails and NewPipeStreamLinks read the page through it. NewPipeYouTube takes a CoroutineScope for the timer. Unit tests of SharedPages, and replay tests against the saved Big Buck Bunny set that count the requests.
- `:core:data`: YouTubeModule passes the app's ApplicationScope to NewPipeYouTube.
- No change to `:core:playback`, `:core:download`, the feature modules, the database or any dependency.
- Docs: docs/architecture.md's "Network access", "Stream links", "How a call runs", "What each function sends" and "How Hilt provides the layer"; dated notes in ADR 0008 and ADR 0009; docs/testing.md's saved responses and live check; a line for #181 in docs/roadmap.md's Phase 7.
- One pull request, which closes #181 and archives this change as its last commit.

## The maintainer's answers

1. November 30, 2026, in the coordinating session's question dialog. The question, word for word: "The maintainer subagent won't accept OpenSpec approvals that I give for you, because AGENTS.md says only your own words count. #65 is blocked, and #59 and #181 will hit the same thing. Do you approve these three spec changes yourself? (1) #65 keep-videos at 614f0e57: the Keep design you already approved, plus the time each video was kept, stored on the phone only and never backed up; the spec text moves into the cleanup, player and downloads areas; PRIVACY.md lists kept videos; the mark leaves the phone only in an export file you choose. (2) #181 fetch-video-page-once: a fetched video page stays in memory up to a minute, so opening a video fetches it once (about half the data). (3) #59 addition: the overnight check carries on from the channel where Android stopped it, so each channel is asked once per check." Answer: "Approve all three (Recommended)". This is the approval that AGENTS.md's "Spec first" asks for, item (2).
2. November 30, 2026, in the coordinating session's question dialog, after the reviewer found one sentence too strong. The question, word for word: "#181: approve the revised wording of fetch-video-page-once (commit ce9c26aa)? A second request for details or links never reuses the page that answered the first; it may read a page that only the other request has read (e.g. a details request just fetched it), or fetch one. Behaviour unchanged." Answer: "Approve (Recommended)".
