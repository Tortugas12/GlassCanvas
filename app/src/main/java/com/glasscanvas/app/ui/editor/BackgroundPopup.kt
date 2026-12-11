package com.glasscanvas.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.domain.model.BackgroundConfig
import com.glasscanvas.app.domain.model.BackgroundType

@Composable
fun BackgroundPopup(
    background: BackgroundConfig,
    onUpdateBackground: ((BackgroundConfig) -> BackgroundConfig) -> Unit,
    onPickPhoto: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palettes = listOf(
        Triple(0xFF0A1224L, 0xFF1E3A8AL, 0xFF0E7490L),
        Triple(0xFF04101CL, 0xFF0D9488L, 0xFF4F46E5L),
        Triple(0xFF1C1026L, 0xFF7C2D12L, 0xFFBE185DL),
        Triple(0xFF0F172AL, 0xFF334155L, 0xFF64748BL),
        Triple(0xFF050814L, 0xFF1E1B4BL, 0xFF38BDF8L)
    )

    GlassPopupContainer(title = "Background", onDismiss = onDismiss, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text = "Style", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            BackgroundType.entries.forEach { type ->
                val selected = background.type == type
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (selected) Color(0x3D7DD3FC) else Color(0x1FFFFFFF),
                            RoundedCornerShape(10.dp)
                        )
                        .border(
                            1.dp,
                            if (selected) Color(0xFF7DD3FC) else Color(0x33FFFFFF),
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { onUpdateBackground { it.copy(type = type) } }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = type.name.replace('_', ' '),
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }

            if (background.type == BackgroundType.CUSTOM_IMAGE) {
                Button(onClick = onPickPhoto, modifier = Modifier.fillMaxWidth()) {
                    Text(text = "Pick Wallpaper Photo")
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(text = "Color Palette", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                palettes.forEach { (p, s, t) ->
                    Box(
                        modifier = Modifier
                            .size(34.dp)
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

            Text(
                text = "Motion Speed: ${String.format(java.util.Locale.US, "%.2fx", background.animationSpeed)}",
                color = Color.White,
                fontSize = 12.sp
            )
            Slider(
                value = background.animationSpeed,
                onValueChange = { speed -> onUpdateBackground { it.copy(animationSpeed = speed) } },
                valueRange = 0.2f..2.2f
            )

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
