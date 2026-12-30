package com.glasscanvas.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.domain.model.CardStyle
import com.glasscanvas.app.domain.model.FontFamilyChoice
import com.glasscanvas.app.domain.model.TextAlignChoice
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.domain.template.BuiltInThemes
import com.glasscanvas.app.domain.template.ThemePackPreset

@Composable
fun ThemePopup(
    theme: ThemeConfig,
    hasCustomCardOverrides: Boolean,
    onUpdateTheme: ((ThemeConfig) -> ThemeConfig) -> Unit,
    onApplyThemePack: (ThemePackPreset, Boolean) -> Unit,
    onResetAllCardsToGlobal: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var applyMatchingBg by remember { mutableStateOf(true) }

    GlassPopupContainer(title = "Global Theme", onDismiss = onDismiss, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text = "Premade Theme Packs", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                items(BuiltInThemes.all, key = { it.id }) { pack ->
                    val accent = Color(pack.theme.accentArgb.toInt())
                    val bgPreview = Color(pack.background.primaryColorArgb.toInt())
                    val isLightSwatch = bgPreview.luminance() > 0.55f
                    val swatchTitleColor = if (isLightSwatch) Color(0xFF0F172A) else Color.White
                    val swatchSubtitleColor = if (isLightSwatch) Color(0xFF0F172A).copy(alpha = 0.78f) else accent
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .width(136.dp)
                            .background(bgPreview.copy(alpha = 0.9f), RoundedCornerShape(12.dp))
                            .border(1.2.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                            .clickable { onApplyThemePack(pack, applyMatchingBg) }
                            .padding(10.dp)
                    ) {
                        Text(
                            text = pack.name,
                            color = swatchTitleColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = pack.tagline,
                            color = swatchSubtitleColor,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            LabeledSwitchRow(
                label = "Also apply matching background",
                checked = applyMatchingBg,
                onCheckedChange = { applyMatchingBg = it },
                color = Color(0xCCFFFFFF),
                fontSize = 12.sp
            )

            Text(text = "Card Surface", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                CardStyle.entries.forEach { style ->
                    val selected = theme.cardStyle == style
                    val label = when (style) {
                        CardStyle.FROSTED_GLASS -> "Frosted"
                        CardStyle.ONE_UI_GLASS -> "One UI"
                        CardStyle.SOLID_CARD -> "Solid"
                        CardStyle.FRAMELESS -> "Frameless"
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .background(if (selected) Color(0x3D7DD3FC) else Color(0x1FFFFFFF), RoundedCornerShape(10.dp))
                            .border(1.dp, if (selected) Color(0xFF7DD3FC) else Color(0x33FFFFFF), RoundedCornerShape(10.dp))
                            .clickable { onUpdateTheme { it.copy(cardStyle = style) } }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                    ) {
                        Text(text = label, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium, softWrap = false)
                    }
                }
            }

            ColorHuePickerSection(
                label = "Accent Color",
                selectedArgb = theme.accentArgb,
                onColorSelected = { argb -> onUpdateTheme { it.copy(accentArgb = argb) } }
            )

            LabeledSwitchRow(
                label = "Accent Rim Glow",
                checked = theme.glowEnabled,
                onCheckedChange = { enabled -> onUpdateTheme { it.copy(glowEnabled = enabled) } }
            )

            Text(text = "Card Opacity: ${(theme.cardAlpha * 100).toInt()}%", color = Color.White, fontSize = 12.sp)
            Slider(
                value = theme.cardAlpha,
                onValueChange = { v -> onUpdateTheme { it.copy(cardAlpha = v) } },
                valueRange = 0.05f..0.95f
            )

            Text(text = "Backdrop Blur: ${theme.blurRadiusDp.toInt()} dp", color = Color.White, fontSize = 12.sp)
            Slider(
                value = theme.blurRadiusDp,
                onValueChange = { v -> onUpdateTheme { it.copy(blurRadiusDp = v) } },
                valueRange = 0f..48f
            )

            Text(text = "Corner Radius: ${theme.cornerRadiusDp.toInt()} dp", color = Color.White, fontSize = 12.sp)
            Slider(
                value = theme.cornerRadiusDp,
                onValueChange = { v -> onUpdateTheme { it.copy(cornerRadiusDp = v) } },
                valueRange = 0f..40f
            )

            Text(text = "Font Family", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FontFamilyChoice.entries.forEach { choice ->
                    val selected = theme.fontFamily == choice
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .background(if (selected) Color(0x3D7DD3FC) else Color(0x1FFFFFFF), RoundedCornerShape(10.dp))
                            .border(1.dp, if (selected) Color(0xFF7DD3FC) else Color(0x33FFFFFF), RoundedCornerShape(10.dp))
                            .clickable { onUpdateTheme { it.copy(fontFamily = choice) } }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                    ) {
                        Text(text = choice.displayName, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium, softWrap = false)
                    }
                }
            }

            Text(text = "Text Alignment", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                TextAlignChoice.entries.forEach { align ->
                    val selected = theme.textAlign == align
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .background(if (selected) Color(0x3D7DD3FC) else Color(0x1FFFFFFF), RoundedCornerShape(10.dp))
                            .border(1.dp, if (selected) Color(0xFF7DD3FC) else Color(0x33FFFFFF), RoundedCornerShape(10.dp))
                            .clickable { onUpdateTheme { it.copy(textAlign = align) } }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                    ) {
                        Text(text = align.displayName, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium, softWrap = false)
                    }
                }
            }

            if (hasCustomCardOverrides) {
                OutlinedButton(
                    onClick = onResetAllCardsToGlobal,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = "Reset All Cards to Global Theme", color = Color(0xFF7DD3FC), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
