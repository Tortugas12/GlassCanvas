package com.glasscanvas.app.ui.sheets

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.glasscanvas.app.domain.model.ThemeConfig

/**
 * Text, line and accent colors for content drawn on a glass sheet.
 *
 * Dark sheets keep the original white-on-glass values. Light sheets use dark ink instead, and
 * accents or status colors are darkened until they are readable on the light panel.
 */
class SheetColors private constructor(val isDark: Boolean, val accent: Color) {

    /** Content drawn on top of a solid [accent] fill, such as a primary button label. */
    val onAccent: Color = if (isDark) DARK_INK else Color.White

    /** Primary content color at [alpha]; low alphas are used for fills and hairlines. */
    fun ink(alpha: Float = 1f): Color = when {
        isDark -> Color.White.copy(alpha = alpha)
        alpha >= TEXT_ALPHA_THRESHOLD -> LIGHT_SHEET_INK.copy(alpha = alpha.coerceAtLeast(MIN_LIGHT_TEXT_ALPHA))
        else -> LIGHT_SHEET_INK.copy(alpha = alpha * LIGHT_FILL_ALPHA_SCALE)
    }

    /** A status color (red, green, amber...) that stays readable as text on this sheet. */
    fun tone(color: Color): Color = if (isDark) color else darkenForLightSheet(color)

    /** Gives Material buttons, switches, sliders and fields the accent instead of the default purple. */
    fun toMaterialColorScheme(): ColorScheme {
        val base = if (isDark) darkColorScheme() else lightColorScheme()
        val panel = if (isDark) DARK_INK else LIGHT_SURFACE.compositeOver(Color.Black)
        val tint = accent.copy(alpha = SELECTED_TINT_ALPHA).compositeOver(panel)
        val content = ink().compositeOver(panel)
        val onSolidAccent = listOf(DARK_INK, Color.White).maxBy { contrast(it, accent) }
        val track = ink(alpha = 0.16f).compositeOver(panel)
        val muted = ink(alpha = 0.75f).compositeOver(panel)
        return base.copy(
            primary = accent,
            onPrimary = onSolidAccent,
            primaryContainer = tint,
            onPrimaryContainer = content,
            secondary = accent,
            onSecondary = onSolidAccent,
            secondaryContainer = tint,
            onSecondaryContainer = content,
            tertiary = accent,
            onTertiary = onSolidAccent,
            tertiaryContainer = tint,
            onTertiaryContainer = content,
            surfaceTint = accent,
            surfaceVariant = track,
            surfaceContainerHighest = track,
            onSurfaceVariant = muted,
            outline = ink(alpha = 0.55f).compositeOver(panel),
            outlineVariant = track
        )
    }

    companion object {
        const val MIN_TEXT_CONTRAST = 4.5f
        val LIGHT_SURFACE = Color(0xF2F1F5F9)

        private val DARK_INK = Color(0xFF0A0F1A)
        private val LIGHT_SHEET_INK = Color(0xFF0F172A)
        private const val TEXT_ALPHA_THRESHOLD = 0.5f
        private const val MIN_LIGHT_TEXT_ALPHA = 0.74f
        private const val LIGHT_FILL_ALPHA_SCALE = 0.6f
        private const val SELECTED_TINT_ALPHA = 0.28f

        val Dark = SheetColors(isDark = true, accent = Color(0xFF7DD3FC))

        fun of(theme: ThemeConfig): SheetColors {
            val accent = Color(theme.accentArgb.toInt())
            return SheetColors(
                isDark = theme.useDarkGlass,
                accent = if (theme.useDarkGlass) accent else darkenForLightSheet(accent)
            )
        }

        fun contrast(foreground: Color, background: Color): Float {
            val a = foreground.compositeOver(background).luminance() + 0.05f
            val b = background.luminance() + 0.05f
            return if (a > b) a / b else b / a
        }

        /** Darkens until readable even on a selected chip tinted with the same color. */
        private fun darkenForLightSheet(color: Color): Color {
            val panel = LIGHT_SURFACE.compositeOver(Color.Black)
            var result = color.copy(alpha = 1f)
            repeat(40) {
                val chip = result.copy(alpha = SELECTED_TINT_ALPHA).compositeOver(panel)
                if (contrast(result, chip) >= MIN_TEXT_CONTRAST) return result
                result = Color(result.red * 0.93f, result.green * 0.93f, result.blue * 0.93f)
            }
            return result
        }
    }
}

/** Defaults to the dark palette, which the always-dark editor popups rely on. */
val LocalSheetColors = staticCompositionLocalOf { SheetColors.Dark }

@Composable
@ReadOnlyComposable
fun sheetInk(alpha: Float = 1f): Color = LocalSheetColors.current.ink(alpha)

@Composable
@ReadOnlyComposable
fun sheetTone(color: Color): Color = LocalSheetColors.current.tone(color)
