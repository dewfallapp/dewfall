package io.github.dewfallapp.core.data.youtube

import android.os.SystemClock
import kotlin.time.AbstractLongTimeSource
import kotlin.time.DurationUnit

/**
 * Android's elapsed realtime as a monotonic TimeSource. Unlike System.nanoTime, which the coroutine
 * timer and TimeSource.Monotonic read, it keeps counting while the phone is in deep sleep, and the
 * user can't set it, so the YouTube layer measures a shared video page's age on it. See
 * [SystemClock](https://developer.android.com/reference/android/os/SystemClock).
 */
internal object ElapsedRealtime : AbstractLongTimeSource(DurationUnit.NANOSECONDS) {
    override fun read(): Long = SystemClock.elapsedRealtimeNanos()
}
