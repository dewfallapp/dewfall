package io.github.dewfallapp.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

class PhoneModelTest {
    @Test
    fun `the manufacturer goes in front of the model`() {
        assertEquals("Google Pixel 9", phoneModel("Google", "Pixel 9"))
    }

    @Test
    fun `a model that starts with the manufacturer, in any case, stands alone`() {
        assertEquals("Acme One", phoneModel("Acme", "Acme One"))
        assertEquals("ACME One", phoneModel("acme", "ACME One"))
    }
}
