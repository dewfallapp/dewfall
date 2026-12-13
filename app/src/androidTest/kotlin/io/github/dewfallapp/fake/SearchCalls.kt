package io.github.dewfallapp.fake

import java.util.concurrent.atomic.AtomicInteger

/**
 * Counts the calls to the fake YouTube layer's search, so a test can check that opening Search
 * YouTube with a start text sends nothing. Hilt makes one for each test. See
 * docs/testing.md#the-fakes.
 */
class SearchCalls {
    private val calls = AtomicInteger()

    /** Counts one search. */
    fun record() {
        calls.incrementAndGet()
    }

    /** How many searches reached the fake layer. */
    val count: Int
        get() = calls.get()
}
