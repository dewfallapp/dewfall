plugins {
    id("dewfall.android.library")
    id("dewfall.android.hilt")
    // The entries of licenses.json are @Serializable.
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "io.github.dewfallapp.core.data"
}

dependencies {
    // Repositories return Dewfall's own models, so their users see them too.
    api(project(":core:model"))
    implementation(project(":core:database"))
    implementation(project(":core:logging"))
    // The Takeout import reads the picked file with the plain Kotlin/JVM reader.
    implementation(project(":core:takeout"))
    // The export and import write and read the file with the plain Kotlin/JVM writer and reader.
    implementation(project(":core:exportfile"))
    implementation(project(":core:youtube"))
    implementation(libs.androidx.core.ktx)
    // The settings store, which remembers whether onboarding ended. See ADR 0013.
    implementation(libs.androidx.datastore.preferences)
    // Reads licenses.json, the list of what the app ships. It already ships for the export file.
    implementation(libs.kotlinx.serialization.json)
}

// ShippedLicensesTest reads the license list and the texts that ship, from both modules that hold
// some. Declaring them as test inputs makes Gradle run the test again when one changes.
val licenseFolders =
    listOf(
        layout.projectDirectory.dir("src/main/assets/licenses"),
        rootProject.layout.projectDirectory.dir("core/designsystem/src/main/assets/licenses"),
    )

tasks.withType<Test>().configureEach {
    inputs
        .files(licenseFolders)
        .withPropertyName("licenseFolders")
        .withPathSensitivity(PathSensitivity.NAME_ONLY)
    // Tests run in the module's folder. Relative paths keep the cache key the same on every
    // machine.
    systemProperty(
        "dewfall.licenseFolders",
        licenseFolders.joinToString(":") { it.asFile.relativeTo(projectDir).path },
    )
}
