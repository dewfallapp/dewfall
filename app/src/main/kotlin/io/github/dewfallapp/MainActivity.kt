package io.github.dewfallapp

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import dagger.hilt.android.AndroidEntryPoint
import io.github.dewfallapp.core.data.download.DownloadScheduler
import io.github.dewfallapp.core.playback.PlaybackConnection
import io.github.dewfallapp.navigation.Destination
import io.github.dewfallapp.navigation.destinationOf
import javax.inject.Inject

/**
 * The app's only activity. It shows the Compose UI and is Hilt's entry point for it. It tells the
 * player when the app can be seen and when it stops, so the player shows no picture in the
 * background and a video that hasn't played waits, whichever screen played it. See
 * docs/architecture.md#the-player. Each time the app shows, it starts the download queue again, in
 * case Android refused to schedule it while the app was hidden. See ADR 0010. An intent from the
 * wait for space's notification's actions, at the start or while the app runs, shows its
 * destination, as [destinationOf] reads it.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject internal lateinit var playback: PlaybackConnection
    @Inject internal lateinit var downloads: DownloadScheduler

    /** The destination an intent asked for, until the navigation shows it. */
    private val opening = mutableStateOf<Destination?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 15 and later draw apps edge to edge. This makes older versions do the same, with
        // transparent system bars whose icons follow the system's light or dark mode.
        enableEdgeToEdge()
        opening.value = destinationOf(intent.action, intent.flags, savedInstanceState != null)
        setContent { DewfallApp(opening = opening.value, onOpen = { opening.value = null }) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        destinationOf(intent.action, intent.flags, restored = false)?.let { opening.value = it }
    }

    override fun onStart() {
        super.onStart()
        playback.appStarted()
        downloads.start()
    }

    override fun onStop() {
        super.onStop()
        // A configuration change brings the activity back at once, so the connection does nothing.
        playback.appStopped(changingConfigurations = isChangingConfigurations)
    }
}
