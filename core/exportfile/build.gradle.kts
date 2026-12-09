plugins {
    id("dewfall.jvm.library")
    // The file's classes are @Serializable. See docs/adr/0014-the-export-file-format.md.
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    // UserData holds the models' types, such as VideoId, ChannelId and StorageLimit, so its users
    // see the model too.
    api(project(":core:model"))
    implementation(libs.kotlinx.serialization.json)
}
