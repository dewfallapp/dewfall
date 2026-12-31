import com.diffplug.spotless.LineEnding

// Puts AGP, the Kotlin Gradle plugin, the Compose compiler plugin, Kotlin's serialization plugin,
// KSP, the Hilt plugin, the Room plugin, detekt and Animal Sniffer on the build classpath once, at
// the versions in gradle/libs.versions.toml.
// The convention plugins in build-logic apply them to modules. Declaring the Kotlin plugin here
// also raises the Kotlin version that AGP's built-in Kotlin support uses.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room3) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.animalsniffer) apply false
    alias(libs.plugins.spotless)
    id("dewfall.detekt")
}

// Formats every Kotlin file and Kotlin build script in the repository, build-logic included.
// The settings live here because build-logic and the root scripts belong to no module.
spotless {
    // Kotlin files use LF, as .gitattributes sets. By default Spotless asks git for the line
    // endings while Gradle configures the build, which stops Gradle from reusing the
    // configuration cache (https://github.com/diffplug/spotless/issues/2416).
    lineEndings = LineEnding.UNIX
    val ktfmtVersion = libs.versions.ktfmt.get()
    val buildOutput = arrayOf("**/build/**", "**/.gradle/**", "**/.kotlin/**")
    kotlin {
        target("**/*.kt")
        targetExclude(*buildOutput)
        ktfmt(ktfmtVersion).kotlinlangStyle()
    }
    kotlinGradle {
        target("**/*.gradle.kts")
        targetExclude(*buildOutput)
        ktfmt(ktfmtVersion).kotlinlangStyle()
    }
}

// Modules get detekt from their convention plugins. build-logic is a separate build with no
// project here, so the root project checks its sources.
detekt {
    source.setFrom(
        "build-logic/convention/src/main/kotlin",
        "build-logic/convention/src/test/kotlin",
    )
}

// ./gradlew test runs a task of this name in every project of this build, which leaves out
// build-logic. This adds its tests, those of the license checks.
tasks.register("test") {
    group = LifecycleBasePlugin.VERIFICATION_GROUP
    description = "Runs build-logic's unit tests."
    dependsOn(gradle.includedBuild("build-logic").task(":convention:test"))
}
