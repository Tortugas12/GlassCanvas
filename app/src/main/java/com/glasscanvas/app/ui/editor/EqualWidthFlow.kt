package com.glasscanvas.app.ui.editor

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Lays its children out in equal columns, as many per line as fit without cutting off the widest one.
 * A row of short labels stays on one line and wraps evenly when the text gets larger.
 */
@Composable
fun EqualWidthFlow(modifier: Modifier = Modifier, spacing: Dp = 6.dp, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier.fillMaxWidth()) { measurables, constraints ->
        val gap = spacing.roundToPx()
        val columns = columnsThatFit(
            itemCount = measurables.size,
            widestItem = measurables.maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0,
            gap = gap,
            availableWidth = constraints.maxWidth
        )
        val columnWidth = ((constraints.maxWidth - gap * (columns - 1)) / columns).coerceAtLeast(0)
        val lines = measurables
            .map { it.measure(Constraints.fixedWidth(columnWidth)) }
            .chunked(columns)
        val lineHeights = lines.map { line -> line.maxOf { it.height } }
        val height = lineHeights.sum() + gap * (lines.size - 1).coerceAtLeast(0)
        layout(constraints.maxWidth, height) {
            var y = 0
            lines.forEachIndexed { index, line ->
                line.forEachIndexed { column, item ->
                    item.placeRelative(column * (columnWidth + gap), y + (lineHeights[index] - item.height) / 2)
                }
                y += lineHeights[index] + gap
            }
        }
    }
}

/** Avoids leaving a single item alone on the last line when one column fewer spreads them evenly. */
internal fun columnsThatFit(itemCount: Int, widestItem: Int, gap: Int, availableWidth: Int): Int {
    if (itemCount <= 1) return 1
    val fitting = ((availableWidth + gap) / (widestItem + gap).coerceAtLeast(1)).coerceIn(1, itemCount)
    val isOneLeftOver = itemCount % fitting == 1 && fitting > 2
    return if (isOneLeftOver && itemCount % (fitting - 1) != 1) fitting - 1 else fitting
}
