pluginManagement {
    // Convention plugins shared by every module. See build-logic/.
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
        // NewPipeExtractor publishes its releases only on JitPack, which builds them from
        // TeamNewPipe's Git tags. Gradle looks for TeamNewPipe's group only there, and for nothing
        // else there. The group's case must match the POMs, which name nanojson, a dependency of
        // NewPipeExtractor, as com.github.TeamNewPipe. See docs/architecture.md#build-settings.
        exclusiveContent {
            forRepository { maven("https://jitpack.io") { name = "JitPack" } }
            filter { includeGroup("com.github.TeamNewPipe") }
        }
    }
}

rootProject.name = "dewfall"

// Every module's last name segment must be unique in the build. See
// docs/architecture.md#module-names.
include(":app")

include(":core:data")

include(":core:database")

include(":core:designsystem")

include(":core:download")

// The reader and writer of Dewfall's export file, for the export and import of the user's data.
// See docs/architecture.md#the-export-and-import.
include(":core:exportfile")

include(":core:logging")

include(":core:model")

include(":core:mvi")

include(":core:playback")

// The reader of Google Takeout files, for the subscriptions import. See
// docs/architecture.md#the-takeout-import.
include(":core:takeout")

include(":core:ui")

include(":core:youtube")

include(":feature:channel-page-logic")

include(":feature:channel-page-ui")

include(":feature:channels-logic")

include(":feature:channels-ui")

include(":feature:downloads-logic")

include(":feature:downloads-ui")

include(":feature:inbox-logic")

include(":feature:inbox-ui")

// The open-source licenses, which Settings opens. See
// docs/architecture.md#the-open-source-licenses.
include(":feature:licenses-logic")

include(":feature:licenses-ui")

// The first launch's onboarding, which stands in front of the app until it ends. See
// docs/architecture.md#onboarding.
include(":feature:onboarding-logic")

include(":feature:onboarding-ui")

include(":feature:player-logic")

include(":feature:player-ui")

// The Settings screen, the navigation bar's fourth destination. See the settings spec in openspec/.
include(":feature:settings-logic")

include(":feature:settings-ui")

// Search subtitles, which opens from the "Choosing a search" sheet.
include(":feature:subtitle-search-logic")

include(":feature:subtitle-search-ui")

include(":feature:takeout-import-logic")

include(":feature:takeout-import-ui")

include(":feature:youtube-debug-logic")

include(":feature:youtube-debug-ui")

include(":feature:youtube-search-logic")

include(":feature:youtube-search-ui")

// Dewfall's own lint checks, which lint runs on every module of the app. Nothing from it ships. See
// docs/architecture.md#dewfalls-lint-checks.
include(":lint-rules")
