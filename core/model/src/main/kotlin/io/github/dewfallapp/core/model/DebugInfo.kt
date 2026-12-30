package io.github.dewfallapp.core.model

import kotlin.time.Duration

/**
 * What "Copy debug info" on the Settings screen shows and copies: Dewfall's version, null when the
 * build sets none, Android's version and API level, the phone's model, the last [crash], null when
 * none is kept, and the last [errors], the newest first. It holds no user data. See the debug-info
 * spec in openspec/.
 */
data class DebugInfo(
    val appVersion: String?,
    val androidVersion: String,
    val apiLevel: Int,
    val phoneModel: String,
    val crash: RecordedError?,
    val errors: List<RecordedError>,
)

/**
 * A warning, an error or a crash that the phone kept: how long ago it was, [age], worked out once
 * when it was read, the log's [tag], such as Dewfall.YouTube, and the log line's [text].
 */
data class RecordedError(val age: Duration, val tag: String, val text: String)

/**
 * The phone's model with its [manufacturer] in front, such as "Google Pixel 9", or [model] alone
 * when it already starts with the manufacturer.
 */
fun phoneModel(manufacturer: String, model: String): String =
    if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"
