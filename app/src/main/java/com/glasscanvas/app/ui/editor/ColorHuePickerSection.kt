package com.glasscanvas.app.ui.editor

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val DEFAULT_PICKER_SWATCHES = listOf(
    0xFF7DD3FCL,
    0xFF38BDF8L,
    0xFF34D399L,
    0xFF10B981L,
    0xFFA78BFAL,
    0xFF4F46E5L,
    0xFFF43F5EL,
    0xFFF472B6L,
    0xFFFBBF24L,
    0xFFFFFFFFL
)

@Composable
internal fun SwatchRow(swatches: List<Long>, selectedArgb: Long, onSelect: (Long) -> Unit) {
    FlowRow {
        swatches.forEach { argb ->
            ColorSwatch(
                name = SwatchNames.of(argb),
                color = Color(argb.toInt()),
                isSelected = selectedArgb == argb,
                onClick = { onSelect(argb) }
            )
        }
    }
}

@Composable
fun ColorHuePickerSection(
    label: String,
    selectedArgb: Long,
    onColorSelected: (Long) -> Unit,
    modifier: Modifier = Modifier,
    swatches: List<Long> = DEFAULT_PICKER_SWATCHES
) {
    val hsv = remember { FloatArray(3) }
    var hue by remember { mutableFloatStateOf(200f) }
    var saturation by remember { mutableFloatStateOf(0.65f) }
    var lightness by remember { mutableFloatStateOf(0.95f) }

    LaunchedEffect(selectedArgb) {
        AndroidColor.colorToHSV(selectedArgb.toInt(), hsv)
        hue = hsv[0]
        saturation = hsv[1]
        lightness = hsv[2].coerceAtLeast(0.15f)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = label, color = Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .background(Color(selectedArgb.toInt()), CircleShape)
                    .border(1.5.dp, Color.White, CircleShape)
            )
        }

        SwatchRow(swatches = swatches, selectedArgb = selectedArgb, onSelect = onColorSelected)

        Text(text = "Hue: ${hue.toInt()}°", color = Color(0xCCFFFFFF), fontSize = 11.sp)
        Slider(
            value = hue,
            onValueChange = { nextHue ->
                hue = nextHue
                val rgb = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, lightness))
                onColorSelected(0xFF000000L or (rgb.toLong() and 0x00FFFFFFL))
            },
            valueRange = 0f..360f,
            modifier = Modifier.semantics { contentDescription = "Hue" }
        )

        Text(
            text = "Saturation: ${(saturation * 100).toInt()}% • Brightness: ${(lightness * 100).toInt()}%",
            color = Color(0xCCFFFFFF),
            fontSize = 11.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Slider(
                value = saturation,
                onValueChange = { nextSat ->
                    saturation = nextSat
                    val rgb = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, lightness))
                    onColorSelected(0xFF000000L or (rgb.toLong() and 0x00FFFFFFL))
                },
                valueRange = 0f..1f,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "Saturation" }
            )
            Slider(
                value = lightness,
                onValueChange = { nextVal ->
                    lightness = nextVal
                    val rgb = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, lightness))
                    onColorSelected(0xFF000000L or (rgb.toLong() and 0x00FFFFFFL))
                },
                valueRange = 0.15f..1f,
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = "Brightness" }
            )
        }
    }
}
