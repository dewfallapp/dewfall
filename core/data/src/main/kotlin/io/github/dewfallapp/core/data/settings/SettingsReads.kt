package io.github.dewfallapp.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import io.github.dewfallapp.core.logging.ConstantText
import io.github.dewfallapp.core.logging.Logger
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen

/** How long a read of the settings waits before it tries again after a failure. */
internal val SETTINGS_READ_RETRY: Duration = 30.seconds

/**
 * The settings store's values through [read], and [whileUnreadable] while the store can't be read,
 * after which it reads again every [SETTINGS_READ_RETRY], so the Flow never ends at an IOException.
 * Each collector logs [failure] as a warning at the first failure of each run of failures, and
 * nothing while they go on. Any other exception ends the Flow. See ADR 0013.
 */
internal fun <T> DataStore<Preferences>.readsWithRetry(
    log: Logger,
    @ConstantText failure: String,
    whileUnreadable: T,
    read: (Preferences) -> T,
): Flow<T> = flow {
    var failing = false
    emitAll(
        data
            .map(read)
            .onEach { failing = false }
            .retryWhen { error, _ ->
                if (error !is IOException) return@retryWhen false
                if (!failing) {
                    failing = true
                    log.warn(failure, error = error)
                }
                emit(whileUnreadable)
                delay(SETTINGS_READ_RETRY)
                true
            },
    )
}
    .distinctUntilChanged()
