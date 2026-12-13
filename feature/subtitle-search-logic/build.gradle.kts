plugins {
    id("dewfall.jvm.library")
}

dependencies {
    // The state, intents and reducer build on the MVI base types, so the modules that use them see
    // those types too.
    api(project(":core:mvi"))
    // The intents carry the search's results and the download statuses, and the helpers count
    // time ago with the models' rules.
    api(project(":core:model"))
}
