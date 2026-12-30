package com.glasscanvas.app.ui.sheets

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.domain.template.BuiltInTemplates
import com.glasscanvas.app.domain.template.BuiltInThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetColorsTest {

    private val builtInThemes: Map<String, ThemeConfig> =
        BuiltInTemplates.all().associate { "preset ${it.name}" to it.theme } +
            BuiltInThemes.all.associate { "theme ${it.name}" to it.theme }

    private fun assertReadable(label: String, text: Color, background: Color) {
        val contrast = SheetColors.contrast(text, background)
        assertTrue("$label contrast was $contrast", contrast >= SheetColors.MIN_TEXT_CONTRAST)
    }

    @Test
    fun `text accents and buttons are readable on every light built-in theme`() {
        val light = builtInThemes.filterValues { !it.useDarkGlass }
        assertTrue(light.size >= 2)
        val panel = SheetColors.LIGHT_SURFACE.compositeOver(Color.Black)
        val statusColors = listOf(0xFFFCA5A5, 0xFF4ADE80, 0xFFFBBF24, 0xFFF87171, 0xFFFF8A80, 0xFF6EE7B7, 0xFFFDE68A, 0xFFBAE6FD)

        light.forEach { (name, theme) ->
            val colors = SheetColors.of(theme)
            val card = colors.ink(0x22 / 255f).compositeOver(panel)
            listOf(1f, 0xCC / 255f, 0xB3 / 255f, 0x99 / 255f, 0x88 / 255f).forEach { alpha ->
                assertReadable("$name ink $alpha", colors.ink(alpha), card)
            }
            assertReadable("$name accent", colors.accent, card)
            assertReadable("$name selected chip", colors.accent, colors.accent.copy(alpha = 0.28f).compositeOver(panel))
            assertReadable("$name button", colors.onAccent, colors.accent)
            statusColors.forEach { assertReadable("$name status", colors.tone(Color(it)), card) }
        }
    }

    @Test
    fun `text is readable on every dark built-in theme`() {
        builtInThemes.filterValues { it.useDarkGlass }.forEach { (name, theme) ->
            val colors = SheetColors.of(theme)
            val panel = Color(0xFF242933)
            assertReadable("$name ink", colors.ink(), panel)
            assertReadable("$name secondary", colors.ink(0x99 / 255f), panel)
        }
    }

    @Test
    fun `dark sheets keep their original colors`() {
        val theme = ThemeConfig(accentArgb = 0xFF38BDF8L, useDarkGlass = true)
        val colors = SheetColors.of(theme)
        assertEquals(Color(0xFF38BDF8), colors.accent)
        assertEquals(Color.White, colors.ink())
        assertEquals(Color(0x33FFFFFF), colors.ink(0x33 / 255f))
        assertEquals(Color(0xFF0A0F1A), colors.onAccent)
        assertEquals(Color(0xFFF87171), colors.tone(Color(0xFFF87171)))
    }

    @Test
    fun `material controls use the accent and stay readable on every built-in theme`() {
        val schemes = builtInThemes.mapValues { (_, theme) -> SheetColors.of(theme) } + ("editor" to SheetColors.Dark)
        schemes.forEach { (name, colors) ->
            val scheme = colors.toMaterialColorScheme()
            assertEquals(name, colors.accent, scheme.primary)
            assertReadable("$name button", scheme.onPrimary, scheme.primary)
            assertReadable("$name tonal button", scheme.onSecondaryContainer, scheme.secondaryContainer)
        }
    }
}
