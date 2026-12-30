package io.github.dewfallapp.logging

import kotlin.test.Test
import kotlin.test.assertEquals

class CrashHandlerTest {
    private val calls = mutableListOf<String>()
    private val crash = IllegalStateException()
    private val next = Thread.UncaughtExceptionHandler { thread, error ->
        calls += "next ${thread === Thread.currentThread()} ${error === crash}"
    }

    @Test
    fun `it records the crash, then hands it on`() {
        val handler = CrashHandler({ calls += "record ${it === crash}" }, next)

        handler.uncaughtException(Thread.currentThread(), crash)

        assertEquals(listOf("record true", "next true true"), calls)
    }

    @Test
    fun `it hands the crash on when recording fails, with an Error too`() {
        for (failure in listOf(IllegalArgumentException(), OutOfMemoryError())) {
            calls.clear()

            CrashHandler({ throw failure }, next).uncaughtException(Thread.currentThread(), crash)

            assertEquals(listOf("next true true"), calls)
        }
    }
}
