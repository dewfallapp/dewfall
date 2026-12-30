package io.github.dewfallapp.logging

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.dewfallapp.BuildConfig
import io.github.dewfallapp.core.data.debuginfo.ErrorRecorder
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import javax.inject.Singleton

/**
 * Provides the app's one [Logger], which writes to logcat and to the [ErrorRecorder], which keeps
 * the last warnings and errors for "Copy debug info". See ADR 0007.
 */
@Module
@InstallIn(SingletonComponent::class)
object LoggingModule {
    @Provides
    @Singleton
    fun provideLogger(errors: ErrorRecorder): Logger =
        Logger(bothWriters(LogcatWriter(), errors), minLevel(debug = BuildConfig.DEBUG))
}

/** A writer that hands each line to [first] and then to [second]. */
internal fun bothWriters(first: LogWriter, second: LogWriter) = LogWriter { level, tag, text ->
    first.write(level, tag, text)
    second.write(level, tag, text)
}

/**
 * The lowest level a build keeps. Debug builds keep every level. Release builds keep only warnings
 * and errors, which a user can read with adb and share when reporting a problem. See ADR 0007.
 */
internal fun minLevel(debug: Boolean): LogLevel = if (debug) LogLevel.DEBUG else LogLevel.WARN
