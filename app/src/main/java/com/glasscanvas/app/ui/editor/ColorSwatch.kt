package com.glasscanvas.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Spoken names for the colours the editor offers. */
internal object SwatchNames {
    private val names = mapOf(
        0xFF7DD3FCL to "Light blue",
        0xFF38BDF8L to "Sky blue",
        0xFF34D399L to "Mint green",
        0xFF10B981L to "Emerald green",
        0xFFA78BFAL to "Lavender",
        0xFF4F46E5L to "Indigo",
        0xFFF43F5EL to "Rose red",
        0xFFF472B6L to "Pink",
        0xFFFBBF24L to "Amber",
        0xFFFFFFFFL to "White",
        0xFFF8FAFCL to "Off-white",
        0xFFE2E8F0L to "Light grey",
        0xB3E2E8F0L to "Faded grey",
        0xFF0F172AL to "Dark navy"
    )

    fun of(argb: Long): String = names[argb] ?: String.format("Color #%06X", argb and 0xFFFFFFL)
}

/** A round colour choice with a full-size touch area and a spoken name. */
@Composable
internal fun ColorSwatch(
    name: String,
    color: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    borderColor: Color = Color.White,
    borderWidth: Dp = if (isSelected) 2.5.dp else 1.dp
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = name
                selected = isSelected
            }
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .background(color, CircleShape)
                .border(borderWidth, borderColor, CircleShape)
        )
    }
}
