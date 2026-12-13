package com.glasscanvas.app.domain.template

import com.glasscanvas.app.domain.model.BackgroundConfig
import com.glasscanvas.app.domain.model.BackgroundType
import com.glasscanvas.app.domain.model.CardStyle
import com.glasscanvas.app.domain.model.FontFamilyChoice
import com.glasscanvas.app.domain.model.ThemeConfig

data class ThemePackPreset(
    val id: String,
    val name: String,
    val tagline: String,
    val theme: ThemeConfig,
    val background: BackgroundConfig
)

object BuiltInThemes {

    val all: List<ThemePackPreset> = listOf(
        ThemePackPreset(
            id = "oled_obsidian",
            name = "OLED Obsidian",
            tagline = "Pure #000000 • Cyan Glow",
            theme = ThemeConfig(
                cardStyle = CardStyle.ONE_UI_GLASS,
                cardTintArgb = 0x140F172AL,
                cardAlpha = 0.08f,
                blurRadiusDp = 16f,
                cornerRadiusDp = 24f,
                borderAlpha = 0.34f,
                accentArgb = 0xFF38BDF8L,
                textPrimaryArgb = 0xFFFFFFFFL,
                textSecondaryArgb = 0xCCCBD5E1L,
                useDarkGlass = true,
                glowEnabled = true
            ),
            background = BackgroundConfig(
                type = BackgroundType.OLED_PURE_BLACK,
                primaryColorArgb = 0xFF000000L,
                secondaryColorArgb = 0xFF0B1120L,
                tertiaryColorArgb = 0xFF38BDF8L,
                dimAlpha = 0f,
                oledEdgeGlow = true
            )
        ),
        ThemePackPreset(
            id = "liquid_frost",
            name = "Liquid Frost",
            tagline = "Deep Blur • Glacial Blue",
            theme = ThemeConfig(
                cardStyle = CardStyle.FROSTED_GLASS,
                cardTintArgb = 0x331E293BL,
                cardAlpha = 0.24f,
                blurRadiusDp = 32f,
                cornerRadiusDp = 28f,
                borderAlpha = 0.32f,
                accentArgb = 0xFF7DD3FCL,
                textPrimaryArgb = 0xFFF8FAFCL,
                textSecondaryArgb = 0xB3E2E8F0L,
                useDarkGlass = true,
                glowEnabled = false
            ),
            background = BackgroundConfig(
                type = BackgroundType.LIQUID_GLASS,
                primaryColorArgb = 0xFF071426L,
                secondaryColorArgb = 0xFF1E3A8AL,
                tertiaryColorArgb = 0xFF38BDF8L,
                animationSpeed = 0.9f,
                dimAlpha = 0.10f
            )
        ),
        ThemePackPreset(
            id = "cyberpunk_neon",
            name = "Cyberpunk Neon",
            tagline = "Topo Grid • Magenta Glow",
            theme = ThemeConfig(
                cardStyle = CardStyle.ONE_UI_GLASS,
                cardTintArgb = 0x26120B24L,
                cardAlpha = 0.18f,
                blurRadiusDp = 18f,
                cornerRadiusDp = 12f,
                borderAlpha = 0.42f,
                accentArgb = 0xFFF43F5EL,
                textPrimaryArgb = 0xFFF8FAFCL,
                textSecondaryArgb = 0xCC67E8F9L,
                useDarkGlass = true,
                fontFamily = FontFamilyChoice.MONO,
                glowEnabled = true
            ),
            background = BackgroundConfig(
                type = BackgroundType.CYBER_TOPO,
                primaryColorArgb = 0xFF090612L,
                secondaryColorArgb = 0xFF22D3EEL,
                tertiaryColorArgb = 0xFFF43F5EL,
                animationSpeed = 1.15f,
                dimAlpha = 0.08f
            )
        ),
        ThemePackPreset(
            id = "sunset_synth",
            name = "Sunset Synth",
            tagline = "Silk Waves • Warm Gold",
            theme = ThemeConfig(
                cardStyle = CardStyle.FROSTED_GLASS,
                cardTintArgb = 0x33241022L,
                cardAlpha = 0.26f,
                blurRadiusDp = 26f,
                cornerRadiusDp = 26f,
                borderAlpha = 0.30f,
                accentArgb = 0xFFFBBF24L,
                textPrimaryArgb = 0xFFFFF7EDL,
                textSecondaryArgb = 0xCCFDBA74L,
                useDarkGlass = true,
                glowEnabled = false
            ),
            background = BackgroundConfig(
                type = BackgroundType.SILK_RIBBONS,
                primaryColorArgb = 0xFF1C0A1EL,
                secondaryColorArgb = 0xFFBE185DL,
                tertiaryColorArgb = 0xFFF59E0BL,
                animationSpeed = 0.85f,
                dimAlpha = 0.12f
            )
        ),
        ThemePackPreset(
            id = "nordic_minimal",
            name = "Nordic Minimal",
            tagline = "Soft Mesh • Serif Sage",
            theme = ThemeConfig(
                cardStyle = CardStyle.FROSTED_GLASS,
                cardTintArgb = 0x2E182226L,
                cardAlpha = 0.22f,
                blurRadiusDp = 24f,
                cornerRadiusDp = 24f,
                borderAlpha = 0.24f,
                accentArgb = 0xFF6EE7B7L,
                textPrimaryArgb = 0xFFF8FAFCL,
                textSecondaryArgb = 0xB3CBD5E1L,
                useDarkGlass = true,
                fontFamily = FontFamilyChoice.SERIF,
                glowEnabled = false
            ),
            background = BackgroundConfig(
                type = BackgroundType.MESH_GRADIENT,
                primaryColorArgb = 0xFF0F172AL,
                secondaryColorArgb = 0xFF134E4AL,
                tertiaryColorArgb = 0xFF334155L,
                animationSpeed = 0.7f,
                dimAlpha = 0.14f
            )
        ),
        ThemePackPreset(
            id = "emerald_matrix",
            name = "Emerald Matrix",
            tagline = "OLED Black • Mono Green",
            theme = ThemeConfig(
                cardStyle = CardStyle.ONE_UI_GLASS,
                cardTintArgb = 0x16051A12L,
                cardAlpha = 0.10f,
                blurRadiusDp = 16f,
                cornerRadiusDp = 16f,
                borderAlpha = 0.36f,
                accentArgb = 0xFF10B981L,
                textPrimaryArgb = 0xFFECFDF5L,
                textSecondaryArgb = 0xB36EE7B7L,
                useDarkGlass = true,
                fontFamily = FontFamilyChoice.MONO,
                glowEnabled = true
            ),
            background = BackgroundConfig(
                type = BackgroundType.OLED_PURE_BLACK,
                primaryColorArgb = 0xFF000000L,
                secondaryColorArgb = 0xFF064E3BL,
                tertiaryColorArgb = 0xFF10B981L,
                dimAlpha = 0f,
                oledEdgeGlow = true
            )
        ),
        ThemePackPreset(
            id = "solar_glass_light",
            name = "Solar Glass (Light)",
            tagline = "Prism Light • Crisp Slate",
            theme = ThemeConfig(
                cardStyle = CardStyle.FROSTED_GLASS,
                cardTintArgb = 0xCCFFFFFFL,
                cardAlpha = 0.62f,
                blurRadiusDp = 26f,
                cornerRadiusDp = 26f,
                borderAlpha = 0.45f,
                accentArgb = 0xFF4F46E5L,
                textPrimaryArgb = 0xFF0F172AL,
                textSecondaryArgb = 0xB3334155L,
                useDarkGlass = false,
                glowEnabled = false
            ),
            background = BackgroundConfig(
                type = BackgroundType.PRISM_CAUSTICS,
                primaryColorArgb = 0xFFE2E8F0L,
                secondaryColorArgb = 0xFFBAE6FDL,
                tertiaryColorArgb = 0xFFE0E7FFL,
                animationSpeed = 0.8f,
                dimAlpha = 0.0f
            )
        ),
        ThemePackPreset(
            id = "ghost_frameless",
            name = "Ghost Frameless",
            tagline = "Live Sky • Borderless",
            theme = ThemeConfig(
                cardStyle = CardStyle.FRAMELESS,
                cardTintArgb = 0x00000000L,
                cardAlpha = 0.05f,
                blurRadiusDp = 0f,
                cornerRadiusDp = 24f,
                borderAlpha = 0f,
                accentArgb = 0xFF7DD3FCL,
                textPrimaryArgb = 0xFFFFFFFFL,
                textSecondaryArgb = 0xCCE2E8F0L,
                useDarkGlass = true,
                glowEnabled = false
            ),
            background = BackgroundConfig(
                type = BackgroundType.WEATHER_LIVE,
                primaryColorArgb = 0xFF0A1628L,
                secondaryColorArgb = 0xFF1D4ED8L,
                tertiaryColorArgb = 0xFF38BDF8L,
                animationSpeed = 1.0f,
                dimAlpha = 0.10f
            )
        )
    )
}
