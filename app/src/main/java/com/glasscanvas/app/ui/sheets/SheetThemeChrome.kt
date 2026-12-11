package com.glasscanvas.app.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.domain.model.ThemeConfig

object SheetChromeSpec {
    const val MIN_READABILITY_ALPHA = 0.90f

    fun resolvedSheetAlpha(themeCardAlpha: Float): Float =
        themeCardAlpha.coerceIn(MIN_READABILITY_ALPHA, 0.97f)
}

@Composable
fun TranslucentSheetScaffold(
    title: String,
    theme: ThemeConfig,
    onDismiss: () -> Unit,
    headerActionLabel: String? = null,
    onHeaderAction: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val sheetAlpha = SheetChromeSpec.resolvedSheetAlpha(theme.cardAlpha)
    val baseColor = Color(theme.cardTintArgb.toInt()).copy(alpha = 1f)
    val surfaceColor = Color(
        red = (baseColor.red * 0.25f).coerceIn(0.03f, 0.14f),
        green = (baseColor.green * 0.25f).coerceIn(0.04f, 0.16f),
        blue = (baseColor.blue * 0.25f).coerceIn(0.06f, 0.20f),
        alpha = sheetAlpha
    )
    val cornerDp = theme.cornerRadiusDp.coerceIn(16f, 30f).dp
    val accentColor = Color(theme.accentArgb.toInt())

    MaterialTheme(colorScheme = darkColorScheme()) {
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = 12.dp, vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 580.dp)
                    .background(surfaceColor, RoundedCornerShape(cornerDp))
                    .border(1.dp, Color(0x80FFFFFF), RoundedCornerShape(cornerDp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (headerActionLabel != null && onHeaderAction != null) {
                            TextButton(onClick = onHeaderAction) {
                                Text(text = headerActionLabel, color = accentColor, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        TextButton(onClick = onDismiss) {
                            Text(text = "Close", color = Color(0xCCFFFFFF))
                        }
                    }
                }
                content()
            }
        }
    }
}
