package com.glasscanvas.app.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SwatchNamesTest {

    @Test
    fun `every offered colour has its own spoken name`() {
        listOf(DEFAULT_PICKER_SWATCHES, CARD_ACCENTS, TEXT_SWATCHES).forEach { swatches ->
            val names = swatches.map(SwatchNames::of)
            assertEquals(swatches.size, names.toSet().size)
            names.forEach { assertFalse(it, it.contains('#')) }
        }
        assertEquals(CURATED_BG_PALETTES.size, CURATED_BG_PALETTES.map { it.name }.toSet().size)
    }

    @Test
    fun `a colour without a name falls back to its code`() {
        assertEquals("Color #123456", SwatchNames.of(0xFF123456L))
    }
}
