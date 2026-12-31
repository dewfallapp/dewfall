# Proposal

## Why

Dewfall ships other people's work: a font, icons and libraries. The release dependencies name 229 library artifacts, some of them empty. Their licenses ask that the license text, the copyright lines and, for some, a link to the source reach everyone who gets the app. Today only the font's license is in the APK, and no screen shows it. [#139](https://github.com/dewfallapp/dewfall/issues/139) asks for a section in Settings that shows them offline.

## What the release build is made from

Read on December 31, 2026 from the release dependencies of `:app`, each artifact's POM, the files inside the artifacts, and the headers of their source files:

| License | What |
|---|---|
| Apache 2.0 | AndroidX, Compose, Media3, Kotlin and its libraries, OkHttp, Okio, Coil, Dagger and Hilt, Guava, Accompanist, JSpecify, the inject and annotation libraries, nanojson, Material Symbols |
| GPL 3.0 or later | NewPipeExtractor |
| GPL 2.0 with the Classpath Exception | desugar_jdk_libs_nio, Java's newer APIs for older Android versions. [Pull request #119](https://github.com/dewfallapp/dewfall/pull/119) records this license as approved |
| MPL 2.0 | Rhino, and the Public Suffix List, a data file inside OkHttp |
| BSD 3-Clause | Protocol Buffers, on its own and inside AndroidX DataStore. ThreeTen, which Kotlin's `kotlin.time` and the desugared `java.time` come from. desugar_jdk_libs_configuration_nio |
| MIT | jsoup |
| SIL OFL 1.1 | Manrope |
| CC BY 2.5 | Four annotations by Brian Goetz inside jsr305, which R8 removes |
| Notices of their own | Inside Rhino: the V8 project authors, Raffaello Giulietti and Lucent Technologies |

A tool that reads only POMs would miss much of this: nanojson's POM names no license, the desugaring libraries aren't among the runtime dependencies, and no POM mentions the Public Suffix List, ThreeTen or the notices inside Rhino. Rhino's own NOTICE leaves out Lucent's, which is only in the header of DToA.java, and the shipped jar holds that class. design.md records the whole search.

## What Changes

- **The card (question 1).** Settings gets a last section, "About", with "Open-source licenses" and "The fonts, icons and code that Dewfall uses."
- **The list.** It opens a screen with one row per project: its name and its license. Dewfall itself comes first, with GPL 3.0 and a link to its source. The others follow by name.
- **The text.** Tapping a row opens the project's copyright lines, notices and full license text, all from the APK, and its links. Rhino's shows its whole NOTICE, Lucent's notice, and the link to the source of the shipped version.
- **Only what the APK holds.** R8, which #407 turns on, removes code that nothing uses. A project is on the list when the release APK still holds a class, a file or inlined code of it. A project that is only partly kept shows its full license and all its notices. One that is completely gone isn't on the screen.
- **Links.** A link opens in the browser, and only when the user taps it. Nothing else on these screens needs the internet.
- **It can't go out of date (question 2).** The list is a file in the repository. A new build check compares it with what the release build ships, and fails when something shipped isn't covered, when an entry covers nothing any more, when an artifact's own license differs from its entry's, or when Rhino's version changed. A second check reads the finished release APK, and fails when a project that the list calls removed is back, or when a listed one is gone. Both run in the pull request workflow, also on Renovate's updates.

### Why not a plugin

Two were weighed, both under Apache 2.0. [Licensee](https://github.com/cashapp/licensee) 1.14.1 reads POMs and fails on a license that isn't allowed. [AboutLibraries](https://github.com/mikepenz/AboutLibraries) 15.3.0 also writes a list for the app. Either would still need a hand-kept list for these gaps, for every copyright line and for the notices, and a check that this list is complete. That check is most of what Dewfall needs, so the plugin would add a dependency and save little.

## Questions for approval

1. **What users see.** "A last Settings section, 'About', with 'Open-source licenses' and 'The fonts, icons and code that Dewfall uses.' It opens a list of projects with their licenses, Dewfall first, and only projects that the release APK still holds something of. A project opens its copyright lines, notices, full license text and links. No library versions." Options: "Accept (Recommended)" / "Put the row in 'Help', without a new section" / "Other words".
2. **How the list stays right.** "A hand-kept list in the repository, and two build checks that fail when it doesn't match the release build and the release APK. A dependency update that brings a new group, another license or another Rhino version, or a change that makes R8 keep or remove a whole project, fails until someone edits the list, Renovate's included." Options: "Accept (Recommended)" / "Use a plugin, and keep a second list for what it misses".
3. **The change as a whole.** Options: "Approve (Recommended)" / "Change something first".

### jsr305, which the maintainer answered

jsr305 3.0.2, which Hilt and NewPipeExtractor bring, says Apache 2.0 in its POM. Four annotations in it, GuardedBy, Immutable, NotThreadSafe and ThreadSafe, say in their own headers: "Copyright (c) 2005 Brian Goetz. Released under the Creative Commons Attribution License (http://creativecommons.org/licenses/by/2.5)". AGENTS.md's license rule doesn't list CC BY 2.5, so only the maintainer could decide. The answer is under "The maintainer's answers": jsr305 stays a dependency as long as the released app doesn't contain those four files.

It covers only that. It doesn't accept CC BY 2.5 in general, and AGENTS.md's list stays as it is. So:

- R8 removes all of jsr305 from the release build of pull request #407 at 66489459: no class of it is in the APK, and R8's mapping file doesn't name one. The screen doesn't list it. Task 4.3 confirms this on the final build.
- The check of the release APK always fails on a trace of one of the four, whatever the list says, and its message says to stop and ask the maintainer again.
- Debug builds still hold the four. So every APK that the project publishes has to be the shrunken build, any nightly included. The release workflow of #78 needs that rule.

## Capabilities

### New Capabilities

- `open-source-licenses`: what the two screens show, and that the list matches the release build.

### Modified Capabilities

- `settings`: adds the "About" card.

## Impact

- New modules `:feature:licenses-logic` and `:feature:licenses-ui`, so no feature exposes a second public composable.
- `:core:model`: the licenses' types. `:core:data`: the list, the texts and the repository that reads them.
- `build-logic/` and the workflow's Release build job, which #407 adds: the two checks. `:app`: the navigation, and the two modules as dependencies in app/build.gradle.kts.
- The APK grows by about 100 KB of text before compression.
- AGENTS.md's module list, docs/architecture.md and docs/testing.md. openspec/config.yaml describes feature modules in general, so it stays.
- Nothing new ships from outside, and there is no new permission or network request. build-logic gets its first tests, with kotlin.test and JUnit, which other modules' tests already use.
- Not in this change: versions of libraries on the screen, a search, and licenses of build tools, which never ship.

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 31, 2026, in a cross-session message, about this change at 871740cf. The questions and their options are under "Questions for approval" above.

1. What users see. Answer: ""Accept (Recommended)"."
2. How the list stays right. Answer: ""Accept (Recommended)". The failure message must name the exact entry to add or change, because it will also stop Renovate's pull requests, and someone has to act on it there. Say in docs/testing.md what to do on such a pull request."
3. The change as a whole. Answer: ""Approve (Recommended)", add-open-source-licenses as a whole at 871740cf, as one pull request, built after #82 and #407 are merged."

The next answer is the maintainer's own, given in the coordinating session's chat on December 31, 2026:

4. jsr305. Question: "Is it OK to keep the jsr305 library, as long as the released app doesn't contain those four files?" The question's choices were "Yes, keep it" and "Remove it". Answer: "Yes, keep it". "Those four files" are GuardedBy, Immutable, NotThreadSafe and ThreadSafe, under CC BY 2.5, as the coordinating session had explained in the chat before asking.
