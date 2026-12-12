package com.glasscanvas.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.domain.model.CardStyle
import com.glasscanvas.app.domain.model.FontFamilyChoice
import com.glasscanvas.app.domain.model.TextAlignChoice
import com.glasscanvas.app.domain.model.ThemeConfig

@Composable
fun ThemePopup(
    theme: ThemeConfig,
    hasCustomCardOverrides: Boolean,
    onUpdateTheme: ((ThemeConfig) -> ThemeConfig) -> Unit,
    onResetAllCardsToGlobal: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = listOf(0xFF7DD3FCL, 0xFF34D399L, 0xFFA78BFAL, 0xFFF472B6L, 0xFFFBBF24L, 0xFFFFFFFFL)

    GlassPopupContainer(title = "Global Theme", onDismiss = onDismiss, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text = "Card Surface", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                CardStyle.entries.forEach { style ->
                    val selected = theme.cardStyle == style
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .background(if (selected) Color(0x3D7DD3FC) else Color(0x1FFFFFFF), RoundedCornerShape(10.dp))
                            .border(1.dp, if (selected) Color(0xFF7DD3FC) else Color(0x33FFFFFF), RoundedCornerShape(10.dp))
                            .clickable { onUpdateTheme { it.copy(cardStyle = style) } }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                    ) {
                        Text(text = style.name.substringBefore('_'), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Text(text = "Accent Color", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                accents.forEach { argb ->
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .background(Color(argb.toInt()), CircleShape)
                            .border(width = if (theme.accentArgb == argb) 2.5.dp else 1.dp, color = Color.White, shape = CircleShape)
                            .clickable { onUpdateTheme { it.copy(accentArgb = argb) } }
                    )
                }
            }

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
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                FontFamilyChoice.entries.forEach { choice ->
                    val selected = theme.fontFamily == choice
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .background(if (selected) Color(0x3D7DD3FC) else Color(0x1FFFFFFF), RoundedCornerShape(10.dp))
                            .border(1.dp, if (selected) Color(0xFF7DD3FC) else Color(0x33FFFFFF), RoundedCornerShape(10.dp))
                            .clickable { onUpdateTheme { it.copy(fontFamily = choice) } }
                            .padding(vertical = 8.dp)
                    ) {
                        Text(text = choice.displayName, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Text(text = "Text Alignment", color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                TextAlignChoice.entries.forEach { align ->
                    val selected = theme.textAlign == align
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .background(if (selected) Color(0x3D7DD3FC) else Color(0x1FFFFFFF), RoundedCornerShape(10.dp))
                            .border(1.dp, if (selected) Color(0xFF7DD3FC) else Color(0x33FFFFFF), RoundedCornerShape(10.dp))
                            .clickable { onUpdateTheme { it.copy(textAlign = align) } }
                            .padding(vertical = 8.dp)
                    ) {
                        Text(text = align.displayName, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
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
