package io.github.dewfallapp.logging

/**
 * The app's default uncaught exception handler. It records the crash through [record], then always
 * calls [next], the handler that was there before it, so Android logs the crash, ends the app and
 * shows its dialog as without it. See the debug-info spec in openspec/.
 */
internal class CrashHandler(
    private val record: (Throwable) -> Unit,
    private val next: Thread.UncaughtExceptionHandler?,
) : Thread.UncaughtExceptionHandler {
    // The crash can be an OutOfMemoryError or a StackOverflowError, and recording it can then fail
    // the same way. Android still has to get the first one, and the second has nowhere to go.
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    override fun uncaughtException(thread: Thread, error: Throwable) {
        try {
            record(error)
        } catch (e: Throwable) {
            // Android's handler below reports the crash itself.
        }
        next?.uncaughtException(thread, error)
    }
}
