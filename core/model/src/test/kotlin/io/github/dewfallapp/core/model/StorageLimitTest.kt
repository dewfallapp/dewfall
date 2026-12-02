package io.github.dewfallapp.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StorageLimitTest {
    @Test
    fun `the choices come in the dialog's order`() {
        assertEquals(listOf(5, 10, 20, 50), StorageLimit.entries.map { it.gigabytes })
    }

    @Test
    fun `a gigabyte is a billion bytes`() {
        assertEquals(5_000_000_000L, StorageLimit.GB_5.bytes)
        assertEquals(50_000_000_000L, StorageLimit.GB_50.bytes)
    }

    @Test
    fun `the default is 10 GB`() {
        assertEquals(StorageLimit.GB_10, StorageLimit.DEFAULT)
    }

    @Test
    fun `each choice is found by its gigabytes`() {
        for (limit in StorageLimit.entries) {
            assertEquals(limit, StorageLimit.ofGigabytes(limit.gigabytes))
        }
    }

    @Test
    fun `any other number is no choice`() {
        assertNull(StorageLimit.ofGigabytes(0))
        assertNull(StorageLimit.ofGigabytes(15))
        assertNull(StorageLimit.ofGigabytes(-10))
    }
}
