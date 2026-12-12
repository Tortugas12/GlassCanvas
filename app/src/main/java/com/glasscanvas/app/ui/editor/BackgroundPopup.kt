package com.glasscanvas.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.domain.model.BackgroundConfig
import com.glasscanvas.app.domain.model.BackgroundType
import java.util.Locale

private val CURATED_BG_PALETTES = listOf(
    Triple(0xFF000000L, 0xFF0B1120L, 0xFF38BDF8L),
    Triple(0xFF0A1224L, 0xFF1E3A8AL, 0xFF0E7490L),
    Triple(0xFF04101CL, 0xFF0D9488L, 0xFF4F46E5L),
    Triple(0xFF090612L, 0xFF22D3EEL, 0xFFF43F5EL),
    Triple(0xFF1C0A1EL, 0xFFBE185DL, 0xFFF59E0BL),
    Triple(0xFF000000L, 0xFF064E3BL, 0xFF10B981L),
    Triple(0xFFE2E8F0L, 0xFFBAE6FDL, 0xFF4F46E5L),
    Triple(0xFF1C1026L, 0xFF7C2D12L, 0xFFBE185DL),
    Triple(0xFF0F172AL, 0xFF334155L, 0xFF64748BL),
    Triple(0xFF050814L, 0xFF1E1B4BL, 0xFF38BDF8L)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackgroundPopup(
    background: BackgroundConfig,
    onUpdateBackground: ((BackgroundConfig) -> BackgroundConfig) -> Unit,
    onPickPhoto: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isStatic = background.type == BackgroundType.OLED_PURE_BLACK ||
        background.type == BackgroundType.SOLID_COLOR ||
        background.type == BackgroundType.CUSTOM_IMAGE

    GlassPopupContainer(title = "Background", onDismiss = onDismiss, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text = "Style", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            BackgroundType.entries.forEach { type ->
                val selected = background.type == type
                val (label, desc) = backgroundLabelAndDescription(type)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (selected) Color(0x3D7DD3FC) else Color(0x1FFFFFFF), RoundedCornerShape(10.dp))
                        .border(1.dp, if (selected) Color(0xFF7DD3FC) else Color(0x33FFFFFF), RoundedCornerShape(10.dp))
                        .clickable { onUpdateBackground { it.copy(type = type) } }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = label,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                    Text(text = desc, color = Color(0xAAFFFFFF), fontSize = 11.sp)
                }
            }

            if (background.type == BackgroundType.CUSTOM_IMAGE) {
                Button(onClick = onPickPhoto, modifier = Modifier.fillMaxWidth()) {
                    Text(text = "Pick Wallpaper Photo")
                }
            }

            if (background.type == BackgroundType.OLED_PURE_BLACK) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = "OLED Edge Glow", color = Color.White, fontSize = 13.sp)
                    Switch(
                        checked = background.oledEdgeGlow,
                        onCheckedChange = { enabled -> onUpdateBackground { it.copy(oledEdgeGlow = enabled) } }
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            Text(text = "Curated Palettes", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CURATED_BG_PALETTES.forEach { (p, s, t) ->
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .background(Color(s.toInt()), CircleShape)
                            .border(2.dp, Color(t.toInt()), CircleShape)
                            .clickable {
                                onUpdateBackground {
                                    it.copy(primaryColorArgb = p, secondaryColorArgb = s, tertiaryColorArgb = t)
                                }
                            }
                    )
                }
            }

            ColorHuePickerSection(
                label = "Custom Accent Tint",
                selectedArgb = background.tertiaryColorArgb,
                onColorSelected = { argb -> onUpdateBackground { it.copy(tertiaryColorArgb = argb) } }
            )

            if (!isStatic) {
                Text(
                    text = "Motion Speed: ${String.format(Locale.US, "%.2fx", background.animationSpeed)}",
                    color = Color.White,
                    fontSize = 12.sp
                )
                Slider(
                    value = background.animationSpeed,
                    onValueChange = { speed -> onUpdateBackground { it.copy(animationSpeed = speed) } },
                    valueRange = 0.2f..2.2f
                )
            }

            Text(
                text = "Dim Scrim: ${(background.dimAlpha * 100).toInt()}%",
                color = Color.White,
                fontSize = 12.sp
            )
            Slider(
                value = background.dimAlpha,
                onValueChange = { dim -> onUpdateBackground { it.copy(dimAlpha = dim) } },
                valueRange = 0f..0.75f
            )
        }
    }
}

private fun backgroundLabelAndDescription(type: BackgroundType): Pair<String, String> = when (type) {
    BackgroundType.OLED_PURE_BLACK -> "True OLED Black" to "Pure #000000 zero-drain static canvas"
    BackgroundType.WEATHER_LIVE -> "Weather-Reactive Live" to "Dynamic sky, rain, storm, or snow"
    BackgroundType.PRISM_CAUSTICS -> "Prism Caustics" to "Iridescent refractive light over crystal glass"
    BackgroundType.CYBER_TOPO -> "Cyber Topo" to "Animated glowing topographic contour lines"
    BackgroundType.SILK_RIBBONS -> "Silk Ribbons" to "Layered 3D-lit flowing silk waves"
    BackgroundType.AURORA_SHADER -> "Aurora Shader" to "Flowing northern lights gradient"
    BackgroundType.MESH_GRADIENT -> "Mesh Gradient" to "Soft multi-point organic color mesh"
    BackgroundType.LIQUID_GLASS -> "Liquid Glass" to "Refractive fluid glass ripples"
    BackgroundType.SOLID_COLOR -> "Solid Color" to "Minimalist static solid fill"
    BackgroundType.CUSTOM_IMAGE -> "Custom Photo" to "Your own wallpaper image"
}
