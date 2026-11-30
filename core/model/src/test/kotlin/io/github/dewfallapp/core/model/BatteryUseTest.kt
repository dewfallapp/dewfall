package io.github.dewfallapp.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

class BatteryUseTest {
    @Test
    fun `the allowlist alone means unrestricted`() {
        assertEquals(
            BatteryUse.UNRESTRICTED,
            batteryUseOf(backgroundRestricted = false, ignoringOptimizations = true),
        )
    }

    @Test
    fun `neither means optimized`() {
        assertEquals(
            BatteryUse.OPTIMIZED,
            batteryUseOf(backgroundRestricted = false, ignoringOptimizations = false),
        )
    }

    @Test
    fun `a restriction alone means restricted`() {
        assertEquals(
            BatteryUse.RESTRICTED,
            batteryUseOf(backgroundRestricted = true, ignoringOptimizations = false),
        )
    }

    @Test
    fun `a restriction wins over the allowlist`() {
        assertEquals(
            BatteryUse.RESTRICTED,
            batteryUseOf(backgroundRestricted = true, ignoringOptimizations = true),
        )
    }
}
