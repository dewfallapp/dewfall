plugins {
    id("dewfall.android.library")
    id("dewfall.android.compose")
    id("dewfall.android.screenshots")
    id("dewfall.android.hilt")
}

android {
    namespace = "io.github.dewfallapp.feature.subtitlesearch.ui"
}

dependencies {
    implementation(project(":feature:subtitle-search-logic"))
    // The screen reads the saved subtitles, the download statuses and the kept videos through the
    // repositories, on the phone only.
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:logging"))
    implementation(project(":core:model"))
    implementation(project(":core:ui"))
    implementation(project(":core:mvi"))

    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
}
