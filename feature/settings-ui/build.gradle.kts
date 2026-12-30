plugins {
    id("dewfall.android.library")
    id("dewfall.android.compose")
    id("dewfall.android.screenshots")
    id("dewfall.android.hilt")
}

android {
    namespace = "io.github.dewfallapp.feature.settings.ui"
}

dependencies {
    implementation(project(":feature:settings-logic"))
    // The screen reads and saves the settings only through repositories, never through the
    // settings store itself. See ADR 0013.
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:model"))
    implementation(project(":core:mvi"))
    implementation(project(":core:ui"))

    // The "Your data" card's file pickers.
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // DebugInfoTextTest builds its log lines with the real Logger.
    testImplementation(project(":core:logging"))
}
