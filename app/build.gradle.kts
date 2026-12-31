plugins {
    id("dewfall.android.application")
    id("dewfall.android.compose")
    id("dewfall.android.hilt")
    // The navigation keys are @Serializable, so the back stack survives process death.
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "io.github.dewfallapp"

    defaultConfig {
        // Android treats a different application ID as a different app, so this never changes.
        applicationId = "io.github.dewfallapp"

        // The emulator tests run in HiltTestApplication, so Hilt can replace the YouTube layer with
        // fakes. See docs/testing.md#emulator-tests.
        testInstrumentationRunner = "io.github.dewfallapp.HiltTestRunner"
        // AndroidX Test's runner has a usage tracker that is off unless a test turns it on. This
        // keeps it off.
        testInstrumentationRunnerArguments["disableAnalytics"] = "true"
    }

    testOptions {
        // AGP runs the emulator tests with the device's window animations off, without changing
        // the device's settings.
        animationsDisabled = true
    }

    buildFeatures {
        // LoggingModule reads BuildConfig.DEBUG to pick the lowest log level that a build keeps.
        // AGP 8.0 and later generate BuildConfig only when a module asks. See ADR 0007.
        buildConfig = true
    }

    buildTypes {
        release {
            // R8 shrinks and optimizes the code and the resources, with Android's default rules,
            // the rules that libraries ship, and Dewfall's own in src/main/keepRules/. See
            // docs/architecture.md#the-release-build.
            optimization { enable = true }
        }
    }

    compileOptions {
        // NewPipeExtractor needs core library desugaring below API 33. See ADR 0006.
        isCoreLibraryDesugaringEnabled = true
    }
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    // The download engine: DewfallApplication gives WorkManager its worker factory and starts the
    // check after a stop by the user. See ADR 0010.
    implementation(project(":core:download"))
    implementation(project(":core:logging"))
    // MainActivity tells the player whether the app can be seen, and the notification opens it.
    implementation(project(":core:playback"))
    // The "Choosing a search" sheet, which :app shows for the three search buttons. See
    // docs/architecture.md#navigation.
    implementation(project(":core:ui"))
    implementation(project(":feature:channel-page-ui"))
    implementation(project(":feature:channels-ui"))
    implementation(project(":feature:downloads-ui"))
    implementation(project(":feature:inbox-ui"))
    implementation(project(":feature:licenses-ui"))
    // Onboarding stands in front of the navigation until it ends. See
    // docs/architecture.md#onboarding.
    implementation(project(":feature:onboarding-ui"))
    implementation(project(":feature:player-ui"))
    implementation(project(":feature:settings-ui"))
    implementation(project(":feature:subtitle-search-ui"))
    implementation(project(":feature:takeout-import-ui"))
    implementation(project(":feature:youtube-search-ui"))

    implementation(libs.androidx.activity.compose)
    // The navigation between screens. See docs/architecture.md#navigation.
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.androidx.compose.material3)
    // DewfallApplication provides WorkManager's Configuration, so WorkManager starts on demand.
    implementation(libs.androidx.work.runtime)
    // The manifest names App Startup's InitializationProvider to remove emoji2's initializer.
    // Compose already brings App Startup in. Declaring it lets lint find the class.
    implementation(libs.androidx.startup.runtime)
    // The app-wide image loader: Coil with an OkHttp client of its own that loads images only from
    // YouTube's image hosts. See ADR 0011 and docs/architecture.md#network-access.
    implementation(libs.coil)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okhttp)

    coreLibraryDesugaring(libs.desugar.jdk.libs.nio)

    // Saves navigation keys as JSON in tests, because the Bundle that SavedState writes needs
    // Android.
    testImplementation(libs.kotlinx.serialization.json)

    // The emulator tests. See docs/testing.md#emulator-tests. Their fakes implement the YouTube
    // layer's interfaces, so androidTest sees :core:youtube, which the app's own code never does.
    androidTestImplementation(project(":core:youtube"))
    // TestDatabaseModule replaces DatabaseModule with an in-memory database, so each emulator test
    // starts with no saved positions, and names the database's types, which :core:data keeps to
    // itself.
    androidTestImplementation(project(":core:database"))
    // TestSettingsModule replaces SettingsModule with a store in a file of each test's own, and
    // names DataStore's types, which :core:data keeps to itself.
    androidTestImplementation(libs.androidx.datastore.preferences)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    // Newer than the Espresso that Compose's test rules bring, which fails on Android 17.
    androidTestImplementation(libs.androidx.test.espresso.core)
    // Answers the system file picker with a made-up file in TakeoutImportTest.
    androidTestImplementation(libs.androidx.test.espresso.intents)
    androidTestImplementation(libs.hilt.android.testing)
    // TestListenableWorkerBuilder, with which WorkerFactoryTest builds the workers through the
    // app's own factory.
    androidTestImplementation(libs.androidx.work.testing)
    androidTestImplementation(libs.kotlin.test.junit)
    // The test rule's dispatcher. See SearchThenPlayTest.
    androidTestImplementation(libs.kotlinx.coroutines.test)
    kspAndroidTest(libs.hilt.compiler)

    // The YouTube layer's debug screen. Only debug builds contain it. See
    // docs/architecture.md#the-youtube-layers-debug-screen.
    debugImplementation(project(":feature:youtube-debug-ui"))
}

// LaunchThemeTest checks the static launch colors against docs/design/'s tokens.json, AppIconTest
// the launcher icon's colors, and both inspect :app's manifest and resource XMLs. Declaring them as
// test inputs makes Gradle run the tests again when they change, instead of reusing a cached
// result.
val designTokens =
    rootProject.layout.projectDirectory.file("docs/design/claude-design/design-system/tokens.json")
val appResources = layout.projectDirectory.dir("src/main/res")
val appManifest = layout.projectDirectory.file("src/main/AndroidManifest.xml")

tasks.withType<Test>().configureEach {
    inputs
        .file(designTokens)
        .withPropertyName("designTokens")
        .withPathSensitivity(PathSensitivity.NONE)
    inputs
        .dir(appResources)
        .withPropertyName("appResources")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs
        .file(appManifest)
        .withPropertyName("appManifest")
        .withPathSensitivity(PathSensitivity.NONE)
    // Tests run in the module's folder. Relative paths keep the cache key the same on every
    // machine.
    systemProperty("dewfall.designTokens", designTokens.asFile.relativeTo(projectDir).path)
    systemProperty("dewfall.appResources", appResources.asFile.relativeTo(projectDir).path)
    systemProperty("dewfall.appManifest", appManifest.asFile.relativeTo(projectDir).path)
}
