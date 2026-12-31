plugins {
    `kotlin-dsl`
}

group = "io.github.dewfallapp.buildlogic"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(17)
    }
}

dependencies {
    // The root build.gradle.kts puts these plugins on the build classpath.
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.detekt.gradlePlugin)
    compileOnly(libs.ksp.gradlePlugin)
    compileOnly(libs.room3.gradlePlugin)

    // The same test libraries as in the app's plain Kotlin/JVM modules, whose Testing.kt this build
    // can't apply to itself. The root project's test task runs these tests.
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.kotlin.test.junit5)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test { useJUnitPlatform() }

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "dewfall.android.application"
            implementationClass =
                "io.github.dewfallapp.buildlogic.AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "dewfall.android.library"
            implementationClass = "io.github.dewfallapp.buildlogic.AndroidLibraryConventionPlugin"
        }
        register("androidCompose") {
            id = "dewfall.android.compose"
            implementationClass = "io.github.dewfallapp.buildlogic.AndroidComposeConventionPlugin"
        }
        register("androidScreenshots") {
            id = "dewfall.android.screenshots"
            implementationClass =
                "io.github.dewfallapp.buildlogic.AndroidScreenshotsConventionPlugin"
        }
        register("androidHilt") {
            id = "dewfall.android.hilt"
            implementationClass = "io.github.dewfallapp.buildlogic.AndroidHiltConventionPlugin"
        }
        register("androidRoom") {
            id = "dewfall.android.room"
            implementationClass = "io.github.dewfallapp.buildlogic.AndroidRoomConventionPlugin"
        }
        register("jvmLibrary") {
            id = "dewfall.jvm.library"
            implementationClass = "io.github.dewfallapp.buildlogic.JvmLibraryConventionPlugin"
        }
        register("lintRules") {
            id = "dewfall.lint.rules"
            implementationClass = "io.github.dewfallapp.buildlogic.LintRulesConventionPlugin"
        }
        register("detekt") {
            id = "dewfall.detekt"
            implementationClass = "io.github.dewfallapp.buildlogic.DetektConventionPlugin"
        }
    }
}
