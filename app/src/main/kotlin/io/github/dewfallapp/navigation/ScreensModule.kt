package io.github.dewfallapp.navigation

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.dewfallapp.MainActivity
import io.github.dewfallapp.core.download.AppScreens

/** The request code of the intent that opens Settings. SessionActivity's uses 0. */
private const val SETTINGS_REQUEST = 1

/** The request code of the intent that opens Downloads. */
private const val DOWNLOADS_REQUEST = 2

/**
 * Provides the [AppScreens] that the wait for space's notification opens. Each intent names
 * MainActivity with its own action and SessionActivity's new-task and single-top flags, so an open
 * app gets it in `onNewIntent`, and each PendingIntent has its own request code, because
 * PendingIntent equality ignores extras, so neither replaces the other or SessionActivity's. See
 * docs/architecture.md#the-wait-for-space.
 */
@Module
@InstallIn(SingletonComponent::class)
object ScreensModule {
    @Provides
    fun provideAppScreens(): AppScreens =
        object : AppScreens {
            override fun settings(context: Context) =
                screen(context, ACTION_OPEN_SETTINGS, SETTINGS_REQUEST)

            override fun downloads(context: Context) =
                screen(context, ACTION_OPEN_DOWNLOADS, DOWNLOADS_REQUEST)
        }

    private fun screen(context: Context, action: String, request: Int): PendingIntent {
        val intent =
            Intent(context, MainActivity::class.java)
                .setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context,
            request,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
