package io.github.dewfallapp.fake

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.data.debuginfo.ErrorRecorder
import io.github.dewfallapp.core.data.debuginfo.ErrorRecorderModule
import java.io.File
import java.util.UUID
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/**
 * Replaces ErrorRecorderModule in every emulator test with a recorder whose files are in a folder
 * of each test's own, in the cache folder. Hilt makes new singletons for each test, so without it
 * several recorders in one process would write the same files. See docs/testing.md#emulator-tests.
 */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [ErrorRecorderModule::class])
object TestErrorRecorderModule {
    @Provides
    @Singleton
    fun provideErrorRecorder(
        @ApplicationContext context: Context,
        clock: Clock,
        @ApplicationScope scope: CoroutineScope,
    ): ErrorRecorder {
        val name = "errors-test-${UUID.randomUUID()}"
        return ErrorRecorder(
            folder = { File(context.cacheDir, name).apply { mkdirs() } },
            lastUpdate = { Instant.DISTANT_PAST },
            clock = clock,
            dispatcher = Dispatchers.IO,
            scope = scope,
        )
    }
}
