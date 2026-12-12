package com.glasscanvas.app.domain.template

import com.glasscanvas.app.domain.model.BackgroundType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInThemesTest {

    @Test
    fun `all 8 theme packs have unique ids and valid non-zero colors`() {
        assertEquals(8, BuiltInThemes.all.size)
        val ids = BuiltInThemes.all.map { it.id }
        assertEquals(ids.size, ids.distinct().size)

        BuiltInThemes.all.forEach { pack ->
            assertTrue(pack.name.isNotBlank())
            assertTrue(pack.tagline.isNotBlank())
            assertNotEquals(0L, pack.theme.accentArgb)
            assertNotEquals(0L, pack.theme.textPrimaryArgb)
            assertNotEquals(0L, pack.background.primaryColorArgb)
        }
    }

    @Test
    fun `oled obsidian uses pure oled black with edge glow and rim glow`() {
        val oled = BuiltInThemes.all.first { it.id == "oled_obsidian" }
        assertEquals(BackgroundType.OLED_PURE_BLACK, oled.background.type)
        assertEquals(0xFF000000L, oled.background.primaryColorArgb)
        assertTrue(oled.background.oledEdgeGlow)
        assertTrue(oled.theme.glowEnabled)
    }

    @Test
    fun `solar glass light configures light glass mode`() {
        val solar = BuiltInThemes.all.first { it.id == "solar_glass_light" }
        assertFalse(solar.theme.useDarkGlass)
        assertEquals(BackgroundType.PRISM_CAUSTICS, solar.background.type)
    }
}
