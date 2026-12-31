# Testing

This file explains how Dewfall is tested: which kinds of tests exist, what each one covers, and which CI workflow runs them. Read it before writing tests or changing a workflow.

## Test layers

### Fast tests

Fast tests run on every change. They cover:

- Reducers.
- Use cases.
- Repositories with fake data sources, and the database's repositories with fake DAOs.
- The YouTube layer against saved responses.
- The Takeout reader against made-up files. See [The Takeout import](#the-takeout-import).
- The database's column converters and its merge rule for saved videos. The Room queries themselves run on an emulator, as [Database tests](#database-tests) explains.
- The theme against the design tokens. [architecture.md](architecture.md#the-theme) explains the check.
- Dewfall's lint checks, with lint-tests. See [Dewfall's lint checks](#dewfalls-lint-checks).
- Background jobs.
- Screenshot tests of each screen, in light, dark and large font, and in dynamic color with a fixed wallpaper. See [Screenshot tests](#screenshot-tests).

Unit tests never touch the network.

### Slow tests

Slow tests are emulator tests of the main flows, such as search then play, and download then play offline, the database's DAO tests and migration tests, which run against the phone's own SQLite, and the download engine's tests of its workers, which need a real Android. See [Emulator tests](#emulator-tests), [Database tests](#database-tests), [Database migration tests](#database-migration-tests) and [Download engine tests](#download-engine-tests).

### Benchmarks

Benchmarks for startup and scrolling run on a real phone before each release.

## CI workflows

The project uses four GitHub Actions workflows, plus Renovate's weekly update pull requests, which workflow 1 tests.

1. **Every pull request.** Formatting, lint, unit tests, screenshot tests, checks that the database schema files are committed and that released ones don't change, and a debug build. Branch protection blocks merging when any of them fail. A second job builds the release APK. Branch protection doesn't enforce it, but it has to pass too.
2. **Every merge to main.** Everything above, plus the emulator tests, and a nightly APK.
3. **Daily schedule.** The YouTube layer runs against real YouTube and opens an issue when something breaks. It never blocks pull requests. See [The daily YouTube check](#the-daily-youtube-check).
4. **Version tag.** A signed release build, changelog, checksums, and a GitHub release.
5. **Weekly.** Renovate opens dependency update pull requests, and workflow 1 tests them. See [Dependency updates](#dependency-updates).

### The pull request workflow

Workflow 1 is .github/workflows/pull-request.yml. It runs two jobs, Checks and Release build. Checks runs the all-checks command from [AGENTS.md](../AGENTS.md#commands): formatting, detekt, Android Lint with the Android API check, unit tests, [screenshot tests](#screenshot-tests), and a debug build. After the build, it checks that the Room schemas are committed, runs scripts/check_released_schemas.py, which keeps [released schema files](#database-migration-tests) from changing, and runs scripts/scan_screenshot_tests.py on the screenshot test folders. The [database migration tests](#database-migration-tests) need an emulator, so the emulator tests workflow runs them, also on pull requests that change the database.

- Checks also runs on every pull request in the merge queue, and both jobs run on every push to main. The runs on main fill the Gradle cache, which pull request runs and the other workflows only read. Workflow 2 runs the emulator tests, as [The emulator tests workflow](#the-emulator-tests-workflow) describes. The nightly APK isn't built yet.
- It adds `--continue` to the command, so one run reports every failing check.
- It installs the Android SDK packages the build needs, and turns off AGP's automatic SDK downloads, so a missing package fails the build.
- After the Gradle command, a step fails when the build changed or added files in core/database/schemas/. It runs even when the Gradle command failed. See [Database migration tests](#database-migration-tests).
- When the job fails, it uploads the build/reports/ folder of every project as an artifact called reports, kept for 7 days. The artifact also holds each module's build/intermediates/debug/testDebugScreenshotTestDefaultTestSuite/results/ folder, with the new and diff images of the screenshot tests, which their report names but doesn't hold.
- It caches Gradle with setup-gradle's basic caching, which is MIT licensed, because the default, enhanced caching, loads a proprietary component ([DISTRIBUTION.md](https://github.com/gradle/actions/blob/v6.4.0/DISTRIBUTION.md)).
- The Release build job runs `./gradlew :app:assembleRelease` beside Checks. R8 fails that build when a library names a class that Android doesn't have and no rule covers, which a dependency update can bring. Then the job searches the APK for the text of the one debug line and of three info lines, which [ADR 0007](adr/0007-how-the-app-logs.md)'s R8 rule must have removed, and of one warning, which must be there. It looks for text, not calls, because without the rule R8 inlines the calls, and a count of them finds none either way. Last, it runs `checkReleaseApkLicenses` on the APK, as [The license checks](#the-license-checks) says. When it fails, it uploads R8's missing_rules.txt, if R8 wrote one. It only reads the Gradle cache. It can't see what breaks only when the app runs. [Checking a release build by hand](#checking-a-release-build-by-hand) covers that.
- A repository ruleset named main protects the branch. It requires a pull request, allows only merge commits, and requires the check named Checks to pass on the pull request and again in GitHub's [merge queue](https://docs.github.com/en/pull-requests/how-tos/merge-and-close-pull-requests/merging-a-pull-request-with-a-merge-queue). The queue tests each pull request on the newest main, together with the ones ahead of it, so a branch doesn't need to be up to date with main. Release build and the emulator tests don't run in the queue. They run on the pull request, the emulator tests only for some changes, and both run on main after the merge. The ruleset blocks force pushes and deletion, and nobody can bypass it, maintainers included. The ruleset requires the check by its name, so renaming the job blocks merging until the ruleset is updated.
- The repository allows only GitHub's own actions and gradle/actions/setup-gradle, and requires every action to be pinned to a full commit SHA. A new action needs the allow list changed in the repository settings first.

### The merge queue

AGENTS.md says when a pull request may enter the queue. Add it with this command, with its number and the full SHA of the commit that got "Verdict: Merge":

```bash
gh api graphql -f id="$(gh pr view <number> --json id --jq .id)" -f sha=<commit> -f query='
  mutation($id: ID!, $sha: GitObjectID!) {
    enqueuePullRequest(input: {pullRequestId: $id, expectedHeadOid: $sha}) {
      mergeQueueEntry { position state }
    }
  }'
```

GitHub refuses it when the pull request's head is another commit. `gh pr merge` doesn't work here: it turns on auto-merge even when every check has passed, and the repository doesn't allow auto-merge. This is a bug in gh ([cli/cli#13398](https://github.com/cli/cli/issues/13398)), still open on December 31, 2026. "Merge when ready" on the website also adds a pull request, but don't rely on it to check the commit. Compare the head yourself first.

### The daily YouTube check

Workflow 3 is .github/workflows/daily-youtube-check.yml. Every day at 01:43 UTC, 07:43 in Dhaka, it runs the live check of the YouTube layer against real YouTube, and keeps one GitHub issue for each kind of failure. GitHub delays or drops scheduled runs when it is busy, most of all at the start of each hour ([schedule](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#schedule)), so it runs well away from it. It never runs on pull requests and never blocks merging. To start a run now:

```
gh workflow run daily-youtube-check.yml
```

#### What it checks

The Gradle task `:core:youtube:liveYouTubeCheck` runs the check. Its code is in the `newpipe.live` package of `:core:youtube`'s tests, next to the recorder, and never runs in `./gradlew test`. It makes every saved set's call, one at a time, through one layer for the whole run, as the app does. Then it gets Big Buck Bunny's stream links. A new saved set, such as the three of subtitles, joins the check on its own. Each call is a kind, and each kind passes or fails. In the workflow, a kind can also be skipped.

| Kind | Passes when |
|---|---|
| Every saved set | The call ends as SavedSet expects, and sends the requests that the set lists, leaving out sw.js_data. A success logs no warning. VIDEO_BIG_BUCK_BUNNY must succeed, so any failure fails it, UNAVAILABLE included, apart from BLOCKED and NETWORK, which work as [Calls that can't be checked](#calls-that-cant-be-checked) says. |
| SEARCH_NASA | A channel with NASA in its name, and at least one ordinary video |
| VIDEO_BIG_BUCK_BUNNY | Its title, the Blender Foundation's channel, the length 10:35, the exact publish time, and not live |
| UPLOADS_NASA and UPLOADS_AGE_RESTRICTED | The channel's own videos, at least one, with ChannelUploads' promises kept: no Short, no video twice, and newest first |
| UPLOADS_JAWED | One video, "Me at the zoo", 19 seconds long |
| SUBTITLES_ME_AT_THE_ZOO | A written English and a written German track, other tracks allowed. A track counts by its language, whatever region its tag adds. The lines of both read clean: each has text, ends after it starts, starts within the video's 19 seconds, comes in order, and has no markup and no character reference left. The English lines mention the elephants. |
| SUBTITLES_TEARS_OF_STEEL | At least 20 written tracks, one of them in Hebrew, and an auto-generated English track. Every track's tag is BCP 47 as Locale writes it, so he, not iw. At least 50 auto-generated lines, which read clean as above, within the film's 12:14, and none starts by repeating the last row of the line before it, as WebVTT's rolling cues do. Lines may overlap. |
| SUBTITLES_AUTO_DUBBED | At least one auto-generated track, and every auto-generated track in English, the video's language, as en or with a region, such as en-US, which YouTube sometimes lists too. A machine translation made from the video's AI-dubbed audio fails it. |
| The other saved sets | Only how the call ends, and its requests |
| STREAM_LINKS_BIG_BUCK_BUNNY | The requests of video details. An audio-only and a video-only MP4 format with known lengths, an HLS manifest, and every link HTTPS to googlevideo.com. The links work for at least another hour. An audio-only and a video-only link each answer a GET for their first KiB, with a Range header, with 206, the format's length as the total in Content-Range, and the bytes asked for. |
| NOTHING_CHECKED | At least one other kind wasn't skipped |

- Requests are compared by their Endpoint names, not in full. The web client's version, which the check reads from sw.js_data on every run, changes with YouTube's releases, and visitor data and nonces change on every request, so a full comparison would fail every day. The replay tests already pin the exact requests of each NewPipeExtractor version.
- A success that logs "YouTube answer read in part" fails with READ_IN_PART. A part that NewPipeExtractor can't read is often the first sign that YouTube changed its answers.
- The ranged GETs send the User-Agent of the client that made each link, as [Network access](architecture.md#network-access) describes.
- Each call's duration is logged, but never fails the check.

#### Calls that can't be checked

A call that fails with NETWORK is made again once, 30 seconds later. A ranged GET that fails with an IOException is retried the same way.

By default the check skips nothing. A call that YouTube blocks fails its kind with the reason RUNNER_BLOCKED, and a call that still fails with NETWORK after its retry fails its kind with the reason NETWORK. The task then exits with an error. A run by hand works this way, because it exists to check what the runners can't reach, and a run that skipped those calls would prove nothing.

YouTube blocks some calls from GitHub's runners, as [the probe](#youtube-blocks-the-runners-video-calls) below found, so the workflow passes `-PliveCheckSkipUnreachable=true`. Then those kinds are skipped instead, with the same reasons. A skipped kind opens no issue and comments on none, so a lasting block doesn't add a comment every day. A blocked call that YouTube answers on a later run is checked in full, as usual. With skipping on, skipped calls fail the check only when nothing could be checked: when every call is skipped, the kind NOTHING_CHECKED fails with EVERY_CALL_SKIPPED.

#### Results

The check writes core/youtube/build/live-youtube-check/results.txt, with one line for each kind: its name, then PASSED, SKIPPED or FAILED, and for the last two a reason and any fields. Every word is an enum name, a field name or a number. For example:

```
VIDEO_BIG_BUCK_BUNNY SKIPPED RUNNER_BLOCKED
STREAM_LINKS_BIG_BUCK_BUNNY FAILED LINK_NOT_PLAYABLE format=AUDIO_ONLY answer=WRONG_STATUS status=403
```

It logs the same results, and exits with an error when a kind failed. The workflow shows them as a table in the run's summary.

| Reason for a failure | Meaning |
|---|---|
| RUNNER_BLOCKED | YouTube blocked the call. With skipping on, the kind is skipped instead. |
| NETWORK | The call, or a ranged GET, failed with NETWORK, and again after its retry. With skipping on, the kind is skipped instead. |
| UNEXPECTED_RESULT | The call succeeded or failed when its set expects the other, or failed another way. `expected` and `got` name both. When the call got UNAVAILABLE, its set expects something else, and the call sent the visionOS client's player request and got an answer, two more fields say how YouTube answered it. That answer is the only one in which NewPipeExtractor checks playability, and calls that don't send the request, such as search and channel uploads, never get these fields. `playability` names the answer's status: OK, LOGIN_REQUIRED, UNPLAYABLE or ERROR, the four that NewPipeExtractor v0.27.1 compares, OTHER for any other status, STATUS_MISSING for an answer with no status, or NOT_JSON for an answer that isn't JSON. `reasonGiven` says whether the answer gave a reason, GIVEN or MISSING, and is left out for NOT_JSON. No other error gets these fields, BROKEN included. [breakage.md](breakage.md#unexpected_result) says what each name means. |
| REQUESTS_CHANGED | The call sent other requests than its set lists. The log names each one, in order, as the recorder does. Change SavedSet and record the sets again, as [Recording the sets](#recording-the-sets) describes. |
| READ_IN_PART | The call succeeded, but the layer logged warnings, counted in `warnings`. |
| WRONG_CONTENT | The call succeeded with content the check doesn't expect. `what` names it. |
| LINKS_EXPIRE_SOON | The stream links stop working within the hour. |
| LINK_NOT_PLAYABLE | A link's first bytes didn't come back as a player needs them. `format`, `answer` and `status` say how. `status` is 0 when no answer came. |
| LENGTH_MISMATCH | A link's answer gives another total length than the format's. |
| IMAGE_HOST_UNKNOWN | The call worked and its content is as expected, but some of its thumbnail and avatar links aren't on YouTube's image hosts, so the app would show placeholders for them. `links` says how many. Search, the uploads sets and video details check it. The fix is the new host in `:core:model`'s list of image hosts, with its test, as [ADR 0011](adr/0011-images-load-from-youtubes-image-hosts.md) says. |
| EVERY_CALL_SKIPPED | NOTHING_CHECKED only: every call was skipped. `blocked` and `network` count them. |
| SIMULATED | The run was asked to report the kind as failed. See [Testing the issues](#testing-the-issues). |
| NO_RESULTS | DID_NOT_FINISH only: the workflow got no results. The build failed, the check stopped, or the job ran out of time. It also happens when simulate_failure isn't the name of a kind, and when the results file has a line that isn't a result. |

#### Issues

The workflow's second job, Report, reads the results and keeps one issue for each kind that fails.

- A kind that fails gets an issue titled "Daily YouTube check fails: KIND", with the label daily-youtube-check, which the job creates if it is missing. A hidden marker in the issue's body names the kind.
- A later failure adds a comment to the kind's open issue. If its issue closed within the last 14 days, the comment reopens it, because YouTube's changes can come and go. Otherwise a new issue opens.
- A kind that passes again closes its open issue with a comment.
- A skipped kind leaves its issue as it is.
- When the check wrote no results, the kind DID_NOT_FINISH fails.
- An issue holds only the result's line, the date, a link to the run and a link to [breakage.md](breakage.md).

#### Testing the issues

The workflow_dispatch input simulate_failure names a kind to report as failed with the reason SIMULATED. The check still runs as usual. The next normal run closes the issue again, if the runners reach that kind. A kind that they can't reach is skipped, and a skipped kind never closes its issue, so simulate a kind they reach, such as UPLOADS_JAWED, or close its issue by hand.

```
gh workflow run daily-youtube-check.yml -f simulate_failure=UPLOADS_JAWED
```

#### Permissions, cache and public logs

- The workflow's token can only read the code. Only the Report job can write issues. It checks out no code and runs only gh and jq, which the runner image has.
- The input and the results reach a shell only through environment variables. Each result line must match the pattern of RESULT_LINE in LiveResults.kt, so only names and numbers get through. The Report job checks every line before it changes any issue.
- The check job reads setup-gradle's cache but never writes it. On main, its cache key is the same as the Checks job's, and it builds only part of the project. It installs no Android SDK packages, because the task builds only plain Kotlin/JVM modules.
- Anyone signed in to GitHub can read a run's log. So the check logs only through the Logger, with ConsoleLogWriter, in constant text with enum, count and duration fields, as [ADR 0007](adr/0007-how-the-app-logs.md) requires. It never logs a link, an ID, a title or an answer. Of a video's visionOS player answer, it keeps only the status, as one of a fixed list of names, and whether a reason was given, never the answer itself or the reason's text. An exception is logged as class names and stack frames, never its message, which can name a link. That includes an exception that nothing catches, which would otherwise print its message. Every answer is closed, so OkHttp never warns about a leaked one, a warning that names the host. Gradle runs without `--info`, `--stacktrace` or `--scan`. LiveCheckOutputTest feeds the check made-up content and exception messages full of a marker, and checks that no line holds it.

#### Running it by hand

The same check runs on a developer's machine:

```
./gradlew :core:youtube:liveYouTubeCheck
```

It logs the same results, writes the same file, and files no issue, because only the workflow's Report job does. Run it from a home network:

- before merging a NewPipeExtractor update,
- before each release,
- and when the daily check reports a change.

While YouTube blocks the runners, the run by hand is the only place where video details, stream links, subtitles and the ranged GETs are checked. A run by hand skips nothing, so it ends without an error only when every kind was checked and passed.

#### YouTube blocks the runners' video calls

On November 17, 2026, a probe ran the layer's calls once on a GitHub runner, ubuntu-24.04 image version 20261111.127, with NewPipeExtractor v0.26.5.

- Search, NASA's latest uploads and the age-restricted channel's latest uploads succeeded, with the usual requests.
- Video details and stream links failed with BLOCKED after two requests. YouTube answered the Android client's player request with its "confirm you're not a bot" status, which NewPipeExtractor throws as SignInConfirmNotBotException.

YouTube filters requests from data-center addresses such as GitHub's. Phones on home or mobile networks don't use those addresses, so the block affects CI only. That is why the workflow skips blocked calls, and why the run by hand, which skips nothing, checks what the runners can't reach.

On November 18, 2026, with NewPipeExtractor v0.27.1, the workflow ran once on this update's branch, and a probe ran video details three more times, each on another runner. Search and every channel call passed. The video calls failed in one of two ways, depending on the runner:

- On two of the probe's runners, YouTube answered the visionOS client's player request with its "confirm you're not a bot" status, so the calls were BLOCKED, and the workflow skips them.
- On the workflow's runner and on one of the probe's, YouTube answered it with HTTP 403 and an HTML page titled "Sorry...", Google's block page for networks that it suspects of automated requests. NewPipeExtractor reports an HTML answer as a ParsingException, so at the time the calls were BROKEN. The workflow failed VIDEO_BIG_BUCK_BUNNY, VIDEO_PRIVATE, VIDEO_AGE_RESTRICTED, VIDEO_NEVER_EXISTED and STREAM_LINKS_BIG_BUCK_BUNNY, and opened an issue for each, #162 to #166, which were closed because main didn't have the update.

Now NewPipeDownloader turns HTTP 403 with an HTML body from YouTube's hosts into ReCaptchaException, so the layer reports the block page as BLOCKED, like the bot check ([ADR 0009](adr/0009-how-the-youtube-layer-reaches-youtube.md)). It reads only the status and the content type, never the page's text. So on the runners, the workflow skips the video kinds as RUNNER_BLOCKED, whichever of the two answers its runner gets. A run by hand fails them with RUNNER_BLOCKED instead, so a block that reaches every network still fails a run.

After that change, the workflow ran once more on the update's branch on November 18, 2026 ([run 44356669712](https://github.com/dewfallapp/dewfall/actions/runs/44356669712)), on ubuntu-24.04 image version 20261116.376.1. No kind failed, and it opened no issue. VIDEO_BIG_BUCK_BUNNY and STREAM_LINKS_BIG_BUCK_BUNNY were skipped as RUNNER_BLOCKED, and every other kind passed, VIDEO_PRIVATE, VIDEO_AGE_RESTRICTED and VIDEO_NEVER_EXISTED included. That runner got the bot check, not the block page, so the run didn't reach the new rule. NewPipeDownloaderTest covers it.

On November 22, 2026, the scheduled run on main ([run 45004474222](https://github.com/dewfallapp/dewfall/actions/runs/45004474222)) failed VIDEO_BIG_BUCK_BUNNY, STREAM_LINKS_BIG_BUCK_BUNNY and the three subtitle kinds with `UNEXPECTED_RESULT expected=SUCCESS got=UNAVAILABLE`. These were the kinds that the runners had skipped as RUNNER_BLOCKED until the day before. The log showed that NewPipeExtractor v0.27.1 threw ContentNotAvailableException at the end of checkPlayabilityStatus, its catch-all. So YouTube answered the visionOS player request with a status other than OK, in a shape that none of its rules recognises. The log named only the exception's class, so nothing showed which answer it was. What followed:

- A run by hand from a home network the same day passed every kind.
- A probe ran the visionOS player request on five more runners, in two attempts of [run 45028855945](https://github.com/dewfallapp/dewfall/actions/runs/45028855945), from a throwaway branch. Four runners got the bot check, LOGIN_REQUIRED, and one got HTTP 403 with Google's block page. Both are BLOCKED, so none reproduced the morning's answer.
- NewPipeExtractor had no release after v0.27.1, and none of its newest pull requests, issues or dev branch commits touched playability.
- NewPipe's open issue about videos that stop playing, [TeamNewPipe/NewPipe#14005](https://github.com/TeamNewPipe/NewPipe/issues/14005), holds one report from a phone on NewPipe 0.29.3, which uses v0.27.1 too, of `Got error UNPLAYABLE: "This video is not available"`. It is a possible match, unconfirmed.

Since then, when a call gets UNAVAILABLE that its set doesn't expect, and it sent the visionOS player request and got an answer, the check names that answer's status with the fields `playability` and `reasonGiven`, so the next such run shows which answer it was ([Results](#results)).

The three subtitle kinds list a video's tracks first, which sends the player requests of the video's page, so the runners block them as they block video details, and the workflow skips them as RUNNER_BLOCKED. A run by hand checks them.

#### When the schedule stops

In a public repository, GitHub turns off scheduled workflows when the repository has had no activity for 60 days ([Disabling and enabling a workflow](https://docs.github.com/en/actions/how-tos/manage-workflow-runs/disable-and-enable-workflows)). A turned-off workflow opens no issues, so a quiet issue list doesn't mean the check passes. Look at the date of its last run, especially before a release. To turn it back on, run `gh workflow enable daily-youtube-check.yml`, then start a run. [breakage.md](breakage.md#when-the-schedule-stops) has the steps.

### Dependency updates

[Renovate](https://docs.renovatebot.com/) opens a pull request for each dependency update, and workflow 1 tests it like any other pull request. Renovate runs as the Mend Renovate app on Mend's servers, which clone the repository for each run. It reads its settings from renovate.json. Renovate is licensed under AGPL-3.0 and never ships in the app.

- **What it updates.** The plugins and libraries in gradle/libs.versions.toml, the Gradle wrapper, and the actions and the runner image in .github/workflows/. ktfmt and Gummy Bears have no library entry in the catalog, so two custom managers in renovate.json find their versions. The Gummy Bears manager names the artifact for API 29, so change it when minSdk changes. Renovate would also update the JDK version in the workflows' setup-java steps, but the build needs JDK 17, so renovate.json turns that off. Nothing updates the Android SDK packages in the two workflows that install them, pull-request.yml and emulator-tests.yml, the emulator tests' system images, or the Android versions in build-logic. Change these by hand.
- **When.** Renovate creates new branches only on Fridays, in the Asia/Dhaka time zone. On other days it still rebases an open pull request that has a conflict, or when asked.
- **How many.** At most five of Renovate's pull requests are open at once, with no hourly limit. Updates beyond that wait for the next Friday after a pull request closes. The Dependency Dashboard lists them.
- **The 14-day wait.** AGENTS.md says to wait 14 days after a release before adopting it, unless the release fixes a security issue, or the coordinating session approves adopting it early under AGENTS.md's delegation note, which never covers NewPipeExtractor's own artifact. A NewPipeExtractor release that fixes a YouTube breakage waits at least 3 days instead, counted from JitPack's build, under the conditions that AGENTS.md lists. Renovate creates no branch for a release that is less than 14 days old, or that has no release date. The Dependency Dashboard, an issue that Renovate keeps open, lists these updates under "Pending Status Checks".
- **Security fixes.** A pull request that fixes a known vulnerability skips the wait and the schedule. Renovate finds these fixes in the repository's Dependabot alerts and in the [OSV](https://osv.dev/) vulnerability database, which it downloads and searches offline. When a release fixes a security issue that neither source lists, such as a Gradle release, tick its box under "Pending Status Checks" to create the pull request now.
- **NewPipeExtractor.** Its releases are only on JitPack, which settings.gradle.kts adds for TeamNewPipe's group alone ([architecture.md](architecture.md#build-settings)). Renovate reads that repository from the `exclusiveContent` block ([registry-urls.ts](https://github.com/renovatebot/renovate/blob/44.140.0/lib/modules/manager/gradle/parser/registry-urls.ts#L183-L197)). Its Maven datasource takes a release's date from the `Last-Modified` header of the release's POM ([maven/index.ts](https://github.com/renovatebot/renovate/blob/44.140.0/lib/modules/datasource/maven/index.ts#L80-L82)). JitPack sets that header when it builds the version, the first time someone asks for it ([JitPack's README](https://github.com/jitpack/jitpack.io/blob/master/README.md)), so the 14 days count from JitPack's build, not from the Git tag. JitPack built v0.26.5 six minutes after its GitHub release. On November 20, 2026, JitPack's [version list](https://jitpack.io/com/github/TeamNewPipe/NewPipeExtractor/maven-metadata.xml) had 74 versions in both forms, with and without their `v`, such as v0.26.5 and 0.26.5, and 10 only with the `v`. It serves the same jar for both forms. Renovate's gradle manager compares versions with Gradle versioning ([index.ts](https://github.com/renovatebot/renovate/blob/44.140.0/lib/modules/manager/gradle/index.ts#L30)), which ranks any version that starts with a number above any version that starts with a letter ([compare.ts](https://github.com/renovatebot/renovate/blob/44.140.0/lib/modules/versioning/gradle/compare.ts#L178-L180)). So it ranked the unprefixed 0.26.5 above v0.27.1 and opened a downgrade, #189. renovate.json lets it consider only the v-tagged versions, which the catalog uses. If TeamNewPipe ever tags a release without the v, that rule offers nothing, and no warning says so, so check the [tags](https://github.com/TeamNewPipe/NewPipeExtractor/tags) when a release seems to be missing. On November 20, 2026, all 90 tags, back to v0.8, had the v. Renovate updates only the dependencies that the catalog names, so nanojson, which comes only through NewPipeExtractor's POM, pinned to a commit, changes only with a NewPipeExtractor release. A NewPipeExtractor release that fixes a YouTube breakage may land 3 days after JitPack's build instead of 14, when the conditions in AGENTS.md hold, as [breakage.md](breakage.md#how-a-newpipeextractor-update-lands) describes. Renovate still waits 14 days on its own, so tick the update's box under "Pending Status Checks" to create its pull request. An update that changes NewPipeExtractor's requests to YouTube fails the YouTube layer's tests until the saved responses are recorded again, as [Saved YouTube responses](#recording-the-sets) describes.
- **WorkManager.** The fix for [#283](https://github.com/dewfallapp/dewfall/issues/283) rests on WorkManager 2.12.0's own code: the private extras key `EXTRA_WORK_SPEC_ID` that JoblessWorkCheck reads, and how SystemJobService, Processor, ForceStopRunnable and Schedulers keep and replace the work's job. An update of work-runtime reads those classes again in its sources, checks that the key is unchanged, and runs [Checking downloads by hand](#checking-downloads-by-hand), its check "A worker with no job" included, as ADR 0010's note for #283 asks. The overnight work's relaunch for [#288](https://github.com/dewfallapp/dewfall/issues/288) also reads WorkManager's internal JobScheduler namespace, `androidx.work.systemjobscheduler`, from Android 14 on, so an update checks that name too, and runs [Checking the overnight relaunch by hand](#checking-the-overnight-relaunch-by-hand).
- **Groups.** Entries that share a version in the catalog change together, such as Hilt's three entries. Kotlin and KSP share one pull request. So do Spotless and ktfmt, because ktfmt 0.65 and later are published as org.jetbrains.kotlinx:ktfmt, which only Spotless 8.10.4 or later can load. Renovate leaves out a group member that is still inside its 14 days, so a ktfmt release can arrive before the Spotless release that loads it. That pull request fails spotlessCheck until a later run adds Spotless. detekt and compose-rules share one too, because each compose-rules release is built for one detekt version. That pull request waits until an agent or the maintainer ticks its box on the Dependency Dashboard, after checking compose-rules' supported versions table.
- **Pre-releases.** Renovate offers a pre-release only when the current version is a pre-release with the same major, minor and patch numbers. So detekt moves from one 2.0.0 alpha to the next or to 2.0.0, and every other dependency gets stable releases only ([ignoreUnstable](https://docs.renovatebot.com/configuration-options/#ignoreunstable)).
- **Titles.** Gradle updates start with "build:" and Actions updates with "ci:", as the commit message rule in AGENTS.md asks.
- **Up to date with main.** The merge queue tests a pull request on the newest main, so Renovate rebases its open pull requests only on a conflict. To rebase one now, tick the rebase box in its description. Don't press "Update branch". Renovate would then treat the pull request as edited by someone else and stop updating it.
- **Screenshot images.** An update of the Compose BOM, Media3, AGP or the screenshot engine can change how the screens render, so the screenshot tests fail with no change to the app. renovate.json gives those pull requests a note. Read each changed image in the report. If the change comes from the update and every screen still looks right, record the images again on the Mac, as [Screenshot tests](#screenshot-tests) says, and push them to Renovate's branch as the next item describes. It then shows under "PR Edited (Blocked)". Renovate offers the engine only as 0.0.1-alphaNN versions, because it is a pre-release, and an engine version may need a newer AGP.
- **Fixing a pull request.** Some updates need a change before Checks passes. A ktfmt update can change the formatting, a Kotlin or library update can deprecate an API the code uses, an AGP update can need new build tools, and a NewPipeExtractor update can need the saved YouTube responses recorded again. If the branch is behind main, first tick the rebase box in the pull request's description and wait for Renovate, because the pre-push gate fails on a branch that is behind. Then push the fix to Renovate's branch. Renovate then leaves the branch alone and lists it under "PR Edited (Blocked)" on the Dependency Dashboard. For ktfmt and AGP updates, the pull request's description names the usual fix.
- **Keeping a fixed pull request up to date.** It needs this only for a conflict, or before you push another fix. You can't bring Renovate's commit up to date yourself. Merging main adds a merge commit, which the [pre-push gate](#the-pre-push-gate) rejects, and the gate exempts Renovate's commits from its identity rule only while they sit unchanged on the remote branch, so a Renovate commit that you rebased yourself fails it. Instead, tick the pull request's box under "PR Edited (Blocked)" on the Dependency Dashboard, or the rebase box in its description, which Renovate's notice on an edited pull request points at. Either one asks for the rebuild ([branch/index.ts](https://github.com/renovatebot/renovate/blob/44.140.0/lib/workers/repository/update/branch/index.ts#L363)). Renovate then rebuilds its commit on main and drops the fix, so push the fix again, as in #188, the AGP 9.5.1 update.
- **A pull request that Renovate won't rebase.** You can open a pull request early from "Pending Status Checks", under AGENTS.md's security exception, under an early adoption that the coordinating session approved under its delegation note, or for a NewPipeExtractor breakage fix, which often needs the saved responses recorded again. Renovate doesn't rebase it while its `renovate/stability-days` check is pending, so it falls behind main. Renovate's code lets only an unpend request override pending checks, not a rebase request ([branch/index.ts](https://github.com/renovatebot/renovate/blob/44.140.0/lib/workers/repository/update/branch/index.ts#L314-L315)). So tick the pull request's box under "Pending Status Checks" again, the same box that opened it. If the pull request already carries a fix, such as newly recorded saved responses, Renovate may rebuild the branch and drop it, so push the fix again. As of November 20, 2026, nobody has tried this on a pull request that already exists, so if the box does nothing, make the same update as your own commit in a new pull request and merge that one. Then close Renovate's pull request by hand, and put no closing word before its number in the new description. #195 replaced #191, the Gradle 9.9.2 update, this way.
- **The Gradle wrapper.** Renovate writes the new distributionSha256Sum, then runs the wrapper task to update gradle-wrapper.jar, gradlew and gradlew.bat. If that task fails on Mend's servers, only gradle-wrapper.properties changes. Then run `./gradlew wrapper` on the branch and push any changes it makes.
- **Review.** Nothing merges on its own. Before merging, check that Checks passed and read the release notes, especially detekt's. For a library that ships in the app, check that the update adds no artifact whose license breaks the rule in AGENTS.md.
- **Licenses.** Checks or the Release build job fails when an update adds a library that the license list doesn't cover, or changes a license or Rhino's version. The message names the entry to add or change. [When a check stops one of Renovate's pull requests](#when-a-check-stops-one-of-renovates-pull-requests) says what to do.
- **Lint.** `:lint-rules` compiles against lint-api and tests with lint-tests, at AGP's version plus 23. build-logic derives that version from AGP's, so the catalog has no entry for them, and Renovate's AGP update moves them too. Lint runs the checks on its own Kotlin standard library, so on each AGP update, check that the Kotlin API version that dewfall.lint.rules sets is still no newer than the kotlin-stdlib that the new lint-api POM names. Renovate's AGP pull request says so.
- **Exceptions.** Renovate's pull requests don't use the pull request template, and their branches start with renovate/.

AGENTS.md has the command that checks renovate.json.

## Running tests locally

Run these from the repository root. AGENTS.md lists the command that runs every check the pull request workflow runs.

| To run | Command |
|---|---|
| Every unit test | `./gradlew test` |
| One plain Kotlin/JVM module's tests | `./gradlew :core:mvi:test` |
| One Android module's tests | `./gradlew :core:data:testDebugUnitTest` |
| The screenshot tests | `./gradlew testDebugScreenshotTestDefaultTestSuite`. `./gradlew test` doesn't run them. |
| The screenshot tests of one module | `./gradlew :feature:player-ui:testDebugScreenshotTestDefaultTestSuite` |
| One test class | Add `--tests` with the class name, such as `./gradlew :core:mvi:test --tests "io.github.dewfallapp.core.mvi.counter.CounterReducerTest"` |
| The emulator tests, on one emulator or phone | `ANDROID_SERIAL=<serial> ./gradlew :app:connectedDebugAndroidTest`. See [Running them](#running-them). |
| The database's DAO tests and migration tests, on one emulator or phone | `ANDROID_SERIAL=<serial> ./gradlew :core:database:connectedDebugAndroidTest`. See [Database tests](#database-tests) and [Database migration tests](#database-migration-tests). |
| The download engine's tests, on one emulator or phone | `ANDROID_SERIAL=<serial> ./gradlew :core:download:connectedDebugAndroidTest`. See [Download engine tests](#download-engine-tests). |

Each module writes an HTML report to build/reports/tests/test/index.html in a plain Kotlin/JVM module, or to build/reports/tests/testDebugUnitTest/index.html in an Android module. The XML results go to build/test-results/. AGP 9 creates unit tests for the debug build type only, so Android modules have no release unit tests.

### Writing tests

- Use kotlin.test's annotations and assertions, such as kotlin.test.Test, BeforeTest, AfterTest and assertEquals. They run on JUnit 6 in plain Kotlin/JVM modules and on JUnit 4 in Android modules, so a test reads the same in both. [architecture.md](architecture.md#build-settings) explains why there are two.
- Name each local test in src/test/ with backticks, as a sentence about what it checks, such as `` `increment adds one` ``. detekt's naming rule skips test folders. Don't do this in src/androidTest/: Android runs method names with spaces only from API level 30, and the minimum is 29 ([Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html#names-for-test-methods)).
- Put tests in the src/test/ folder of the module whose code they test. Screenshot tests are the exception: their wrappers go in src/screenshotTest/kotlin/, as [Screenshot tests](#screenshot-tests) says.

### Reducers

A reducer is a plain function, so its test calls reduce and compares the Next it returns. It needs no coroutines and no ViewModel. [CounterReducerTest.kt](../core/mvi/src/test/kotlin/io/github/dewfallapp/core/mvi/counter/CounterReducerTest.kt) shows the pattern.

### ViewModels and coroutines

ViewModel tests use kotlinx-coroutines-test, as Google's guides describe ([Testing Kotlin coroutines](https://developer.android.com/kotlin/coroutines/test), [Testing Kotlin flows](https://developer.android.com/kotlin/flow/test)). [MviViewModelTest.kt](../core/mvi/src/test/kotlin/io/github/dewfallapp/core/mvi/MviViewModelTest.kt) shows the pattern.

- Replace the Main dispatcher with `Dispatchers.setMain(UnconfinedTestDispatcher())` in a @BeforeTest function, and reset it with `Dispatchers.resetMain()` in an @AfterTest function. viewModelScope runs on Main. Without a Main dispatcher, its coroutines run on Dispatchers.Default's threads, and the test becomes flaky.
- Wrap each test in runTest. It shares the Main dispatcher's scheduler and skips delays.
- Where the code under test takes a dispatcher, pass `StandardTestDispatcher(testScheduler)`, so every TestDispatcher in the test shares one scheduler. Call advanceUntilIdle() to run the work it queued.
- Read a ViewModel's state and pendingEffects through their value. Both are StateFlows that hold their latest value, so the test needs no collector.
- To check every value a Flow emits over time, collect it in backgroundScope, as Google's flow testing guide shows. The project doesn't use Turbine.
- setMain, resetMain, UnconfinedTestDispatcher and advanceUntilIdle are marked experimental, and compiler warnings fail the build. So annotate the test class with `@OptIn(ExperimentalCoroutinesApi::class)`.
- Test which work each intent starts, and that its result comes back through the reducer. The reducer's own tests cover the rest of the screen's logic.

### Logging

A class that logs receives a Logger in its constructor, as [architecture.md](architecture.md#logging) describes. So a test chooses what happens to the lines.

- Pass `Logger.Silent` when the test doesn't check logging. It writes nothing and builds no text.
- To check what a class logs, pass a Logger whose writer records each line. LogWriter has a single function, so a lambda is enough:

  ```kotlin
  val lines = mutableListOf<String>()
  val logger = Logger({ level, tag, text -> lines += "$level $tag $text" }, LogLevel.DEBUG)
  ```

- Check log lines only where logging is the behavior under test, such as a warning that a class must write when a retry fails. Compare the message and the fields, not stack frames, which change whenever the code moves.
- Tests never read logcat. LogcatWriter's own tests pass a function in place of Log.println, because android.util.Log has no working code in local unit tests.
- Tests follow the logging rules too. Lint checks test sources with Dewfall's checks, so a println, a printStackTrace or a message built from a template fails `./gradlew lint` in a test as well. Lint can't read the screenshot test folders, src/screenshotTest, so scripts/scan_screenshot_tests.py checks them instead. Only ConsoleLogWriter, in `:core:youtube`'s tests, writes to standard output, and it never writes to standard error. See [Dewfall's lint checks](#dewfalls-lint-checks).

## Dewfall's lint checks

`:lint-rules`' tests check each lint issue with lint-tests, Google's library for testing lint checks ([unit testing](https://github.com/googlesamples/android-custom-lint-rules/blob/5751b4f0b7d6c5af67b990e7e06571179baa1e07/docs/api-guide/unit-testing.md.html)). Run them with `./gradlew :lint-rules:test`. [architecture.md](architecture.md#dewfalls-lint-checks) explains the checks.

- **The runner.** Tests call lint-tests' `lint()` from kotlin.test tests, which run on JUnit 6 like the other plain Kotlin/JVM modules. LintTestFiles.kt sets up a project with a Gradle build file, so src/main holds main sources and src/test holds test sources. `lintJvmWith` sets up a plain Kotlin/JVM project instead, for Java's API that Android lacks, such as System.Logger.
- **Test modes.** lint-tests runs each test again with the source rewritten: with fully qualified names, import aliases, extra parentheses, reordered arguments and more. Each run must give the same result, so every form of a call is covered. The tests skip the mode that suppresses each finding and expects it to go away, because nothing can suppress Dewfall's issues. Each detector has a test that shows @Suppress and `//noinspection` don't work.
- **Expected output.** Each test compares lint's whole text output, with the file, line, message and the part of the line that it marks. lint-tests writes a `$` in that output as `＄`.
- **What lint-tests can't do.** Its test sources have no Kotlin standard library, so a call into it, such as println, can't be resolved there. Tests of test sources use Java's classes instead, such as System.out. Its bytecode stubs accept only methods without bodies, so the test of a compiled Logger uses an abstract one.

### Checking a rule in the real build

A unit test can't show that the real build runs the checks. To check a rule, break it in a real file for a moment, then run `./gradlew lint`. The build fails, and the report names the issue, such as `[DewfallConsoleOutput from dewfall]`. Then undo the change and check that `git diff` is empty. Do this when a check changes, or when an AGP update changes lint.

## Saved YouTube responses

The YouTube layer's tests replay YouTube's real answers, which are saved in core/youtube/src/test/resources/youtube/. A test never reaches YouTube. Recording the answers does, so a developer runs it by hand, and it never runs in `./gradlew test` or in CI. The live check reaches YouTube too, as [The daily YouTube check](#the-daily-youtube-check) describes. The code is in the `newpipe.saved` package of `:core:youtube`'s tests.

### The saved sets

A saved set is one call through the layer, with every request it sent and YouTube's answer to each. SavedSet.kt lists the sets, with each set's call, the category it fails with, if it fails, and the requests it sends, named by the Endpoint enum there. The recorder and the tests both read that list.

| Set | Call | Requests | Size | What its tests check |
|---|---|---|---|---|
| SEARCH_NASA | Search for "nasa" | 1 | 425 KiB | Channels named after NASA, Shorts are marked, nothing is dropped |
| VIDEO_BIG_BUCK_BUNNY | Video details of aqz-KE-bpKQ, the Blender Foundation's Big Buck Bunny | 5 | 413 KiB | Every detail, the description as plain text, and the stream links |
| UPLOADS_NASA | Latest uploads of NASA's channel, which has a Live tab | 2 | 841 KiB | The two tabs merged in the order that ChannelUploads states, with no Shorts |
| UPLOADS_JAWED | Latest uploads of jawed's channel, which has no Live tab | 1 | 39 KiB | Its one video, "Me at the zoo", and its relative publish time |
| UPLOADS_AGE_RESTRICTED | Latest uploads of an age-restricted channel | 5 | 1,122 KiB | Its system playlists, read in place of its tabs |
| VIDEO_PRIVATE | Video details of a private video | 2 | 2 KiB | PRIVATE |
| VIDEO_AGE_RESTRICTED | Video details of an age-restricted video | 2 | 2 KiB | UNAVAILABLE, because NewPipeExtractor v0.27.1 doesn't recognise the visionOS client's wording, as [architecture.md](architecture.md#mapping-newpipeextractors-exceptions) explains |
| VIDEO_NEVER_EXISTED | Video details of don-t-exist, an ID that no video ever had | 2 | 2 KiB | UNAVAILABLE, for video details and stream links (#155) |
| CHANNEL_TERMINATED | Latest uploads of a channel that YouTube closed | 1 | 12 KiB | CHANNEL_CLOSED |
| CHANNEL_DELETED | Latest uploads of a deleted channel | 1 | 12 KiB | UNAVAILABLE |
| SUBTITLES_ME_AT_THE_ZOO | The subtitle tracks of "Me at the zoo", then the lines of its first written English and German tracks | 7 | 455 KiB | Its two written tracks with TTML links, and every line's times and text |
| SUBTITLES_TEARS_OF_STEEL | The subtitle tracks of Tears of Steel, the Blender Foundation's film, then the lines of its first auto-generated English track | 6 | 441 KiB | iw written as he, and clean auto-generated lines with YouTube's times |
| SUBTITLES_AUTO_DUBBED | The subtitle tracks of "Who Can Be a NASA Astronaut? Myth or Fact", a NASA video with AI-dubbed audio | 5 | 530 KiB | The 20 machine-translated tracks of its dubbed audio left out |

- The requests don't count sw.js_data, which every set that reaches the web client also fetches. See [What the tests check](#what-the-tests-check).
- Together the sets take about 4.2 MiB, or about 350 KiB compressed. Each new recording can add up to about that much to the repository's history.
- Video details, stream links and subtitle tracks send the same requests, so their tests share one set, and so do their tests of a video that can't be played. Big Buck Bunny, which has no speech, also stands for a video with no subtitle tracks.
- The content should last: the Blender Foundation's films, NASA's channel, and "Me at the zoo", the first video on YouTube. "Me at the zoo" has only written subtitles, so Tears of Steel, the foundation's open film from 2012, with speech, stands for an auto-generated track, and its 28 written tracks bring YouTube's odd codes, such as iw. The NASA video is the newest content: if NASA takes it down or YouTube drops its dubbing, record another video with AI-dubbed audio. The failures use the IDs that NewPipeExtractor's own tests use.
- Whether YouTube treats a channel as age-restricted can depend on the country of the network that asks, as a note in NewPipeExtractor's own tests says ([YoutubeChannelExtractorTest](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/test/java/org/schabi/newpipe/extractor/services/youtube/YoutubeChannelExtractorTest.java#L714-L723)). The recorder checks the set's requests, so it fails if the channel's page came back without the restriction.

### What the tests check

- Each function's result, read from a real answer, as the table says. Each test makes one call, through a SavedYouTube of its own, except PageSharingReplayTest.
- That the video details and stream links calls share one fetch of a video's page (#181). PageSharingReplayTest builds its SavedYouTube with SharedPages, as NewPipeYouTube does, and counts the requests of VIDEO_BIG_BUCK_BUNNY: one page for details then links, or links then details, and a new page for a second call of the same kind or a call more than a minute later. Before a second fetch it calls `prepareNextFetch`, which resets NewPipeExtractor's state again, so the second page sends the saved requests, with the same seeded playback nonce, and needs no new recording. Without SharedPages, the default for the tests, the recorder and the live check, each call fetches its own page, so their request counts stay as the sets list them. SharedPagesTest checks the sharing rules themselves, with virtual time.
- The requests that each call sends, in order. They match the counts in [What each function sends](architecture.md#what-each-function-sends). The first call in a process that uses the web client also fetches www.youtube.com/sw.js_data, and every replayed call is a first call, so each one that reaches the web client fetches it too.
- A playable stream link. A test can't play anything, so it checks what a player needs: a sound format and a picture format that play together, each with a known length, and the HLS manifest, all HTTPS links to googlevideo.com. The layer keeps a format only when it is a single file with a direct link, and no link needed YouTube's player code to decode, which would have added a request. Fetching real bytes from a link is left to the live check, which [The daily YouTube check](#the-daily-youtube-check) describes.
- Relative publish times. See [Relative dates](#relative-dates).
- Subtitles: the tracks of each video, with their tags and TTML links, and the lines of a written and an auto-generated track, read from YouTube's real TTML. The parsing of odd files, such as a document type declaration, styling or a time that can't be read, has tests of its own, with made-up files.

### How a set is stored

Each set has a folder named after it, such as video-big-buck-bunny. It holds exchanges.txt, which lists each request and its answer in order, and one file for each answer's body, named by its place and the last segment of its link, such as 05-player.json. A body stays exactly as YouTube sent it, apart from masking.

```
# Saved YouTube responses for the set VIDEO_BIG_BUCK_BUNNY.
# Written by ./gradlew :core:youtube:recordYouTubeResponses. Don't edit it by hand.
# Signed out, asking for the country GB and the language en-GB.
# recorded: 2026-11-18
# newpipe-extractor: v0.27.1

> POST https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false
> Accept-Language: en-GB, en;q=0.9
> Content-Type: application/json
> User-Agent: com.google.visionos.youtube/1.04(RealityDevice17,1; U; CPU visionOS 26_6_0 like Mac OS X; GB)
> X-Goog-Api-Format-Version: 2
>
> {"context":{"client":{"clientName":"VISIONOS","clientVersion":"1.04", ...}}}
< 200
< content-type: application/json; charset=UTF-8
<
< @01-visitor_id.json
```

Lines that start with `>` are the request: the method and link, the headers sorted by name, then an empty line and the body, on one line. Lines that start with `<` are the answer: the status code, the headers, then an empty line and the name of the body's file. So a changed request shows as a changed line in a diff.

- .gitattributes marks the folder `-text`, so Git never changes the files' line endings, and `linguist-generated`, so GitHub collapses their diffs in a pull request.
- .editorconfig turns off the final newline, the trimming of trailing whitespace and the line-ending setting in that folder, so an editor doesn't change a body when it saves it.
- Spotless and detekt read only Kotlin files, and lint leaves the folder alone. Only the tests read it.

### How the replay works

SavedYouTube builds the layer over one saved set for a test. Its HTTP client, ReplayingClient, answers each request from the set in an interceptor, before OkHttp opens a connection. It goes under NewPipeDownloader, as the app's client does, so the layer's own HTTP code runs too, with its host checks.

A request matches a saved one when its method, link, headers and body are the same. Only the order of the headers may differ, because NewPipeExtractor builds the Origin and Referer headers with Map.of, whose order changes from one JVM to the next ([getOriginReferrerHeaders](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/main/java/org/schabi/newpipe/extractor/services/youtube/YoutubeParsingHelper.java#L1138-L1141)). Matching exactly means that any change in NewPipeExtractor's requests fails a test.

These parts of a request change from one run to the next. Each is made the same:

| Part | Why it changes | How it stays the same |
|---|---|---|
| Visitor data, in two player requests | Each comes from the answer to the visitor ID request before it | The recorder gives each value the same placeholder in the answer and in the request |
| The playback nonce in the body, and the `t` parameter in the link | NewPipeExtractor makes them with a random generator | resetNewPipeExtractorState gives the generator a fixed seed before each call |
| The web client's version, in a header and in the body | NewPipeExtractor reads it from sw.js_data once per process, and keeps it in a static field | resetNewPipeExtractorState makes it read sw.js_data again, so each call takes its own set's version |
| The order of the Origin and Referer headers | Map.of | Headers match in any order |
| The country | It is the device's region | The recorder and the tests give NewPipeCalls a UK locale, so every request asks for GB |

Before each call, resetNewPipeExtractorState resets the static state that NewPipeExtractor keeps between calls, as NewPipeExtractor's own tests do in [ensureStateless](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/test/java/org/schabi/newpipe/extractor/services/youtube/YoutubeTestsUtils.java#L27-L32): the client version, the random generator, the cookie consent flag, and YouTube's player code with what NewPipeExtractor decoded with it. SavedYouTube then builds a NewPipeCalls of its own, whose first call sets NewPipeExtractor up with the replaying client. NewPipeCalls' Mutex doesn't cover the reset, so the replay relies on this module's tests running one at a time, as JUnit and Gradle run them by default. If parallel test runs are ever turned on, these tests must still run alone.

A request without a saved answer fails the test with a report. This one came from a change to the random generator's seed:

```
No saved YouTube response matches request 2 of the saved set VIDEO_BIG_BUCK_BUNNY, recorded with NewPipeExtractor v0.27.1 on 2026-11-18. This build uses NewPipeExtractor v0.27.1.
  POST https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false&t=vP8jBHsy2YDR&id=aqz-KE-bpKQ
Closest saved request: number 2.
  Its link differs. Saved: https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false&t=867fZ6WKSXg3&id=aqz-KE-bpKQ
  Its body differs at character 413:
    saved: false}},"videoId":"aqz-KE-bpKQ","cpn":"uGaaNCVq9tAJ9K8j","contentCheckOk":true,"
    sent:  false}},"videoId":"aqz-KE-bpKQ","cpn":"uS5Af2_C27_cOhE1","contentCheckOk":true,"
If NewPipeExtractor changed its requests, record the set again with ./gradlew :core:youtube:recordYouTubeResponses. See docs/testing.md#saved-youtube-responses.
```

The layer itself reports such a request as NETWORK, so SavedYouTube fails the test with the report before the test checks the result.

### Relative dates

YouTube gives most publish times in lists as relative text, such as "21 years ago". NewPipeExtractor turns the text into an instant by counting back from the clock at the moment it reads the answer, in the JVM's time zone. It truncates a time in days or longer to midnight there, and takes one more day off for years ([TimeAgoParser](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/main/java/org/schabi/newpipe/extractor/localization/TimeAgoParser.java#L106-L115), [TimeAgoPatternsManager](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/main/java/org/schabi/newpipe/extractor/localization/TimeAgoPatternsManager.java#L22-L24)). It takes no clock from the caller, so a saved answer gives a different instant on each day that a test runs.

assertAgo checks such a time against the test's own clock: the time is an estimate, and lies between the count back from just before the call, less two days, and the count back from just after it. That holds on any day and in any time zone. The test reads the amount, such as 21 years, from the saved answer, so it still passes after the set is recorded again. Exact times, such as the publish time on a video's page, are checked exactly.

### Privacy

The repository is public, so no saved file may say which machine, session or network recorded it, and no file may keep data about a viewer. A recording showed each of these values, and the recorder masks them all:

| Value | Where YouTube puts it | What the recorder does |
|---|---|---|
| The machine's IP address | The `ip` parameter of googlevideo links, URL-encoded for IPv6, `/ip/` in the link of an HLS manifest, and sw.js_data, as a string of its own, written out in full for IPv6 | Replaces every form of it with a documentation address, 192.0.2.1 or 2001:db8::1 |
| Visitor data | The answer to each visitor ID request and the context of other answers, the player request that follows, and sw.js_data, which holds it under no name. It holds a visitor ID, a time and the network's country. | Replaces each value with VISITOR_DATA_1, VISITOR_DATA_2 and so on, the same in answers and requests. In sw.js_data, each string that decodes to a visitor ID counts. |
| The visitor ID in another encoding | The `visitor_data` tracking parameter | Replaces it with VISITOR_DATA |
| Cookies | Set-Cookie headers on the web client's answers: YSC, VISITOR_INFO1_LIVE, VISITOR_PRIVACY_METADATA, __Secure-YNID, __Secure-YEC and __Secure-ROLLOUT_TOKEN | Keeps only the Content-Type and Location headers of an answer, and masks a cookie's value where a body repeats it |
| The rollout token | The context of some answers | Replaces it with ROLLOUT_TOKEN, wherever it appears |
| Event IDs | The `ei` parameter of links, the `responseId` of each answer, the tracking parameters that carry the same ID (`trackingParams`, `clickTrackingParams` and `trackingParam`), and the request IDs in the CSI tracking parameters, such as `GetPlayer_rid` | Replaces them with EVENT_ID |
| Tokens that YouTube encrypts or hashes, so no check can see what they hold | `plid`, `vm` and `of` in playback statistics links, `redir_token` in the links of a description, `id`, `bui`, `spc` and the signatures `sig` and `lsig` in googlevideo links, which cover the `ip` parameter, the attestation challenge, `videoPlaybackUstreamerConfig`, `continue_action` and `continueAction` in sign-in links, the number in the comment at the start of sw.js, which NewPipeExtractor fetched before v0.27.0, and the value at the end of sw.js_data, before two vertical bars, which changes on every fetch | Replaces them with TOKEN |
| The network's CDN node | The host and the `mn` parameter of googlevideo links | Replaces it with sn-masked |
| The connection's bandwidth | The `initcwndbps` parameter | Replaces it with 0 |
| The size of the machine's network | The `pl` parameter of googlevideo links: the length of the address prefix that a link was made for | Replaces it with 0 |
| The experiments that YouTube put the visitor in, some of which change from one visitor to the next | The `e` tracking parameter, and `fexp` in links | Replaces them with EXPERIMENTS |
| The network's country | sw.js_data, as its one string of two capital letters, even though the request asks for GB, and visitor data | Replaces it with GB in sw.js_data, where every string of two capital letters counts, in `gl` and in any other country field, such as `countryCode` or `regionCode`. Lists of available countries keep it. |
| YouTube's public API key for its web client | sw.js_data | Replaces it with API_KEY, because GitHub's secret scanning would flag it |
| The parameters of stream, ad, tracking and subtitle links that nothing reads, such as `cps`, `mh`, `mm`, `ms`, `mv`, `rms` and `pcm2cms` in googlevideo links, `ord` and `dc_rdid` in an ad link, and `signature`, `expire` and `ip` in a subtitle link | googlevideo links, in their query and, for an HLS manifest, their path, links to ad.doubleclick.net and other ad hosts, in their query and after semicolons in their path, the playback statistics links on s.youtube.com, `/ptracking` links, links through YouTube's `/redirect`, and subtitle links on `/api/timedtext` | Replaces each value with MASKED, but those that [Links](#links) lists, and any placeholder that a rule above wrote first |
| Data about viewers: comments, who wrote them, their handles, avatars and profile links | The comments in a video's microformat, as schema.org Comment objects, and any member whose name starts with `comment`, `teaser` or `liveChat` | Replaces each string with VIEWER_DATA and each number with 0. Only the `@type` of a schema.org object stays. Wherever else they appear, the recorder also masks every string of at least 8 characters that it found there, and every handle and channel ID, whatever its length. |
| The experiments that YouTube put the visitor in, as flags | The EXPERIMENT_FLAGS object in sw.js, and the `experiments` and `experimentFlags` objects in the Android client's player answer, which NewPipeExtractor fetched before v0.27.0. No answer of v0.27.1 holds them, and the masking stays in case one does again. | Replaces each flag's value with false, 0, an empty string, or an empty list or object. The flags' names stay. |
| Any other opaque value | Anywhere, such as entity keys, share entities, thumbnail parameters and the IDs in image links | Replaces each value that isn't kept with TOKEN_1, TOKEN_2 and so on, the same in answers and requests, or with the number alone for a value that is a number |

#### Opaque values

The rules above mask the values that a recording showed. A value of a kind that no rule knows yet would slip through them, so the masking also works the other way round: every opaque value is masked, unless it sits under a key on a short list of kept keys. SavedResponsesPrivacyTest fails on any opaque value that is neither masked nor kept, so a kind of value that YouTube adds later fails a test instead of reaching the repository. The check is in OpaqueValues.kt, and the recorder and the test share it.

A value is opaque on its own when it is at least 16 characters long, and it is one of these:

- A number.
- Hex, with both digits and letters, which may have hyphens, as a UUID has.
- A mix of upper and lower case that changes from one kind of character to another as often as base64 does: on average every 2.2 characters, or every 3 when it has a digit.
- A single-case mix of letters and digits, such as base32 or base36, with a part of at least 12 characters between hyphens and underscores. How often it changes between letters and digits doesn't count, because base32 can have long runs of letters.

Words don't count, such as COMPACT_VIDEO_RENDERER, YoutubeChannelV2 or GetPlayer_rid, and neither do the placeholders, which are upper-case words. A value that isn't opaque on its own, but isn't a word and has a digit or both cases, counts too when another value under its key is opaque on its own. A random value can look like a word by chance, and this catches it where its key gives it away.

16 characters of base64 hold 12 bytes, enough for an ID that could tie a file to a machine or a session. The shorter random values that the recordings showed, ei, plid, of and vm, have rules of their own in the table above. Video IDs have 11 characters, and the `t` parameter of a player request has 12 and comes from the fixed seed.

The check looks for opaque values in every saved file, exchanges.txt included:

- In a JSON body or a script, each string sits under its member's name, or under the name of the array it is in. Members' names count too, and so does text outside strings, such as a number or a comment in a script.
- In a link, the host counts, each path segment sits under the segment before it, or the host, each query parameter under its name, and the fragment after `#` counts too. Parameters' names count. Links inside other values count, and so do the request links and the headers in exchanges.txt.
- URL-encoded text is decoded, and so is base64, from each run of at least 6 characters that base64 can be made of, and from each of the run's first four characters, so a value that follows other text still decodes. A last character that can't make a byte is dropped, so a value that runs on into other characters decodes too. Decoded text that has its own names, such as a link, is checked by those names. Other decoded text stays under the outer key. In decoded bytes that are mostly not text, each printable run of at least 6 characters is read further.
- Each link, parameter, decoding and the like is one step deeper. Past 8 steps, every run counts as opaque, so a value can't hide by being nested deeper.
- The digits after the point of a decimal number don't count.

A value may stay when it sits under a key that keeps it, or when it is a value, or part of one, that sits under such a key elsewhere in the set, such as a channel ID in a playlist's ID. A key belongs on the list only if NewPipeExtractor reads its value or a test checks it, and its value can't identify the machine or the session. These keys keep their values everywhere:

| Kept key | Why |
|---|---|
| browseId | Channel and playlist IDs. NewPipeExtractor reads them and sends them, and the tests check channel IDs. |
| channelId | Channel IDs. NewPipeExtractor reads them, and the tests check them. |

These keep their values in a request, when no earlier answer in the set holds the value, because the replay compares every request, and NewPipeExtractor makes these values itself. A value that an earlier answer holds came from YouTube, so it is masked with the same placeholder in that answer and in the request, and the replay still matches. An answer keeps one of these values only when it is part of a value that a request kept.

| Kept key | Why |
|---|---|
| params | The parameters that pick a channel's tab, a search's filter or a playlist's view, which NewPipeExtractor sends as constants. The replay compares them. |
| continuation | The request that NewPipeExtractor builds from a playlist's ID to read its first videos ([YoutubePlaylistExtractor](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/main/java/org/schabi/newpipe/extractor/services/youtube/extractors/YoutubePlaylistExtractor.java#L103-L118)). It holds that ID and a constant, and the replay compares it. |
| cpn | The playback nonce, which NewPipeExtractor makes from the fixed seed, so it is the same on every run. The replay compares it. |

YouTube also names the tabs of a channel in its answer, with the same params that NewPipeExtractor sends for them, so these constants in NewPipeExtractor's code stay in a request even when an earlier answer holds them:

| Value | Why |
|---|---|
| EgZ2aWRlb3PyBgQKAjoA | The params of a channel's Videos tab, which NewPipeExtractor sends for a channel's uploads ([YoutubeChannelTabExtractor](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/main/java/org/schabi/newpipe/extractor/services/youtube/extractors/YoutubeChannelTabExtractor.java#L61-L62)). |
| EgdzdHJlYW1z8gYECgJ6AA | The params of a channel's Live tab, without its URL-encoded padding, which NewPipeExtractor sends for a channel's past live streams ([YoutubeChannelTabExtractor](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/main/java/org/schabi/newpipe/extractor/services/youtube/extractors/YoutubeChannelTabExtractor.java#L65-L66)). |

KEPT_KEYS, KEPT_REQUEST_KEYS and NEWPIPE_EXTRACTOR_VALUES in OpaqueValues.kt are the lists, with the same reasons. When the test fails, its message names each file and key, never the value, and writes (opaque key) in place of a key that may itself be opaque or real, such as a path segment or a host. Mask the value in Masking.kt. Add its key to a list only when it meets the rule above, with the reason.

#### Links

Stream links on googlevideo.com, links to ads and ad trackers, the links that YouTube's player reports playback to, links through YouTube's redirect, and subtitle links, which YouTube signs for the session that asked for them, say what happened in the session, and which machine and network they were for. Their parameters are masked by default: each value becomes MASKED, unless Dewfall or NewPipeExtractor v0.27.1 reads it for the layer's calls, or, in a subtitle link, the value is public and the replay needs it to tell a set's requests apart. Links.kt holds the kept parameters, with the same reasons:

| Link | Kept parameter | Why |
|---|---|---|
| googlevideo.com | `expire` | When the link stops working. Dewfall's expiryOf in FormatMapping.kt reads it from a format's link, and from the path of an HLS manifest's link, and StreamLinksReplayTest checks it. |
| www.youtube.com/redirect | `q` | The page that a link in a description goes to. NewPipeExtractor reads it to write the description ([getUrlFromNavigationEndpoint](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/main/java/org/schabi/newpipe/extractor/services/youtube/YoutubeParsingHelper.java#L692-L717)), and VideoDetailsReplayTest checks the description. |
| www.youtube.com/api/timedtext | `fmt` | The format of the subtitle file. NewPipeExtractor removes it from YouTube's link and adds the one asked for ([getSubtitles](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/main/java/org/schabi/newpipe/extractor/services/youtube/extractors/YoutubeStreamExtractor.java#L683-L723)), the layer asks for ttml, and SubtitlesReplayTest checks it. |
| www.youtube.com/api/timedtext | `variant` | How YouTube made an auto-generated track, such as timing-optimized for a track made from AI-dubbed audio. Dewfall's isMadeFromDubbedAudio in NewPipeSubtitles.kt reads it to leave those tracks out, and SubtitlesReplayTest checks it. |
| www.youtube.com/api/timedtext | `lang` | The track's language, which YouTube's answer also names in the track's languageCode. It is public, and it keeps the requests for a video's tracks apart, which the replay needs. |
| www.youtube.com/api/timedtext | `kind` | asr for an auto-generated track. It is public, and it keeps the request for an auto-generated track apart from the one for a written track in the same language, which the replay needs. |

A subtitle link also has an `ip` parameter. In the recordings it named no address, 0.0.0.0, so it isn't the machine's, and the recorder masks it as MASKED with the link's other parameters. Its `ipbits` was 0, which stays, because 0 is what a masked number becomes.

NewPipeExtractor reads a format's length, type and quality from the answer's fields, not from its link. Its code reads two more parameters of a googlevideo link, and both are masked, because nothing that the layer does reads them:

- `c`, the client that asked for the link, only to fetch the start of a format for a DASH manifest, which Dewfall never asks for ([the patterns](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/main/java/org/schabi/newpipe/extractor/services/youtube/YoutubeParsingHelper.java#L186-L191), [getInitializationResponse](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/main/java/org/schabi/newpipe/extractor/services/youtube/dashmanifestcreators/YoutubeDashManifestCreatorsUtils.java#L597-L629)).
- `n`, only to decode it with YouTube's player code ([getThrottlingParameterFromStreamingUrl](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/main/java/org/schabi/newpipe/extractor/services/youtube/YoutubeThrottlingParameterUtils.java#L143-L157)). No saved link has one, and a link that did would need the player code, which no set fetches.

The ad link that a recording showed, on ad.doubleclick.net, carries its parameters after semicolons in its path, among them `ord` and `dc_rdid`. Nothing reads any of them. NewPipeExtractor only recognises a link on googleads.g.doubleclick.net as an ad, when it is asked to open one ([YoutubeStreamLinkHandlerFactory](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/main/java/org/schabi/newpipe/extractor/services/youtube/linkHandler/YoutubeStreamLinkHandlerFactory.java#L126-L130)).

#### Known limits

The recorder's check is the guarantee: it looks for every real value that it knows. SavedResponsesPrivacyTest knows no real value, so it relies on patterns, and these shapes get past its patterns. None of the saved values has one of them.

- A single-case run made only of letters, such as base32 that happens to have no digit, looks like a word, so it isn't opaque on its own. It still counts under a key that holds an opaque value.
- A value shorter than 16 characters isn't opaque on its own. The short random values that the recordings showed have rules of their own.
- Data about viewers is found by the shapes that YouTube uses today: schema.org Comment objects, and members whose names start with `comment`, `teaser` or `liveChat`. Data in a new shape gets past the test. The recorder still looks anywhere for the strings that it masked in a known shape, as the next list says.
- A tracked link counts when it is written with its scheme or `//`, also with `\/` for a slash and `\u0026` for an ampersand. A tracked link that is URL-encoded inside another value is checked only for opaque values.
- A country field counts when its name is `gl`, ends with `_gl`, or is `country`, `countryCode`, `regionCode` or `contentRegion`, written in any case, with or without an underscore.

The recorder's check has limits of its own:

- It knows the machine's address only from the `ip` parameter of stream links and from the strings of sw.js_data. It doesn't take 0.0.0.0 or ::, which name no address, for the machine's, so the `ip=0.0.0.0` of a subtitle link doesn't make it look for the number 0 everywhere. If the machine reaches YouTube over both IPv4 and IPv6 in one run, an address that neither a link nor sw.js_data names is found only as text, by the check for any public address.
- It knows the network's country from sw.js_data and from visitor data, not from the `gl` that other answers repeat from the request.
- From data about a viewer, it looks elsewhere only for strings of at least 8 characters, and for handles and channel IDs of any length: a string that is a handle, and the handle or channel ID in a link to a viewer's page, also decoded from its URL encoding. It finds a handle only where the handle ends, so a viewer's @al doesn't match a channel's @alpha. A shorter name or text is masked where the shape is known, but not looked for anywhere else, as it could match other text by chance.
- A comment by the channel itself counts as data about a viewer too, so its name and channel ID are masked wherever they appear. If that breaks a replay test, record another video.

NewPipeExtractor's own recorder masks only IPv4 addresses, and only in the bodies of answers ([RecordingDownloader](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/extractor/src/test/java/org/schabi/newpipe/downloader/RecordingDownloader.java#L39-L96)), so its saved answers keep IPv6 addresses, cookies and visitor data.

The recorder records signed out: its client keeps no cookies, and the only cookie in its requests is the fixed `SOCS=CAE=` that NewPipeExtractor adds. It asks for GB and en-GB, as the tests do.

The recorder keeps YouTube's answers in memory only. First it collects the real values from every set that it records: the machine's address, the session's values, the network's country and the strings in data about viewers. If no set names the address or the country, it also makes VIDEO_BIG_BUCK_BUNNY's call, whose stream links name the address and whose sw.js_data and visitor data name the country, keeps only those values, and writes nothing of it. If they are still unknown, it writes nothing at all, because its check couldn't look for them.

Then it masks each set and checks it for every real value of the run. The check decodes exactly as the check of opaque values does, with the same code: every string of a body, every link and its parameters, URL-encoded text, and base64, nested in each other, up to 8 steps deep. In every text, at every layer, it looks for:

- The address: as text, with its colons URL-encoded once or twice, written out in full, written with other zeros, as one number in decimal or hex, and an IPv4 address as an IPv4-mapped IPv6 address. In every array of bytes that it decodes from base64, it looks for the address's 4 or 16 raw bytes and for its text.
- Each visitor data value and visitor ID, each cookie value and each rollout token, as text and as bytes.
- From data about a viewer: each string of at least 8 characters, and each handle and channel ID, whatever its length, as text and as bytes. A handle counts on its own, or in a link to a viewer's page, also decoded from its URL encoding.
- The network's country, when it isn't GB, in any country field. A list of available countries isn't a country field.

It also runs the test's checks below, and fails on any opaque value that isn't kept. Only when every set passes does it write any file. Nothing unmasked is ever written to disk, not even to a temporary folder. If a set fails a check, the recorder writes no set at all, so a run never writes only some of the sets it was asked for. RecordYouTubeResponsesTest checks this with made-up recordings, and MaskingTest checks that values hidden in base64 inside URL encoding inside base64 are found.

SavedResponsesPrivacyTest runs on every pull request, and knows no real value. It fails when a saved file holds a public IP address, when a place that held a real value holds anything but its placeholder, when an opaque value is neither masked nor kept, when a parameter of a stream, ad or tracking link holds anything but MASKED or another placeholder and isn't kept, when data about a viewer isn't masked, when an experiment flag isn't masked, when an answer keeps a header other than Content-Type or Location, or when a file in the folder belongs to no set.

### Recording the sets

Record every set with:

```
./gradlew :core:youtube:recordYouTubeResponses
```

`-PyoutubeSets=SEARCH_NASA,UPLOADS_NASA` records only the sets it names. If none of them names the machine's address and the network's country, the recorder also makes VIDEO_BIG_BUCK_BUNNY's call to learn them, and writes nothing of it. The task sends real requests to YouTube, through the layer's own HTTP client and NewPipeDownloader, so the saved requests are the ones that the app sends, and the host allow list applies. It logs through the Logger, with ConsoleLogWriter: a line for each set that it records, with the number of requests, sw.js_data included, and the size, and a line for each kind of value that it masked, with how many. It never logs a value. For example:

```
INFO Dewfall.Recorder Recorded a saved set set=UPLOADS_NASA requests=3 kibibytes=841
INFO Dewfall.Recorder Masked values in a saved set set=UPLOADS_NASA value=ADDRESS count=183
```

The recorder writes no set, keeps every old file, says why, and fails when a set's call ends differently than SavedSet expects, when it sends other requests, when a real value is still in the masked set, or when no answer names the machine's address or the network's country. When a call sends other requests, it logs each one, in order, by its name in the Endpoint enum, or OTHER for a request that the enum doesn't name, so SavedSet can be changed to match. Each line looks like this:

```
WARN Dewfall.Recorder A saved set's call sent a request set=UPLOADS_JAWED position=2 endpoint=BROWSE
```

`-PyoutubeSets` leaves out a set that can't be recorded from your network.

Record the sets again:

- **When a NewPipeExtractor update changes its requests.** Renovate's pull request then fails Checks with a report like the one above. Check out Renovate's branch and record every set. If the requests changed, the recorder writes nothing and logs the requests that each call sent. Change them in SavedSet, add any new endpoint to the Endpoint enum, change the counts in the tests and in architecture.md, and record again. Then run `./gradlew :core:youtube:test`, review `git diff --stat`, and commit with a message such as "test: record saved YouTube responses again for NewPipeExtractor vX.Y.Z". Push it to Renovate's branch. Renovate then leaves the branch alone, as [Dependency updates](#dependency-updates) explains. When the update also changes what YouTube's answers hold, as v0.27.1's sw.js_data did, check that the masking still finds every real value before you record: a value with a shape or a place that no rule knows yet can pass every check.
- **After any other NewPipeExtractor update,** so that the version the app ships reads the saved answers.
- **When the live check shows that YouTube changed its answers,** such as with REQUESTS_CHANGED or READ_IN_PART. See [The daily YouTube check](#the-daily-youtube-check).

## Emulator tests

Emulator tests are the [slow tests](#slow-tests). They run the app on an emulator or a phone, and live in app/src/androidTest/. Today there are forty-one: LicensesTest (#139), DebugInfoTest (#82), SearchThenPlayTest (#46), TryAgainOfflineTest (#212), VideoScreenBackgroundTest (#211), FullscreenClearOfBarsTest (#218), ChannelSubscribeTest (#47), ResumeTest (#50), ChannelInitialTest (#213), SearchChannelTest (#222), ListEndAfterVideoTest (#241), InboxFromChannelTest (#49), ChannelsNavigationTest (#115), NavigationBarLargeFontTest (#115), TakeoutImportTest (#51), InboxCheckTest (#52), ImageLoaderTest (#176), DownloadTest (#54), DownloadButtonsTest (#54), WaitingChipTest (#268), DownloadNowTest (#67), DownloadsScreenTest (#55), PlayFromFilesTest (#56), DownloadThenPlayOfflineTest (#58), OnboardingTest (#66), SavedThumbnailTest (#256), ChannelPictureTest (#297), SettingsTest (#63), BatterySettingTest (#296), RightAwayDownloadsTest (#64), ScreenIntentsTest (#310), ExportImportTest (#68), StopArmsCheckTest (#69), WorkerFactoryTest (#69), SubtitleSearchTest (#72), OpenMomentTest (#73), OfflineTextTest (#74), SubtitlesBadgeTest (#376), SaveThenSearchTest (#76), SubtitleQueryTest (#76) and InboxOfflineTest (#336). Onboarding has ended in every test but OnboardingTest, through TestSettingsModule. So the app opens on the inbox, and every test that searches first taps the inbox's search button through `openSearchFromInbox` in OpenSearch.kt, which finds it by its content description, "Search", then the "Choosing a search" sheet's "Search YouTube" row, by its line, because the "No channels yet" button says "Search YouTube" too. `chooseSearchYouTube` and `chooseSearchSubtitles` tap a row of the sheet that another destination's search button opened. ChannelInitialTest, ChannelPictureTest, ScreenIntentsTest, WorkerFactoryTest and SubtitleQueryTest are the ones that start no screen. ChannelInitialTest calls a function of the app in the app's process, on the device's own Android. The database's DAO tests run on an emulator too, from core/database/src/androidTest/, as [Database tests](#database-tests) explains, and so do the download engine's tests of its workers, from core/download/src/androidTest/, as [Download engine tests](#download-engine-tests) explains.

### What search then play checks

SearchThenPlayTest opens the app, opens Search YouTube from the inbox, types a search, and presses the keyboard's search action. It taps the video that the search finds, waits until the video screen shows the video's description, and then waits until the video plays past 3 seconds, with its 320x180 picture and no failure. It reads the player through PlaybackConnection, the connection that the screens use, on the main thread. It also checks that AssetMedia answered at least one request for each of the two files, never an exact number, because ExoPlayer's range requests vary.

Everything that it runs is the app's own code, apart from the YouTube layer and the player's media clients: the screens, their ViewModels and reducers, `:app`'s navigation, the repositories in `:core:data`, PlaybackConnection, PlaybackService with its media session, the format choice with the device's own decoders, the media sources, and ExoPlayer decoding H.264 and AAC.

It finds the search field by its role, the screen's only text field, and the video by the test video's own text, and it checks playback through the player, not through the video screen's controls. So a new layout of a screen doesn't break it.

Two settings keep it running on Android 17, as its first runs on November 21, 2026 showed:

- **Espresso 3.7.0.** Compose's test rules in ui-test-junit4 1.12.1 bring Espresso 3.5.0, which calls InputManager.getInstance, a hidden API that Android 17 no longer has. Every test then fails with NoSuchMethodException before it starts. `:app` declares Espresso 3.7.0, the latest stable release, for androidTest.
- **An UnconfinedTestDispatcher for the Compose rule.** Compose's v2 rule, `androidx.compose.ui.test.junit4.v2.createAndroidComposeRule`, which replaces the deprecated v1 rules ([Migrate to v2 testing APIs](https://developer.android.com/develop/ui/compose/testing/migrate-v2)), queues the composition's effects on a StandardTestDispatcher. In 1.12.1, the test thread runs them. The video area's Media3 state holders then remove their player listeners off the main thread, which MediaController refuses with "MediaController method is called from a wrong thread". Given an UnconfinedTestDispatcher, the rule runs each effect on the thread that resumes it, the main thread, as the v1 rule did. Compose's [Synchronize your tests](https://developer.android.com/develop/ui/compose/testing/synchronization) says main-thread synchronization comes in ui-test-junit4 1.13.0-alpha01, which may make this unnecessary; nobody has checked that yet. Since Compose 1.13.0, the rule takes the dispatcher through a `ComposeUiTestConfig`, because 1.13.0 deprecates the overload that took it alone. The config also sets `testTimeout = Duration.INFINITE`. Without it, that overload limits each whole test to 60 seconds, and some tests' own waits add up to more. The deprecated overload had no limit.

Every wait names its timeout: 10 seconds for the search results and the description, and 60 seconds for the playback, which covers the service's start, the links and the first frames on a cold emulator that draws in software. `waitUntil`'s default is 1 second.

It doesn't check:

- the YouTube layer, which the [saved responses](#saved-youtube-responses), the [daily check](#the-daily-youtube-check) and the [debug screen](#checking-the-youtube-layer-on-a-phone) cover;
- background play, the notification and media buttons, which [Checking the player by hand](#checking-the-player-by-hand) covers.

### What try again offline checks

TryAgainOfflineTest checks #212's bug: a video opened with the network off stayed stopped after "Try again" when the player still held an earlier video's error. It goes like this:

1. With FakeNetwork's media off, it opens the first test video. The details and the links load, the files fail, and the test waits until PlaybackConnection reports a NETWORK failure.
2. The back gesture minimizes it, so it stays the player's item, with its error, in the mini player.
3. With FakeNetwork all off, it opens the second test video. Its details and its links fail. The test waits until the player is ended with no item, which it is only once the session's prepare has run on the empty player that the failed links left, and then checks that the failure is still NETWORK. Before the fix, that prepare cleared the earlier video's error, and PlaybackService then cleared the second video's failure too.
4. With FakeNetwork back on, it taps the one "Try again", and waits until the second video plays past 3 seconds.

Every test ends with `stopPlayback`, which stops the player and PlaybackService and waits until the connection has lost its player. The tests share one process, and Hilt makes new objects for each test, but a service that still runs keeps the objects of the test that started it, so the next test's connection would wait for a session that never comes. On November 22, 2026, TryAgainOfflineTest timed out that way whenever it ran after SearchThenPlayTest.

It finds "Try again" and the network message by their text from `:feature:player-ui`'s resources. The details and the playback both failed with NETWORK, so the screen shows one "Try again", and the test's tap would fail if there were two. The waits for the player take up to 60 seconds, because ExoPlayer retries a failed load a few times, with growing delays, before it reports the error.

### What the video screen background test checks

VideoScreenBackgroundTest opens the test video the same way as SearchThenPlayTest, waits until it plays its 320x180 picture, and pauses it, so the screen stays still with the last frame. It then captures the window with Compose's `captureToImage`, which copies the window's own pixels, and checks two regions: the minimize button and the description. Neither may have a pixel that isn't fully opaque, and the button must have more than one color, so its icon shows.

It guards #211. Android 10 and 11 make a SurfaceView's hole by clearing everything inside the canvas's clip, and before ClippedContentFrame clipped it, that cleared the video screen's background and minimize button. Those pixels were transparent in the window, and black on the screen. Android 12 and later clear only the SurfaceView's rectangle, so the test matters on the workflow's Android 10 emulator. Screenshot tests can't catch it, because they draw no SurfaceView hole.

### What fullscreen clear of bars checks

FullscreenClearOfBarsTest opens the test video the same way as SearchThenPlayTest and taps the fullscreen button. It waits until the window is in landscape. Before Android 11 it then checks that the navigation bar sits on a side, and skips with a message saying it needs three-button navigation if not, because with the bar at the bottom it would check nothing. It waits until the controls and the system bars hide, 3 seconds after the video starts playing, and taps the picture, which shows them again. It pauses the video through PlaybackConnection, so they stay, and waits up to 10 seconds until the exit button, the play button and the title all sit inside the system bars' insets, whether the bars show or not, as the root view has them through androidx.core's `getInsetsIgnoringVisibility`. On the Android 10 emulator of the hand checks it failed in every run without #218's fix, and passed with it. It skips through JUnit 4's `Assume`, because kotlin.test has no assumptions.

It guards #218. On Android 10 the navigation bar of three-button navigation sits on the side in landscape. There, Compose's `systemBarsIgnoringVisibility` lost that bar once the bars had shown or hidden, and the bar covered the exit button, so a tap on it reached the bar. Android 11 and later report the bar correctly, so the test matters on the workflow's Android 10 emulator. The workflow's Android 10 job checks after boot that the emulator uses three-button navigation, `navigation_mode` 0, and fails there if not, so a newer image with another default fails the job instead of letting the test skip. After the tests, the job also reads their JUnit results in app/build/outputs/androidTest-results/ and fails unless FullscreenClearOfBarsTest ran once without skipping. Screenshot tests can't catch it, because they draw no system bars.

### What channel subscribe checks

ChannelSubscribeTest searches for the test video, opens it, and taps its channel on the video screen. It waits until the channel page shows the test channel's description, taps "Subscribe", and waits until the card offers "Unsubscribe". It checks through SubscriptionsRepository that the database keeps the subscription. Then it taps the page's back arrow, opens the video again and its channel, and waits until the new page offers "Unsubscribe", read from the database. Each time the page opens, it also waits for the mini player's close button, which shows that the video plays on under the page. It finds the buttons by the text and content descriptions in `:feature:channel-page-ui`'s string resources, and the screens by TestVideo's own text. It unsubscribes the test channel before and after. Since #50, TestDatabaseModule gives each test an empty in-memory database, so that cleanup is no longer needed, and harmless. Restarting the app isn't part of it: the channel page's hand check covers that.

### What search channel checks

SearchChannelTest searches for the test video, whose search also finds the test channel, with an excerpt of its description that only the channel row shows. It taps the row's "Subscribe to" button, waits until it says "Subscribed to", and checks through SubscriptionsRepository that the database keeps the subscription. It taps the button again, confirms the dialog, and waits until the row says "Subscribe to" and the database no longer keeps the subscription. Then it taps the excerpt to open the channel page, subscribes there, goes back with the page's back arrow, and finds the row saying "Subscribed to". Last, it opens the page again and asks the activity to save its state into a Bundle, as Android does before it ends the process in the background. Saving moves the activity's lifecycle back to CREATED, so nothing comes after it. It writes the Bundle to a Parcel and reads every string in it. The Bundle must hold ChannelKey's serialized name and the channel's ID, so an empty Bundle can't pass, and must hold no channel name, excerpt or description, and no video ID or title. The test channel's made-up ID holds the first video's ID, so it looks for video IDs only outside the channel's ID. It finds the buttons by their content descriptions and text, from `:feature:youtube-search-ui`'s, `:feature:channel-page-ui`'s and `:core:ui`'s string resources. It unsubscribes the test channel before and after.

### What inbox from channel checks

InboxFromChannelTest opens the test video's channel page as ChannelSubscribeTest does, taps "Subscribe", and goes back to the inbox with the back arrows of the channel page and Search YouTube. The page saved the test channel's two videos when the subscription was kept, with no request of its own, so the inbox shows the channel's card with "2 videos", the two latest. Then it opens a video from the inbox, waits for the video screen, and minimizes it back to the inbox. Last, it asks the activity to save its state, as Android does before it ends the process in the background, and checks every value in the Bundle, at any depth: it must hold the back stack, by InboxKey's name, so an empty Bundle can't pass, and no video or channel ID, title or name, as the inbox spec promises. That comes last because saving the state moves the activity's lifecycle back to CREATED, after which Compose's test finds no screen to tap. TestDatabaseModule's database is empty for every test, so it starts with no subscription.

### What channels navigation checks

ChannelsNavigationTest subscribes to the test channel through SubscriptionsRepository before each test, and finds the navigation bar's items by their label and their selectable role. Its tests follow the inbox spec's navigation bar requirements and the subscriptions spec's Channels screen requirements:

- **History and back.** It taps "Channels", opens the channel from its row, taps "Inbox" and "Channels" again, and finds the same channel page. The back gesture returns to the Channels screen, and again to the inbox, with "Inbox" selected.
- **Tapping Channels again** on a channel page shows the Channels screen.
- **Search YouTube from Channels**, through the "Choosing a search" sheet, hides the bar, and its back arrow returns to the Channels screen with "Channels" selected.
- **A Search YouTube in each destination.** It searches from the inbox and opens a video and its channel, then searches something else from Channels and opens the channel row. Back in each destination, the back gesture shows that destination's own search text.
- **Recreation.** With a channel page opened from Channels, it recreates the activity, which saves and restores the state as a configuration change does, and finds the same page, "Channels" selected, and the Channels screen under it.
- **Saved state.** With the Channels list showing, it saves the activity's state to a Bundle as InboxFromChannelTest does, checks that it holds the back stacks, by ChannelsKey's name, and that no value holds the channel's ID or name.

The Channels list shows "1 channel" for the one test channel, which the tests use to know it shows, because the inbox shows the channel's name too once the channel page saved its videos.

NavigationBarLargeFontTest sets the device's font scale to 2 through the shell user, the largest that Android 14 and later offer in their settings and the scale the screenshot tests' large font previews use (Android 10's settings stop at 1.3), starts the app, and puts the scale back after. It checks that each label of the navigation bar, Inbox, Channels, Downloads and Settings, lies inside its item, has no ellipsis, fits its height, has no line wider than its box, and breaks inside a word only with a hyphen. At this scale on a phone as wide as a Pixel 6, "Downloads" is wider than its item and breaks as "Down-" and "loads", as the maintainer chose on November 28, 2026. A line ending inside a word must be wider than its own letters measured alone, which only a drawn hyphen makes it; without hyphenation the label broke as "Download" and "s", and the test fails on that. It doesn't use TextLayoutResult's `hasVisualOverflow`, because a label laid out in a box wider than it needs reports `didOverflowWidth` although every glyph shows, as the first run found on November 24, 2026. `:app` has no screenshot tests, so this is the bar's check at large font sizes. Its colors and glyphs are hand checks.

### What inbox check checks

InboxCheckTest subscribes to the test channel through SubscriptionsRepository with nothing saved, as after an import, and waits for "Nothing new from your channel.". It turns FakeNetwork's `youTubeReachable` off and taps "Check for new videos", found by its content description: the banner "Couldn't check for new videos. YouTube can't be reached. Check your connection." shows above "You're all caught up", and the line under "Dewfall" no longer reads "Checking for new videos". Then it turns YouTube back on and taps "Try again": the check saves the channel's two videos through the real UploadsChecker and repositories, the inbox shows both, and the banner is gone. The words come from `:feature:inbox-ui`'s string resources.

### What resume checks

ResumeTest checks #50's resume end to end, through the real PlaybackService and WatchProgress, on TestDatabaseModule's in-memory database. It opens the test video the same way as SearchThenPlayTest and waits until it plays past 13 seconds by its MediaController, which adds wall-clock time to the position while the video plays, so on a slow emulator whose audio can't keep up its position runs ahead of the player's own, and the 3 extra seconds keep the saved position past 10. It pauses it through PlaybackConnection, so it stays well short of 27 of its 30 seconds, where it would count as watched, minimizes it with the back gesture and taps the mini player's close button. It waits until the injected WatchStateRepository holds a position of at least 10 seconds, so the close's save has landed, and checks that the video isn't marked watched. Then it adds a Player listener and opens the video again. The listener reads the position at the player's first ready state with the reopened item, which must be at least 10 seconds. A start from zero is near zero there, so it can't pass by playing on to 10 seconds, as a polling wait could.

### What channel initial checks

ChannelInitialTest checks the channel emblem's initial for names that start with an emoji of several code points: a flag, a family emoji joined by U+200D, an emoji with a skin tone, and a heart with the emoji variation selector U+FE0F. Each must come back whole, as openspec/specs/player/spec.md's "A name that starts with an emoji" scenario asks. Each case also checks that its expected initial has more than one code point, so a cut to the first code point fails all four. On November 23, 2026, with `initialOf` cut that way, all four failed on Android 10 and Android 17 emulators, and passed without the cut.

- **What it calls.** `initialOf` in `:core:model`, the one function that the video screen and the channel page take the emblem's text from, through `:core:ui`'s ChannelAvatar. The emblem hides its text from the semantics tree with `clearAndSetSemantics`, which a Compose test reads, so the test checks the function, not the screen. It starts no activity and needs no Hilt.
- **Why an emulator.** `initialOf` uses java.text.BreakIterator. Android backs it with its own ICU, which keeps these emoji whole from Android 10 on. JDK 17's BreakIterator follows Unicode's grapheme rules only from JDK 20 ([JDK-8291660](https://github.com/openjdk/jdk/pull/9991)), and splits flags and joined emoji into code points, so core/model's InitialOfTest leaves them out. The variation selector case may pass on JDK 17 too, because U+FE0F is a nonspacing mark.
- **What it misses.** A screen that stopped taking its emblem's text from `initialOf` wouldn't fail it, and the workflow's path filter doesn't name feature/. Whether the phone's font draws the emoji is a separate question, which the emoji fonts note in [architecture.md](architecture.md#network-access) covers.

### What image loader checks

ImageLoaderTest checks that the emulator tests, which run under HiltTestApplication, use the app's image loader, which ImageLoaderInitializer sets from App Startup, and not Coil's default one. The singleton's disk cache must be in cacheDir/images. A `file://` link to a small image that the test writes in the cache folder, an `android.resource://` link to one of Android's own drawables, and an https link to a made-up host must each end in an error whose cause is RefusedImageLink. Coil's default loader would load the first two, so the test fails if the initializer stops running. A last test builds a loader of its own with `dewfallImageLoader` and a files dispatcher that counts what it runs, not the singleton, and loads a small image that it writes as a saved thumbnail in a download folder of its own, with both caches off, so it never opens the cache folder that it shares with the singleton. The image must load, and the dispatcher must have run, so the folders of the saved images are found on the dispatcher the loader was given, as AGENTS.md's "Inject dispatchers so tests can replace them" asks (#308). Nothing in it reaches the network.

- **What it leaves out.** A real image from YouTube's image hosts. The hand checks in [Checking images by hand](#checking-images-by-hand) cover that.

### What list end after video checks

ListEndAfterVideoTest (#241) checks that a list scrolled to its end keeps its place when the video screen closes. It searches TestVideo's long query, opens the second video and goes back, so the mini player shows before the list is scrolled. Then it scrolls Search YouTube's results to their end, where the test video's row is the last one, opens that video, and goes back with one back press. The row must be where it was, within 1 pixel, and not cut off, and the list must end at or above the mini player's title.

- **What it guards.** When a video opened, the mini player used to leave DewfallNavigation's Column, so NavDisplay grew and the outgoing screen got the full height for its exit transition. Its list, at its end, clamped its scroll back, and saved that place. Before the fix, the test failed with "The last row scrolled out of view".
- **What it leaves out.** A list scrolled to its end while the mini player shows no video, before the first video or after its close button, was measured at full height, so its last rows end up under the mini player when it next appears. That is a different case, which #241 doesn't cover. Both test videos have short one-line titles from the same channel, so the mini player has the same height for each.

### What Takeout import checks

TakeoutImportTest starts on the empty inbox, taps "Import from Google Takeout", and taps "Choose Takeout file". Espresso-Intents ([Espresso-Intents](https://developer.android.com/training/testing/espresso/intents)) answers the system file picker's ACTION_OPEN_DOCUMENT with a file:// link to a made-up .csv file that the test writes to the app's cache folder, so no other app opens. The file has Takeout's header, three made-up channels and one line that holds no channel. The test waits for "3 channels found", checks the counts line "3 new. 1 line couldn't be read." and the three names, and checks through SubscriptionsRepository that the database keeps exactly those three channels. Then it taps Done and waits for the inbox's "Nothing new from your 3 channels.". It deletes the file after. The import never calls the YouTube layer, and TestDatabaseModule's database is empty for every test.

Its second test taps "Channels" in the navigation bar, finds the Channels screen's own "No channels yet" line, taps its "Import from Google Takeout", checks that the import screen shows without the navigation bar, taps the back arrow, and checks that the Channels screen shows again with "Channels" selected.

- **What it leaves out.** The real picker, a content:// link from another app, and a .zip file. The reader's tests in `:core:takeout` cover the .zip, and the hand checks in [The Takeout import](#the-takeout-import) cover the picker.

### What export and import check

ExportImportTest subscribes to two made-up channels and sets a storage limit of 20 GB through the repositories, opens Settings and taps "Export data". Espresso-Intents answers the picker's ACTION_CREATE_DOCUMENT and, later, ACTION_OPEN_DOCUMENT with a file:// link to one file in the app's cache folder, so no other app opens. The test waits for "Data exported.", checks that the picker was offered a name that starts with "dewfall-data-", and that the file holds both channels' IDs. Then it unsubscribes both and sets the default limit, as on a cleared app, taps "Import data", waits for "Import data?", checks the dialog's text with "2 channels", no videos and no kept videos, and taps "Import". It waits for "Data imported." and checks through the repositories that both channels and the 20 GB limit are back. It deletes the file before and after. The export and import never call the YouTube layer, and TestDatabaseModule's database and TestSettingsModule's store are new for every test.

A second test checks the import's answer on cleanup end to end, with the real RightAwayCleanup, which it starts. It writes a finished download of the test video, requested 10 minutes ago, with a file in its folder, as RightAwayDownloadsTest does, chooses "Never", marks the video watched now and exports. Then it marks the video unwatched with a time a minute before the file's mark, so the merge keeps the file's, chooses "Right away", imports the file and waits for "Data imported.". The settings must say "Never", and the folder must still be there 3 seconds later. Last, it chooses "Right away" again, and the folder must go within those 3 seconds, which shows that the imported mark counts for cleanup and that 3 seconds give cleanup time to act. After the 3-second wait it also checks that FakeSubtitles was never asked for the video's tracks, because an imported watch mark saves no subtitles.

- **What it leaves out.** The real pickers, a content:// link from another app, Keep marks, a mark older than the download, and the files that can't be read. FileUserDataRepositoryTest and ExportFileTest cover those on the JVM, UserDataDaoTest covers the merge on an emulator, and the hand checks in [The export and import](#the-export-and-import) cover the pickers.

### What download checks

DownloadTest runs the download engine end to end: the real job, on Android 14 and later the user-initiated data transfer job and below it the WorkManager worker, the real runner and writer, TestDatabaseModule's in-memory database, and FakeYouTubeModule's stream links and AssetMedia's files. It shows MainActivity first, so the app is visible when the download is scheduled, as a UIDT job needs. Each wait reads DownloadsRepository's status until it is what the test expects, with a generous timeout, never a fixed sleep. After each test it cancels every job and every WorkManager work, and deletes the download folders.

- **The whole download.** It downloads the test video and checks that the folder holds `video.mp4` and `audio.m4a`, byte for byte the test APK's assets, and that the status's size is theirs.
- **Pause and go on.** It turns FakeNetwork off, asks for the download, which waits, pauses it, turns the network on and asks again. The second ask schedules a run at once, replacing any backoff that a run which already asked to run again left. When it comes while the run that found no connection is still running, that run claims again before it ends instead. Either way the download goes on at once, and the wait allows 3 minutes for a slow emulator. Before #279, an ask in that moment waited for the job's backoff, which on the Android 17 emulator sometimes didn't start within the test's 3 minutes while the app stayed on screen.
- **A wait that goes on by itself.** It turns FakeNetwork off, so the requests fail while Android still says the phone is connected, as when YouTube blocks a download, and asks for the download, which waits. On Android 14 and later it first cancels any check alarm that an earlier test left, with its PendingIntent, and then waits until the run that asked to run again has set the check alarm, whose PendingIntent it reads with FLAG_NO_CREATE; its cleanup cancels the alarm and the PendingIntent again. Then it turns the network on, without asking again, and the download finishes within RETRY_TIMEOUT_MS: only the job's backoff starts the next run, which the check alarm makes JobScheduler keep ([ADR 0010](adr/0010-download-engine.md)'s notes on #284 and #299). On Android 10 the worker's own backoff runs it.
- **What it leaves out.** A pause part way through a file: the test files are under 1 MiB, one range each, so where a pause lands would depend on timing. FormatWriterTest and DownloadRunnerTest cover going on from a partial file. The Task Manager's Stop, a reboot and a real video are in [Checking downloads by hand](#checking-downloads-by-hand).

### What stop arms check checks

StopArmsCheckTest turns ADR 0010's hand checks of [#307](https://github.com/dewfallapp/dewfall/issues/307) into a test, on Android 14 and later; below it, it skips. It shows MainActivity, asks for the test video's download through DownloadsRepository, and holds the download's first media request on FakeNetwork's `mediaHold` latch, so the run of job 54, the user-initiated job, is still downloading when the test stops it. It stops the job as Android would, with `cmd jobscheduler stop`, whose `-s` and `-i` set the stop reason and the internal one, run as the shell user through UiAutomation. The command returns before the app handles the stop, so the test opens the latch only once the stop's effect shows, the alarm or the pause. Otherwise the download could finish before the stop reached the run, as CodeRabbit pointed out on #365. Neither effect waits for the held request, because the writer's call resumes as soon as the stop cancels the run.

- **A lost network.** `-s 7 -i 1`, STOP_REASON_CONSTRAINT_CONNECTIVITY: the check alarm's PendingIntent exists within 60 seconds. Each whole test, the download's start included, took under 2 seconds on December 12, 2026.
- **The user's stop.** `-s 13`, STOP_REASON_USER: the download says Paused, and for 5 seconds after that, with the latch open, no check alarm exists. The hand check watched 150 seconds, which a test can't spend, but a stop arms the alarm as its run ends, just after the pause.

Before each stop it checks that no check alarm exists, after cancelling any that an earlier test class left, so the one it finds is the stop's. It reads the alarm as DownloadTest does, by its PendingIntent with FLAG_NO_CREATE, not from `dumpsys alarm`, whose output is no stable interface. Its cleanup cancels every job, every work and the check alarm, and deletes the download folders. With `armsCheckAfterStop` changed to say false, the first test failed, and with it changed to arm on the user's stop too, the second did. On December 12, 2026, both passed on the Dewfall_Pixel_6_API_37 and Dewfall_Pixel_6_API_34 emulators and skipped on Dewfall_Pixel_4_API_29_GA.

### What worker factory checks

WorkerFactoryTest takes DownloadWorkerFactory from the app's Hilt graph, through the test runner's WorkerFactoryEntryPoint, and builds DownloadWorker and OvernightWorker with it through work-testing's TestListenableWorkerBuilder, as WorkManager would. Neither worker has the constructor that WorkManager's default factory calls, so with a factory that made neither, TestListenableWorkerBuilder's build would throw. It names the two classes by their names, because both are internal to `:core:download`. It runs nothing: the workers' own tests, in [Download engine tests](#download-engine-tests), run their doWork.

### What the waiting chip test checks

WaitingChipTest opens the test video, taps the video screen's "Download" chip, waits for "Waiting to download" and checks that the chip has no click action, so a screen reader announces none. It also reads the row from the in-memory database, which must be WAITING, and waits until the tap's write asked for a run. Its scheduler is HeldScheduler, which starts no run, so nothing claims the row and it stays WAITING for the whole check. With the real job, the run claims the row at once and marks it DOWNLOADING, and with no media it puts it back to WAITING when the first request fails, so a check of the chip could land while it said "Downloading". That is the likely cause of the failure that #268 reports: it fits the order of these writes in the engine and the failure's own text, though nobody saw the flip happen. The way a lost connection puts a download back to WAITING runs in DownloadRunnerTest's JVM tests instead. The test has its own class, because `@UninstallModules` applies to every test in a class, and DownloadButtonsTest needs the real job.

### What download now checks

DownloadNowTest checks "Download now" on a download that the app queued by itself and that still waits (#67). It writes the test video's WAITING row straight into the in-memory database, with `by_app` set or not, because the app queues rows only after its overnight check, which no test runs. Its scheduler is HeldScheduler, as in WaitingChipTest, so no run claims the row, and the test reads it as the tap left it.

- **The inbox.** It subscribes to the test channel and checks it, so the inbox shows the test video. The app's waiting row says "Waiting to download" and has a button of its own, "Download now". A tap leaves the row WAITING with `by_app = 0`, asks for a run, and the button goes. The user's waiting row has no button.
- **The video screen.** The test video's chip says "Waiting to download" and its click action's label is "Download now", so a screen reader hears both. A tap makes the row the user's, as in the inbox, and asks for a run.
- **What it leaves out.** A row that waits for space, whose chip and button are the same, and which `chipOf`'s tests and the screenshot tests cover. A row that the app's run claims just before the tap: AppDownloadsQueryTest's `askingForAUsersWaitingRowOrAnAppsRunningRowChangesNothing` checks that the tap's write leaves it the app's, and QueueSchedulerTest that the start that follows schedules no run while none of the user's downloads waits; a real run shows the rest, as [Checking the overnight downloads by hand](#checking-the-overnight-downloads-by-hand) says. The DAO's write, with its kept folder, formats and bytes, is AppDownloadsQueryTest's, in the [Database tests](#database-tests).

### What the Downloads screen test checks

DownloadsScreenTest writes each download to the in-memory database through DownloadDao as the engine leaves one, with a folder of its own that holds a file, so no test waits for a real download. It runs the real repository and the real job. Its tests follow the downloads spec's Downloads screen requirements, the player spec's Keep chip and the inbox spec's navigation bar requirements:

- **The bar.** "Downloads" opens the Downloads screen, selected, with "No downloads yet", and the back gesture returns to the inbox, with "Inbox" selected.
- **Remove download.** On a finished download, "Remove download" deletes its row and its folder, and "Download removed" shows.
- **Cancel.** On a paused download, "Cancel" deletes its row and its folder, and no message shows.
- **A row.** The row's text is one node with a click action that holds the title and the channel name but not the button's word, and "Remove download" is a node of its own. A tap on the row opens the video screen, and the back gesture returns to the Downloads screen, "Downloads" selected.
- **Search YouTube from Downloads** hides the bar, and its back arrow returns to the Downloads screen with "Downloads" selected.
- **Kept.** A tap on a finished download's row opens the video screen, where "Keep" becomes "Kept", selected, and writes the mark to the database. Back on the Downloads screen, the row's one node holds "Kept", as a screen reader reads it with the row. "Kept" clears the mark, and the badge goes. It follows the downloads spec's "Kept from the video screen" and "Cleared from the video screen" (#65).
- **The storage card.** With a finished download of 1,000 bytes and a paused one of 400, the card is one node whose description is exactly "Offline storage, 1.4 kB of 10 GB used". The node holds no text of its own, and no node holds "1.4 kB / 10 GB", because a screen reader would read that text after the description. No "Raise limit" shows, because the space is below the default limit.
- **Raise limit.** With a row that says it keeps 10 GB, the default limit, the card's description is exactly the heading, "10 GB of 10 GB used" and the message that new videos won't download overnight. The card's node holds no text of its own, and no node holds the message as text. "Raise limit" is a control of its own, apart from the card's node, and it opens the Settings screen, with "Settings" selected.
- **Saved state.** With a download listed, it saves the activity's state to a Bundle as ChannelsNavigationTest does, checks that it holds the back stacks, by DownloadsKey's name, and that no value holds the video's ID or title.

The deletion of a running download's folder, the sweep and a remove that races a new download of the same video run in DownloadRunner's JVM tests, RunnerRemovesTest, because on an emulator where a running download stands when the tap lands would depend on timing.

### What settings checks

SettingsTest is #63's test, #64 added the Cleanup card to it, and #75 the Subtitles card. It runs the real StorageLimitRepository, CleanupSettingsRepository and SubtitleRetentionRepository on TestSettingsModule's store, which is new for each test, so every test starts at the default limit, the default cleanup settings and "Forever".

- **Choosing a limit.** "Settings" in the navigation bar opens the Settings screen, whose "Storage limit" row says "10 GB". The row opens the dialog, "20 GB" closes it, the row says "20 GB", the repository holds it, and on the Downloads screen the card's description then holds "Offline storage, " and "of 20 GB used", which is what a screen reader reads. The card itself shows "Offline storage" and "/ 20 GB". The test finds those words in the unmerged tree, because the description replaces them in the merged one.
- **Cancel.** The dialog marks "10 GB", its body can scroll, and "Cancel" closes it with the limit unchanged.
- **The Wi-Fi row and back.** The Wi-Fi row has no click action, and the back gesture on Settings shows the inbox, with "Inbox" selected.
- **Cleanup.** The Cleanup card marks "The next night". "After a week" and the switch to clear unwatched downloads are saved in the repository, and both are still set after the activity is made again.
- **Subtitles.** "Keep subtitles for" says "Forever". The row opens the dialog with "Forever" marked, "6 months" closes it, the row says "6 months", the repository holds it, and the row still says it after the activity is made again.

RightAwayDownloadsTest is #64's test. It writes a finished download of the test video with a file in its folder, marks it watched, and starts RightAwayCleanup, which the test application doesn't start. The download shows on the Downloads screen until "Right away" is chosen on the Settings screen, and then leaves it, and its folder goes. A video that the player holds is covered by RoomCleanupTest and RightAwayCleanupTest in `:core:data`, and by hand.

The engine's side of the limit, which only the app's own downloads reach, runs in the JVM tests StorageLimitRunTest and FormatWriterTest, and the TalkBack reading and a save that fails are checked by hand, as [Checking Settings and the storage limit by hand](#checking-settings-and-the-storage-limit-by-hand) lists.

### What debug info checks

DebugInfoTest is #82's test. It logs an error through the app's Logger, with the phone's language set to one with digits of its own.

- **Copy.** "Copy debug info" on the Settings screen opens the dialog, which shows Android's version, a logged error and a recorded crash, with the class names of the exception and its cause and without the link, the title and the path in their messages. "Copy" closes it, and the clipboard holds exactly the text shown. "Debug info copied." shows on Android 12L and earlier only.
- **Coming back.** After a copy, the test copies something else, stops the screen and starts it again: the clipboard still holds the other text.
- **Cancel.** The clipboard holds what it held before.

It never expects "none", because a run of the app can log a warning of its own. It records its crash through ErrorRecorder and doesn't make the app crash: the tests run in DewfallTestApplication, so DewfallApplication never sets its crash handler. ErrorRecorderTest and CrashHandlerTest cover the parts, and [Checking the debug info by hand](#checking-the-debug-info-by-hand) the whole.

### What licenses checks

LicensesTest is #139's test. It reads the files that the app ships, and Espresso-Intents answers each link, so no browser opens.

- **Rhino and back.** Settings' "Open-source licenses" opens the list, whose Rhino row opens its notices and its license. Lucent's notice, NOTICE.txt and the Mozilla Public License can all be scrolled to, and the back arrow returns to the list, then to Settings.
- **A link.** "Source code" starts Android's view action with the address of Rhino's shipped version.
- **No app for a link.** "No app can open this link." shows, and the address stays.

### What battery setting checks

BatterySettingTest is #296's test. It replaces BatteryModule with a fixed setting through `@BindValue`, as OnboardingTest does, and onboarding has ended through TestSettingsModule.

- **From Settings, optimized.** "Battery setting" opens the step: its heading and "Open battery setting" show, "Skip for now" and the navigation bar don't, and the back arrow, "Back", returns to Settings with "Settings" selected.
- **Unrestricted.** "Dewfall can run overnight" shows, with neither Finish nor "Open battery setting".
- **Above the mini player.** It plays the fake layer's video from Search YouTube, minimizes it to the mini player, goes back to the inbox and opens the step from Settings. "Open battery setting" ends at or above the mini player's top edge: the top of its row, which the video's title and its close button give, less the row's top padding and the progress line above it, which have no node of their own. It stops the playback service after each test. A real video is the hand check in [Checking the battery step from Settings by hand](#checking-the-battery-step-from-settings-by-hand).

### What play from files checks

PlayFromFilesTest downloads the test video as DownloadTest does, through the real job and the fakes, waits until it says Downloaded, then opens it from Search YouTube's results, with the same UnconfinedTestDispatcher as SearchThenPlayTest. AssetMedia's request counts tell whether the player streamed. After each test it stops the playback service, cancels every job and work, and deletes the download folders.

- **Offline.** With the results showing, it turns FakeNetwork off, so the details, the stream links and the media all fail, and opens the video. The screen shows the details saved with the download: the title as a heading and the channel row, with the message that YouTube can't be reached. The video plays past 3 seconds while AssetMedia got no new request, answered or refused, and the player's metadata has the saved title and channel name, which the notification and the mini player show.
- **A file gone.** It deletes the download's `audio.m4a`, opens the video, and checks that it plays, that AssetMedia answered new requests for the sound, and that the status still says Downloaded.
- **A file deleted while playing.** The video plays from its files past 3 seconds. The test deletes `audio.m4a` and seeks to the start, which ExoPlayer's empty back buffer makes a new load, so the player opens the file again and fails with OTHER, "This video stopped playing.". The video area's "Try again" then streams the video.
- **What it leaves out.** The download from the video screen with the network then off, which [DownloadThenPlayOfflineTest](#what-download-then-play-offline-checks) adds, and a real video, which [Checking downloads by hand](#checking-downloads-by-hand) covers.

### What download then play offline checks

DownloadThenPlayOfflineTest is #58's test, Phase 6's whole flow as a user meets it, with the same UnconfinedTestDispatcher as SearchThenPlayTest and the same clean-up as PlayFromFilesTest:

1. It opens the test video from Search YouTube. The video streams past 1 second, and StreamLinkCalls and AssetMedia show that its links and both files were asked for, which also shows that the counts work. The test pauses it through PlaybackConnection, so it can't reach its end however long the download takes.
2. It taps the video screen's "Download" chip, and waits up to 60 seconds for "Downloaded", through the real job and runner. DownloadsRepository's status says Downloaded too.
3. The back gesture minimizes the video, and the mini player's "Close player" lets go of the stream, as the player spec's "A download that finishes while the video streams" asks before the files can play. A video that the player still holds goes on with its stream. The close comes before the network goes off, so the held stream can't fail and leave its failure behind.
4. It turns FakeNetwork off, goes back to the inbox with Search YouTube's back arrow, taps "Downloads" in the navigation bar and waits for the video's row. The Downloads screen reads only the phone, as it would in airplane mode.
5. It reads StreamLinkCalls' and AssetMedia's counts just before it taps the row, so a load of the closed stream can't land after them. The video plays, its position moving at least 3 seconds past where it started, with no failure, no new call for its links and no new request for its bytes, answered or refused, and its status still says Downloaded. The video screen still asks the fake layer for the details, which FakeNetwork refuses, as the real layer's call fails offline, so "no request" means the player's: its links and its bytes. The details can't load, so the description never shows; the details that #262 saves have no description either. With the player's check of the files forced to "not downloaded", the test fails with "Playback failed: NETWORK", which shows that the network is off when the video plays. Where the video starts, the position that the close saved, is ResumeTest's check.

- **Why FakeNetwork, not the device's network.** The fakes never use the device's network: AssetMedia answers in the app's process, and the fake YouTube layer is in memory. Turning off Wi-Fi and data, or airplane mode, would change nothing that the test's requests depend on. With FakeNetwork off, every request the app can make in the test, the details' call included, fails, as it does offline. It needs no shell command, it is the test's own, made by Hilt, and a test that dies can't leave the emulator offline for the next one.
- **What it leaves out.** The details area's text offline, which PlayFromFilesTest checks, because #262 changes what it shows. Real airplane mode and a real video, which "Playing a download" in [Checking downloads by hand](#checking-downloads-by-hand) covers, as the roadmap's "Done when" asks.

### What onboarding checks

OnboardingTest is #66's test. TestSettingsModule gives every test a settings store where onboarding has ended, and Hilt can't uninstall a `@TestInstallIn` module for one test ([Hilt testing guide](https://developer.android.com/training/dependency-injection/hilt-testing)), so each test writes "not ended" to the store it injects, then starts MainActivity itself, with an empty Compose rule, so nothing reads the store before the write. The class also removes BatteryModule with `@UninstallModules` and binds a fixed battery setting with `@BindValue`, as WaitingChipTest does for the scheduler, so the tests don't depend on the emulator's own setting. BatteryModule is public for this.

- **Skip**, with the setting Optimized: the battery step's heading and "Skip for now" show, and the navigation bar's Inbox item doesn't. "Skip for now" shows the inbox with its navigation bar, the heading is gone, and the store says onboarding ended. After `recreate()`, a configuration change, the inbox still shows.
- **Finish**, with the setting Unrestricted: "Dewfall can run overnight" shows and "Skip for now" doesn't. Finish shows the inbox, and the store says onboarding ended.

Its write uses TestSettingsModule's copy of the key. If that copy ever differed from `:core:data`'s, every other emulator test would start on the battery step and fail, so the copy can't drift silently. The real battery reader, process death and the way back from Android's Settings app stay checked by hand, as [Checking onboarding by hand](#checking-onboarding-by-hand) lists.

### What subtitle search checks

SubtitleSearchTest is #72's test. Before each test it saves the subtitles of a made-up video, one line of it, and marks the video watched, through SubtitlesDao and WatchStateDao, so nothing is fetched and the app's own save after a watch mark never runs. The row has no thumbnail links and no channel ID, so no screen shows a link on YouTube's image hosts. Each test opens Search subtitles from the inbox's search button and the "Choosing a search" sheet's "Search subtitles" row.

- **A line found.** The count line says "1 watched video with saved subtitles". A word of the line finds it, read by its content description, which holds its time in words and its text, and the card shows the video's title. The back arrow returns to the inbox, with "Inbox" selected.
- **Search YouTube instead.** A word that no line holds shows "No moments found" with the text for one watched video, and "Search YouTube instead" opens Search YouTube with the same text in its field and its screen as before a search. After a second, SearchCalls still counts no search, so the start text was never sent. Search YouTube's back arrow returns to Search subtitles, which still shows "No moments found" and its text.
- **Recreation.** After a search, it recreates the activity, which saves and restores the state as a configuration change does. The field holds the text, the line shows, and after a second CountingSubtitleSearchDao counts no new search. A real process end, after which the screen searches its restored text again, is a hand check. The test recreates the activity rather than use Compose's StateRestorationTester, which needs a test's own `setContent`, while MainActivity draws its own content.

### What open moment checks

OpenMomentTest is #73's test. Before each test it saves subtitles for TestVideo with one line at 15 seconds and marks the video watched, through SubtitlesDao and WatchStateDao, so nothing is fetched. The saved subtitles have no thumbnail links, and TestVideo's details have none, so no screen shows a link on YouTube's image hosts. Each test searches a word of the line in Search subtitles and taps the moment. A start check reads the position the first time the player plays the video, in the same main-thread call, so a start from 0 or from a saved position can't pass by playing on to the moment.

- **Streamed.** With 25 seconds saved, the video starts at 14.9 seconds or later and before 25. Paused past 18 seconds, the stored position becomes the paused one, under 25 seconds, and the watched mark keeps its time.
- **One button.** The moment's node holds its time in words and its line as its one content description, has the Button role, and names its click action "Play from here", which is what TalkBack reads. Performing that action opens the video at the moment.
- **Downloaded.** After a real download of TestVideo, the moment starts at 14.9 seconds or later and before 25, and StreamLinkCalls counts no call after the download's own.
- **Paused in the mini player.** The video plays from Search YouTube, pauses past 4 seconds, which must store 1 second or more, and is minimized. After the tap, within 10 seconds, the same playback ID plays past 14.9 seconds after a seek to 15000 ms and nowhere else, StreamLinkCalls counts no new call, and no stored position is exactly 15000 ms, which only a seek while paused would save.
- **Still loading in the mini player.** FakeNetwork's `linkHold` holds the links while the video opens, is minimized and paused. The test taps the moment, then opens the hold. The same playback ID plays past 14.9 seconds after a seek to 15000 ms and nowhere else, StreamLinkCalls counts 1, and no stored position is exactly 15000 ms.
- **Offline.** With YouTube off, the tap shows "can't be reached" once, with one "Try again". With YouTube on again, "Try again" reaches its first ready state at 14.9 seconds or later.

A live stream at a moment has no emulator test, because the fake layer has no live video. The start action's and `momentSeek`'s tests in `:feature:player-logic`, ScreenPlaybackTest in `:feature:player-ui` and WatchProgressRulesTest in `:core:playback` cover it.

### What save then search checks

SaveThenSearchTest is #76's test. The other tests of Search subtitles write their rows through the DAOs, so they can't show that what the app saves is what it finds. Here the app does all of it. FakeSubtitles gives TestVideo two lines, one at 2 seconds and one at 15 seconds, and the test only reads the database. Both tests check the saved title, channel, times and text.

- **Marked watched.** The video opens from Search YouTube, and once it plays, "Mark as watched" is tapped. The test pauses it at once, checks that it stopped before the moment, waits until its subtitles are saved, and closes the player. A word of the line then finds it in Search subtitles, and the moment starts at 14.9 seconds or later.
- **Downloaded, then watched.** A real download of the video saves its subtitles, but a search shows "No moments found", because the video isn't watched. The test marks it watched through WatchStateRepository, and the line shows by itself. For 3 seconds after that, the lines aren't fetched again.

### What subtitle query checks

SubtitleQueryTest is #76's second test. It types queries into SubtitleSearch, the repository that the screen uses, and reads the lines and highlights that the phone's own SQLite gives back. SubtitleMatchTest checks only the text of the match expression, and SubtitleSearchDaoTest writes its expressions by hand, so neither shows that the query builder and the index split words alike. It saves its lines through the DAOs and shows no screen.

It covers every word in any order, the start of a word, a one-letter word, words and characters that look like operators, `don't`, the 20-word limit, a query with no letter or digit, accents built in and combining, Cyrillic, Arabic without vowel marks, a Hindi word whose vowel signs set it apart from another (#398), Hangul, Japanese, an emoji before the match, and the 500-line cap across two videos.

- **What it leaves out.** Tamil, Thai and vowelled Arabic, whose words hold vowel signs too. SubtitleSearchScriptsTest covers them in the index, as [Database tests](#database-tests) says.

### What the offline text checks

OfflineTextTest is #74's test. Before each test it saves nine made-up lines for TestVideo, 3 seconds apart, and marks the video watched, through SubtitlesDao and WatchStateDao. FakePhoneConnection says what the phone's connection is. Each test searches a word that only the line at 15 seconds holds and taps its moment.

- **Offline.** "Saved subtitles" shows with "Offline" and the offline card, a polite live region, and no "Play from". The match and 3 lines on each side show in order, each read as its time in words and its text, with "Matching line." before the match, and none can be tapped. StreamLinkCalls counts no call and the player holds nothing. Back returns to the results with the text in the field.
- **The network comes back.** The card changes to the one with "Play from", the lines stay, and nothing opens by itself. "Play from" plays the video at 14.9 seconds or later, and back returns to the lines.
- **Unconfirmed.** With a network that Android hasn't confirmed, the tap opens the lines with "Play from". When the network goes, the offline card replaces it.
- **Downloaded.** After a real download of TestVideo, the moment plays from its files offline, and StreamLinkCalls counts no new call.
- **Deleted while showing.** After a delete of the saved subtitles, "These subtitles are no longer on your phone" replaces the lines and the title.
- **Recreation.** A recreated activity shows the same lines and the same match. A real process end is a hand check.

### What inbox offline checks

InboxOfflineTest is #336's test. It subscribes to the test channel and runs a check, so the inbox shows TestVideo, which has no download. FakePhoneConnection says what the phone's connection is. When it goes, the banner and the row's "Can't stream right now" show and the download button goes. The banner is a polite live region and the row isn't one. When the connection returns, also one that Android hasn't confirmed, the row is as before. A tap on the offline row opens the video, and back returns to the inbox. Each check that the user runs offline puts a new banner in place of the old one, which is what has a screen reader read it again.

### What the "CC" badge checks

SubtitlesBadgeTest is #376's test. It opens TestVideo's screen, waits for the publish line and saves one made-up line for the video through SubtitlesDao. The badge appears in the publish line's own item, which has no click action and isn't a live region, so a screen reader hears one item and no announcement. The item keeps its semantics ID when the badge appears, and when a delete of the saved subtitles takes it away. TalkBack's own focus and speech are a hand check.

### The fakes

- **FakeYouTubeModule** replaces YouTubeModule in every emulator test, through Hilt's `@TestInstallIn` ([Hilt testing guide](https://developer.android.com/training/dependency-injection/hilt-testing)). It binds the YouTube layer's five interfaces to fakes that know TestVideo's two made-up videos and their made-up channel, and the player's two media clients to AssetMedia. Nothing builds NewPipeYouTube, so the tests send nothing to YouTube or googlevideo.com, locally or in CI. The repositories in `:core:data` are the real ones, as in [Fast tests](#fast-tests)' "repositories with fake data sources".
- **YouTubeModule is public** for this, because `@TestInstallIn` names the module that it replaces, and Kotlin's `internal` would hide it from `:app`'s tests. `:app`'s androidTest depends on `:core:youtube` for the five interfaces only. NewPipeExtractor stays off its compile classpath.
- **TestDatabaseModule** replaces DatabaseModule in every emulator test, through `@TestInstallIn`, with an in-memory database built as `buildDewfallDatabase` builds the real one, with AndroidSQLiteDriver, plus the DAOs, the clock and the `@ApplicationScope` scope that DatabaseModule provides. Hilt makes new singletons for each test, so each test starts with an empty database. Since #50 every stop saves the video's position, and the tests open the same test video, so without it a test would resume from where the one before it left off, and SearchThenPlayTest's "played past 3 seconds" could pass without playing from the start. `:app`'s androidTest depends on `:core:database` for the database's types.
- **TestSettingsModule** replaces SettingsModule in every emulator test, through `@TestInstallIn`, with a settings store in a new file in the cache folder for each test, because DataStore refuses two stores on one file in a process. Before it hands the store out, it writes that onboarding has ended, so the tests start on the inbox as before. The write runs on the store's own dispatcher, so blocking for it can't deadlock. SettingsModule is public for this, as DatabaseModule is.
- **TestErrorRecorderModule** replaces ErrorRecorderModule in every emulator test, through `@TestInstallIn`, with a recorder whose files are in a new folder in the cache folder for each test, because each test's Hilt objects make a recorder of their own in the same process. ErrorRecorderModule is public for this, as DatabaseModule is.
- **AssetMedia** answers the player's requests from the test APK's assets, as a real server does: 200 with the whole file for a request with no Range header, 206 with the bytes that a Range header asks for, and 416 for a range that starts at or past the end. Its OkHttp interceptor answers every request itself and never calls `chain.proceed`, and any other link fails with an IOException. TestVideo's links use the reserved .invalid domain, which never resolves ([RFC 2606](https://www.rfc-editor.org/rfc/rfc2606#section-2)). It counts the requests for each file, so SearchThenPlayTest checks that the player read both.
- **FakeNetwork** stands in for the network, one for each test. While its YouTube switch is off, the fake details, stream links and channel answer NETWORK. While its media switch is off, AssetMedia fails every request with an IOException, which Media3 reports as a network error, errorCode 2001. Both start on, so SearchThenPlayTest runs as with a network. While its `mediaHold` latch is set and closed, AssetMedia holds every media request until the test opens it, for at most 2 minutes, so a download stays in DOWNLOADING while DownloadTest and StopArmsCheckTest look at it. While its `linkHold` latch is set and closed, the fake stream links wait until the test opens it, so a playback stays loading while OpenMomentTest acts on it.
- **StreamLinkCalls** counts the fake stream links' calls for each video, answered or refused, so DownloadThenPlayOfflineTest can check that a video played from its files asked for no links. With FakeNetwork's YouTube off, the fake refuses a links call anyway, so without the count such a call would go unnoticed.
- **FakeSubtitles** is the fake layer's subtitles. Every video's are unavailable, so a watch mark or a download in a test saves none, until a test gives a video lines. It counts the calls for tracks and for lines, so SaveThenSearchTest can check that the lines were fetched once, and ExportImportTest that an import asks for none.
- **SearchCalls** counts the fake search's calls, so SubtitleSearchTest can check that Search YouTube opened with a start text sends nothing.
- **CountingSubtitleSearchDao** is the in-memory database's SubtitleSearchDao, which TestDatabaseModule provides in every emulator test. It counts each search and passes every call on, so SubtitleSearchTest can check that a recreated Search subtitles doesn't search again.
- **FakeConnectionModule** replaces ConnectionModule in every emulator test, through `@TestInstallIn`, with FakePhoneConnection, so no test depends on the emulator's own network. It says CONFIRMED until a test sets another state. It is apart from FakeNetwork, because Android can confirm a network while YouTube can't be reached, which OpenMomentTest's offline test needs. ConnectionModule is public for this, as DatabaseModule is.
- **HeldScheduler** replaces the download scheduler in WaitingChipTest and DownloadNowTest only. The test removes DownloadSchedulerModule with Hilt's `@UninstallModules` and binds HeldScheduler with `@BindValue`, as the [Hilt testing guide](https://developer.android.com/training/dependency-injection/hilt-testing) shows for one test class. HeldScheduler starts no run and counts the calls to `start()`. DownloadSchedulerModule is public for this, because `@UninstallModules` names the module that it removes, and Kotlin's `internal` would hide it from `:app`'s tests.
- **TestVideo** has a video-only and an audio-only format, as most YouTube videos do, so the player merges two files, as it does for real videos. Its second video, with its own ID and title, uses the same files, so a test can open one video while the other is in the mini player. The same search finds both, and the test channel, with only an excerpt of its description, as YouTube's search gives. A second search, its long query, finds the second video, then 20 filler videos of the test channel, then the test video last, a list that scrolls on any phone, and no channel. The fillers can't be opened.
- **HiltTestRunner** starts DewfallTestApplication, which Hilt's `@CustomTestApplication` generates from DewfallTestApplicationBase, in place of DewfallApplication. Like DewfallApplication, it gives WorkManager its configuration, so the download worker runs in the tests on Android 10 to 13. WorkManager keeps its configuration for the whole process, and each test has its own Hilt objects, so its worker factory asks the current test's DownloadWorkerFactory for each worker. It doesn't start the check after a stop by the user; the runner starts it when it first waits for it. `:app`'s build names it as the test runner, and passes it `disableAnalytics=true`. AndroidX Test's runner has a usage tracker that sends to Google Analytics only when a test turns it on, and that argument keeps it off.

- **Image links.** The YouTube layer's fakes give no image links, so no screen in an emulator test loads an image from a host. A fake that gives one uses a made-up host, such as `example.invalid`, which the app's image loader refuses. The image loader, which App Startup builds outside Hilt, keeps its real client in the tests, so no test may show a screen with an image link on YouTube's hosts.
- **FakeImageCallsModule** replaces ImageCallsModule in every emulator test, through `@TestInstallIn`, so neither the download job's thumbnail saver nor the check's channel picture saver reaches YouTube's image hosts. Its interceptor answers every request itself and never calls `chain.proceed`: a small PNG, drawn on the phone, for TEST_THUMBNAIL_LINK, a made-up link on i.ytimg.com, and for TEST_AVATAR_LINK, a made-up link on yt3.ggpht.com, and 404 for any other link. Only SavedThumbnailTest's video has the first, and only ChannelPictureTest's channel, PictureChannel, the second. The test starts the download through DownloadsRepository while MainActivity shows the empty inbox of the in-memory database, which a user-initiated job needs, and no screen lists the video, so Coil never sees the link. It checks that the saved thumbnail is in the download's folder, that the app's image loader opens it and refuses a copy of the same image under another name in its folder, that the download still plays from its files, and that removing it deletes it. ChannelPictureTest starts no activity: it subscribes to PictureChannel, which has that picture and no videos and which no other test subscribes to or lists, through SubscriptionsRepository, runs a check through UploadsChecker, and checks that the picture is in the pictures' folder, that the subscription names it, that the app's image loader opens it and refuses a copy of the same image under another name in its folder, that a second check keeps the same file, and that unsubscribing deletes it.

### The media files

app/src/androidTest/assets/media/ holds two files, which only the test APK contains:

- video.mp4: 30 seconds of FFmpeg's testsrc2 pattern, 320x180 at 30 frames a second, H.264 Constrained Baseline, level 3.0, with a key frame every second and no sound.
- audio.m4a: 30 seconds of a 440 Hz tone, AAC-LC, mono, 44.1 kHz, 48 kbit/s.

Both are plain MP4 files, not fragmented ones, with their index at the front. YouTube's separate formats are often fragmented, but ExoPlayer's progressive source reads both shapes, and the test checks the app's flow, not the container. The clip is 30 seconds long, so it can't end before the test sees it playing past 3 seconds.

FFmpeg generates both from its lavfi sources, so they are Dewfall's own content, under the repository's license. To make them again, run these from the repository's root:

```bash
ffmpeg -f lavfi -i testsrc2=size=320x180:rate=30:duration=30 -c:v libx264 -profile:v baseline -level 3.0 -pix_fmt yuv420p -g 30 -crf 36 -an -bsf:v filter_units=remove_types=6 -map_metadata -1 -metadata:s:v:0 encoder= -fflags +bitexact -flags:v +bitexact -movflags +faststart app/src/androidTest/assets/media/video.mp4
```

```bash
ffmpeg -f lavfi -i sine=frequency=440:sample_rate=44100:duration=30 -c:a aac -b:a 48k -ac 1 -map_metadata -1 -fflags +bitexact -flags:a +bitexact -movflags +faststart app/src/androidTest/assets/media/audio.m4a
```

x264 writes its version and options into the stream as an SEI message, as the first files made on November 21, 2026 showed. `-bsf:v filter_units=remove_types=6` drops every SEI message, as FFmpeg's docs show for H.264 ([filter_units](https://ffmpeg.org/ffmpeg-bitstream-filters.html#filter_005funits)). `-map_metadata -1`, the empty encoder tag and the bitexact flags keep FFmpeg's name and version out of the container. What is left is each track's handler name, VideoHandler and SoundHandler, and the MP4 brands. On November 21, 2026, FFmpeg 9.0.2 made files of 455,761 and 187,499 bytes, and `strings` found no encoder name in them. Another version may make other bytes, which still play. TestVideo's formats name the codecs `avc1.42C01E` and `mp4a.40.2`, so change them with the files.

### Running them

Connect an emulator or a phone, then run the tests with `ANDROID_SERIAL` set to its serial, from `adb devices`. Without it, the tests run on every device that adb sees, and fail when one of them can't run them. For example:

```bash
ANDROID_SERIAL=emulator-5556 ./gradlew :app:connectedDebugAndroidTest
```

- It installs the debug app and the test APK, and uninstalls both at the end. So it removes a debug build that was installed before, with its data.
- AGP turns the device's window animations off for the run, through `animationsDisabled` in `:app`'s build, without changing the device's settings.
- The report goes to app/build/reports/androidTests/connected/debug/index.html.
- Run them on Android 10 (API 29) and the newest Android before merging a change to the inbox, Search YouTube, the video screen, the player, the channel page or `:app`'s navigation, because the workflow runs them before merging only for the changes that its path filter names. On the Apple silicon Mac, boot the Android 17 emulator with `-feature -HardwareDecoder`, as [Checking the player by hand](#checking-the-player-by-hand) says.
- On Android 10, use a phone-sized emulator with three-button navigation, its usual default, so FullscreenClearOfBarsTest finds the navigation bar on a side in landscape. With gesture navigation it skips.
- When Espresso calls fail with RootViewWithoutFocusException, another window holds focus, often an ANR dialog. `adb -s <serial> shell dumpsys window displays | grep mCurrentFocus` shows which one.
- Name test methods without spaces, as [Writing tests](#writing-tests) says.

### The emulator tests workflow

Workflow 2 is .github/workflows/emulator-tests.yml. It runs `:app:connectedDebugAndroidTest`, `:core:database:connectedDebugAndroidTest`, the DAO tests and the migration tests, and `:core:download:connectedDebugAndroidTest`, with `--continue`, so one run reports all three, on an emulator, once with Android 10 (API 29) and once with Android 17 (API 37), the oldest and newest Android that the app supports.

- **When.** On every push to main, as workflow 2's plan says. Also on pull requests to main that change app/src/androidTest/, core/database/, core/data/, whose repositories ChannelSubscribeTest reaches the real database through, core/download/, the download engine, whose own tests run here too, core/model/, whose types the database's rows use and whose `initialOf` ChannelInitialTest checks, the workflow itself, gradle/libs.versions.toml, the Gradle wrapper, gradle.properties, settings.gradle.kts, the root build.gradle.kts, app/build.gradle.kts or build-logic/, so a change to the tests or the database, and Renovate's updates of Compose, Media3, Hilt, Room, AGP, androidx.test and Gradle, run them before merging. Branch protection doesn't require it, so its path filter can't leave a required check pending. GitHub's Actions tab can start it by hand too, but only once the workflow is on main, because workflow_dispatch "will only trigger a workflow run if the workflow file exists on the default branch" ([Events that trigger workflows](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#workflow_dispatch)).
- **What it misses before merging.** The Checks job doesn't compile androidTest. So a pull request that changes only other modules, such as a screen or the player, can break the tests' code or their run, and that shows only on main. Run the tests by hand before merging such a change, as [Running them](#running-them) says.
- **The emulator.** The images are Google's AOSP images, `system-images;android-29;default;x86_64` and `system-images;android-37.0;default;x86_64`, which have no Google apps. On November 21, 2026, Google's [list](https://dl.google.com/android/repository/sys-img/android/sys-img2-4.xml) had revision 8 of the first and revision 6 of the second. sdkmanager installs the newest emulator and image and can't pin them, so the job's log prints the versions that ran.
- **KVM.** GitHub's standard Linux runners have had KVM for the emulator since April 2, 2024 ([GitHub's changelog](https://github.blog/changelog/2024-04-02-github-actions-hardware-accelerated-android-virtualization-now-available/)), and the job turns it on with the udev rule from that changelog. On November 21, 2026, a standard Linux runner for a public repository had 4 CPUs, 16 GB of RAM and 14 GB of disk ([GitHub-hosted runners](https://docs.github.com/en/actions/reference/runners/github-hosted-runners)).
- **How the emulator runs.** With no window, no snapshot and swiftshader graphics, because the runner has no GPU. With `-feature -HardwareDecoder`, which keeps the emulator from offering its emulated hardware video decoders, so Android decodes in software. The emulator's own lib/advancedFeatures.ini describes the feature. With `-no-metrics`, which keeps the emulator from sending usage data to Google. Before the start, the log shows /dev/kvm, the AVDs that the emulator finds and its acceleration check. avdmanager and the emulator look for AVDs in different folders unless `ANDROID_AVD_HOME` names one, so both steps set it, and the job creates that folder first, because avdmanager uses the variable only when the folder exists. The step fails when the emulator doesn't list the AVD. The boot wait stops early when the emulator's process ends, and prints the end of the emulator's log. After boot, the job unlocks the screen with `adb shell wm dismiss-keyguard`, so the test's activity doesn't start behind the keyguard. The Android 10 job then checks that `adb shell settings get secure navigation_mode` prints 0, three-button navigation, which FullscreenClearOfBarsTest needs, and fails with a message if not. After the tests, it checks the JUnit results that the connected run writes: FullscreenClearOfBarsTest must have run once, with no `<skipped>`, because a skip passes the run. API 29 and API 37 run as separate jobs, and one failing doesn't cancel the other.
- **No key at boot, and no dialog over the tests.** The unlock sends no key. Until November 2026 it also sent KEYCODE_MENU (`input keyevent 82`) right after boot. When that key reached the launcher before its first window, Android's input dispatcher raised an ANR for an app with no focused window ([InputDispatcher.cpp](https://android.googlesource.com/platform/frameworks/native/+/refs/heads/main/services/inputflinger/dispatcher/InputDispatcher.cpp), `processNoFocusedWindowAnrLocked`). The ANR dialog is a focusable TYPE_SYSTEM_ALERT window ([BaseErrorDialog.java](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/services/core/java/com/android/server/am/BaseErrorDialog.java)). While it stayed on screen, it held window focus over the test's activity, so every Espresso call, such as `Espresso.pressBack()`, failed with RootViewWithoutFocusException. The tests that use only Compose's test calls passed in the same runs. That was [#266](https://github.com/dewfallapp/dewfall/issues/266), found in the failed runs' logcat on November 28, 2026. Both source files were read on that day. After the unlock, the job waits up to about 3 minutes for the launcher to take window focus, and fails if it doesn't. While it waits, it sends `wm dismiss-keyguard` again on each pass, in case the keyguard wasn't up yet at boot. It fails while an "Application Not Responding" or "Application Error" dialog is on screen, then and again 15 seconds later. It prints the ANRs that logcat holds before the tests, as a warning, and the ANRs that logcat still holds after the tests, also when they pass, because a passing run keeps no logcat.
- **After a dialog, wait for the activity's focus.** A test that calls Espresso on the activity's window, such as `intended` or `Espresso.pressBack()`, after a dialog has shown, first waits until the dialog has closed and the activity's window has focus, as ExportImportTest's `waitForActivityFocus` does. A call meant for the dialog itself, such as Back to close it, is outside this rule, because the activity's window has no focus while the dialog is open. No test makes such a call today. Espresso picks one root window and then waits up to 10 seconds for that window to have focus, without picking again ([RootViewPicker.java](https://github.com/android/android-test/blob/axt_2025_07_31_stable/espresso/core/java/androidx/test/espresso/base/RootViewPicker.java)). Its default matcher takes a dialog only once the dialog has focus ([RootMatchers.java](https://github.com/android/android-test/blob/axt_2025_07_31_stable/espresso/core/java/androidx/test/espresso/matcher/RootMatchers.java), `DEFAULT`). Both are at tag axt_2025_07_31_stable, Espresso 3.7.0, read on December 12, 2026. So an Espresso call made right after a dialog appears, before the dialog has focus, can pick the activity's window, which gets no focus while the dialog is open, and it fails with RootViewWithoutFocusException. ExportImportTest's `intended` after "Import data" did so on Android 17 now and then ([#354](https://github.com/dewfallapp/dewfall/issues/354)). It now runs once the dialog has closed and the activity's window has focus.
- **Permissions.** The token can only read the code. The job writes no issue and no comment, so a failure shows only as a failed run.
- **Cache.** It reads setup-gradle's cache, which the Checks job on main fills, and never writes it.
- **Failures.** When it fails or is cancelled, it uploads the test reports of `:app`, `:core:database` and `:core:download`, the emulator's logcat and the emulator's own log as an artifact, kept for 7 days. Anyone signed in to GitHub can read them, as with the daily check's logs. The app logs no user data ([ADR 0007](adr/0007-how-the-app-logs.md)), and the tests' data is made up.
- **Requests.** The tests send nothing to YouTube. The runner downloads the SDK packages and the image from Google, as the Checks job does for the platform and the build tools.
- **When the job breaks without an app change.** A new emulator or image release can break the job. Compare the versions in the log of the last run that passed with those of the run that failed. Run the tests by hand on a local emulator: if they pass there, the job's emulator flags or image need a change, not the app.

## Checking the YouTube layer on a phone

The saved responses and the daily check run the YouTube layer on the computer's JVM. The YouTube layer's debug screen runs it inside the app, on a phone or an emulator, with the app's own build: its desugaring, its Hilt setup and its logger. [architecture.md](architecture.md#the-youtube-layers-debug-screen) describes the screen. Only debug builds contain it.

Use it:

- After a NewPipeExtractor update, on Android 10 (API 29), the oldest version the app supports, and on the newest.
- When the daily check or a user reports a breakage, to see whether it happens on a phone.
- After a change to the YouTube layer, to desugaring, or to the app's minSdk or targetSdk.

An emulator reaches YouTube through the computer's network, so YouTube doesn't block its video calls the way it blocks GitHub's runners ([YouTube blocks the runners' video calls](#youtube-blocks-the-runners-video-calls)).

### Opening the debug screen

Install a debug build with `./gradlew :app:installDebug`. Then open "Dewfall debug" in the launcher, or run:

```bash
adb shell am start -n io.github.dewfallapp/io.github.dewfallapp.feature.youtubedebug.ui.YouTubeDebugActivity
```

### What to check

- Run each section with the input it starts with. All five should work, with the answers that the saved sets describe: NASA's channels for the search, Big Buck Bunny's details with a length of 10m 35s, NASA's uploads with no Shorts, Big Buck Bunny's formats with an expiry a few hours ahead, and Tears of Steel's tracks.
- In the Subtitles section, Tears of Steel lists written tracks, a Hebrew one among them tagged he, not iw, and at least one auto-generated English track. Read lines on a written track and on the auto-generated one. Each shows lines with plain text, no markup, and times within the film's 12:14. No auto-generated line starts with the last row of the line before it. Auto-generated lines may overlap, so their overlap count may be above 0.
- The details and stream links sections share one fetch of a video's page (#181): wait a minute after any earlier call on the video, then run one section and the other within a minute: the second sends no request and logs "Video page shared" at DEBUG. To see both fetch, wait a minute between them.
- A wrong ID, such as @NASA, shows "Not a video ID" or "Not a channel ID", and sends nothing.
- The failure categories show as text. The IDs of the saved sets VIDEO_PRIVATE and CHANNEL_TERMINATED, in SavedSet.kt, give PRIVATE and CHANNEL_CLOSED. With the network off, every call gives NETWORK.
- Cancel while a call runs shows Cancelled. Leaving the screen stops its calls. Neither writes a "YouTube call failed" line, because a cancelled call isn't a failure.
- `adb logcat -d | grep ' Dewfall'` shows only constant messages with call names, categories and counts, never a search text, ID, title, subtitle text or URL. ADR 0007 lists what counts as user data.
- On Android 10, NewPipeExtractor runs with core library desugaring, and Animal Sniffer doesn't check NewPipeExtractor's own calls ([architecture.md](architecture.md#formatting-and-lint)). An API that Android 10 lacks shows up as NoSuchMethodError, NoClassDefFoundError, VerifyError or AbstractMethodError in `adb logcat -b crash -d`. These are errors, which the layer doesn't catch, so the app stops. A missing API that throws an exception instead shows as BROKEN, with an ERROR line in logcat.
- The calls run from the main thread, so a request that the layer didn't move off the main thread would fail with NetworkOnMainThreadException, which shows as BROKEN. Six working calls, the listing and the lines included, also show that the layer is main-safe.
- The screen in light and dark theme, with dynamic color on Android 12 and later, and at a large font size, such as `adb shell settings put system font_scale 2.0`. Text wraps, and nothing sits under the system bars or the display cutout.

### Checking that release builds leave it out

`:app` adds the debug screen to debug builds only. Build both APKs:

```bash
./gradlew :app:assembleDebug :app:assembleRelease
```

Then count the debug screen's classes and its activity in the release APK, which is unsigned until the release workflow signs it (#78). apkanalyzer comes with the Android SDK command-line tools, in $ANDROID_HOME/cmdline-tools/latest/bin.

```bash
apkanalyzer dex packages --defined-only app/build/outputs/apk/release/app-release-unsigned.apk | grep -c youtubedebug
```

```bash
apkanalyzer manifest print app/build/outputs/apk/release/app-release-unsigned.apk | grep -c YouTubeDebugActivity
```

Both print 0. For app/build/outputs/apk/debug/app-debug.apk, the first prints several hundred and the second prints 1, which shows that the commands find the screen where it is. The release workflow on version tags should run the same two commands, and fail if either finds the screen. A comment on #78, the task that adds the workflow, asks for this.

## Checking a release build by hand

R8 shrinks release builds only, as [The release build](architecture.md#the-release-build) describes. It can remove a class or a method that the app finds by name while it runs, and no test sees that, because the tests run debug builds. So check a release build on Android 10 and the newest Android before each release, and after a change to app/src/main/keepRules/, and after an update of NewPipeExtractor, Hilt or AGP.

**Installing it.** The release APK is unsigned. Sign a copy with a throwaway key, and keep both outside the repository. A debug build has another signature, so uninstall it first, which deletes its data. Set `check` to a folder outside the repository first.

```bash
./gradlew :app:assembleRelease
```

```bash
keytool -genkeypair -keystore "$check/check.jks" -alias check -keyalg RSA -keysize 2048 -validity 30 -dname CN=check -storepass checkonly
```

```bash
"$ANDROID_HOME/build-tools/36.0.0/apksigner" sign --ks "$check/check.jks" --ks-pass pass:checkonly --out "$check/check.apk" app/build/outputs/apk/release/app-release-unsigned.apk
```

```bash
adb install "$check/check.apk"
```

**What to check.** Keep `adb logcat` running. It must hold no crash, no ClassNotFoundException, NoSuchMethodException or NoSuchFieldException from Dewfall's process, and no DEBUG or INFO line with a Dewfall tag.

- **Every screen with a ViewModel.** Hilt finds ViewModels through generated code that R8 once broke ([google/dagger#4739](https://github.com/google/dagger/issues/4739)). Open onboarding, the inbox, Channels, Downloads, Settings, its battery step, Search YouTube, a channel page, a video, Search subtitles, the saved subtitles around a moment, and the Takeout import.
- **The icons.** Release builds also lose the resources that nothing seems to use. See the app's icon in the launcher, and the drop in the media notification while a video plays, as [Checking the app icon by hand](#checking-the-app-icon-by-hand) describes them.
- **YouTube.** Search, play a video, and see its thumbnails, description and channel. Play in the background and use the notification. Use the mini player and fullscreen.
- **Downloads.** Download a video with a tap, on Android 10, where a worker runs it, and on the newest Android, where a job does. Play it with airplane mode on. Run the overnight work, as the next step says.
- **The overnight work.** Keep the signed release build installed, and use an emulator of Android 14 or later without Google Play. Subscribe to about seven channels, so that the check takes a few seconds. Move the clock, and find and force the job, as [Checking the overnight check by hand](#checking-the-overnight-check-by-hand) says. That section confirms its steps with INFO lines, which a release build doesn't have. Look at these instead:
  - **A stop.** Set the emulator charging with `adb shell dumpsys battery set ac 1` and `adb shell dumpsys battery set status 2`. Force the job, stop it about 3 seconds later with that section's `timeout` command, and run `adb shell dumpsys battery unplug` right away. The job history at the end of `adb shell dumpsys jobscheduler` has a START line for the job, and a STOP line that ends in "timeout". A new job for the overnight work waits, with CHARGING among its unsatisfied constraints. The inbox shows new videos of some of the channels.
  - **A run to its end.** Set the emulator charging again. The new job may start by itself, on a Wi-Fi network that Android has checked. If it doesn't, read its ID and force it. With the app's notifications allowed, the shade shows "Downloading new videos" with a count, such as "Video 7 of 14". The inbox then shows new videos of the other channels too. When the run ends, its STOP line ends in "app called jobFinished", the next job has a minimum latency of 12 hours, and the Downloads screen lists the downloaded videos. When YouTube refuses a video, the run ends there with the same two signs, and the rest say "Waiting to download". A latency of about 15 minutes instead isn't a fault of R8 by itself: the app tries again then after a failed check, a lost connection, a failure on the phone or a wait for space.
  - **Afterwards.** Run `adb shell dumpsys battery reset`, and put the clock back as the linked section says. Keep the app for the next steps.
- **What the app stores.** Change settings, subscribe to a channel, end the process and open the app: all of it is still there.
- **Navigation.** Open a video from a channel page and go home. End the process with `adb shell am kill io.github.dewfallapp`, and check with `adb shell pidof io.github.dewfallapp` that it is gone. Android can keep it while the player's service runs. Then use `adb root` and `adb shell kill -9` with its process ID, on an emulator image without Google Play. Open the app from the recent apps: the same screen shows, and Back goes to the channel page.
- **Files.** Import a Takeout file, export the app's data, and import that file.
- **Subtitles.** Mark a video with subtitles as watched, search for a word in it, open the moment, and read the saved subtitles with airplane mode on.

**Rhino and protobuf.** Playing a video doesn't always run one of YouTube's scripts, so it doesn't prove that Rhino works. Check that on its own, after every NewPipeExtractor update too. Write a small Java program that calls Rhino the way NewPipeExtractor's JavaScript.java does, with `setInterpretedMode(true)` and `initSafeStandardObjects()`. Let its scripts use string and array functions, a regular expression and `new RegExp`, typed arrays, JSON, Map and Set, and a caught TypeError. Let it also parse a few bytes with NewPipeExtractor's `Xtags.XTags.parseFrom`, and read a key and a value by reflection from the fields `xtags_`, `key_` and `value_`, because R8 inlines the getters. Compile it against NewPipeExtractor's jars, turn it into a dex jar with d8, push it and the release APK to /data/local/tmp, and run it with the APK's classes, where Probe is the program's class:

```bash
adb shell CLASSPATH=/data/local/tmp/check.apk:/data/local/tmp/probe.jar app_process /system/bin Probe
```

Then check that the program notices when a rule is missing. Build two more APKs, each without one of newpipe-extractor.keep's two keep rules, and run it with each. Without Rhino's rule, every script must fail and the protobuf message must pass. Without protobuf's rule, only the protobuf message must fail. Put the rules back afterwards. Each of these builds overwrites the mapping file, so copy the release's own first, as the [release checklist](release.md#release-checklist) says.

### Reading a trace from a release build

A stack frame from a release build keeps its class and method names, but holds `r8-map-id-` and a hash where the source file's name was, and its number isn't a line in the source. R8 also merges classes and moves code, so a frame can name the wrong class. Turn the trace back with the mapping file of the same build, which has to be kept for each release, as the [release checklist](release.md#release-checklist) says, and the `retrace` tool from the Android SDK command-line tools:

```bash
"$ANDROID_HOME/cmdline-tools/latest/bin/retrace" mapping.txt trace.txt
```

It reads both an uncaught exception's trace and the frames under Dewfall's own WARN and ERROR lines.

## Checking the player by hand

The player's unit tests cover its decisions, as [The player](architecture.md#how-the-playback-tests-run) describes. The code that turns Media3's objects into those decisions, the service, the session, the notification and the screen run only on a device. So a change to `:core:playback`, the video area, the mini player, fullscreen or MainActivity's visibility signal gets these checks, on emulators with Android 10 (API 29), Android 12L (API 32) and the newest Android, unless a check says it needs a real phone. Android 12L matters because Media3 starts the foreground service before play only on API 31 and 32. Install a debug build with `./gradlew :app:installDebug`, and open videos from Search YouTube.

- **Playing.** Open a video and see it start, with sound and picture together. Seek, pause and play. Play a short video to its end, see the button offer to play it again, and replay it from the start.
- **A long video.** Play a video an hour or longer for several minutes at 1080p, and seek near its end. This checks MediaRequests' request shape, which no unit test reaches.
- **Live.** Open a live stream and see "Live".
- **Networks.** Play once on Wi-Fi and once on mobile data only, after `adb shell svc wifi disable`, and turn Wi-Fi back on with `adb shell svc wifi enable`. Turn the network off while playing, see the failure, then "Try again" with it on.
- **The background.** Play and go home: the sound goes on, and the notification shows the title, the channel name and pause. Pause and play from it, and from the lock screen. Turn the screen off for 10 minutes, then force Doze with `adb shell dumpsys deviceidle force-idle`: the sound goes on. Restore it with `adb shell dumpsys deviceidle unforce`. Tap the notification: Dewfall opens as it was.
- **The picture in the background.** While a 1080p video plays, compare the received bytes in `adb shell cat /proc/net/dev` over one minute with the app visible and with it in the background: far fewer in the background. Come back: the picture shows again at the current position. Play a live stream on mobile data and go home for three minutes: the sound goes on, and the bytes per minute are no more than about 20 percent above those with the app visible. The segments keep their variant in the background, so the bytes should match, and the margin allows for segments of different sizes and for the variant ExoPlayer adapts to within the limit. Come back: the picture returns, within the 480p limit, as the platform codec's lines in `adb logcat` show by its size.
- **Leaving early.** Open a video and go home before it starts: no sound, and coming back it waits for play. The developer option "Don't keep activities" no longer stops background play: with it on, play, go home, and come back: the video screen shows it still playing.
- **Stopping.** Minimize a playing video and tap the mini player's close button: the sound stops, the notification and the mini player go away, and `adb shell dumpsys media_session` shows no title or channel name. Remove Dewfall from the recent apps while it plays: the sound stops and the notification goes away. Resize a split screen window, or change the theme, while it plays, and see it keep playing.
- **Minimizing.** Minimize a playing video with the button, with the back gesture, and with a quick double tap: the screen it was opened from, such as the inbox or Search YouTube, shows as it was, the app goes back once, and the mini player shows the title, the channel name and pause while the sound goes on. Minimize a paused video: it stays paused, and the mini player offers play. Minimize one that is still loading: it starts, and the mini player shows it. Minimize one whose details failed: the mini player says "Now playing".
- **The mini player.** Pause and play from it. Let a short video end and play it again from the start. Turn the network off until the player runs out of data, turn it on, and press play: it plays on. Tap its title: the video screen shows the video at the same position, playing or paused, without starting it again. Open the same video from search: the same. Open another video that has never played: it starts from the start.
- **The mini player's layout.** Scroll the search results to the end with the mini player, at the default and the largest font size, with gesture and three-button navigation: the last result is fully above it, and a long title wraps. Type in the search field: the keyboard covers the mini player, and the results end above the keyboard. On a tablet or a resizable emulator, its background fills the width and its content sits in a centered column. Minimize and open the video again a few times while watching the screen above it during the animation: no text hides under it. Scroll the results to their end, open the last video, and go back with one back gesture: the list is where it was, with the last result above the mini player (#241).
- **Minimized in the background.** Minimize a playing video, go home, and tap the notification: the screen under the video screen shows with the mini player, still playing, and the received bytes in `adb shell cat /proc/net/dev` stay low, because the picture is off until the video screen opens. Compare the bytes of a 1080p video over one minute with the video screen open and minimized: far fewer minimized. Open it again: the picture shows at the current position. Minimize a video that is still loading and go home at once: no sound, and coming back the mini player offers play. On Android 10, make the back gesture on the inbox with the mini player, which finishes the root activity there: the sound plays on, and the notification reopens the inbox with the mini player. Minimize a playing video, go home, and end the process: coming back shows no mini player, and nothing plays. Minimize a paused video, go home, wait over 10 minutes until the service leaves the foreground, and stop it with `adb shell am make-uid-idle io.github.dewfallapp`: coming back shows no mini player, and opening the video goes on from where it was paused.
- **Resume and watched.** Each check opens videos from Search YouTube. Pause a long video at a few minutes, go back, and open it again: it starts where it was paused. Play one, minimize it, close the mini player, remove Dewfall from the recent apps, and open it again: it starts where it was. Play a short video to its end and open it again: it starts from the start, and its chip says "Watched". On a video that hasn't been watched, seek to about 85 percent and let it play past 90 percent: within 30 seconds, or at once on pause, the chip changes to "Watched" by itself. Tap "Watched": it says "Mark as watched", and pausing past 90 percent leaves it so, until the video plays to its end. Tap "Mark as watched" while it plays: the chip says "Watched", playback goes on, and the video opens again at the same place. Seek from about 50 to 95 percent while it plays: the chip changes to "Watched" (Phase 7 decides whether a seek should count). Open a live stream, pause it, and open it again: it starts at the live edge. Play a video, go home, let it play on for a minute and pause from the notification, wait over 10 minutes so the service leaves the foreground, then end the process with `adb shell am kill io.github.dewfallapp` and come back: the video screen waits at the later, paused position. Open a video that resumed, let it play on, pause it in the background, and wait until Android stops the player as in the check above: the screen waits at the later position. With `adb shell dumpsys media_session`, no video ID shows. `adb logcat` shows no video ID or position.
- **Keep.** On any video, a live stream included, the chip row shows "Keep" between the download chip and "Mark as watched". Tap it: it says "Kept", selected, with a check, and playback goes on. Leave and open the video again: it still says "Kept". On a downloaded video, the Downloads screen's row shows the "Kept" badge before the channel name, and TalkBack reads "Kept" with the row. Remove the download and download the video again: the row still shows "Kept". Tap "Kept" on the video screen: it says "Keep", and the badge goes. At the largest font size, the chips wrap onto new lines and the badge's word shows in full. `adb logcat` shows no video ID.
- **A video that can't decode, minimized.** On the Android 17 emulator without `-feature -HardwareDecoder`, open a video and minimize it: if the mini player shows, play fails again and gives no reason, and opening the video screen says why.
- **Fullscreen on a phone.** In light mode, enter fullscreen while a video plays: the phone turns to landscape, the colors are dark, and the sound doesn't pause. The controls and the system bars hide 3 seconds after the last touch while it plays, with light bar icons while they show, and a tap brings them back. A tap while they show hides them. With them hidden, swipe from an edge: the bars show for a moment and hide again. In landscape with three-button navigation, show the bars: they cover no part of the title or the control row, and nothing moves. Turn the phone the other way round: it follows when auto-rotate is on. Exit with the button and with the back gesture: portrait, the bars back, still playing.
- **Fullscreen controls.** With them hidden, pause with `adb shell input keyevent KEYCODE_MEDIA_PAUSE`, let a short video end, and turn the network off until the player runs out of data: each time the controls show. Press play: they stay, and hide 3 seconds later. Tap while paused: they stay. Press a key on a hardware keyboard: they show. With `adb shell settings put secure accessibility_interactive_ui_timeout_ms 60000` they hide only after a minute. Put it back with `adb shell settings delete secure accessibility_interactive_ui_timeout_ms`. With TalkBack on, where the emulator has it, they show and stay.
- **More fullscreen.** On an emulator with a display cutout, no text, control or picture sits under it. A live stream says "Live". Turn the network off while it plays: the failure shows with "Try again" and the exit button. At the largest font size, the title wraps in its box and the controls are whole. On Android 17 in light mode, connect a hardware keyboard or change the navigation mode in fullscreen: the bar icons stay light. Go home and come back, and tap the notification: still fullscreen, still playing. Pause, go home, end the process with `adb shell am kill io.github.dewfallapp`, or, if that leaves it running, as on Android 10 while the paused service is in the foreground, with `adb shell kill -9` and the process ID from `adb shell pidof io.github.dewfallapp` after `adb root`, then `adb unroot`. On the Android 10 emulator, `run-as io.github.dewfallapp kill -9` answered "unknown pid" for it. Come back: fullscreen shows, waiting for play, and the back gesture leaves it and turns the phone back to portrait.
- **Fullscreen on large screens.** On a tablet in portrait, in split screen, and on a foldable or resizable emulator: fullscreen keeps the window's shape, with black around the video. Enter fullscreen unfolded, fold, and leave fullscreen: the phone is in portrait. On the Pixel Fold emulator, `adb shell cmd device_state state 0` folds it, and the outer screen asks for a swipe up before the app goes on there. In split screen Android keeps the status bar, which the app can't hide there, so check only that nothing sits under it.
- **Dismissing.** On Android 10, pause in the background, wait over 10 minutes, and dismiss the notification: playback stops. Come back: the video waits at its position, and play goes on from it. Android 11 and later show media as a player in Quick Settings or the shade, and hide a paused one about 10 minutes after it pauses, the same moment the notification becomes dismissible, so this check runs on Android 10 only.
- **Coming back.** Play, go home, let it play a minute, and pause from the notification. Wait over 10 minutes, so the service leaves the foreground, then stop it with `adb shell am make-uid-idle io.github.dewfallapp` where this Android has it. Send `adb shell input keyevent KEYCODE_MEDIA_PLAY` while the process lives on: nothing plays. Come back: the video waits at the paused position. Go home again, end the process with `adb shell am kill io.github.dewfallapp`, and send the key again: the app doesn't start, and nothing crashes. Come back: the video waits at the position it had when you left the app.
- **A notification left behind.** On Android 10: pause in the background and wait over 10 minutes, until the notification can be dismissed. Within about a minute, before Android stops the service, end the process with `adb shell am kill io.github.dewfallapp`. That works here, because the service has left the foreground. If it leaves the process running, use `adb shell kill -9` with the process ID from `adb shell pidof io.github.dewfallapp` after `adb root`, then `adb unroot`, as in [More fullscreen](#checking-the-player-by-hand). Check with `adb shell pidof` that the process ended and the notification still shows. Tap its play button: nothing plays, nothing crashes, and the notification goes away.
- **The end in the background.** Let a short video end in the background, then press Play in the notification once, on Android 10 to 12, or send `adb shell input keyevent KEYCODE_HEADSETHOOK` once: it plays again from the start.
- **Failures in the background.** Turn the network off while playing in the background, turn it on, and press play in the notification: it plays on from the same position, and the video screen shows no failure.
- **Sound.** Start music in another app while a video plays, and see the video pause. On a real phone, unplug headphones, or turn off a Bluetooth headset, while a video plays, and see it pause.
- **The screen.** Watch a video past the screen timeout without touching the screen, and see it keep playing.
- **Buttons.** In the background, send `adb shell input keyevent` with KEYCODE_MEDIA_PAUSE, KEYCODE_MEDIA_PLAY and KEYCODE_HEADSETHOOK: they pause and play. KEYCODE_MEDIA_NEXT, KEYCODE_MEDIA_PREVIOUS, KEYCODE_MEDIA_FAST_FORWARD and KEYCODE_MEDIA_REWIND: nothing changes. On Android 10, the notification shows only play and pause. On the newest Android, the media player in the notification shade plays, pauses and seeks with its seek bar, and shows no previous or next button. On a real phone, a Bluetooth headset's play and pause button pauses and plays in the background, and its next button does nothing.
- **Playing again after the foreground ended.** On Android 12L and the newest Android, pause from the shade and wait over 10 minutes. The moment `adb shell dumpsys activity services io.github.dewfallapp` no longer shows `isForeground=true`, and before Android stops the service about a minute later, send `adb shell input keyevent KEYCODE_MEDIA_PLAY`: the sound plays, and the service is in the foreground again. The shade's player disappears at that same moment, so the key stands in for its play button. On Android 12L this runs Media3's API 31 and 32 path that starts the foreground service before play.
- **Android 17's background audio.** On Android 17, with `adb shell cmd audio set-enable-hardening throw`, play in the background for a minute: the sound goes on, nothing crashes, and `adb shell dumpsys audio` shows the app's AudioTrack started with `mutedState:none` and no new AudioHardening line. Then run the check above with it still on. If the sound doesn't play, that is a bug to report. An AudioHardening line at the moment `am force-stop` ends the app comes from the dying process, not from background play. Turn it off with `adb shell cmd audio set-enable-hardening disable`.
- **The Android 17 emulator.** On the Apple silicon Mac where the checks ran, the Android 17 image's emulated hardware video decoders fail at decode time, so every video says it can't play on this phone. Boot it with `-feature -HardwareDecoder`, which makes Android use its software decoders, as the checks on November 21, 2026 found.
- **What other apps see.** Check that `adb shell dumpsys media_session` shows the random playback ID, the title and the channel name, no video ID or link, and the same constant error message after any failure.
- **The log.** Check that `adb logcat` shows no link, ID or title, and no line from Media3's own tags. Lines from Android's media codecs, such as MediaCodec or CCodec, and from the system's MediaSessionService, come from the platform, not from Media3.
- **The live check.** Run `./gradlew :core:youtube:liveYouTubeCheck` by hand when the stream links call changes, because the runners skip that call.

## Checking the channel page by hand

The channel page's reducer, ViewModel and screenshot tests cover its decisions and its look, and ChannelSubscribeTest covers subscribing on an emulator. A change to the channel page, its subscription card or the way into it gets these checks too, on emulators with Android 10 (API 29) and the newest Android. Install a debug build with `./gradlew :app:installDebug`, and reach the page from a video's channel.

- **Opening it.** Open a video from Search YouTube and tap its channel: the channel page shows, and the video plays on in the mini player. Tap the channel twice quickly: one page opens, and one back gesture leaves it. Open an upload from the page, then tap that video's channel: the same page shows again. Tap the mini player on the page: the video screen opens.
- **Subscribing.** Tap "Subscribe": the card says "Subscribed" at once. Go back, open the page again: still subscribed. Close the app from the recent apps, open it again, and reach the page: still subscribed.
- **Unsubscribing.** Tap "Unsubscribe", in light and in dark: the dialog names the channel. Cancel it, with the button, the back gesture and a tap outside: nothing changes. Change the theme with it open: it stays. Confirm: the card says "Not subscribed".
- **Offline.** Subscribe, turn the network off with `adb shell svc wifi disable` and `adb shell svc data disable`, and open the page again: it shows the channel's name, its description and "Unsubscribe", and says that YouTube can't be reached, with "Try again". Unsubscribe, then subscribe again: the name and the card stay. Turn the network on and tap "Try again": the uploads show. A channel you don't follow shows only the failure offline.
- **TalkBack.** With TalkBack on, where the emulator has it, tap "Subscribe" and "Unsubscribe": TalkBack says "Subscribed to" or "Not subscribed to" and the channel's name once after each, and not again after a rotation or a theme change. The video screen's channel reads its name and "Open" with it.
- **The description.** A channel with a long description shows three lines and "More". "More" shows all of it, and "Less" folds it again. A channel with a short description has no button.
- **Layout.** Check light, dark and the largest font size, a tablet-sized window and split screen: the content sits in one centered column, text wraps, and nothing sits under the system bars, the display cutout or the mini player.
- **Process death.** Open a channel page, go home, end the process with `adb shell am kill io.github.dewfallapp`, and come back through the recent apps: the same channel's page loads again.
- **The log.** Check that `adb logcat` shows no channel ID, name, description or video title.

## Checking Search YouTube's channel results by hand

The search reducer, ViewModel and screenshot tests cover the channel rows' decisions and look, and SearchChannelTest covers subscribing from a row on an emulator. A change to the channel rows, their button or the way from them to the channel page gets these checks too, on emulators with Android 10 (API 29) and the newest Android, with a real search, such as "sourdough" or "NASA".

- **The rows.** The channels show under "Channels", above "Videos", each with its emblem, name and at most two lines of excerpt. YouTube's excerpts can hold runs of spaces and invisible characters, as NASA Goddard's does in the saved SEARCH_NASA response, a zero-width joiner among spaces. The row shows each run of spaces as one space, but keeps the joiner: check that they read cleanly.
- **Subscribing.** Tap "Subscribe": the button says "Subscribed" at once, without a question. Open the channel's page from the row: it says "Subscribed". Go back: the same results show, and the row still says "Subscribed". Unsubscribe on the page, go back: the row says "Subscribe".
- **Unsubscribing.** Tap "Subscribed", in light and in dark: the dialog names the channel. Cancel it, with the button, the back gesture and a tap outside: nothing changes. Change the theme with it open: it stays. Confirm: the row says "Subscribe".
- **Opening a channel.** Tap a row outside its button: the channel page opens. Tap a row twice quickly: one page opens, and one back gesture leaves it.
- **TalkBack.** With TalkBack on, where the emulator has it, the button reads "Subscribe to" or "Subscribed to" and the channel's name. After a tap, TalkBack says the new state once, and not again after a rotation or a theme change.
- **Layout.** Check light, dark and the largest font size, a tablet-sized window and split screen: at the largest font the button moves under the name, text wraps, and nothing is cut off.
- **The log.** Check that `adb logcat` shows no channel ID, name or excerpt after searching, subscribing and unsubscribing.

## Checking the Channels screen by hand

The Channels screen's reducer, ViewModel and screenshot tests cover its rules and its look, the DAO tests its read, and ChannelsNavigationTest and NavigationBarLargeFontTest the navigation bar on an emulator. A change to the Channels screen, its read or the navigation bar gets these checks too, on emulators with Android 10 (API 29) and the newest Android. Install a debug build with `./gradlew :app:installDebug`.

- **The bar.** The bar shows "Inbox", "Channels", "Downloads" and "Settings" on the inbox, the Channels, Downloads and Settings screens and channel pages, and hides on Search YouTube, the battery step opened from Settings and the video screen. Check its colors in light, dark and dynamic color: the bar's background is the surface container color, the selected destination has its filled glyph on the indicator pill with its label in the strong text color, and the other destinations have their outlined glyphs and labels in the weaker text color. At the largest font size the bar grows and no label is cut off.
- **The list.** With a few subscriptions, including one with an accented name, the Channels screen shows the count, the channels by name with the accented one among its plain letter, and "Last upload ..." for each channel whose videos were saved. A channel subscribed to with no saved video, such as from an import, has no such line. The line comes from saved videos only, so it can be older than the channel's real last upload until a refresh saves its uploads again; that is expected.
- **Taps.** Tap a row: its channel page opens, with "Channels" selected. Tap "Inbox", then "Channels": the same page. Tap "Channels" on it: the list. Tap a row twice quickly: one page opens.
- **Back.** The back gesture on the Channels screen shows the inbox, and on the inbox it leaves the app.
- **Search.** The search button opens the "Choosing a search" sheet, whose "Search YouTube" opens Search YouTube with no bar, and its back arrow returns to the Channels screen.
- **The mini player.** Minimize a video, then tap "Channels": the video plays on in the mini player, just above the bar, and the last row scrolls fully above both.
- **No channels.** Unsubscribe from everything: "No channels yet" with a "Search YouTube" button.
- **Layout.** Check a tablet-sized window and split screen: the card sits in one centered column, and nothing sits under the system bars, the display cutout, the mini player or the bar.
- **Process death.** Close the mini player first. Open a channel from Channels, go home, end the process with `adb shell am kill io.github.dewfallapp`, check that `adb shell pidof io.github.dewfallapp` prints nothing, and come back through the recent apps: the same channel page, "Channels" selected, and the back gesture shows the Channels screen. Do the same with the Channels list scrolled down: the same scroll position.
- **The log.** Check that `adb logcat` shows no channel ID or name.

## Checking the inbox by hand

The inbox's reducer, ViewModel, DAO and screenshot tests cover its rules and its look, and InboxFromChannelTest covers the way in from a channel page on an emulator. A change to the inbox, its query or the way into it gets these checks too, on emulators with Android 10 (API 29) and the newest Android. Install a debug build with `./gradlew :app:installDebug`.

- **Opening the app.** With no subscription, the app opens on the inbox with "No channels yet" and a "Search YouTube" button, which opens Search YouTube. Its back arrow and the back gesture return to the inbox, and opening it again shows an empty field.
- **Filling it.** Subscribe to a channel on its page and go back: the inbox shows its card with its 2 latest videos, newest first, and "That's everything for now." under the last card. Subscribe to a second channel: the card with the newest video comes first.
- **Taps.** Tap a video: its video screen opens, and one back gesture returns to the inbox at the same scroll position. Tap a card's channel row: the channel page opens. Tap either twice quickly: one screen opens.
- **Watched and started.** Mark a video watched on its video screen and go back: it leaves the inbox, and no older video takes its place. Open an old video from a subscribed channel's page, watch a few seconds and leave it: it joins the inbox until it is marked watched. Mark everything watched: "You're all caught up" with the number of channels.
- **The mini player.** Minimize a video over the inbox: the mini player shows at the bottom, and "That's everything for now." scrolls fully above it. Tap the same video in the inbox: it plays on from where it was.
- **Layout.** Check light, dark, dynamic color and the largest font size, a tablet-sized window and split screen: the cards sit in one centered column, text wraps, and nothing sits under the system bars, the display cutout or the mini player.
- **Process death.** Close the mini player first, because a playing or paused video keeps the process alive through its media service. Scroll down the inbox, go home, end the process with `adb shell am kill io.github.dewfallapp`, check that `adb shell pidof io.github.dewfallapp` prints nothing, and come back through the recent apps: the same videos at the same scroll position. Do it again with a check's banner showing, from a check on [a network that reaches nothing](#a-network-that-reaches-nothing): the banner is gone after the process ends, and the same card is at the top.
- **Offline.** Turn the network off with `adb shell svc wifi disable` and `adb shell svc data disable`, and open the app: the inbox shows the same videos under "You're offline. Downloaded videos still play.", and `adb logcat` shows no request.
- **Going offline.** Turn the network back on with `adb shell svc wifi enable` and `adb shell svc data enable`, and wait until the banner goes. Give the inbox a downloaded video and one with no download: subscribe to a channel with new videos and download one of its two. With the inbox open, turn airplane mode on with `adb shell cmd connectivity airplane-mode enable`. After about a second the banner shows. A video with no download, or with a waiting one of the app's, says "Can't stream right now" with no button, and a downloaded one keeps its check mark. Both open on a tap, and the downloaded one plays. Turn airplane mode off with `disable`: the banner goes and the buttons return. Turn off Wi-Fi alone, with mobile data on: no banner shows. TalkBack reads the banner once when it appears, and again after each check that you start offline.
- **Coming back online.** With a network, start the app cold, and also go home for a minute and come back: no offline banner flashes.
- **The log.** Check that `adb logcat` shows no video ID or title, and no channel ID or name.
- **Checking for new videos.** Turn the network back on with `adb shell svc wifi enable` and `adb shell svc data enable`. Subscribe to two channels, then tap "Check for new videos": the line under "Dewfall" reads "Checking for new videos", the glyph turns, a second tap does nothing, and the channels' new videos show once it ends, with "Inbox" again. Start a check and open Search YouTube while it runs, then come back: it still runs, or has ended with the videos saved. On a network that reaches nothing, a check shows the connection banner with "Try again", which starts a check again. With airplane mode on, the offline banner stays instead, and the check's banner shows once airplane mode is off. With animations off (`adb shell settings put global animator_duration_scale 0`), the glyph stays still and the words still change; put the scale back to 1 after. With TalkBack, the screen reader says "Checking for new videos" when a check starts. `adb logcat -s Dewfall.UploadsCheck` shows only counts and the failure's name.

### A network that reaches nothing

Give the device a private DNS host that doesn't exist, so Android reports a network but no name resolves. Close the app first, so it holds no open connection to YouTube. Note both settings, because the device may use a private DNS host already:

```bash
adb shell settings get global private_dns_mode
```

```bash
adb shell settings get global private_dns_specifier
```

Then set the host. On Android 10 a check there takes about 17 seconds to stop.

```bash
adb shell settings put global private_dns_specifier dns.example.invalid
```

```bash
adb shell settings put global private_dns_mode hostname
```

After the check, put back what you noted with `settings put`. Delete a setting that read `null`:

```bash
adb shell settings delete global private_dns_mode
```

```bash
adb shell settings delete global private_dns_specifier
```

## Checking the app icon by hand

AppIconTest checks the icon's files and colors, but no test sees what Android draws. So a change to the icon, the launch theme or the media notification's small icon gets these checks on Android 10 (API 29), Android 12 or 13, and the newest Android. Open the app from the launcher each time, not with `adb shell am start`, because Android may leave the icon off the splash screen otherwise. End the app before each cold start with `adb shell am force-stop io.github.dewfallapp`.

- **The launcher.** The home screen and the app drawer show the pale drop with its moon on green, with the whole drop inside the launcher's shape. On Android 17, the wallpaper settings offer other icon shapes under Icons, Shape: the drop stays whole in each.
- **Themed icons.** On Android 13 or later, turn on themed icons in the wallpaper settings, which Android 17 calls "Minimal" under Icons, Style: the drop and the moon show in the wallpaper's two colors, in light and in dark mode.
- **The splash screen.** On Android 12 and later, light mode shows the whole icon. Dark mode shows the drop alone on Android 12 and 13, and the whole icon or the drop alone on Android 14 and later, because the colors there are close to Android's limit ([architecture.md](architecture.md#the-theme)). The moon shows each time. Android 10 shows only the surface color.
- **The media notification.** While a video plays on Android 10, the status bar and the notification in the shade show the small drop, and its moon can be seen. On the newest Android, the media player in the shade shows it, and on December 31, 2026, Android 17's status bar showed no icon for it. Check light and dark.

## Checking images by hand

Screenshot tests show only made-up fills, and the unit and emulator tests send no image request, so a change to the image loader, its rules or a row's image gets these checks on an emulator or phone with a network, Android 10 (API 29) and the newest Android:

- **Real images.** Search for a word, open a channel page from a result, subscribe, check for new videos in the inbox, open the Channels screen, and open a video: each row shows its video's thumbnail under the length tag, and each channel its picture with the emblem's ring. Images fill their boxes and circles, cut to their shape. Check light, dark and the largest font size.
- **Placeholders.** With channels subscribed, clear only the app's cache, in Android's settings under Apps, Dewfall, Storage, "Clear cache", end the app with `adb shell am force-stop io.github.dewfallapp`, because images already in memory would still show in a running app, turn the network off with `adb shell svc wifi disable` and `adb shell svc data disable`, and open the app: the inbox's rows show the plain box with the length, and its cards the emblem with the initial, and taps open videos as before. Turn the network back on: once a list shows again, the images load.
- **The cache.** With images loaded, end the app with `adb shell am force-stop io.github.dewfallapp`, so only the disk cache can show them, turn the network off and open the inbox and the Channels screen again, which read from the phone, unlike Search YouTube and channel pages, which need the network: the images still show, from the cache in the app's cache folder.
- **The log.** Check that `adb logcat` shows no image link.

## Checking downloads by hand

The download engine's own tests run on the JVM and in DownloadTest with fakes. These checks run it against YouTube on an emulator, because only a real video, a real Task Manager and a real reboot show what Android does with the jobs. Start a download with the video screen's Download chip or an inbox row's download button. Run them on Android 10, 12L, 13, 14 and the newest Android, after a change to `:core:download`, the jobs' manifest entries or WorkManager's version:

- **A download finishes.** Download a real video of a few minutes. It finishes, and its folder under `noBackupFilesDir/downloads/` holds `video.mp4` and `audio.webm` or `.m4a` (`adb shell run-as io.github.dewfallapp ls -R no_backup/downloads`).
- **The process ends.** During a download from an inbox row, with the app in the background, end the app's process with `adb shell am kill io.github.dewfallapp`, or, when that leaves a process with a running job or foreground service alone, with `adb shell su 0 kill -9 <pid>`, and check with `adb shell pidof io.github.dewfallapp` that the process ID changed. Don't touch the emulator: the download goes on from its bytes by itself within about a minute, without the screen turning on or the app opening. That minute holds only while the phone is awake and connected, as the downloads spec says. The screen may be off, but the phone mustn't be asleep or in Doze, which an emulator that counts as charging isn't, and its network must stay on. Otherwise the backup job can wait much longer, as ADR 0010's "Limits" say, and the check proves nothing either way. On Android 14 and later, `adb shell dumpsys jobscheduler` shows backup job 55 or 56 start, or job 54 start again. A kill rarely leaves a backup run going: with the app's notifications allowed, job 54 usually starts again at once, and without them it usually starts beside backup 55 and takes the download back. So for the next three checks, force a backup run as "Backup runs and the Task Manager" says. With the app's notifications allowed, the shade shows "Downloading a video" during the backup run, and it goes when the run ends. Open the app during a backup run: job 54 takes it back. End the process again during a backup run: the other backup goes on with it.
- **Backup runs and the Task Manager.** On Android 14 and later, the Task Manager doesn't list a backup run, only the app's user-initiated job or a foreground service such as the player's. Keep the phone awake and connected, as in "The process ends", for every timing below. To force one, during a download run `adb shell cmd jobscheduler timeout -u 0 io.github.dewfallapp 54`, which stops job 54 for a while with a backoff, then `adb shell cmd jobscheduler run -f -u 0 io.github.dewfallapp 55`; job 54 takes the download back when its backoff ends. Don't use `cmd jobscheduler cancel`, which stops the job as the user would, and so pauses the download. Stop Dewfall from the Task Manager during a run of job 54: about 30 seconds later, or later if Android holds it, backup 55 starts the app's process, and the download stays paused, with no bytes added, without opening the app. Then resume the download with its download control, open a video so it plays, press Home so it plays on, force a backup run, and Stop Dewfall from the Task Manager, which lists it for the player: the next start logs "Downloads paused after the app was stopped", and `adb shell dumpsys activity exit-info io.github.dewfallapp` shows `importance=125`. Force each backup run with a long video, such as a broadcast of a few hours, because job 54 takes a short download back when its backoff ends. Check a kill and a swipe apart, each with the download resumed first:
  - **A kill.** During a backup run, end its process as in "The process ends": the download goes on by itself, within about a minute, and never says "Paused".
  - **A swipe.** Open the app so its task is in the recent apps, press Home, force a backup run, then open the recent apps and swipe Dewfall away while the backup run's process still runs. `adb shell dumpsys activity exit-info io.github.dewfallapp` shows, as its latest record, `reason=10 (USER REQUESTED) subreason=22 (REMOVE TASK)` and `importance=230`, and the download goes on by itself, within about a minute, and never says "Paused".
  - **Force stop.** During a backup run, Force stop the app: opening the app shows "Paused".
- **Saved details offline.** Download a real video, close the mini player if it shows, because a video that the player still holds goes on with its stream, turn airplane mode on, and open it from the inbox: it plays, and the screen shows its title, publish line, chips and channel with the emblem, with "YouTube can't be reached" and "Try again" in the description's place. Minimize it: the mini player and the notification show its title and channel name. Tap the mini player's title to open the video screen again, which still shows the saved details. Turn airplane mode off and tap "Try again": YouTube's details with the description show. `adb logcat` of the app's process holds no title.
- **No connection.** Turn the emulator's network off during a download. It says "Waiting to download" and goes on when the network is back.
- **A wait with the app open.** On Android 14 and later, with the phone awake and connected, start a download that YouTube blocks or breaks, or one whose requests fail while the network stays up, and keep the app on screen. Each run that asks to run again logs "Downloads run ended done=false", and the next "Downloads run started" comes once the job's backoff has ended: 30 seconds after the first run that asks to run again, then 60, 120 seconds and so on. The first usually comes about 30 to 61 seconds after the run's end. Later ones can come later than their backoff, because AlarmManager may deliver each check late: AOSP's AlarmManagerService allows up to three quarters of its delay, and Android's [Schedule alarms](https://developer.android.com/develop/background-work/services/alarms/schedule) page promises an inexact alarm only within an hour of its time on Android 12 and later, and no bound under battery saver or in Doze, so a check that comes later than that isn't a failure. Either JobScheduler starts the job by itself, or a check does, right after its "Download check ran step=N" line. A check that is still set when it goes off logs that line: check 0 about 35 seconds to a minute after a run's end, then, while the job still waits, the next steps about 30, 60 and 120 seconds apart and so on. Each run's end replaces the check that is set, with check 0 when the run asks to run again, or cancels it when the download finished, so not every run's end is followed by a check line, as ADR 0010's note on #299 explains. Do the same with the app in the background and the screen on. Don't run `adb shell dumpsys jobscheduler` meanwhile: its dump marks a passed delay satisfied without starting the job, so from then on the job waits for some other event. Read `adb shell dumpsys alarm`, which lists the app's own alarm for DownloadCheckReceiver with its time, and logcat instead.
- **A reboot.** Reboot during a download. It goes on after the boot, once the phone is connected, without opening the app. On Android 14 and later, reboot twice: once during a run of job 54 that was scheduled fresh, by a tap or the app's return, which Android restores at boot and runs, and once during a run of job 54 that Android rescheduled with a backoff, which it drops at boot, as [#280](https://github.com/dewfallapp/dewfall/issues/280) found. For the second, during a run of job 54 `adb shell cmd jobscheduler timeout -u 0 io.github.dewfallapp 54`, wait until `adb shell dumpsys jobscheduler` shows job 54 running again, then reboot. After the boot, logcat shows JobStore's warning "Unable to build job from XML, ignoring" for job 54, followed by JobInfo's exception "A user-initiated job cannot have a time delay", then JobScheduler's "not in a state to schedule user-initiated jobs" and the app's "Download backup armed after boot", and backup 55 starts 30 seconds or more later, 41 to 80 seconds in the checks of November 28, 2026, and goes on with the download from its bytes; opening the app gives it back to job 54. After the first, BootReceiver arms no backup: the log has no "Download backup armed after boot" line. The restored run arms backup 55 again while it downloads, so `adb shell dumpsys jobscheduler` lists job 55 as scheduled. On Android 10 to 13, also reboot within a few seconds of a tap while the network is off: after the boot, `adb logcat` shows the app's process started for BootReceiver, and `adb shell dumpsys jobscheduler` lists WorkManager's job for it.
- **The Task Manager.** On Android 13 and later, with a download running, open the quick settings' active apps list and tap Stop for Dewfall. When the app opens again, the download is paused. `adb shell dumpsys activity exit-info io.github.dewfallapp` shows `reason=10 (USER REQUESTED)`.
- **A swipe from the recent apps.** While a download runs, swipe Dewfall away: it goes on. While one waits for a connection, swipe it away and turn the network back on: it goes on, and isn't paused.
- **A swipe and a stop after a reboot, on Android 12L and 13.** Reboot during a download: the worker goes on in the background without a foreground service, and `adb shell dumpsys activity services io.github.dewfallapp` lists SystemJobService but no SystemForegroundService. Open the app, press Home, open the recent apps and swipe Dewfall away, or tap "Clear all", which takes the same path. `adb shell dumpsys activity exit-info io.github.dewfallapp` shows `reason=10 (USER REQUESTED)`, `description=remove task` and an importance of 230 or more, on Android 13 with `subreason=22 (REMOVE TASK)`, and the download goes on by itself without "Paused", without opening the app. The next check covers the run with no job that WorkManager can leave behind here. Reboot during a download again and Force stop the app from its settings: the description starts with `stop io.github.dewfallapp due to`, and opening the app shows "Paused". On Android 13, the Task Manager's Stop records `fully stop io.github.dewfallapp/0 by user request` and pauses, during a background run beside the player's foreground service too.
- **A worker with no job, on Android 10, 12L and 13.** WorkManager can leave the worker running with no JobScheduler job as it starts in a new process, as [ADR 0010](adr/0010-download-engine.md)'s note for #283 says. Make it happen in two ways: on Android 12L or 13, the swipe after a reboot in the check above; on Android 10, 12L and 13, `adb shell su 0 kill -9 <pid>` during a download. In the new process, `adb logcat` shows "Application was force-stopped, rescheduling" after the swipe or "Found unfinished work, scheduling it" after the kill, then WorkManager's "Cancelling work ID ..., Job ID ...", and for a few seconds `adb shell dumpsys jobscheduler` lists no Dewfall job. About 10 seconds after "Downloads run started", the app logs "Download work had no job, scheduled again", and `adb shell dumpsys jobscheduler` lists a job for Dewfall's SystemJobService again. Then end the process again, with a second swipe or `kill -9`: the download goes on by itself, without opening the app, and never says "Paused". A tap with the app open, whose run holds its foreground service, logs no "had no job", even after `adb shell cmd jobscheduler timeout -u 0 io.github.dewfallapp <job ID>` stops its job, when WorkManager logs "Ignored stopWork".
- **Without the notification permission.** Turn the app's notifications off in the system settings while no download runs, and only then start one, so a change of the permission can't end the process in the middle of the check; turn them back on the same way afterwards. On Android 14 and later, with the app's notifications not allowed, a download runs, and while job 54 runs it, the active apps list shows Dewfall. A forced backup run then shows nowhere, neither in the shade nor in the active apps list, and still downloads; opening the app gives the download back to job 54, which the list shows again. With them allowed, the shade shows "Downloading a video" and no title.
- **The buttons.** In the inbox, tap a row's download button: the video doesn't open, and the row says "Waiting to download" or "Downloading", then shows the check mark. Tap the ring of a row that downloads: it says "Paused" with its percentage. On the video screen, the chip goes from "Download" through "Downloading" to "Downloaded", even after leaving the screen and coming back. A live stream has no chip.
- **TalkBack and the largest font.** With TalkBack on, a downloaded row reads its title, length and time ago as one item, then "Downloaded" as the next, and the download button reads "Download". "Waiting to download" and "Downloaded" on the video screen announce no action. At the largest font size, the row's words wrap, the button stays at the end of the meta line, and the chips wrap onto new lines.
- **Playing a download.** On Android 10 and the newest Android, after a change to how the player picks the files: close the mini player if it shows, and open a downloaded video in airplane mode. It plays, in the background with the screen off and in the mini player, and the screen shows the details saved with its download, with the message that YouTube can't be reached. Close the mini player before each of the next openings, because a video the player still holds goes on with its source. Offline and online, the notification shows its title. Delete one of the files that `adb shell run-as io.github.dewfallapp ls no_backup/downloads/<folder>` lists, such as `audio.webm`, or `media.mp4` for a download with one file. Use `adb shell run-as io.github.dewfallapp rm no_backup/downloads/<folder>/<that file>`, then open the video again online: it streams, and still says "Downloaded".
- **Logs.** `adb logcat` during all of this holds no video ID, title, link, file path or file name, WorkManager's lines included.

## Checking the Downloads screen by hand

The Downloads screen's reducer, ViewModel and screenshot tests cover its rules and its look, RunnerRemovesTest and the repository's tests its deletes, and DownloadsScreenTest its buttons on an emulator. A change to the Downloads screen, its read or its deletes gets these checks too, on one emulator with the newest Android; DownloadsScreenTest runs on Android 10 (API 29) too. They download real videos, so run them when YouTube answers this network; if it blocks it, ask the maintainer whether the real-video steps can wait for a follow-up issue. Putting off a hand check counts as weakening a check on the coordinating session's own work, which AGENTS.md's "Review before handing off" keeps with the maintainer's own words, under "Weakening any other check on the coordinating session's own work", even in Claude Code. List the folders with `adb shell run-as io.github.dewfallapp ls -l no_backup/downloads/` before and after each delete.

- **Pause and Resume.** Start a download from the inbox, open "Downloads": its row shows the bar and "42%, 344 of 820 MB" as it goes. "Pause" stops it within a few seconds and the row says "Paused, 42%"; "Resume" goes on from there.
- **A waiting download.** Download two videos: the second says "Waiting to download". Tap its "Pause": it says "Paused" and stays paused when the first finishes.
- **Cancel while it runs.** Tap "Cancel" on a running download: its row goes within a few seconds, the next waiting download starts, its folder is gone, and the video's download control, on its screen or its inbox row, shows "Download" again.
- **Remove download.** On a finished download, "Remove download": "Download removed" shows, the row goes and so does its folder.
- **Try again.** With the network off long enough, or a full phone, a failed download shows the error glyph, its words, "Try again" and "Cancel"; "Try again" goes on from its bytes.
- **The storage card.** "Offline storage" at the top says the space downloads take. While a download runs, the amount grows without leaving the screen; after "Pause" it stays; after "Cancel" or "Remove download" it drops by that download's size. TalkBack reads the heading and the amount as one item, once, with nothing after it. At the largest font size nothing is cut off: the amount stays on the heading's line where they fit side by side, as on a Pixel 4 or Pixel 6 sized phone, and goes under the heading where they don't.
- **The playing video.** Play a downloaded video, minimize it, and tap its row on the Downloads screen: the video screen shows it playing on from where it was.
- **Layout.** Check light, dark, dynamic color, the largest font size, a tablet-sized window and the mini player over the list's end: nothing is cut off, and the last button sits above the mini player and the bar.
- **The log.** `adb logcat` holds no video ID, title or file name, and the sweep's line only counts.

## Checking the overnight check by hand

UploadsCheckerTest and OvernightWorkTest cover the check's two callers, its progress and the worker on the JVM. These checks run the overnight work on an emulator, because only JobScheduler shows its constraints, its stops and its timing. A change to the overnight work, its request or the check gets them, on one emulator of Android 14 or later. Uninstall any earlier debug build first, because an emulator charges on an unmetered network, so an old schedule can run during the checks.

- **The schedule.** Install a debug build, open the app once, and run `adb shell dumpsys jobscheduler | grep -A 20 'io.github.dewfallapp/androidx.work'`: a job for the overnight work, in the namespace `androidx.work.systemjobscheduler`, requires charging and a NOT_METERED network, and has a minimum latency of about an hour. No request goes out, and after the app's process ends and the app opens again, the job is the same one, with the same latency.
- **Moving the clock.** WorkManager runs no worker before its own schedule: a forced job before then logs "Delaying execution for io.github.dewfallapp.core.download.OvernightWorker because it is being executed before schedule" and does nothing. So before each forced run below, move the emulator's clock past the next run: `adb root`, `adb shell settings put global auto_time 0`, then `adb shell date @<seconds>`, an hour ahead for the first run and 12 hours ahead for each later one. Put it back afterwards with `adb shell settings put global auto_time 1` and `adb unroot`. This needs an emulator image without Google Play.
- **A run.** Subscribe to a few channels, set the emulator charging with `adb shell dumpsys battery set ac 1`, and force the job with `adb shell cmd jobscheduler run -f -n androidx.work.systemjobscheduler io.github.dewfallapp <job id>`, with the job ID that `dumpsys jobscheduler` shows. On Android 14 and later WorkManager 2.12 schedules its jobs in that namespace of its own, so the command needs `-n`. `adb logcat` shows "Background check started", the check's lines and "Background check ended outcome=FINISHED", and the inbox shows the channels' new videos. With the inbox open, its line reads "Checking for new videos", then "Inbox".
- **Android's time limit and an unplug.** Force the job again, and a few seconds into the check run `adb shell cmd jobscheduler timeout -n androidx.work.systemjobscheduler io.github.dewfallapp <job id>`, which stops it as the 10-minute limit does: the log shows "Background check stopped" and "Uploads check cancelled" with the channels saved so far, and no request after them. WorkManager starts the work again at once, because a stopped run keeps its old enqueue time. Run `adb shell dumpsys battery unplug` right away: that run stops too, and the job waits for CHARGING. Then `adb shell dumpsys battery set ac 1`: the job runs by itself, logs "Uploads check goes on from=4" or wherever the first run stopped, saves only the channels after it, ends FINISHED, and the next job has a minimum latency of 12 hours.
- **No connection.** Turn airplane mode on and force the job: `run -f` ignores the constraints, so the check runs, stops with CANT_REACH_YOUTUBE in the worker's line, and the inbox shows the offline banner and no check's banner. Since #61 the run then logs "Overnight try set try=1 minutes=15", as [Checking the overnight tries by hand](#checking-the-overnight-tries-by-hand) says.
- **A channel's time.** A tapped check's start and end lines, with its count of channels, give the time a channel takes, which says how many channels one run of about 10 minutes covers.
- **Logs.** No channel ID, name, video ID or title, in Dewfall's lines or WorkManager's.
- **Afterwards.** `adb shell dumpsys battery reset`, airplane mode off, the clock back to automatic, and the app uninstalled.

On November 30, 2026, #59's checks passed on the Dewfall_Pixel_6_API_34 emulator with 10 channels: the schedule as above, a background check of all 10 in 8.4 seconds while the inbox read "Checking for new videos", a timeout after 4 channels, an unplug, then "Uploads check goes on from=4" and 6 saved, a run in airplane mode that ended CANT_REACH_YOUTUBE with no banner, and a tapped check of all 10 in 10.0 seconds. That is about one channel a second, so one run of about 10 minutes covers several hundred channels. The logs held no channel name or ID.

## Checking the overnight downloads by hand

The app's own downloads (#60) are covered on the JVM and on an emulator with fakes. In `:core:download`, AppRunTest covers `runForApp`: only the app's rows, newest first, with no run record; a user's run never claims them; a user's run that comes during an app's download goes first, and the app's run waits while a user's run holds the lock; its AppRunOutcome: DONE, WAITING for a lost connection, a failure on the phone or a wait for space, YOUTUBE for a blocked or broken links call, an unexpected answer and a refused media request, with YouTube's third block failing the row while the run goes on, and NO_ROOM for a full phone; the removal of rows that left the inbox before each claim; a cancel that puts the row back with no pause; a user's run cancelled while it waits for the lock, by Android or by the user; a start during the app's run that never resets its running row; and a cancel during the reset, which keeps the run lock until the reset ends, as RunnerStopsTest checks for a user's run too. OvernightWorkTest covers the worker's steps: a first run, a run after this period's check, a run that waited for the user's check, an exception or a stop in each step, and the 12-hour rule of the check-ended file. It also covers #61's tries: a failed check of each kind, which queues but doesn't count, and a try that checks again; the waits of 15, 30, 60, 120 and 240 minutes and no sixth; a waiting download or downloads that throw asking for a try; NO_ROOM and YOUTUBE winning over a failed check; a stopped check with downloads DONE starting the count again; a stop in the check, in the downloads or after them asking for nothing; a count that can't be read or written, a try that WorkManager doesn't set and one that throws; the try's request and its UPDATE of the work `overnight`; and, on a copy of its WorkSpec, WorkManager's 15-minute floor after the first period. FileOvernightTriesTest covers the count's file. RunRecordTest covers that a Stop that ended an app's download pauses nothing, not even a waiting download of the user's, and that a Stop during the user's download pauses only the user's. QueueSchedulerTest covers the reset with and without an app's run active, a start during the app's run with none of the user's downloads waiting, which schedules nothing and leaves the row the app's (#67), and a cancel during a start's reset, which keeps the lock until the reset ends. In `:core:data`, RoomDownloadQueueTest covers the app's queueing, its claim and reads, and the reset and the Stop that leave the app's rows alone. AppDownloadsQueryTest runs the SQL on an emulator, with the [Database tests](#database-tests), including #67's request that makes an app's waiting row the user's with its folder, formats and bytes, and leaves the user's waiting row and either kind's running row alone. SpaceWaitDaoTest checks that such a row leaves the wait to the app's other rows, and stops it when it was the last.

These checks run the overnight downloads on an emulator, because only JobScheduler shows the work's constraints and stops, and only a real Task Manager, swipe and Force stop show what Android does with them. A change to the app's run, the overnight work or the queue's split between the user's downloads and the app's gets them, on one emulator of Android 14 or later, and the tap check also on Android 12 or 13. They download real videos, so run them when YouTube answers this network. The commands below name the emulator emulator-5556; use the serial that `adb devices` shows. Uninstall any earlier debug build first, and move the emulator's clock before each forced run, as [Checking the overnight check by hand](#checking-the-overnight-check-by-hand) says.

- **The job.** Read the overnight work's job ID from `adb -s emulator-5556 shell dumpsys jobscheduler`: the job of io.github.dewfallapp/androidx.work.impl.background.systemjob.SystemJobService. Force it with `adb -s emulator-5556 shell cmd jobscheduler run -f -u 0 io.github.dewfallapp <job ID>` on Android 10 to 13, and with `adb -s emulator-5556 shell cmd jobscheduler run -f -u 0 -n androidx.work.systemjobscheduler io.github.dewfallapp <job ID>` on Android 14 and later, where WorkManager schedules its jobs in a namespace of its own, as [Checking the overnight check by hand](#checking-the-overnight-check-by-hand) says. Read the ID again after the app's data was cleared or the app was force-stopped, because WorkManager schedules the work again then.
- **Rows queue and download.** Subscribe to a channel or two, and force the job. `adb logcat` shows "Background check ended outcome=FINISHED", "App downloads queued queued=<count>", "App downloads run started", and in the end "App downloads ended outcome=DONE". The Downloads screen lists the queued videos under "Downloading", after any of the user's, newest first, each "Waiting to download" until it runs, one at a time. With the app's notifications allowed, the shade shows no "Downloading a video" notification for them, only "Downloading new videos", as [Checking the progress notification by hand](#checking-the-progress-notification-by-hand) says, and the active apps list doesn't list Dewfall. Every video the inbox shows is downloaded, and plays in airplane mode.
- **Straight to the downloads.** With several of the app's downloads still waiting, stop the run as Android's time limit does, with `adb -s emulator-5556 shell cmd jobscheduler timeout -u 0 io.github.dewfallapp <job ID>`, with `-n` as above where needed. WorkManager starts the work again at once, and that run logs no "Background check started": it goes straight to "App downloads run started", and the download goes on from about where it stopped.
- **A tap goes first.** During one of the app's downloads, start a download of the user's. Or tap "Download now" on one of the app's other queued videos in the inbox, which makes it the user's download. Within a few seconds the app's download says "Waiting to download", the log shows "App downloads run ended done=false yielded=true", and the tapped video downloads: on Android 14 and later in job 54, on Android 12 or 13 in DownloadWorker, with its notification when the app's notifications are allowed. When it has finished, the log shows "App downloads run started" again, and the app's download goes on from about where it was.
- **Download now (#67).** Subscribe to a channel with several new videos and force the job. Right after the log shows "App downloads queued", turn Wi-Fi off and unplug together: unplugging alone doesn't stop a forced run, and a timeout alone doesn't keep the rows waiting, because WorkManager starts the work again at once, but the lost network stops the app's download, and the unplug keeps the work from running again. The phone is now on mobile data, not charging. Check that at least three of the app's rows say "Waiting to download"; if they had already downloaded, subscribe to another channel with new videos and try again, because the app never queues a video it queued before, even after its download is deleted. Each of the app's waiting rows in the inbox shows the download button beside "Waiting to download", and TalkBack reads it "Download now". Tap it: the row starts downloading at once on mobile data, the button goes, and on the Downloads screen the video moves after the user's other downloads. Open another of them: its chip says "Waiting to download", and TalkBack reads its words and the action "Download now"; tap it, and it downloads too. A download of the user's that waits shows no button, and its chip can't be tapped. A tap on a row's title still opens the video and streams it. On a row that says "Waiting for space", as [Checking the wait for space by hand](#checking-the-wait-for-space-by-hand) shows it, the button and the chip do the same, and when no other of the app's downloads waits or runs, the banner and the notification go. Last, while one of the app's downloads still waits untapped, turn Wi-Fi back on and plug in, because the overnight work runs only while charging on an unmetered network, and wait for one of the app's downloads to start. The run that the lost network stopped set a try about 15 minutes later, which the log shows as "Overnight try set try=1 minutes=15", so the work may start only then. Don't force the job here, because a forced run ignores the unplug that comes next. When it starts: its row says "Downloading" with its ring and has no "Download now"; unplug, and it says "Waiting to download" with its button again.
- **A swipe and Force stop, on Android 14 and later.** During one of the app's downloads, open the app, press Home, and swipe Dewfall away from the recent apps. Open the app again: no row says "Paused", the log has no "Downloads paused after the app was stopped", and the app's downloads say "Waiting to download". They go on from their bytes the next time the work runs; read the job ID again and force the job if it hasn't started by itself. Then, during another of the app's downloads, Force stop the app from its settings: nothing more downloads, and when the app opens again no row says "Paused". Read the job ID again and force the job: the app's downloads go on from their bytes.
- **Charging and forced runs.** On Android 10 an emulator charges for JobScheduler only with both `adb -s emulator-5556 shell dumpsys battery set ac 1` and `adb -s emulator-5556 shell dumpsys battery set status 2`, and stops charging with `dumpsys battery unplug` and `set status 3`. A forced run, `cmd jobscheduler run -f`, ignores the constraints, so an unplug doesn't stop it: to check an unplug, stop the forced run with `cmd jobscheduler timeout`, plug in, let the job start by itself, then unplug.
- **Unplugging.** During one of the app's downloads, run `adb -s emulator-5556 shell dumpsys battery unplug`. Within a few seconds the download stops, the log shows "App downloads stopped", and the video says "Waiting to download" with its bytes kept. Then run `adb -s emulator-5556 shell dumpsys battery reset`: the work runs again by itself, with no new check, and the download goes on from about where it stopped.
- **Logs.** `adb logcat` during all of this holds no video ID, title, channel or link, in Dewfall's lines or WorkManager's: the app's lines hold only constant text and counts.
- **Afterwards.** `adb -s emulator-5556 shell dumpsys battery reset`, the clock back to automatic, and the app uninstalled.

## Checking the progress notification by hand

The progress notification of the app's own downloads (#62) is covered on the JVM. In `:core:download`, AppRunReportTest covers what the runner tells the report: each video's place of how many, a total that drops when a waiting video leaves the inbox, a claimed video that leaves the queue counting as ended, a video claimed again after a yield keeping its place, a turn's end at every outcome and at a cancel, a run with nothing to download, and a new notice for each run of the overnight work. OvernightProgressTest covers the notice: no post before the first progress, the text with and without a percent, at most one change a second with the latest shown, an update at the next video's claim, a swipe that keeps it away for the run but not the next one, a read right after a post that isn't a swipe, each turn's end taking it away, failures that are logged, the leftover at a start, and the notification's private, not-ongoing look. AppDownloadsQueryTest runs the count's SQL on an emulator, with the [Database tests](#database-tests).

These checks show what Android does with the notification, on Android 10 and on the newest Android, because only a real shade, lock screen and swipe show it. A change to the notice, its notification or the app's run gets them. Set up and force the overnight work as [Checking the overnight downloads by hand](#checking-the-overnight-downloads-by-hand) says, with three or more videos to download, and allow Dewfall's notifications first: on Android 13 and later in the app's notification settings.

- **The text.** The shade shows one silent notification, "Downloading new videos" with "Video 1 of 3, 12%", its bar moving, then "Video 2 of 3" and on, with no sound or pop-up. It never names a video or a channel. It doesn't show during the check, before the first download writes bytes.
- **The tap.** Tapping it opens the app on the Downloads screen, with "Downloads" selected.
- **A tapped download.** During the run, tap Download on another video: the progress notification goes, and "Downloading a video" shows for the tapped one. When that download finishes, the progress notification comes back with the run's place.
- **Download now.** During a run of three or more videos, tap "Download now" on one of the app's waiting videos that the run hasn't reached: the progress notification goes while it downloads, and comes back with a total one lower.
- **A swipe.** Swipe the notification away: it doesn't come back while the run goes on, also after a tapped download. Force the job again later: it shows again.
- **The end and an unplug.** When the last video finishes, the notification goes. In another run, unplug as "Unplugging" says: it goes within a few seconds.
- **The lock screen.** Lock the phone and record what it shows with the default settings, with sensitive content hidden, where only "Downloading new videos" should show, and with silent notifications hidden from the lock screen, where the setting has that choice. Write down what the emulator shows in each case in the pull request.
- **A leftover.** During a download, end the process with `adb -s emulator-5556 shell am kill io.github.dewfallapp` after pressing Home, or `kill` on its PID: the notification may stay. Open the app: it goes at once.
- **No permission.** On the newest Android, turn Dewfall's notifications off and force the job: nothing shows, and the videos download.
- **Logs.** No line holds the place, the total or the percent.

## Checking the overnight tries by hand

OvernightWorkTest covers the tries on the JVM, as [Checking the overnight downloads by hand](#checking-the-overnight-downloads-by-hand) says. These checks read what JobScheduler gets after a try, because only it shows the job's latency and constraints. A change to the tries, the overnight request or WorkManager's version gets them, on one emulator of Android 14 or later. Uninstall any earlier debug build first, and use the emulator's serial with `-s`, as above.

- **Setup.** Install a debug build, subscribe to one channel, and set the emulator charging with `dumpsys battery set ac 1`. Make the app's downloads wait for the network without real downloads while the Wi-Fi stays validated, which JobScheduler needs to start a job: set an HTTP proxy that can't connect, `adb shell settings put global http_proxy 127.0.0.1:9`. On December 8, 2026, the check still reached YouTube with this proxy set and queued the channel's videos, while the media requests failed, so the run ended with "App downloads ended outcome=WAITING", which asks for a try as a failed check does. Why the check got through wasn't found: both clients are plain OkHttp clients with no proxy setting. If the check fails through the proxy instead, the log shows "Background check ended outcome=CANT_REACH_YOUTUBE", nothing is queued, and the run asks for a try just the same, so the steps below hold. Before the last force, cancel the queued downloads on the Downloads screen, so nothing real downloads once the proxy is gone. If the check failed through the proxy, also unsubscribe from the channel first, because with the proxy gone the last force runs the check again, and a run queues and downloads the videos it finds in the same run.
- **Validated.** Before each force, `adb shell dumpsys connectivity | grep -m1 VALIDATED` shows the Wi-Fi network with VALIDATED in its capabilities.
- **The first try.** Move the clock an hour ahead and force the overnight job, as [Checking the overnight check by hand](#checking-the-overnight-check-by-hand) says. The log shows "Overnight try set try=1 minutes=15". `dumpsys jobscheduler` shows a new job for the work, under a new ID, that requires charging and a NOT_METERED network, with a minimum latency of about 15 minutes.
- **The next try.** Move the emulator's clock past the try's time, as "Moving the clock" says, because WorkManager won't run a forced job before its schedule, read the new job ID and force it. The log shows "Overnight try set try=2 minutes=30", and the job's latency is about 30 minutes.
- **Back to the period.** Cancel the queued downloads, remove the proxy with `adb shell settings put global http_proxy :0`, move the clock past the try, and force the job again, with nothing to download. The run's downloads end DONE, the log has no "Overnight try set", and the job's latency is the 12-hour period again. `adb shell run-as io.github.dewfallapp cat no_backup/overnight-tries` shows 0.
- **Logs.** No channel ID, name, video ID or title, in Dewfall's lines or WorkManager's.
- **Afterwards.** `adb shell settings delete global http_proxy`, `dumpsys battery reset`, the clock back to automatic, and the app uninstalled.

On December 8, 2026, #61's checks passed on the Dewfall_Pixel_6_API_34 emulator with one channel. The first force's check finished, queued 2 videos, and their downloads waited behind the proxy: "Overnight try set try=1 minutes=15", and a new job with a latency of about 15 minutes, CHARGING, and a network request of NOT_METERED, INTERNET and VALIDATED. After the clock moved 16 minutes, the second force went straight to the downloads: "Overnight try set try=2 minutes=30", and a latency of about 30 minutes. With the downloads cancelled and the proxy gone, the third force ended DONE with no try, and the next job's latency was 12 hours. The Wi-Fi was NOT_METERED and VALIDATED before each force, and the log held no channel or video ID or title.

## Checking the overnight relaunch by hand

OvernightJobWatchTest covers the watch of #288 on the JVM, on virtual time with a scripted WorkJobs and a fake TrySchedule: a run with its job at every check goes on and keeps its result; two misses in a row set one 15-minute relaunch, cancel the run's steps after they started and before they ended, and end with success; a miss then a job, and misses only after the 60-second window, don't act; the window and the interval are the caller's; a check that throws counts as a job and logs once; a relaunch that isn't set or throws lets the run go on to its end; the watch acts once per process, a relaunch that wasn't set included; a stop of the worker is thrown on and sets nothing; steps that end first end the watch; and steps that cancel themselves without a relaunch are thrown on. OvernightJobWatchTest also covers the run's one end: a run that has begun to settle keeps its end and leaves the watch its turn, a run that settles after the relaunch, or while the relaunch is being set, settles nothing, and a relaunch that isn't set leaves the settlement to the run. OvernightWorkTest runs the real `overnightRun` with a relaunch during its downloads, which sets only the relaunch's wait and leaves the count of tries as it was, and with downloads that end after the relaunch was set, which settle no try. JoblessWorkCheckTest checks that the app's own jobs 54 to 57 never count as the work's.

No JVM test reaches JobScheduler, so these checks run on emulators: on Android 12L or 13, where #283 met WorkManager's race, and on Android 14 or later, where WorkManager's jobs live in its own namespace. A change to the watch, the overnight work's request or WorkManager's version gets them. Uninstall any earlier debug build first, set up the overnight downloads with several videos to download, and force the job, as [Checking the overnight downloads by hand](#checking-the-overnight-downloads-by-hand) says. The commands name emulator-5556, with `adb -s emulator-5556`, and the emulator needs `adb root` for `kill -9`.

- **A healthy run.** On Android 14 or later, force the overnight job in WorkManager's namespace with `adb -s emulator-5556 shell cmd jobscheduler run -f -u 0 -n androidx.work.systemjobscheduler io.github.dewfallapp <job ID>`, and let it run past its first minute. The log has no "Overnight work had no job". That is the only check that the namespace read finds the work's job: a broken read would cost the first run of every process 15 minutes.
- **The race and the relaunch.** During one of the app's downloads, end the process with `adb -s emulator-5556 shell kill -9 <pid>`. JobScheduler starts the job again in a new process, on Android 12L within a minute; on Android 14 it gives the killed job a backoff of about an hour, so force the job then. In the new process WorkManager's cleanUp schedules the work again and can race that job. When it does, within about 10 seconds of "App downloads run started", or of "Background check started" when the run starts with its check, the log shows "Overnight work had no job, relaunch set minutes=15", then "App downloads stopped", or "Background check stopped" when the relaunch comes during the check, and `dumpsys jobscheduler` shows a job for the work that requires charging and a NOT_METERED network, with a latency of about 15 minutes. The download says "Waiting to download" with its bytes. If the race doesn't happen, `dumpsys jobscheduler` lists a job for the work during the run, and the log has no "had no job"; repeat the `kill -9` a few times, and if it never happens on a version, the pull request says so, with the logs.
- **A second end of the process.** After the relaunch, end the process again with `kill -9`. The job stays in `dumpsys jobscheduler`. Wait the 15 minutes, because JobScheduler counts the delay on the phone's uptime, not its clock, and the download goes on from its bytes when the job runs, with no app opened. To skip the wait, move the clock 16 minutes ahead and force the job, because WorkManager doesn't run the work before its next run time on the clock.
- **On main.** The same race on a build without the fix leaves no job for the work in `dumpsys jobscheduler` while the run goes on. Then `dumpsys battery unplug` and Wi-Fi off don't stop it: the run goes on, or waits on the lost network, with no "App downloads stopped".
- **Logs.** No channel ID, name, video ID or title, in Dewfall's lines or WorkManager's.
- **Afterwards.** `dumpsys battery reset`, Wi-Fi on, the clock back to automatic, `adb unroot`, and the app uninstalled.

## Checking saved subtitles by hand

SubtitleRetentionTest, DataStoreSubtitleRetentionRepositoryTest, RoomOldSubtitlesTest and OvernightOldSubtitlesTest cover the deletion of old subtitles (#75) on the JVM: the choices' cutoffs, the stored names, an unreadable store deleting nothing, and the step's place after cleanup, its runs after a failed check, a YouTube block and a failed cleanup, and a failure or stop that changes nothing else. SubtitlesDaoTest covers its query on an emulator, as [Database tests](#database-tests) says. It sends nothing, so the hand checks below don't cover it. RoomSubtitleSavesTest, RoomSubtitleRetryTest, PickTrackTest, SavedSubtitlesRunTest and OvernightSubtitleStepTest cover the saves on the JVM, with fakes of the YouTube layer. They also cover the overnight step's skip after a save that YouTube blocked in the same run (#372). These checks use the real layer, so they show that YouTube still answers with tracks and lines the app can read. A change to the saves, the track order, the subtitle calls of the YouTube layer or the overnight step gets them, on emulators of Android 10 and of the newest Android, one at a time, with the emulator's serial in `-s` and ANDROID_SERIAL. Boot an Android 17 emulator with `-feature -HardwareDecoder`, as [Checking the player by hand](#checking-the-player-by-hand) says, or videos won't decode. Uninstall any earlier debug build first, and use public test videos, such as "Me at the zoo", which has written English and German tracks.

- **Reading the rows.** Pull the database into a folder outside the repository, with its `-wal` file: `adb exec-out run-as io.github.dewfallapp cat databases/dewfall.db > dewfall.db`, and the same for `dewfall.db-wal` and `dewfall.db-shm`. Read `video_subtitles` with sqlite3: its state, tries and whether the details are there, and count each video's rows in `subtitle_lines`. Delete the files when you're done, and quote only counts and states.
- **A watch mark.** Play a video past 90 percent, or tap "Mark as watched". The log shows "Subtitles saved lines=" with a count and "Subtitle save tried outcome=SAVED", and the row is SAVED with the video's details.
- **Offline.** Turn on airplane mode with `adb shell cmd connectivity airplane-mode enable`, and mark another video watched. The log shows "outcome=YOUTUBE_FAILED", and the row is WAITING with 1 try and no lines.
- **A tapped download.** Turn airplane mode off and tap Download on a video whose subtitles aren't saved. Once it finishes, the log shows "Download finished", then "Subtitles saved", and the row is SAVED.
- **A save that fails during the run (#372).** YouTube's bot check can't be asked for, so a lost connection stands in for it: both take the same path in the saves. The offline mark's save must still wait. Set the emulator charging on validated Wi-Fi, with `dumpsys battery set status 2` too on Android 10. Open another video whose subtitles aren't saved, and pause it. After `adb root`, drop the app's traffic with `iptables -I OUTPUT -m owner --uid-owner <uid> -j DROP` and the same with `ip6tables`, where `stat -c %u /data/data/io.github.dewfallapp` gives the uid. Tap "Mark as watched", and force the overnight job within a few seconds, as [Checking the overnight downloads by hand](#checking-the-overnight-downloads-by-hand) says. The log shows "App downloads ended outcome=DONE", then, up to about 30 seconds later, "Subtitle save tried outcome=YOUTUBE_FAILED" and "Waiting subtitle saves skipped waiting=2", and the offline mark's row keeps its 1 try. The save has to fail after the run starts, because an earlier failure doesn't hold the run back: when "outcome=YOUTUBE_FAILED" comes before "Background check started", or before "App downloads run started" in a run that skips the check, repeat this check with another video. Each repeat leaves one more save waiting, so the number after "waiting=" grows by one, here and in the overnight retry below, and the offline mark's row has to keep the tries it had before the repeat. Take the rules away with `-D` in place of `-I`.
- **The overnight retry.** In the same process, with the app's traffic back and the saves still waiting, move the clock on and force the overnight job again. After "App downloads ended", the log shows "Waiting subtitle saves tried tried=2 waiting=2", or higher numbers after a repeat, and every row is SAVED.
- **Removing the download.** Remove the tapped download on the Downloads screen. Its `video_subtitles` row and lines stay.
- **Logs.** No video ID, title, channel, line text, track language or link in Dewfall's lines.
- **Afterwards.** Airplane mode off, `dumpsys battery reset`, the clock back to automatic if you moved it, the app uninstalled, and the pulled files deleted.

On December 13, 2026, #70's checks passed on the Dewfall_Pixel_4_API_29_GA and Dewfall_Pixel_6_API_37 emulators, the second with `-feature -HardwareDecoder`.
- Watch marks saved the 6 and 76 lines of two public videos, and an offline mark left its save WAITING with 1 try.
- On Android 17, a video unmarked and played to its end saved the subtitles of a save that had been waiting.
- A tapped download logged "Download finished", then "Subtitles saved lines=6", before its run ended.
- A forced overnight run, with the clock an hour ahead, logged "App downloads ended outcome=DONE", then saved the offline mark's 76 lines, with "Waiting subtitle saves tried tried=1 waiting=1".
- After the download was removed, both rows stayed SAVED with their lines.
- The emulators already reported charging.
- On Android 10, `adb root` broke the android CLI's `layout` command until the next boot, so `uiautomator dump` read the screen instead.
- The logs held no video ID, title or link.

On December 30, 2026, #372's checks passed on the same two emulators, both booted with `-read-only`.
- Watch marks, an offline mark, a tapped download and its removal gave the rows and log lines above.
- With the app's traffic dropped, the overnight run logged "App downloads ended outcome=DONE", then "Subtitle save tried outcome=YOUTUBE_FAILED" and "Waiting subtitle saves skipped waiting=2". The offline mark's save kept its 1 try.
- The next forced run, in the same process, saved both with "Waiting subtitle saves tried tried=2 waiting=2".
- The logs held no video ID, title or link.

## Checking a moment by hand

OpenMomentTest covers opening a moment with the fake layer. A change to opening a moment, the start action or the moment row gets these checks too, on an Android 17 emulator booted with `-feature -HardwareDecoder`, as [Checking the player by hand](#checking-the-player-by-hand) says, with a public test video watched and its subtitles saved by the real app.

- **Downloaded.** Download the video, turn on airplane mode, and tap a moment. It plays from the moment, from its files.
- **Streamed.** With airplane mode off, a moment of a video that isn't downloaded starts at its time.
- **The mini player's video.** While the same video plays in the mini player, and again while it is paused, tap its moment. The same playback jumps to the moment and plays.
- **Light, dark and the largest font.** The glyph and the time sit in one chip, and a long line wraps without cutting anything.
- **TalkBack.** A moment is read as its time in words, then its line, then "Button" and "double-tap to play from here". The glyph isn't read on its own.
- **Rotation.** On the video screen after the moment, open full screen, which turns to landscape, and leave it, then switch between the light and dark theme. A phone keeps every other screen upright. The video plays on and doesn't jump back.
- **Back.** Back from the video screen shows Search subtitles with the same text and results.
- **Process end.** Open a moment, pause a little later, go home, run `adb shell 'run-as io.github.dewfallapp kill -9 $(pidof io.github.dewfallapp)'`, and return from the recent apps. `am kill` leaves the process alone while the paused player's service holds it. The video screen waits at the paused position, not at the moment.
- **Offline.** With airplane mode on, a moment of a video that isn't downloaded opens the saved subtitles, which the next section checks.
- **Afterwards.** Airplane mode, theme, font size, TalkBack and rotation back as they were, and the app uninstalled.

## Checking the offline text by hand

OfflineTextTest covers the saved subtitles screen with a fake connection. A change to the screen, to what a tap on a moment opens, or to PhoneConnection gets these checks too, with the same setup as [Checking a moment by hand](#checking-a-moment-by-hand).

- **Airplane mode.** A moment of a video that isn't downloaded opens "Saved subtitles" with "Offline", the lines around the moment and no button. A moment of a downloaded video plays from its files.
- **A network without confirmed internet.** Make Android's own check fail, with `adb shell settings put global` and `captive_portal_https_url`, `captive_portal_http_url`, `captive_portal_fallback_url` and `captive_portal_other_fallback_urls`, the names in Android's [NetworkStackUtils](https://android.googlesource.com/platform/packages/modules/NetworkStack/+/refs/heads/main/src/com/android/networkstack/util/NetworkStackUtils.java) (checked on December 30, 2026), each set to an address that never answers, such as `http://192.0.2.1/` ([RFC 5737](https://www.rfc-editor.org/rfc/rfc5737)), then turn the network off and on. `adb shell dumpsys connectivity` lists the network without VALIDATED. A moment opens the lines with "Play from".
- **The network comes and goes.** While the lines show, turn airplane mode off, then on. The card changes each time and the lines stay. "Play from" streams from the moment, and back returns to the lines.
- **Light, dark and the largest font.** Everything wraps, and the screen scrolls to the last line.
- **TalkBack.** Each line is one item, the match starts with "Matching line", and the card is read when it changes.
- **Rotation in a large window.** The lines and the highlight stay.
- **Process end.** Go home, run `adb shell 'run-as io.github.dewfallapp kill -9 $(pidof io.github.dewfallapp)'`, because a paused player keeps the process alive through `am kill`. Check that `adb shell pidof io.github.dewfallapp` prints nothing, and return from the recent apps. The same lines and highlight show, and back leads to Search subtitles.
- **Afterwards.** Delete the four captive portal settings, or put back what they held, and the rest as in the section above.

## Checking the video screen's "CC" badge by hand

SubtitlesBadgeTest covers the badge with rows that it saves itself, because the fake layer has no subtitles until a test gives it some, and the screenshot tests cover how it looks. A change to the badge or to the publish line gets these checks too, with the same setup as [Checking a moment by hand](#checking-a-moment-by-hand), and with TalkBack on for the first three.

- **Appearing.** Open a video with subtitles that aren't saved yet, put TalkBack's focus on its publish line, and turn the device's media volume down. Tap "Mark as watched" with a second input, such as `adb shell input tap`, so the focus stays on the line. When the subtitles are saved, "CC" appears before the line. TalkBack says nothing about it, and its focus stays on the line.
- **Going away.** In Settings, choose the shortest time to keep subtitles. Open the video again, put TalkBack's focus on the publish line, move the emulator's clock past that time, and force the overnight job, as [Checking the overnight check by hand](#checking-the-overnight-check-by-hand) says. The deletion of old subtitles takes the badge away while the screen is open. TalkBack says nothing about it, and its focus stays on the line. Set the clock back to automatic.
- **One item.** Move TalkBack's focus away and back. It reads "Searchable subtitles" and the publish line as one item, and offers no action. The next swipe goes to the chips.
- **The other places.** The fullscreen player, the mini player and the media notification show no badge.
- **Fonts and themes.** At the largest font and in light and dark, nothing overlaps or is cut off.

On December 30, 2026, #376's checks passed on the Dewfall_Pixel_6_API_37 emulator with two public videos. TalkBack's focus stayed on the publish line when the badge came and when it went. TalkBack's speech showed on the screen, with its developer setting for that, and a screen recording showed none when the badge came and went. A badge on a video with no publish line wasn't checked by hand.

## Checking onboarding by hand

Onboarding's reducer, ViewModel, repository and screenshot tests cover its rules and its look, and OnboardingTest covers Skip and Finish on an emulator. A change to onboarding, its steps or the settings store gets these checks too, on emulators with Android 10 (API 29), 12L (API 32) and the newest Android, with a fresh install, so onboarding hasn't ended:

- **First launch.** The battery step shows, with no navigation bar. The card's steps are the ones [architecture.md](architecture.md#steps-and-pages-by-android-version) lists for the version.
- **Open battery setting.** It opens App info for Dewfall, or on Android 10 the battery optimization list. Follow the card's steps and come back with the back gesture: "Dewfall can run overnight" shows with Finish, and on Android 10 the "Android doesn’t optimize" line.
- **Changing it back.** Set Optimized again in Settings and come back: the steps and both buttons show again. On the newest Android, turn the "Allow background usage" switch off while Dewfall is open, which makes it Restricted, and come back: the steps show. Follow them from there to the done card.
- **Finish.** Finish shows the inbox. Close the app from the recent apps and open it again: the inbox shows, with no flash of the step.
- **Leaving early.** On a fresh install, leave the step with the back gesture and open the app again: the step shows again.
- **Process death.** With onboarding ended, the two process-death checks in [Checking the Channels screen by hand](#checking-the-channels-screen-by-hand) and [Checking the inbox by hand](#checking-the-inbox-by-hand): a channel page opened from Channels, and a scrolled inbox, each after `adb shell am kill io.github.dewfallapp`, come back as they were.
- **Layout.** Light, dark, dynamic color, the largest font size and a tablet-sized window: the text scrolls, the buttons stay in reach, and nothing sits under the system bars or the display cutout.
- **The log.** `adb logcat` shows "Onboarding ended" once after Finish or Skip, and nothing else from onboarding.

## Checking Settings and the storage limit by hand

The Settings screen's reducer, ViewModel and screenshot tests, the storage limit's repository and DownloadSpace tests, and the engine's StorageLimitRunTest cover the rules, and SettingsTest covers choosing a limit on an emulator. A change to the Settings screen, the storage limit or the Downloads card gets these checks too, on emulators with Android 10 (API 29) and the newest Android:

- **The destination.** "Settings" is the fourth item of the navigation bar, with the `settings` glyph, filled when selected. The back gesture on Settings shows the inbox, and tapping "Settings" again changes nothing.
- **The card.** "Overnight downloads" with the Wi-Fi row and "Storage limit", "10 GB" on a fresh install. Tapping the Wi-Fi row does nothing.
- **The dialog.** Tapping "Storage limit" opens the dialog with "10 GB" marked. "20 GB" closes it and the row says "20 GB". "Cancel", the back gesture and a tap outside close it with no change. Rotate a tablet-sized window with the dialog open: it stays open with the same choice marked.
- **After a restart.** Choose "5 GB", close the app from the recent apps and open it again: the row says "5 GB", and so does the Downloads card's "/ 5 GB".
- **The Downloads card.** With a download on the phone, the card says the space against the limit with its bar. Choose a limit below the space: the bar is full, and the card says "New videos won't download overnight until there's room." with "Raise limit", which opens Settings with "Settings" selected.
- **A save that fails.** Make the app's datastore folder unwritable with `adb shell run-as io.github.dewfallapp chmod 500 files/datastore`, choose another limit, and check that the dialog closes and the row keeps the old limit, and that `adb logcat` shows "Storage limit not saved". Put it back with `chmod 700`.
- **TalkBack.** The Wi-Fi row reads as one item with no action; "Storage limit" as one item with its text and limit that can be activated; the dialog's choices as a radio group with the chosen one selected; the card as "Offline storage" and the space "of" the limit "used" as one reading, followed at the limit by the message, with nothing read after it, and "Raise limit" its own control.
- **Layout.** Light, dark, dynamic color, the largest font size, with the dialog open too, because the screenshot tests draw the dialog's body without its window and its scrim, and a tablet-sized window: everything shows and scrolls above the mini player and the navigation bar.
- **The log.** `adb logcat` shows "Storage limit changed" once for each choice, and never a limit.
- **Subtitles (#75).** Under "Cleanup", "Subtitles" with "Keep subtitles for", its text and "Forever" on a fresh install. The row opens the dialog with "3 months", "6 months", "1 year" and "Forever", the chosen one marked. A choice closes it and the row shows it; "Cancel", the back gesture and a tap outside change nothing. Rotate with the dialog open: it stays open with the same choice marked. Choose "1 year", close the app from the recent apps and open it again: the row says "1 year". TalkBack reads the row as one item with its title, text and time that can be activated, and the dialog's choices as a radio group. In the largest font the row's words and time all show. `adb logcat` shows "Subtitle setting changed" once for each choice, and never the choice.

## Checking cleanup by hand

The cleanup rules' JVM tests in `:core:model`, the cleanup settings' repository, RoomCleanup and RightAwayCleanup tests in `:core:data`, OvernightCleanupTest, which is in OvernightWorkTest's file and also checks that a cleanup that fails leaves the run's try as it was, the DAO tests of CleanupQueryTest, and the Settings screen's reducer, ViewModel and screenshot tests cover the rules, and SettingsTest and RightAwayDownloadsTest cover the Cleanup card and "Right away" on an emulator. A change to cleanup or the Cleanup card gets these checks too, on emulators with Android 10 (API 29) and the newest Android:

- **The card.** Below "Overnight downloads", "Cleanup" with "Delete watched videos", its four choices with "The next night" marked, and the switch row, off, on a fresh install. Light, dark, dynamic color, the largest font size and a tablet-sized window: every word shows, and the content scrolls above the mini player and the navigation bar.
- **Choosing and toggling.** "After a week" is marked once tapped; tapping the switch row, or the switch, turns it on. Close the app from the recent apps and open it again: both stay.
- **TalkBack.** "Delete watched videos" reads as a heading; each choice as a radio button with its words and whether it is selected; the switch row as one item with its title, its text and its state, that can be toggled. Check the merged nodes with `adb shell uiautomator dump` or Android Studio's Layout Inspector too.
- **"Right away".** With a finished download played past 90 percent in the mini player, choose "Right away": the download stays on the Downloads screen while the mini player shows it, and leaves once the mini player is closed.
- **The overnight run.** With "The next night", a finished download marked watched more than 3 hours earlier, and the emulator's clock between 18:00 and 06:00, force the overnight work's job as [Checking the overnight downloads by hand](#checking-the-overnight-downloads-by-hand) says, after moving the clock past the work's next run as [Checking the overnight check by hand](#checking-the-overnight-check-by-hand) says. Also move the work's enqueue time back, `last_enqueue_time` in the WorkSpec table of WorkManager's database, no_backup/androidx.work.workdb, before each later forced run in the same night, because WorkManager runs it again only 12 hours after the last. The download goes, and `adb logcat` shows "Cleanup deleted downloads" with only a count. A second run by hand in the same night keeps a download that the first run kept. A kept download, and a watched video downloaded again, stay.
- **The watch state.** Open a downloaded video, let it play a few seconds and close it: the video has a watch state, so cleanup's two-week rule counts from it.
- **The log.** `adb logcat` shows "Cleanup setting changed" once for each change, and never a choice, a video or a time.

## Checking the debug info by hand

ErrorRecorderTest, ShortenLogTextTest, CrashHandlerTest, DebugInfoTextTest, the Settings screen's tests and DebugInfoTest cover the rules. A change to ErrorRecorder, the crash handler or "Copy debug info" gets these checks too, on emulators with Android 10 (API 29) and the newest Android:

- **A crash.** Open the app, then run `adb shell am crash io.github.dewfallapp`. The app ends and Android shows what it shows for any crash. Open the app again: "Copy debug info" under "Help" shows "Last crash:" with its age, "Dewfall: App crashed", the class name and frames, and no message.
- **A failed request.** In airplane mode, search YouTube. The debug info shows "YouTube call failed" under "Last errors", and the crash still under "Last crash".
- **The files.** Tap "Copy", paste into another app, and compare with `adb shell run-as io.github.dewfallapp cat no_backup/last-crash` and `last-errors`. They hold the same texts, and none holds a title, a channel, a link, a search or an ID.
- **An update.** Install the app again with `adb install -r` and open it: "Last crash: none", the errors from before are gone, and so are the files.
- **The message after a copy.** Android 13 and later show only Android's own. Android 12L and earlier show "Debug info copied.", which TalkBack reads. Tap "Copy", switch to another app at once, copy something else there and come back: the clipboard still holds the other text.
- **The dialog.** "Cancel", the back gesture and a tap outside close it and copy nothing. Rotate with it open: it stays open with the same text. With a long crash at the largest font, the text scrolls to its last line and both buttons show all the time. Light, dark and dynamic color.
- **TalkBack.** The row reads as one item that can be activated, and each part of the text as an item of its own.

`run-as` works on debug builds only. For a release build, use an emulator image without Google Play, run `adb root`, and read the same files under `/data/data/io.github.dewfallapp/no_backup/`. R8 changes the frames' line numbers and can merge classes there, so read a trace with that build's mapping file, as [Reading a trace from a release build](#reading-a-trace-from-a-release-build) says.

## Checking the licenses by hand

LicensesReducerTest, LicensesViewModelTest, AssetLicensesRepositoryTest, ShippedLicensesTest, the screenshot tests and LicensesTest cover the screens, and [The license checks](#the-license-checks) the list. A change to the screens gets these checks too, on emulators with Android 10 (API 29) and the newest Android:

- **Offline.** In airplane mode, "Open-source licenses" under "About" opens the list with Dewfall first, and Rhino, Manrope and Dewfall show their whole texts.
- **A link.** "Source code" opens its address in the browser, and coming back shows the same place.
- **Back.** The back gesture goes from a project to the list at the same place, and to Settings. With a project open, press Home, run `adb shell am kill io.github.dewfallapp` and open the app from the recent apps: the project shows again.
- **Layout.** Dark, the largest font size, and on Android 16 or later a tablet-sized window in landscape, because a phone keeps the app upright: every word shows, the last line scrolls above the system's navigation bar and the mini player, and nothing is under the display cutout.
- **TalkBack.** Each row reads its name and license as one item that can be activated, the titles are headings, and a link reads its kind and address.
- **A shrunken build.** Both screens in [a release build](#checking-a-release-build-by-hand).

## Checking the wait for space by hand

The record's DAO tests, SpaceWaitDaoTest, run its SQL on an emulator with the [Database tests](#database-tests). RoomDownloadsRepositoryTest and RoomSpaceWaitRecordTest cover the reads, DataStoreStorageLimitRepositoryTest a higher limit, StorageLimitRunTest the engine's call, SpaceWaitNoticeTest the notification's rules, the inbox's and the Downloads screen's reducer, ViewModel and screenshot tests the banner, the card and the rows, and ScreenIntentsTest the notification's actions, on the JVM and on an emulator. A change to the wait for space, its banner, its notification or its words gets these checks too, on one emulator of Android 14 or later, as [Checking the overnight downloads by hand](#checking-the-overnight-downloads-by-hand) runs them, and the notification on Android 10 too:

- **Meeting the limit.** Choose "5 GB" in Settings, and tap downloads of long videos until the Downloads card says the space is at or near 5 GB. Subscribe to a channel with new videos, and force the overnight job. `adb logcat` shows "Download waits for space", and the app's waiting rows in the inbox, on the channel page and on the Downloads screen say "Waiting for space" with the pause_circle glyph, the video screen's chip says the same, and the rows' "Download now" button and the chip make the download the user's, as [Checking the overnight downloads by hand](#checking-the-overnight-downloads-by-hand) says, and the user's own rows never say it.
- **The banner.** Above the inbox's cards, or above "You're all caught up": at or above the limit, "Downloads paused at your 5 GB limit. 3 new videos are waiting for space." with the count of the app's waiting downloads, "near your 5 GB limit" when the space is below it, with "Raise limit", which opens Settings, and "Manage downloads", which opens Downloads, each with its destination selected in the navigation bar, even after a video or the battery setting was opened there. Make a check fail, as [Checking the inbox by hand](#checking-the-inbox-by-hand) does: the check's banner shows instead, and the storage banner again once the next check starts.
- **The card.** The Downloads screen's card shows "New videos won't download overnight until there's room." with the pause_circle glyph and "Raise limit", below the limit too while the app's downloads wait for space there.
- **The notification.** With Dewfall's notifications allowed, one silent "Downloads paused" notification shows, with the same words as the banner but "Storage is full" or "Storage is nearly full", and "Raise limit" and "Manage downloads". Each action opens the app on its destination, from a closed app and from an open one, and a tap on the rest opens the app as it was. Press Back after an action: the app goes back to the inbox. Open the app from the recent apps after an action: it doesn't move to the destination again. Force the job again while the wait holds: no second notification, and no sound.
- **The lock screen.** Lock the phone and record what it shows with the default settings, with "Sensitive notifications" or "Show sensitive content" turned off, where only "Downloads paused" should show, and with silent notifications hidden from the lock screen, where the setting has that choice. Write down what the emulator shows in each case in the pull request, as answer 13 of the say-when-downloads-wait-for-space change asks.
- **An update in place.** While the notification shows, tap "Download now" on one of the app's waiting rows, then pause another of the app's waiting rows, then let a later check queue one more video of the app's into the wait: each time the notification's count changes to match the banner, down at "Download now" and the pause and up at the new video, with no sound, at the same place in the shade and with the same time shown. `adb shell dumpsys notification --noredact` shows the same `mRankingTimeMs` and `mCreationTimeMs` for ID 2002 after each change. A Resume of the paused row makes it the user's, so it doesn't bring the count back up.
- **A swipe.** Swipe the notification away, close the app, open it again and force the job: the notification stays away, and the banner still shows. Then change the count, with "Download now" or a pause of one of the app's waiting rows: the notification still stays away. A video that a later check queues and whose try finds no room says "Waiting for space" too, and the banner counts it.
- **The ends of the wait.** Choose "10 GB" in Settings: the rows say "Waiting to download", and the banner and the notification go. Meet the limit again, then remove one of the downloads with bytes from the Downloads screen: the same. Meet the limit again, then choose a lower limit: the wait stays, with its rows and its banner, and the notification shows the lower limit in place, with the same time shown, as "An update in place" says.
- **Notifications not allowed.** With Dewfall's notifications off, meet the limit: no notification shows, the banner and the rows still say so, and turning notifications on later doesn't bring it back for the same wait.
- **TalkBack.** The banner is read when it appears, its two buttons are controls of their own, and a waiting row reads "Waiting for space".
- **Layout.** Light, dark, dynamic color, the largest font size, where the banner's buttons wrap onto two lines, and a tablet-sized window.
- **The log.** `adb logcat` holds no limit, space, count, video ID, title, channel or link in Dewfall's lines.
- **Afterwards.** The limit back to 10 GB, the battery, the clock and the notification settings as they were, and the app uninstalled.

## Checking the battery step from Settings by hand

On emulators with Android 10 and the newest Android, with onboarding ended:

- **The row.** Settings shows "Battery setting" with "Lets Dewfall run at night." and a chevron. TalkBack reads "Battery setting, Lets Dewfall run at night" as one button whose double-tap action is "Open battery setting", and skips the chevron.
- **The back arrow.** On the step from Settings, TalkBack reads the back arrow as "Back", a button.
- **The step.** The row opens the step with the back arrow, no step counter and no navigation bar. "Open battery setting" opens Android's page; follow the steps and come back: the done card shows with no button. Set it back to Optimized and come back: the steps and "Open battery setting" alone show again.
- **Back.** The back arrow and the back gesture each return to Settings.
- **With a video.** Minimize a playing video, open the step: the mini player shows under it, and "Open battery setting" sits fully above it.
- **Layout.** Light, dark, the largest font size: the text scrolls and the button stays in reach.

The Android 17 AVD, Dewfall_Pixel_6_API_37 (`system-images;android-37.0;google_apis;arm64-v8a`, revision 7), has TalkBack, as `adb shell pm list packages` showed com.google.android.marvin.talkback on December 2, 2026. With it on, the Tab key moves its focus (`adb shell input keyboard keyevent KEYCODE_TAB`; a tap from `adb shell input tap` goes past TalkBack to the app), and "Display speech output" in TalkBack's settings shows what it says. Turn both off afterwards.

The Tab key moves TalkBack's focus to controls only, so it can't reach a heading or a card. To touch those as a user does, run TalkBack's own gestures through a virtual touchscreen with `adb shell uinput -`, which reads its `register` and `inject` commands from standard input ([AOSP's uinput README](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/cmds/uinput/README.md)): a slow touch on an item moves the focus there and reads it, and a double tap activates it. On a Samsung tablet with Android 17, on December 12, 2026, TalkBack's keyboard shortcuts with the Action (Meta) key also started Samsung's own, a split screen and the app search, so they weren't a way to move the focus there.

## The pre-push gate

scripts/pre_push_gate.py checks every commit that a push would send, before the push. Run it from the repository's folder:

```bash
python3 scripts/pre_push_gate.py
```

It fetches origin, then checks every commit in origin/main..HEAD, not just the last one, then the build, then the build's manifest merge reports. Two of its checks run scans of their own: scripts/scan_saved_responses.py on the saved YouTube responses, and scripts/scan_screenshot_tests.py on the screenshot test folders. It ends with PASS only when every check passed. It prints the names of the rules that failed, with each commit's hash and subject, and never an identity or a value it found.

| Check | Fails when |
|---|---|
| The gate's own tests | A test in scripts/tests fails, so a broken check can't pass by finding nothing. They run first. The folder also holds the tests of the maintainer subagent's guard and checkout script, so a broken guard blocks every push too. |
| The branch | origin/main isn't part of HEAD's history, or a commit is a merge. Rebase onto origin/main instead of merging it. |
| Identity | A commit's author or committer isn't this clone's own `user.name` and `user.email` from `git config --local`, or uses the email of the global configuration when that differs. The clone must set its identity locally. Renovate's commits are exempt, only once they are on the branch on GitHub, because a fix pushed to Renovate's branch sends them again, as [Dependency updates](#dependency-updates) describes. The gate takes that branch from the current branch's name, or from `--remote-branch origin/<name>` in a detached worktree, where nothing is exempt without it. |
| Messages | A subject doesn't start with one of the conventional types in AGENTS.md, a message has a trailer, such as a co-author line, or a closing word, such as "closes", comes before an issue's number or link. The pull request's description closes issues, never a commit. |
| Secrets | A commit adds or changes a local.properties, .env, keystore or key file, or a line with a private key, a GitHub token, an AWS access key or a Google API key. |
| Saved responses | A commit changes core/youtube/src/test/resources/youtube/, and its own copy of the folder fails the scan below. |
| Screenshot tests | A commit adds or changes a file in a src/screenshotTest* folder, and its own copy of those folders fails scripts/scan_screenshot_tests.py. See [Screenshot tests](#screenshot-tests). |
| Released Room schemas | The branch changes or removes a file in core/database/schemas/ that origin/main had where the branch left it, and scripts/check_released_schemas.py fails. A file that main gained later doesn't count. See [Database migration tests](#database-migration-tests). It runs only for such a branch, and only then the gate needs [gh](https://cli.github.com/), signed in. Without it, the gate fails and prints "Can't ask GitHub for the public releases" and the reason. |
| Nothing uncommitted | The folder has a change or a file that no commit holds, which the build would check although the push doesn't send it. |
| The build | The pull request workflow's command, with `--continue` and `-Pandroid.builder.sdkDownload=false`, fails, or changes a file, such as a Room schema. |
| Manifest merge reports | After a build that passed, a module's manifest merge report or blame file names a path outside the checkout and outside Gradle's user home, or the gate finds no report or no path to check. See [Manifest merge reports](#manifest-merge-reports). |

`--no-build` skips the build for a quick look. The gate then ends INCOMPLETE, with exit code 3, when every other check passed, and FAIL, with exit code 1, when one didn't, never PASS. A `--remote-branch` that doesn't start with origin/, or that holds `..`, stops the gate with exit code 2. With no commit to push, it says so and ends with exit code 0. It needs Python 3.9 or later.

The gate reads each commit's saved responses from Git's objects, not from an archive, so `export-ignore` and other settings in the commit's .gitattributes can't leave a file out. A commit that deletes the folder has nothing to scan. Its tests in scripts/tests build small repositories of their own, without the user's Git configuration, to check merges, the Renovate exemption, the scan of saved responses and the exit codes. The tests of the manifest merge reports write reports into plain temporary folders.

### Manifest merge reports

Checkouts on one machine share Gradle's build cache. AGP once restored a manifest merge from it with another checkout's absolute paths in the merge report, and lint then checked that checkout's manifest (#230). PR #231 keeps the merge out of the cache, as [Build settings](architecture.md#build-settings) in docs/architecture.md describes. This check makes sure it stays that way, for example after an AGP update moves the report to another task (#232).

After a build that passed, the gate reads every module's `build/outputs/logs/manifest-merger-*-report.txt` and every file under `build/intermediates/manifest_merge_blame_file/`. In the reports it reads the location after `ADDED from`, `MERGED from [<library>]` and the like, and in the blame files the location after `<line>-->`, never the merged manifest's XML. It reads no report below a folder with its own .git, because that folder is another checkout.

The gate judges each absolute path by where it leads, with its `..` parts removed and its symbolic links resolved, so a link inside the checkout can't hide another checkout. It resolves the checkout's and Gradle's user home's paths too, because macOS's /tmp is a link to /private/tmp. The path passes when it leads inside the checkout or inside Gradle's user home, and not inside another checkout within this one, such as a worktree in the main checkout's .claude/worktrees/, nor inside the checkout's .git folder, where the maintainer subagent's worktrees live, in .git/maintainer-check/.

Gradle's user home is the folder that a `-Dgradle.user.home=` option for gradlew's JVM names, else GRADLE_USER_HOME, else ~/.gradle. The gate reads that option where Java does, in the order Java applies it: JAVA_TOOL_OPTIONS, which the JVM puts before all other options ([JVM TI](https://docs.oracle.com/en/java/javase/17/docs/specs/jvmti.html#tooloptions)), then JDK_JAVA_OPTIONS, which the java launcher puts before its command line ([java](https://docs.oracle.com/en/java/javase/17/docs/specs/man/java.html#using-the-jdk_java_options-launcher-environment-variable)), then JAVA_OPTS and GRADLE_OPTS, which gradlew puts on that command line in this order. The last one wins. Both pages were checked on November 24, 2026. Like Gradle, the gate expands no `~` in these values, and reads a relative or empty one from the checkout, where gradlew runs. Gradle 9.9.2 looks in the same order ([BuildLayoutParameters.java](https://github.com/gradle/gradle/blob/v9.9.2/platforms/core-runtime/build-discovery/src/main/java/org/gradle/initialization/BuildLayoutParameters.java#L61-L66), checked on November 24, 2026). The gate runs `./gradlew` without `--gradle-user-home`.

It fails with:

- `FOREIGN_PATH <report>:<line>` for each line that names another path. It names the report and the line, never the path, which holds a user's folder.
- `NO_MANIFEST_MERGE_REPORT` when it finds no `manifest-merger-*-report.txt`, even if blame files are there. The build always merges the app's manifest, and lint reads that report, so AGP must have moved or renamed it, and the check would miss the file that matters.
- `NO_PATH_READ` when the reports hold no absolute path. The app's report always names its own manifest, so the reports' format must have changed.

A build that failed may not have merged the manifests, so the gate checks the reports only after a build that passed.

The check reads every variant's reports, not only those that the gate's build writes. Release reports from a build before #231 can still name another checkout, and the gate's build never runs the release merge, so they stay. They no longer reach lint, because #231's extra input makes the merge run again before lint reads them. Still, the gate fails on them. Remove them once, in a checkout that was built before #231:

```bash
./gradlew clean
```

### The scan of saved responses

scripts/scan_saved_responses.py is a second check of the saved responses, next to [Privacy](#privacy)'s masking and SavedResponsesPrivacyTest. It shares no code with them, so a mistake in one doesn't hide in the other. It can scan any folder:

```bash
python3 scripts/scan_saved_responses.py core/youtube/src/test/resources/youtube
```

It reads every file, with JSON's `\uXXXX` and `\/` escapes undone, then decodes URL encoding, up to three times. It splits a link's parameters where the link appears, then decodes each value and checks it, so a link inside a value, such as a description's link through YouTube's redirect, can't look like more parameters of the outer link. Text that a fourth decoding would still change fails. It fails on:

- an `ip=` or `/ip/` value other than the documentation address 2001:db8::1. A subtitle link's `ip` may be MASKED, because YouTube's subtitle links name no address, 0.0.0.0, which the masking replaces with MASKED like the link's other parameters;
- an IPv4 address outside the documentation and private ranges, or an IPv6 address outside 2001:db8::/32 other than the loopback address. No letter, digit or dot may touch an IPv4 address, so a version such as 26.6.0.23O770 isn't one;
- a `gl`, `countryCode`, `contentRegion` or `regionCode` that isn't GB, or a two-letter string in sw.js_data that isn't GB. Lists of the countries where a video plays aren't country fields;
- visitor data that isn't a placeholder, as `visitorData`, as a `visitor_data` key and value, or as a `visitor_data` parameter;
- a Set-Cookie header, or a Google API key;
- a parameter of a googlevideo link, a link through YouTube's redirect or a subtitle link that isn't on its list in [Links](#links) and isn't a placeholder, and a googlevideo host other than a masked one, such as rr1---sn-masked.googlevideo.com.

## The license checks

The app shows the license of everything it ships, from core/data/src/main/assets/licenses/licenses.json and the texts next to it. Two tasks fail the build when that list and the build differ. Their rules are in build-logic's `licenses` package, with tests that `./gradlew test` runs.

- **`./gradlew :app:checkReleaseLicenses`** compares the list with the libraries of the release build and the licenses in their POMs. `./gradlew lint` runs it, so Checks and the pre-push gate do too.
- **`./gradlew :app:checkReleaseApkLicenses`** builds the release APK and looks in it, and in R8's mapping file, for a class, inlined code or a file of each library. Only the workflow's Release build job runs it. The all-checks command and the gate don't, and branch protection doesn't require that job, so run it by hand after a change to dependencies, keep rules or the list. It takes a few minutes. The job doesn't run in the [merge queue](#the-merge-queue) either, so two pull requests that each pass can fail it together. After a merge, look at the Release build job of main's run.

### Adding an entry

The failure prints an entry to paste, with TODOs for what a person has to look up. Take everything from the project itself, at the version that ships.

| Field | What it holds |
|---|---|
| `id`, `name` | A short ID of its own, and the project's name |
| `license` | The SPDX identifier. A new one also needs a value in LicenseId and its name in `:feature:licenses-ui`'s strings, and an address in LicenseRules.kt. Check it against AGENTS.md's license rule first. |
| `copyright` | The copyright lines from the project's license file, NOTICE or source headers. Lines that differ only in their year become one line with the first and the last year. Empty when the project has none. |
| `texts` | The files to show, notices before the license, copied unchanged |
| `links` | https addresses, each a `source` or a `website`. `versionInDewfallsSource` adds "Dewfall's source names the exact version." |
| `covers` | The artifacts, as `group:artifact`, or `group.*` for a group and those below it. The most exact pattern wins. An artifact whose POM names no license needs its exact name here. |
| `removed` | true when R8 leaves nothing of the project in the APK. The app then doesn't show it. |
| `version` | Only for a project whose notices or source link belong to one version, today Rhino |
| `inside` | For data that comes in another project's artifact, today the Public Suffix List: the artifact and the file |

The checks can't see other people's code inside a library, such as Rhino's Lucent notice. So search each new library, and Rhino when its version changes: look at every file of its artifact that isn't code, such as META-INF/NOTICE, and search its sources jar for "copyright", "licen", "public domain", "derived" and "adapted". Other updates aren't searched again, so new code from others inside them can go unseen.

### When a check stops one of Renovate's pull requests

1. Read the failure in the log of Checks or the Release build job. It names the library, the rule and the entry.
2. For a new library, check its license against AGENTS.md's rule, search it, and add its entry. For another license, change the entry's `license` and `texts`, or give the artifact an entry of its own. For Rhino, take NOTICE.txt and the notice in DToA.java from the new version's tag, change the source link, then the `version`. For a `removed` mark, add it or take it away, as the message says.
3. Push the fix to Renovate's branch, as "Fixing a pull request" under [Dependency updates](#dependency-updates) says.

### Four annotations that may never ship

The jsr305 library holds four annotations under CC BY 2.5, a license that AGENTS.md's rule doesn't list: GuardedBy, Immutable, NotThreadSafe and ThreadSafe, in javax.annotation.concurrent. The maintainer allowed the library on December 31, 2026, as long as the released app doesn't contain them. R8 removes them, and `checkReleaseApkLicenses` always fails when one is left, whatever the list says. Then stop the merge or the release and ask the maintainer. Don't change the check or the list.

Debug builds hold them, because R8 doesn't shrink those. So every APK that is published, a nightly too, has to be the release build, after this check passed on it.

## Screenshot tests

Screenshot tests render each screen's previews and compare them, pixel for pixel, with reference images committed in the repository. They run on the computer's JVM, with no emulator. Google's [Screenshot testing](https://developer.android.com/training/testing/ui-tests/screenshot) page calls screenshot testing "the recommended way to verify visual attributes in Compose UIs".

### The tool

The tests use Google's Compose Preview Screenshot Testing, through the screenshot test suites built into AGP (9.5.3 in the build on December 12, 2026) ([Screenshot testing with test suites](https://developer.android.com/studio/preview/compose-screenshot-testing-with-testsuites)). The suite renders previews with Layoutlib, the renderer of Android Studio's previews. It needs no Gradle plugin of its own. The standalone plugin is the older way: its own page says it is "no longer maintained", and the test-suites page calls it "deprecated". These facts were checked on November 21, 2026, with AGP 9.5.1.

- **The engine.** The suite runs engine 0.0.1-alpha17, whose version is `screenshot` in gradle/libs.versions.toml, shared with the @PreviewTest annotation's artifact, screenshot-validation-api. It is an alpha. Google's [release notes](https://developer.android.com/studio/preview/compose-screenshot-testing-release-notes) stopped at alpha16 on November 21, 2026, so alpha17's changes are unlisted. Its POM's Last-Modified header on Google's Maven repository says October 30, 2026. Every artifact it brings is test only, and none ships. The maintainer approved it on November 21, 2026, for #45.
- **Guava.** The engine's classpath has Guava 33.4.0-jre, which has the high-severity advisory [GHSA-xxph-c9ww-hj94](https://github.com/advisories/GHSA-xxph-c9ww-hj94), fixed in 33.7.2 (checked on November 21, 2026). The advisory is about deserializing untrusted data, which a test of our own previews doesn't do, and AGP's own build classpath runs the same version (`./gradlew buildEnvironment`). The maintainer accepted it on November 21, 2026, with no constraint. The constraint in `:core:playback` covers the app that ships.
- **The flags.** gradle.properties turns on `android.experimental.enableScreenshotTest` and `android.experimental.testSuiteSupport`, which the suites need. Each build prints a warning that they are experimental.
- **The task names.** AGP 9.5.1 names the tasks `testDebugScreenshotTestDefaultTestSuite` and `updateDebugScreenshotTestDefaultTestSuite`. The test-suites page gives the pattern `test{SuiteName}{Target}{Variant}TestSuite`, which is a different order (checked on November 21, 2026). On December 12, 2026, `./gradlew help --task` found both tasks under these names with AGP 9.5.3, the build's version, and the pull request workflow ran `testDebugScreenshotTestDefaultTestSuite` on main at dfa432df ([run 48910004371](https://github.com/dewfallapp/dewfall/actions/runs/48910004371)). If an AGP update renames them, renovate.json's note lists every file that names them.
- **The setup.** The convention plugin dewfall.android.screenshots creates the suite, named screenshotTest, for the debug variant, and `:core:ui` and every feature's `-ui` module apply it. [architecture.md](architecture.md#build-settings) describes it.
- **Android Studio.** The test-suites page says Studio runs and records these tests from Android Studio Rabbit 1 Canary 4 on. Whether Studio shows the previews through the wrappers in src/screenshotTest, now that the previews in src/main have no @Preview, is still to be confirmed in a real Studio.

### What gets tested

Each `-ui` module's previews file in src/main, such as YouTubeSearchPreviews.kt, holds internal preview functions with made-up data and a fixed clock. The module's src/screenshotTest/kotlin/ folder holds one wrapper for each of them, in a file such as YouTubeSearchScreenshots.kt:

```kotlin
@PreviewTest
@Preview(name = "Light")
@Preview(
    name = "Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
)
@Preview(name = "LargeFont", fontScale = 2f)
@Composable
private fun ResultsScreenshot() = ResultsPreview()
```

Each @Preview annotation makes one image. Every screen has a light, a dark and a large font image (font scale 2) of at least one state, and each state keeps the variants its previews had before the tests, so the images stay few, as Google's page advises. The previews' names have no spaces, because the engine puts them in the images' file names.

**Why wrappers.** Lint can't read src/screenshotTest, so Dewfall's lint checks of the logging rules don't reach it. The previews' code stays in src/main, where lint reads it, and the wrappers hold no code beyond their one call to a preview. scripts/scan_screenshot_tests.py, which the pre-push gate and the pull request workflow run, checks that every file there is such a wrapper, and fails on anything else. It allows only a package line, plain imports, `//` comments, and wrappers whose function is exactly `private fun <Name>Screenshot() = <Name>Preview()`, written either one part to a line or all on one line, as ktfmt writes one that fits. The only other files it allows are the reference images. detekt reads the folder for its style and Compose rules. [ADR 0007](adr/0007-how-the-app-logs.md#the-lint-checks)'s note of November 21, 2026 records this.

**Dynamic color.** On a phone, dynamic color comes from the wallpaper, so a test can't use it. The previews pass `DewfallTheme(dynamicColor = false)`, so the light, dark and large font images show Dewfall's own palette and don't depend on Layoutlib's default wallpaper. Each screen's main state also has a preview with dynamic color on, whose wrapper makes a DynamicLight and a DynamicDark image with `wallpaper = Wallpapers.BLUE_DOMINATED_EXAMPLE`, as ThemePreviews.kt does. Layoutlib turns that fixed wallpaper into a fixed palette, and a color that a screen hardcodes stands out against the blue.

**The same image on every machine.** A test fails on any pixel that differs, so nothing in an image may depend on the machine or the moment:

- The suite's JVM runs with the locale en-GB and the time zone UTC, which dewfall.android.screenshots sets on the check task and the recording task. Without them, the debug screen's list of counts, which ICU's ListFormatter joins, read "LIVE: 0, and UPCOMING: 0" on a Mac set to US English and "LIVE: 0 and UPCOMING: 0" in British English.
- The previews pass a fixed clock to the screens.
- The video screen's made-up player holds its position with `PositionSupplier.getConstant`. Given a plain number, SimpleBasePlayer moves a playing position on with the clock, and the first images showed the Mac's uptime as the position.
- The fields of Search YouTube and Search subtitles take focus when their screens open. Their previews wrap the screen in `:core:ui`'s PreviewTextInput, which keeps the cursor steady, because a blinking one follows the clock, and holds the text input session, so the field never asks for the keyboard. That call reaches a class that layoutlib sometimes can't initialize, and then every later render in the same JVM fails ([#366](https://github.com/dewfallapp/dewfall/issues/366)). A new preview with a field that takes focus uses it too.

A difference in text or content, such as a word, a comma, a moved element or an indicator's frame, is never settled with a tolerance. It means something like the above is still unfixed, and the fix goes there.

**Images.** The previews' made-up data gives image links on a made-up host, `https://images.example.invalid/…`, never a real video ID or a YouTube host, because the reference images are public. Each preview wraps its screen in `:core:ui`'s PreviewImages, which draws every image as a plain fill of the theme's `primary` color, so an image never loads and the reference shows a fill where a real thumbnail or picture would be. Rows without image links keep the plain box and the emblem with its initial, so every screen's images show both. Only `:app` has a network fetcher, so a preview that forgot PreviewImages still loads nothing and shows the placeholder. See [ADR 0011](adr/0011-images-load-from-youtubes-image-hosts.md).

**What the images can't show.** Layoutlib draws no system bars, even with `showSystemUi = true`, so the images can't show whether text sits under them. The insets stay checked by hand on a phone. The video area draws nothing in Layoutlib, so it shows as an empty box.

### Running them

```bash
./gradlew testDebugScreenshotTestDefaultTestSuite
```

Add a module's path to run one module's tests, such as `./gradlew :feature:player-ui:testDebugScreenshotTestDefaultTestSuite`. `./gradlew test` doesn't run them. The pull request workflow and the pre-push gate do. The report goes to build/reports/tests/testDebugScreenshotTestDefaultTestSuite/index.html in each module.

### Recording and updating the images

After a change to a screen that you meant, record its images again:

```bash
./gradlew updateDebugScreenshotTestDefaultTestSuite
```

```bash
python3 scripts/scan_screenshot_tests.py
```

The images go to src/screenshotTestDefaultDebug/reference/ in each module, in a folder for the wrapper file under the package's folders, named after the wrapper, the preview's name and a hash of its settings, such as feature/youtube-search-ui/src/screenshotTestDefaultDebug/reference/io/github/dewfallapp/feature/youtubesearch/ui/YouTubeSearchScreenshotsKt/ResultsScreenshot_Light_b29dc7a7_0.png. Then:

1. Before you commit, look at every changed image: `git status` lists them, and your image viewer opens them. A change you didn't mean is a bug to fix, not an image to commit. After the push, GitHub shows each image's old and new versions side by side in the pull request, for the review.
2. Check that the scan above passed. It fails on any chunk of a PNG file other than the image data, such as text or a time, and on image data whose zlib stream holds anything beyond the pixels that IHDR describes, so no image carries the name of the machine or a folder. The engine writes only the IHDR, IDAT and IEND chunks, in 8-bit RGBA that isn't interlaced.
3. Commit the images with the change that caused them.

To add a screen or a state, add an internal preview to the previews file in src/main, then a wrapper in src/screenshotTest, then record. Renaming a wrapper or a preview's name changes the image's file name, so record again and delete the old image. Add a preview only when it shows something the others don't. The images take about 4 MB today, and every recording of a changed image adds a whole new copy to Git's history, which the folders' size doesn't show. If the folders pass 20 MB, or the history's PNG objects grow fast, such as after Renovate updates of the Compose BOM, Media3 or AGP, revisit this: fewer variants, or Git LFS, as Google's page suggests.

### When a test fails

The task often prints "WARN: Slow render action 0/3" with a TimeoutException's stack trace, when Layoutlib takes a while on a busy machine. It is a warning, and the test still passes or fails on its image alone, so it isn't a failure by itself. The task's output names each image that didn't match, with its difference as a percentage, and the paths of the reference, new and diff images. The new and diff images are in the module's build/intermediates/debug/testDebugScreenshotTestDefaultTestSuite/results/ folder. In CI, the reports artifact holds both, as [The pull request workflow](#the-pull-request-workflow) says.

1. Look at the diff image and the new image.
2. If the screen changed by mistake, fix the code.
3. If the change is one you meant, record the images again, as above.
4. If the app didn't change at all, look for what else did: an update of a library, the JDK, macOS or the Mac itself can move pixels, as Google's page warns. Read the diff. Record again only when the app is unchanged and the new image is right, and say in the pull request why the images changed.

### The Mac and Linux

The images are recorded on a Mac with Apple silicon, and the pull request workflow checks them on Ubuntu on x86-64. Google's page warns that the two can render differently. The suite sets no tolerance, so the check stays pixel for pixel. Any tolerance above zero, set with `imageDifferenceThreshold` in dewfall.android.screenshots, needs the maintainer's approval first. It is a fraction, so 0.0001f allows 0.01 percent of the pixels to differ. A real change can be that small: one digit of the position text is about 0.008 percent of a phone image. Recording the images only on Linux instead, which Google's page calls taking screenshots on a server, would fail the gate on the Mac whenever the two render differently, because the gate runs the same check. While they match, as below, images recorded on either one pass on both.

On November 21, 2026, #45's first run on the runners ([run 44936455307](https://github.com/dewfallapp/dewfall/actions/runs/44936455307), on an earlier push of #45, commit 755fe20, ubuntu-26.04) matched all 41 images recorded on the Mac pixel for pixel, so no tolerance was needed. The images didn't change after that push, and every later run of the pull request workflow on #45 that finished passed the same check. Layoutlib's text and shapes come out the same on both. Its native code comes from a file of layoutlib-runtime for each system, such as layoutlib-runtime-16.1.0-jdk17-linux.jar and -mac-arm.jar, which AGP picks by the host. If a later update makes the two differ, the check fails on one of them, and the maintainer decides what to do, as above. On November 22, 2026, the channel page's unsubscribe dialog, which Material 3 draws in a window of its own, came out under 0.01 percent different on the runners in light mode and at a large font size, while its dark image matched ([run 45051919193](https://github.com/dewfallapp/dewfall/actions/runs/45051919193), on commit 4cfe326 of #234, where only UnsubscribeDialogScreenshot_Light and UnsubscribeDialogScreenshot_LargeFont failed, with "<0.01% difference"). Asked in #47's session's question dialog, the maintainer chose "Keep only the dark picture (Recommended)", so the dialog has only a dark screenshot test, and its light look is part of the channel page's hand checks. On December 9, 2026, the Settings screen's export and import message came out under 0.01 percent different on the runners in light mode, while its dark, large font and dynamic color images matched ([run 48205750174](https://github.com/dewfallapp/dewfall/actions/runs/48205750174), on commit 7e22d9e of #342, where only DataMessageScreenshot_Light failed, with "<0.01% difference"). Asked in the coordinating session's question dialog, the maintainer chose "Drop Light, like #234 (Recommended)", so the message has no light screenshot test, and its light look is part of [the export and import](#the-export-and-import)'s hand checks.

On December 31, 2026, the offline inbox's dark image differed in one pixel ([run 52840005636](https://github.com/dewfallapp/dewfall/actions/runs/52840005636), on commit a494bd24 of #409, where only OfflineScreenshot_Dark failed, with "<0.01% difference"). The pixel is on the edge of the first row's `cloud_off` glyph, at 472, 720, and its red is 137 on the Mac and 138 on the runner. The same glyph matched in another row, because the shades of its edges change a little with its place on the screen. The coordinating session, under the maintainer's delegation of December 1, 2026, asked for a fix in the preview or the reference image, with no tolerance and no dropped test. So the preview now shows the first card's two states in the other order, and all its images stay. They then matched on the runner ([run 52874931067](https://github.com/dewfallapp/dewfall/actions/runs/52874931067), on commit eb061ff1). When a difference is this small, read the two images' pixels first: if it is one shade on an edge, moving the element in the preview's made-up data can settle it, without a tolerance or a dropped image.

## The Takeout import

TakeoutReaderTest in `:core:takeout` builds every file it reads in the test: .csv text, and .zip files made with ZipOutputStream, which writes a data descriptor after each deflated entry. Its channels are made up. Each ID is "UCtakeouttest" and 11 digits, 24 characters like a real one and no real channel's. Never put a real Takeout file, or a row, ID, name or count from one, in a test, a commit or a report, because it is someone's list of subscriptions. TakeoutFiles.kt has the helpers, including a stream that makes a .zip larger than 256 MiB as it is read, and one with a name byte that isn't UTF-8.

ReaderTakeoutImportRepositoryTest in `:core:data` uses a fake DocumentOpener and a fake SubscriptionsRepository, and checks each failure, the counts, that a cancelled read stops and writes nothing, that channels that can't be saved give NOT_SAVED, that an import cancelled during the save ends as cancelled, and that nothing logged holds a made-up ID, name or file link. ChannelDaoTest covers `subscribeAll` on an emulator, with more than 999 rows, and with a row that the database refuses part way, which keeps none. TakeoutImportTest, an emulator test, imports a made-up .csv file from the empty inbox to the report and back, as [What Takeout import checks](#what-takeout-import-checks) describes.

To check the reader against a real export, keep the file outside the repository, write a JVM test that reads its path from a system property and asserts only counts, run it with `--no-build-cache --no-configuration-cache`, then delete the test and the module's build output. Report counts only, and only in the hand-off, never in the repository.

**By hand.** On one emulator, push a made-up .csv file and a made-up .zip file to Downloads with `adb push <file> /sdcard/Download/`, open the import from the empty inbox and from the empty Channels screen, pick each, and check the report, Back and Done, in light, dark and the largest font. Pick a file that isn't from Takeout and see "This file holds no channels". To check leaving while reading, push a made-up .zip of about 200 MiB, such as one large stored entry of zeros next to a subscriptions table, pick it, and leave while the screen says "Reading the file", once with the back arrow and once with the back gesture. The inbox must still say "No channels yet".

## The export and import

ExportFileTest in `:core:exportfile` writes and reads the export file on the JVM: each field, the version, the size, entry and depth caps, a damaged file and a newer one, every subtitle choice under its own name, a version 1 file, which reads with no subtitle choice, and a version 2 file without one, which isn't readable. FileUserDataRepositoryTest in `:core:data` uses fake DAOs, a fake DocumentCreator and DocumentOpener and a settings store in a temporary file, and checks each result, that an export over the entry limit opens no file, that an export and an import go on when their caller is cancelled while a read stops, that the import saves the settings before the data, that a cleanup run started during an import waits until the merge ends, that a cleanup choice made before an import is saved before the file's settings, that a higher imported limit ends the wait for space, that an export holds the subtitle choice and fails while it can't be read, that a version 2 import saves the choice with the other settings and a version 1 import leaves the phone's, and that nothing logged holds a made-up ID or a file link. UserDataDaoTest checks the merge rules on an emulator. SettingsReducerTest and SettingsViewModelTest cover the card, the dialog and the messages, and ExportImportTest exports and imports a file end to end, as [What export and import check](#what-export-and-import-check) describes. Every channel and video in these tests is made up. Never put a real export file, or an ID or name from one, in a test, a commit or a report, because it holds someone's channels and history.

**By hand.** On one emulator, on Android 10 and Android 17, check each of these, in light, dark and the largest font:

- Export to the Downloads folder, and export again over the file that is there.
- Cancel each picker, and see that nothing changes and no message shows.
- Import into a cleared app, and into one that has data, and check the dialog's counts against the file.
- Turn the phone with the dialog open, and leave Settings while an import runs.
- Pick a photo, a file cut short, and a file whose version was raised by hand, and see "Couldn't read this file" or "This file is from a newer version".
- Turn airplane mode on, and see that the export and import still work.
- With "Right away" chosen, import a file that marks a downloaded video watched after its download, and see that cleanup deletes the download. Then, with "Right away" chosen again and another download, import a file set to "Never" that marks it watched the same way, and see that the download stays.
- With TalkBack, or the layout inspector's semantics, check that each row reads as one item that can be activated, and that the messages are announced.
- In light mode, with dynamic color off, look at the "Data exported." and "This file is from a newer version" messages: the text is whole and readable on the message's own color. The message has no light screenshot test, as [Screenshot tests](#screenshot-tests) says.

## Database tests

The DAO tests are in core/database/src/androidTest/: ChannelDaoTest, ChannelOverviewsQueryTest, VideoDaoTest, InboxQueryTest, WatchStateDaoTest, DownloadDaoTest, AppDownloadsQueryTest, SpaceWaitDaoTest, UserDataDaoTest, SubtitlesDaoTest, SubtitleSearchDaoTest, SubtitleSearchScriptsTest, SavedSubtitlesStayTest, SubtitleExcerptDaoTest and DatabaseFileTest, among others. Each spec scenario that the DAOs decide has a test, in the subscriptions, player and inbox specs, and in the data-export spec, [openspec/specs/data-export/spec.md](../openspec/specs/data-export/spec.md). AppDownloadsQueryTest covers the background-sync spec's downloads that the app queues by itself (#60): which of the inbox's videos it queues, never one that had a download, the newest first across nights, that the user's claim, queue states and Stop never touch the app's rows, that going on with a paused or failed row of the app's makes it the user's, the removal of the app's waiting rows that left the inbox unless kept, and the Downloads screen's order. SpaceWaitDaoTest covers the wait for space (#310): when `waitForSpace` begins, keeps and ends it, when it holds, and which writes end it. UserDataDaoTest covers the export and import (#68): the rows the export reads, the videos that had a download that it leaves out, each kind of merge, that a second merge changes nothing, that a merge that fails part way leaves no row, and that cleanup counts an imported watched mark after the download's request and leaves the download for an older one. SubtitlesDaoTest covers the saved subtitles (#70), as the transcript-search spec keeps them: when `want` asks for a save and starts the count again, a save keeping every line with its times and updating its row in place, the outcomes and failed tries leaving a saved row alone, the waiting saves with tries left in order of their last try, that deleting a video's row deletes its lines through the foreign key, and that a save that fails part way on the foreign key changes nothing. It also covers `deleteOlderThan` (#75): a saved row older than the cutoff goes with its lines while one saved at or after it stays, the rows without subtitles go by their last try, a waiting row goes only once its tries ran out, one never tried stays, and a row wanted again stays. SubtitleSearchDaoTest covers the search (#71), as the transcript-search spec defines it, with the match expressions written as the query builder writes them: only saved lines of watched videos, every word in one line, case and a single accent, case pairs newer than the tokenizer's Unicode 6.1 that don't fold, prefix matching and one-letter words, operator words and the parts of `don't` inside phrases, a 20-word query, a letter newer than the tokenizer's Unicode 6.1, lone sound labels, the rows newest saved first and the cap, the offsets of ASCII and non-ASCII lines through `matchRanges`, the index following a save that replaces lines, a delete of lines, an update, a DELETE on `video_subtitles` through the cascade, and #75's `deleteOlderThan`, and a query plan with no sort. SubtitleSearchScriptsTest covers the search in scripts whose words hold vowel signs and other marks (#398): a Hindi, a Tamil, a Thai and a vowelled Arabic word each find their own word and a longer one, highlighted whole, and not a word with the same letters and other marks; a Mongolian and a Greek mark stay inside their word; every letter, number, mark and private-use character that the phone knows stays inside a word, apart from the marks that [architecture.md](architecture.md#searching-subtitles) lists; a word next to an emoji is found; and accents as separate marks still don't matter. SavedSubtitlesStayTest (#76) covers what must leave the saved subtitles and the index as they were: a download that the user or cleanup removes, an unsubscribe, an imported watch mark, which also asks for no save, and a save that fails part way. SubtitleExcerptDaoTest covers the saved lines around a match (#74): 3 lines on each side and fewer at the ends, a video with one line, lines that start together or were saved out of order, a line of another video, the video's details and watch mark, a delete and a new save while the query is collected, and a query plan that never scans the lines. They build an in-memory database as the app builds its own, with AndroidSQLiteDriver, so they run against the phone's own SQLite: 3.22 on Android 10 and 3.50 on Android 17, the two versions the emulator tests workflow runs. That is the point of running them on an emulator: a query that Android 10's SQLite can't run, such as one with UPSERT or `NULLS LAST`, or a statement that binds more than 999 values, fails there. [architecture.md](architecture.md#database-tables) explains those limits. MigrationTest is in the same folder and has its own section, [Database migration tests](#database-migration-tests). DatabaseFileTest writes to a database file in the test app's cache folder, never the real dewfall.db, closes it and opens it again, for the "after the app closes" scenarios. Every test chooses its own times, so none depends on the clock.

The JVM unit tests in core/database/src/test/ cover what needs no SQLite: DatabaseConvertersTest and VideoMergeTest, with one test for each part of the merge rule. The repositories' tests in `:core:data` use fake DAOs that record what they were asked, and check the mapping, the clock, the Flows and that a write finishes after its caller is cancelled. They don't reimplement SQL.

Run the DAO tests with `ANDROID_SERIAL=<serial> ./gradlew :core:database:connectedDebugAndroidTest`. Run them on Android 10 before pushing a change to a query, because the Checks job doesn't compile androidTest. The emulator tests workflow runs them on pull requests that change core/database/ or core/model/. On November 25, 2026, 72 tests passed on the Dewfall_Pixel_4_API_29_GA emulator, whose SQLite is 3.22.0, and InboxQueryTimingTest and ChannelOverviewsTimingTest were skipped, as they are unless turned on.

**Timing the inbox query.** InboxQueryTimingTest fills an in-memory database with a heavy user's data, 300 subscribed channels with 300 saved videos each and a watch state for a tenth of them, runs the inbox query once to warm up, then 5 times, and fails when the median is 250 ms or more. Saves never delete a row and Room runs the query again after every change, so its time grows with the user's history. It is skipped unless the instrumentation argument `inboxTiming` is `true`, because it fills a large database first and its time depends on the device, so the workflow doesn't run it. Run it on the Android 10 emulator when the query changes, and read the median from the status line `inbox_median_ms`:

```bash
ANDROID_SERIAL=<serial> ./gradlew :core:database:installDebugAndroidTest
```

```bash
adb -s <serial> shell am instrument -w -r -e inboxTiming true -e class io.github.dewfallapp.core.database.InboxQueryTimingTest io.github.dewfallapp.core.database.test/androidx.test.runner.AndroidJUnitRunner
```

On November 23, 2026, on the Dewfall_Pixel_4_API_29_GA emulator, with SQLite 3.22.0 and the Mac's load average about 16, two runs gave medians of 194 ms and 205 ms, under the bound. Most of the inbox's rows in that data are the 4,500 started videos, so a real inbox reads fewer. On the same day, on the Dewfall_Pixel_6_API_37 emulator (Android 17), booted with `-feature -HardwareDecoder` and with the Mac's load average about 15 to 20, two runs gave medians of 214 ms and 217 ms.

**Timing the Channels screen's query.** ChannelOverviewsTimingTest fills an in-memory database with a heavy user's data, 300 subscribed channels with 300 saved videos each and an upcoming premiere every 50th video, the newest of each channel included, runs the query once to warm up, then 5 times, and fails when the median is 100 ms or more. Room runs the query again after every save, so it must not grow with the saved videos. It is skipped unless the instrumentation argument `channelsTiming` is `true`, so the workflow doesn't run it. Run it on the Android 10 emulator when the query changes, and read the median from the status line `channels_median_ms`:

```bash
ANDROID_SERIAL=<serial> ./gradlew :core:database:installDebugAndroidTest
```

```bash
adb -s <serial> shell am instrument -w -r -e channelsTiming true -e class io.github.dewfallapp.core.database.ChannelOverviewsTimingTest io.github.dewfallapp.core.database.test/androidx.test.runner.AndroidJUnitRunner
```

On November 23, 2026, on the Dewfall_Pixel_4_API_29_GA emulator, with SQLite 3.22.0 and the Mac's load average about 30, two runs gave medians of 5 ms, with runs from 3 to 7 ms.

**Timing the subtitle search.** SubtitleSearchTimingTest fills an in-memory database with a heavy user's saved subtitles: 500 videos of 1,000 lines each, 500,000 lines of 8 words picked with a fixed seed from a list of 61 common English words. Tears of Steel's auto-generated track has 97 lines in 12 minutes ([architecture.md](architecture.md#subtitles)), so 1,000 lines is about two hours of speech, and the data is about 1,000 hours, two hours a day for over a year, kept forever, which is the default of "Keep subtitles for". It times the search for "th", whose prefix matches most lines, "light" and "light straightedge", each once to warm up, then 5 times, in two cases: every video watched, and only the 50 oldest saved of the 500 watched, so the query reads past the matches of 450 unwatched videos first. It fails when a median is 250 ms or more. It is skipped unless the instrumentation argument `searchTiming` is `true`, so the workflow doesn't run it. Run it on the Android 10 emulator when the search query, the index or its options change, and read the medians from the status lines `search_<case>_<query>_median_ms`. `search_fill_ms` is the time that saving the 500,000 lines took, with no bound:

```bash
ANDROID_SERIAL=<serial> ./gradlew :core:database:installDebugAndroidTest
```

```bash
adb -s <serial> shell am instrument -w -r -e searchTiming true -e class io.github.dewfallapp.core.database.SubtitleSearchTimingTest io.github.dewfallapp.core.database.test/androidx.test.runner.AndroidJUnitRunner
```

On December 13, 2026, on the Dewfall_Pixel_4_API_29_GA emulator, with SQLite 3.22.0 and the Mac's load average from 23 to 58, two runs gave these medians, in ms:

| Query | All watched | 50 of 500 watched |
|---|---|---|
| "th" | 27 to 30 | 187 to 192 |
| "light" | 5 to 8 | 37 to 41 |
| "light straightedge" | 6 to 9 | 13 to 16 |

Two runs with FTS4's `order=DESC` gave the same numbers, within 4 ms, so the index keeps the default order.

On December 30, 2026, #398 gave the tokenizer its list of marks. On the same emulator, three runs without the list and three with it, in turn, with the Mac's load average from 8 to 10 before each, gave these medians, in ms:

| Query | All watched, without | All watched, with | 50 of 500 watched, without | 50 of 500 watched, with |
|---|---|---|---|---|
| "th" | 30 to 37 | 30 to 31 | 204 to 215 | 198 to 203 |
| "light" | 7 to 10 | 6 to 8 | 43 to 45 | 40 to 42 |
| "light straightedge" | 8 to 12 | 7 to 9 | 17 to 19 | 15 to 16 |

So the list doesn't slow the search. Saving the 500,000 lines took 12.9 to 13.9 seconds without it and 13.6 to 14.0 seconds with it.

**On the computer's JVM.** The comment on #48 asked whether the DAO tests could run on the JVM with the bundled driver instead. On November 22, 2026 one test was tried as a JVM unit test of `:core:database`, with Room 3.0.3, `Room.inMemoryDatabaseBuilder<DewfallDatabase>()` without a Context, and androidx.sqlite:sqlite-bundled-jvm 2.7.1, the version Room 3.0.3 resolves, published on Google's Maven on September 9, 2026 by its POM's Last-Modified header (checked on November 22, 2026), as a test-only dependency, on macOS with an Apple silicon Mac. It ran and passed: it subscribed a channel and read it back. The try wasn't committed. The DAO tests stay on the emulator anyway, because the bundled SQLite is 3.50, so on the JVM a query that Android 10 can't run would pass. Fast JVM runs of the same tests could be added later, next to the emulator runs, if their speed is worth a second copy of the setup. A later Room or androidx.sqlite release can change this answer, so try again before relying on it.

## Download engine tests

The download engine's emulator tests are in core/download/src/androidTest/. They check the code of `:core:download` that needs a real Android, with WorkManager's test helpers from androidx.work:work-testing, where the JVM tests in core/download/src/test/ reach only the logic behind its seams. The project has no Robolectric, which would be another dependency, and without it Android's stub jar says Android version 0 and throws at Notification.Builder, so even a worker built by WorkManager's helpers can't run on the JVM. They run on an emulator or a phone, with the plain AndroidJUnitRunner and no Hilt, in their own test app, so they see the module's internal classes and build each worker with small fakes of its seams, in WorkerFakes.kt. src/test's fakes can't be shared with them.

- **DownloadWorkerTest** builds DownloadWorker, the tapped download's worker on Android 10 to 13, with TestListenableWorkerBuilder. It gives it a fake run of the queue, a fake of JoblessWorkCheck's watch and a foreground updater that records each call. It checks these things:
  - The watch gets the worker's own work ID while the run runs. The watch is cancelled when the run returns and when it throws.
  - A run that asks to run again is `Result.retry()`, and an empty queue is `Result.success()`. A run that throws is a retry, logged with "Download job failed".
  - A run in the foreground shows its notification at the start and on each new percent. A refused foreground service is a retry that runs nothing.
  - From Android 12 on, a run in the background never asks for the foreground. On Android 10 and 11 it still does.
- **OvernightWorkerTest** builds OvernightWorker with TestListenableWorkerBuilder, fakes of its steps and the real OvernightJobWatch over a fake of JobScheduler's jobs. It checks that the watch asks about the worker's own work while the steps run in order, and that a run with no job sets the 15-minute relaunch, cancels the downloads, writes no try and ends with success, as [ADR 0012](adr/0012-overnight-work.md)'s note for #288 says. The watch asks every 2 seconds, so its tests take a few seconds each.

- **JobSchedulerBackupsTest** checks JobSchedulerBackups against the real JobScheduler and AlarmManager, on Android 14 and later; below it, it skips. It checks that a backup is a job for DownloadJobService on any network with internet, metered or not, after its 30-second delay, with the 30-second exponential backoff and PRIORITY_HIGH, not persisted and not user-initiated, that a disarm removes it, and that the check alarm's PendingIntent exists from its arm until its cancel. The test app has the service and DownloadCheckReceiver but not their Hilt entry points, so each test cancels what it made before a job or the alarm can start them. The nudge isn't tested, because JobScheduler may start its job before its cancel. [StopArmsCheckTest](#what-stop-arms-check-checks) checks that the real job's stop arms the check alarm.
- **OvernightScheduleTest**, **DownloadWorkerStopTest** and **QueueWorkTest** run the workers in a test WorkManager, which WorkManagerTestInitHelper starts in the test app, with a factory that builds them with the same fakes, in TestWorkManager.kt. The code under test enqueues through its real classes, OvernightSchedule, WorkManagerTrySchedule and WorkRunLauncher, whose `WorkManager.getInstance` then gets the test WorkManager, and each test says through WorkManager's TestDriver when a work's delay and constraints are met, or stops a run with a reason, as Android stops a job. The test WorkManager keeps the phone's real main thread, as in the app, with `ExecutorsMode.PRESERVE_EXECUTORS`. The helper's default mode runs main thread work on whichever thread calls, so on Android 10 and 11 the end of a work could overlap with WorkManager's foreground service and crash the test process, as #411 found. After a run, WorkManager reads its database in a message on the main thread, so stopTestWorkManager waits for the main thread twice before it closes the database. Without that, 4 of 20 runs crashed on Android 17.
  - OvernightScheduleTest checks the overnight work's request. The work runs only once its first delay and its constraints are met, then waits for its next period, and a second schedule keeps it as it is. A run that asks for a try moves the next run by the try's wait and keeps the work's ID, interval and constraints. A run with no job sets the relaunch 15 minutes on and writes no try. A stop when the phone is unplugged sets no try and leaves the work waiting to run again. The test checks that once the run's code has ended, because WorkManager sets the work waiting as soon as it cancels the run. [ADR 0012](adr/0012-overnight-work.md) and its notes for #61 and #288 describe all of this. TestDriver's calls that let a work run set its next run to now. So a test reads the next run's time before any later call, and checks each time between bounds read from the clock around the run.
  - DownloadWorkerStopTest checks, from Android 12 on, that a stop by the user tells the run so, which pauses the queue, and that a stop by a lost network doesn't. Below Android 12 WorkManager gives no stop reason, so it skips there.
  - QueueWorkTest has a probe worker in place of DownloadWorker. It checks that the queue's work waits for a network, that WorkManager starts it on the main thread, which shows that the test WorkManager keeps the real one, that a second launch replaces the work that waits, whose rows WorkManager deletes, that a run that asks to run again waits 30, 60 and then 120 seconds, the exponential backoff's steps, where a linear one's third would be 90, and, below Android 12, that the work is expedited, since WorkManager then asks the worker for its notification. From Android 12 on WorkManager hands expedited work to JobScheduler, which the test WorkManager replaces, so nothing there shows it.

DownloadWorker takes the queue's run and the watch as two seams, QueueRun and WorkJobWatch, which DownloadRunner and JoblessWorkCheck implement, so these tests need no real queue or scheduler.

Run them with `ANDROID_SERIAL=<serial> ./gradlew :core:download:connectedDebugAndroidTest`. The emulator tests workflow runs them on Android 10 and 17, on pull requests that change core/download/ among its other paths. The Checks job doesn't compile androidTest, so run them before pushing a change to them. On December 31, 2026, 26 passed on the Dewfall_Pixel_6_API_37 emulator (Android 17), booted with `-feature -HardwareDecoder`, with the two tests for Android 10 and 11 skipped, and 21 passed on the Dewfall_Pixel_4_API_29_GA emulator (Android 10), with the three tests for Android 12 and later and the four for Android 14 and later skipped. On December 12, 2026, before QueueWorkTest had its test of the main thread, 25 passed on the Dewfall_Pixel_6_API_34 emulator (Android 14), with the two tests for Android 10 and 11 skipped.

## Database migration tests

The first public release is the first GitHub release, including a pre-release, published from a version tag. A tag made only to test the release workflow, with no published release, doesn't count, and nightly APKs don't count. Until then, the database stays at version 1 and a schema change needs no migration, as AGENTS.md says. From then on, every schema change needs one, with a test. MigrationTest, in core/database/src/androidTest/, is ready for the first (#53).

**The schema check.** Room writes the schema of each database version to core/database/schemas/, and the files are committed. When the schema changes, Room rewrites the file, even when the version number stays the same, and the build still passes. So the pull request workflow has a step after the build that fails when the build changed or added a file in that folder. Locally, `git status core/database/schemas` shows the same changes after a build.

**From the first public release on.** A committed schema file must never change after that, because phones with the release have databases in that shape. scripts/check_released_schemas.py makes sure of it, in the pull request workflow's Checks job and in [the pre-push gate](#the-pre-push-gate) (#134). It asks GitHub for the public releases, and passes until the first one exists. Then it fails when:

- a schema file of a public release is missing, or has other content or another file mode. This compares with the releases themselves, so it also finds a wrong file that is already on main;
- a schema file that main has, and no release yet, changes or disappears.

A new file always passes. To repair a wrong file, put it back as the release has it, and the check passes.

It counts more releases than the definition above, on purpose. Every published release counts, a pre-release included, unless its tag starts with "nightly". Drafts and tags with no release don't count. No version tag pattern is decided yet, and a release that the check missed would let a change through that can't be repaired on phones. A release too many only blocks a pull request.

When GitHub can't be asked, the check fails if a schema file differs from main, and says why. Run the job again. With no such file it passes, with a warning on the run's page. To run it by hand, use `python3 scripts/check_released_schemas.py origin/main`, on a branch that contains origin/main. On one that is behind, a file that main gained later looks removed. It needs [gh](https://cli.github.com/), signed in.

### What the migration tests check

Room's MigrationTestHelper, from androidx.room3:room3-testing, makes a database file of a version from its schema file, which the Room Gradle plugin puts in the androidTest assets ([Test migrations](https://developer.android.com/training/data-storage/room/migrating-db-versions#test)). MigrationTest then opens the file with `buildDewfallDatabase`, as the app does. The file is `dewfall.db` in the storage of the module's own test app, never the Dewfall app's. It checks these things:

- **Every version opens.** The schema files are numbered from 1 with no gap. A file of each version, with a row in `watch_state`, opens as the app's database, ends at the version in the code and keeps the row. At version 1 no migration runs. From version 2 on, this runs every migration that the app has.
- **The tables match the code.** The newest schema file's tables, columns, indexes, foreign keys and full-text options, the tokenizer's marks included, are the ones the code expects.
- **A database that differs is refused.** A missing index, an unknown column, a missing table and a full-text index without the tokenizer's marks each make Room refuse the file and name the table. A file with another schema's hash is refused too, with "Room cannot verify the data integrity". These show that the first two tests can fail.
- **The search index works.** Lines written with SQL before the app opens the file are found by a search, and a word with other vowel signs isn't. Room doesn't compare triggers, so only this test sees the ones in the schema file.

**Why the tests drop `room_master_table`.** Room keeps a hash of the schema in that table. When it is there and no migration runs, Room compares only the hash, never the tables. So the helper's `runMigrationsAndValidate(1)` right after `createDatabase(1)` compares the file's hash with itself and always passes. Without the table, Room compares every table with the code. This was read in Room 3.0.3's source, in `checkIdentity` of RoomConnectionManager.kt, on December 30, 2026.

**What they can't catch.** When the entities change and the version doesn't, the build rewrites the newest schema file, and from the next build on the tests read the new file and pass. The schema check above fails that pull request until the file is committed, and [the check of released files](#database-migration-tests) refuses the change once a public release exists.

**Where they run.** With the DAO tests, by the same command, `ANDROID_SERIAL=<serial> ./gradlew :core:database:connectedDebugAndroidTest`. [The emulator tests workflow](#the-emulator-tests-workflow) runs both on Android 10 and Android 17, on every push to main and on pull requests that change core/database/. Google doesn't recommend Robolectric for Room tests ([Test and debug your database](https://developer.android.com/training/data-storage/room/testing-db)), and tests on the computer's JVM would need a Kotlin Multiplatform JVM target, which ADR 0006 rules out.

### Changing the schema after the first public release

1. Change the entities, and raise `version` in DewfallDatabase by one.
2. Write the migration. For a change that Room can work out, such as a new column with a default value, add an `@AutoMigration` to `@Database`. Otherwise write a `Migration` and add it in `buildDewfallDatabase` with `addMigrations`. Never use a destructive migration ([Migrate your Room database](https://developer.android.com/training/data-storage/room/migrating-db-versions)).
3. When the migration writes to `subtitle_lines`, or makes it or its index `subtitle_lines_fts` again, rebuild the search index after that, with `INSERT INTO subtitle_lines_fts(subtitle_lines_fts) VALUES('rebuild')` ([the "rebuild" command](https://www.sqlite.org/fts3.html#rebuild)). Do it at the end of the `Migration`, or in `onPostMigrate` of the auto migration's AutoMigrationSpec. Room drops the triggers that keep the index in step before a migration and makes them again after it, so the index misses every change in between. An index that a `Migration` makes again starts empty, so without the rebuild a search finds none of the lines saved before.
4. Build with `./gradlew :core:database:assembleDebug`, and commit the new `<version>.json` in core/database/schemas/. The files of older versions must not change. Do this before you run the tests, in a command of its own: Gradle copies the schema files into the test app before Room writes the new one, so a first build of the tests misses it, and they fail (seen with Room 3.0.3 on December 30, 2026).
5. Add a test of the data to MigrationTest, as below. Make the old version with the helper, write rows with SQL, open the file as the app does, and check the rows through the DAOs. DAOs know only the newest schema, so they can't write the old rows. When step 3 applies, write subtitle lines into the old version too, and find them with `subtitleSearchDao().search` after the app opens the file, because Room's own check doesn't see an index that wasn't rebuilt. Search for a word that the migration wrote, if it changes the text: the old index still finds the old words. The search needs the video's rows in `video_subtitles` and `watch_state` too, as `theSearchIndexOfTheNewestSchemaFileWorks` writes them. Don't end the test with `runMigrationsAndValidate`: the helper doesn't drop the triggers, so a migration that forgets step 3 would pass there and fail on phones.
6. Two of MigrationTest's tests write rows with SQL: one into `watch_state` at every version, and one into the newest version's `watch_state` and subtitle tables. Change that SQL if it no longer fits.
7. Run the tests on Android 10 and on Android 17. Android 10's SQLite is 3.22, which can't rename a column ([3.25.0](https://www.sqlite.org/releaselog/3_25_0.html) added that) or drop one ([3.35.0](https://www.sqlite.org/releaselog/3_35_0.html)), so the migration makes the table again instead ([ALTER TABLE](https://www.sqlite.org/lang_altertable.html)).
8. Update [architecture.md](architecture.md#database-tables), and say in the pull request what happens to the data on phones.

An example, for a made-up version 2 that adds a `note` column to `kept_videos`. No such version exists:

```kotlin
val MIGRATION_1_2 =
    object : Migration(1, 2) {
        override suspend fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE kept_videos ADD COLUMN note TEXT")
        }
    }
```

```kotlin
@Test
fun version2KeepsTheKeptVideos() = runTest {
    createFile(version = 1) {
        it.execSQL("INSERT INTO kept_videos (video_id, kept_at) VALUES ('${videoId(1)}', 0)")
    }

    openAsTheApp { database ->
        assertEquals(listOf(videoId(1)), database.keptVideoDao().keptIds().first())
    }
}
```
