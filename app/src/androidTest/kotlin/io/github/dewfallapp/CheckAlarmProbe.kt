package io.github.dewfallapp

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.dewfallapp.core.download.DownloadCheckReceiver

/**
 * The request code of the check alarm that the download engine sets on Android 14 and later after a
 * run that asks to run again, or that Android stops: `:core:download`'s CHECK_REQUEST_CODE, in
 * BackupJobs.kt, which is internal there.
 */
private const val CHECK_REQUEST_CODE = 57

/**
 * The check alarm's PendingIntent, or null when none exists. The tests run in the app's process, so
 * it is the app's own. DownloadTest and StopArmsCheckTest read it, not `dumpsys alarm`, whose
 * output is no stable interface.
 */
fun checkIntent(context: Context): PendingIntent? =
    PendingIntent.getBroadcast(
        context,
        CHECK_REQUEST_CODE,
        Intent(context, DownloadCheckReceiver::class.java),
        PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
    )

/**
 * Cancels the check alarm and its PendingIntent, which neither AlarmManager's cancel nor a
 * delivered alarm ends, so a later check finds only its own.
 */
fun cancelCheck(context: Context) {
    checkIntent(context)?.let {
        context.getSystemService(AlarmManager::class.java).cancel(it)
        it.cancel()
    }
}
