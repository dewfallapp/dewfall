plugins {
    id("dewfall.android.library")
    id("dewfall.android.compose")
    id("dewfall.android.screenshots")
}

android {
    namespace = "io.github.dewfallapp.core.ui"
}

dependencies {
    // The shared composables take the domain models' types, such as VideoKind and PublishedTime,
    // so the modules that call them see those types too.
    api(project(":core:model"))
    implementation(project(":core:designsystem"))
    // HandleEffects takes the screens' pending effects, and runs them while the screen is started.
    api(project(":core:mvi"))
    implementation(libs.androidx.lifecycle.runtime.compose)
    // AsyncImage draws thumbnails and avatars. Only :app adds a network fetcher, so previews and
    // screenshot tests here can never reach the network. See ADR 0011.
    implementation(libs.coil.compose)
}
