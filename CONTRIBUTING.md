# Contributing to Dewfall

Thanks for your interest in Dewfall. This page explains how changes get into the project.

Dewfall is in early development. The app works, but it has no public release yet. The commands to build and test it are in [AGENTS.md](AGENTS.md#commands). [docs/roadmap.md](docs/roadmap.md) holds the plan, phase by phase. The [Dewfall roadmap](https://github.com/orgs/dewfallapp/projects/1) project board shows what is done and what is next.

Everyone who takes part follows the [Code of Conduct](CODE_OF_CONDUCT.md).

## Before you start

Read [docs/vision.md](docs/vision.md). It says what the app is and what it will never do. Dewfall has no recommendation feed, accounts, ads, analytics or tracking, and user data stays on the device. Changes that bend these rules will not be accepted unless the vision changes first.

## Branches and pull requests

- Never push to main. Work on a branch and open a pull request.
- Name the branch after the type of change, such as `feat/inbox-screen` or `docs/phase-0`.
- Keep each pull request small, with one concern.
- Fill in the sections of the [pull request template](.github/pull_request_template.md) in the pull request description.
- A pull request is merged only when every CI check passes.
- CodeRabbit, an AI code review service, can comment on a pull request. A member of the dewfallapp organization asks for a review by commenting `@coderabbitai review`. Its comments are advice, and it posts no check. Merging still follows the rules above and in AGENTS.md. Its settings are in [.coderabbit.yaml](.coderabbit.yaml).
- The pull request workflow runs the same checks as `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug` and `python3 scripts/scan_screenshot_tests.py`, the all-checks commands in [AGENTS.md](AGENTS.md#commands). Run them before you push. A second job builds the release APK with `./gradlew :app:assembleRelease`. GitHub's branch protection doesn't enforce it, but it has to pass before a merge like every other check. The workflow also fails when the build changed or added Room schema files in core/database/schemas/, so commit the ones the build writes. From the first public release on, it also fails when a schema file that a release or main has changes or disappears, as [docs/testing.md](docs/testing.md#database-migration-tests) says. A change to a screen changes its screenshot tests' images, which you record again and review, as [docs/testing.md](docs/testing.md#screenshot-tests) says.
- Run `./gradlew spotlessApply` before you commit, so the Kotlin code and build scripts pass the formatting check.

## Commit messages

Use [Conventional Commits](https://www.conventionalcommits.org/). Start each message with one of these types: `feat`, `fix`, `docs`, `test`, `refactor`, `build`, `ci` or `chore`. For example:

```
feat: add storage limit setting
fix: crash on empty inbox
```

The release workflow builds the changelog from these messages, so the type matters.

## Spec first, with OpenSpec

Every new feature or change in behavior starts as an OpenSpec change, before any code is written.

1. Run `/opsx:propose` in your AI coding tool to create the change. It goes in `openspec/changes/`.
2. Open a pull request with the proposal and wait for approval.
3. Build the feature in the same pull request.
4. Before the pull request is merged, run `/opsx:archive` to archive the change in that pull request, so its requirements move into the living specs in `openspec/specs/`.

Write every requirement with WHEN and THEN scenarios, so each one maps onto a test.

Docs, small fixes, and refactors that do not change behavior do not need an OpenSpec change. Neither do developer tools that only debug builds or CI contain, such as the YouTube layer's debug screen, the saved YouTube responses and the daily YouTube check, because release behavior doesn't change.

## Decisions go in ADRs

A decision that would be hard to reverse gets an architecture decision record (ADR) in [docs/adr/](docs/adr/). Copy [docs/adr/0000-template.md](docs/adr/0000-template.md) and give the new file the next number.

When the structure of the app changes, update [docs/architecture.md](docs/architecture.md) in the same pull request.

## Tests with every change

- New logic ships with tests in the same pull request.
- Unit tests never touch the network.
- Screens get screenshot tests in light, dark and large font.
- Never delete, skip or weaken a test to make it pass. If a test looks wrong, say why in the pull request.

See [docs/testing.md](docs/testing.md) for the test layers and CI workflows.

## Dependencies

Ask in an issue before adding a dependency. Anything that ships in the app must be compatible with GPLv3. Apache 2.0, MIT, BSD and LGPL are fine. So is MPL 2.0, unless the code carries the "Incompatible With Secondary Licenses" notice from MPL 2.0's Exhibit B. Bundled fonts may use the SIL Open Font License 1.1 and must ship with their copyright notice and license text. Build tools that never ship, such as Gradle plugins and the tools they download, may use any open source license or be in the public domain. No dependency may send data anywhere the user did not choose.

Wait 14 days after a release before adopting it, unless the release fixes a security issue. For work done in Claude Code, the coordinating session may approve adopting a release early under AGENTS.md's delegation note, except NewPipeExtractor's own artifact. A NewPipeExtractor release that fixes a YouTube breakage may land sooner, under the conditions in AGENTS.md, as [docs/breakage.md](docs/breakage.md#how-a-newpipeextractor-update-lands) describes. Renovate opens a pull request for each dependency update once the wait is over, so don't open pull requests that only change a version. If a Renovate pull request needs a fix before its checks pass, push the fix to its branch. Renovate then stops updating that branch, and you can't bring its commit up to date with main yourself. Renovate's pull requests don't use the pull request template or the branch names above. [docs/testing.md](docs/testing.md#dependency-updates) explains how the updates work.

## Things never to commit

Secrets, keystores, signing passwords and `local.properties`.

## Writing docs

Write docs in plain English with short sentences, in Markdown, with Mermaid for diagrams. No emoji in docs, code comments or commit messages.

## Reporting bugs and asking for features

[Open an issue](https://github.com/dewfallapp/dewfall/issues/new/choose) and pick the bug report or the feature request. The bug report says where to find each value it asks for on your phone. If neither fits, such as a question about a dependency, open a blank issue.

Issues are public. Leave out your Google Takeout file, your Dewfall export file, and channel names, video names and search words that you don't want to share.

For a security problem, follow the next section instead.

## Reporting security problems

Do not open a public issue. Follow [SECURITY.md](SECURITY.md).
