package io.github.dewfallapp.core.data.debuginfo

import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dewfallapp.core.model.DebugInfo
import io.github.dewfallapp.core.model.phoneModel
import javax.inject.Inject

/** Reads what "Copy debug info" shows. See the debug-info spec in openspec/. */
interface DebugInfoRepository {
    /** The app's and the phone's versions, and the errors and the crash that still count. */
    suspend fun read(): DebugInfo
}

/**
 * [DebugInfoRepository] from the installed package, Android's Build and [recorder]. It reads no
 * serial number, build fingerprint or name that the user gave the phone.
 */
internal class PhoneDebugInfoRepository
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val recorder: ErrorRecorder,
) : DebugInfoRepository {
    override suspend fun read(): DebugInfo {
        val recorded = recorder.read()
        val app = context.packageManager.getPackageInfo(context.packageName, 0)
        return DebugInfo(
            appVersion = app.versionName?.ifBlank { null },
            androidVersion = Build.VERSION.RELEASE,
            apiLevel = Build.VERSION.SDK_INT,
            phoneModel = phoneModel(Build.MANUFACTURER, Build.MODEL),
            crash = recorded.crash,
            errors = recorded.errors,
        )
    }
}
