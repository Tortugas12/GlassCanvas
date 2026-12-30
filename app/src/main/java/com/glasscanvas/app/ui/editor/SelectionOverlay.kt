package com.glasscanvas.app.ui.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.domain.layout.CanvasRect
import com.glasscanvas.app.domain.layout.ResizeHandle
import com.glasscanvas.app.engine.WallpaperHitTester
import kotlin.math.roundToInt

@Composable
fun SelectionOverlay(
    state: EditorUiState,
    onSelectModule: (String?) -> Unit,
    onEditModule: (String) -> Unit,
    onBeginGesture: () -> Unit,
    onDragSelected: (Float, Float) -> Unit,
    onResizeSelected: (ResizeHandle, Float, Float) -> Unit,
    onEndGesture: () -> Unit,
    onCopyLayoutHere: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(state.snapTick) {
        if (state.snapTick > 0) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val latestState = rememberUpdatedState(state)
    val density = LocalDensity.current
    val handleHitPx = with(density) { 40.dp.toPx() }
    val editBadgeSizePx = with(density) { 28.dp.toPx() }
    val editBadgeInsetPx = with(density) { 6.dp.toPx() }
    val selected = state.selectedModule
    val selectedRect = selected?.bounds?.toCanvasRect(state.canvasWidthPx, state.canvasHeightPx)

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val s = latestState.value
                    val hit = WallpaperHitTester.hitTest(
                        x = offset.x,
                        y = offset.y,
                        canvasW = s.canvasWidthPx,
                        canvasH = s.canvasHeightPx,
                        modules = s.activeModules
                    )
                    onSelectModule(hit?.module?.id)
                }
            }
            .pointerInput(selected?.id, selected?.locked) {
                if (selected != null && !selected.locked) {
                    detectDragGestures(
                        onDragStart = { onBeginGesture() },
                        onDragEnd = { onEndGesture() },
                        onDragCancel = { onEndGesture() },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            onDragSelected(dragAmount.x, dragAmount.y)
                        }
                    )
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val snap = state.preset.snapSettings
            if (snap.gridEnabled) {
                val stepPx = (snap.gridStepDp * state.density).coerceAtLeast(12f)
                var gx = stepPx
                while (gx < size.width) {
                    drawLine(Color(0x28FFFFFF), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                    gx += stepPx
                }
                var gy = stepPx
                while (gy < size.height) {
                    drawLine(Color(0x28FFFFFF), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                    gy += stepPx
                }
            }

            if (snap.showSafeAreaGuides) {
                val sa = state.safeAreaPx
                drawRect(
                    color = Color(0x557DD3FC),
                    topLeft = Offset(sa.x, sa.y),
                    size = Size(sa.width, sa.height),
                    style = Stroke(
                        width = 1.5f * state.density,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                    )
                )
            }

            state.activeGuides.forEach { guide ->
                val color = if (guide.isMatchSize) Color(0xFF34D399) else Color(0xFF38BDF8)
                if (guide.isVertical) {
                    drawLine(color, Offset(guide.position, 0f), Offset(guide.position, size.height), strokeWidth = 2f * state.density)
                } else {
                    drawLine(color, Offset(0f, guide.position), Offset(size.width, guide.position), strokeWidth = 2f * state.density)
                }
            }

            if (selectedRect != null) {
                val strokeColor = if (selected.locked) Color(0xFFFBBF24) else Color.White
                drawRect(
                    color = strokeColor,
                    topLeft = Offset(selectedRect.x, selectedRect.y),
                    size = Size(selectedRect.width, selectedRect.height),
                    style = Stroke(width = 2f * state.density)
                )
            }
        }

        if (state.showsOtherScreensLayout) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .systemBarsPadding()
                    // Leaves room below for the tool button.
                    .padding(start = 16.dp, end = 16.dp, bottom = 96.dp)
                    .background(Color(0xE6000000), RoundedCornerShape(20.dp))
                    .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(20.dp))
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "These cards come from your other screen.",
                    color = Color.White,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
                TextButton(onClick = onCopyLayoutHere) {
                    Text(
                        text = "Copy this layout here",
                        color = Color(0xFF7DD3FC),
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else if (state.activeModules.isEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xB8000000), RoundedCornerShape(20.dp))
                    .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(20.dp))
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Tap the tool button to add a module",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        if (state.activePopup == null) {
            val visibleModules = state.activeModules.filter { it.visible }.sortedBy { it.zIndex }
            val badges = placeEditBadges(
                cards = visibleModules.map { it.bounds.toCanvasRect(state.canvasWidthPx, state.canvasHeightPx) },
                badgeSize = editBadgeSizePx,
                inset = editBadgeInsetPx,
                canvasWidth = state.canvasWidthPx,
                canvasHeight = state.canvasHeightPx
            )
            visibleModules.zip(badges).forEach { (mod, badge) ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset { IntOffset(badge.x.roundToInt(), badge.y.roundToInt()) }
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(0xD90A0F18), CircleShape)
                        .border(1.dp, Color(0xCCFFFFFF), CircleShape)
                        .clickable { onEditModule(mod.id) }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = "Edit ${mod.type.name}",
                        tint = Color(0xFF7DD3FC),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        if (selected != null && selectedRect != null) {
            DimensionsPill(rect = selectedRect, density = state.density, locked = selected.locked)
            if (!selected.locked) {
                ResizeHandlesOverlay(
                    rect = selectedRect,
                    hitSizePx = handleHitPx,
                    onBeginGesture = onBeginGesture,
                    onResize = onResizeSelected,
                    onEndGesture = onEndGesture
                )
            }
        }
    }
}

@Composable
private fun DimensionsPill(rect: CanvasRect, density: Float, locked: Boolean) {
    val xDp = (rect.x / density).roundToInt()
    val yDp = (rect.y / density).roundToInt()
    val wDp = (rect.width / density).roundToInt()
    val hDp = (rect.height / density).roundToInt()
    val pillY = (rect.y - 34f * density).coerceAtLeast(16f * density).roundToInt()
    val pillX = rect.x.coerceAtLeast(12f * density).roundToInt()
    val label = if (locked) "LOCKED • $wDp×$hDp dp" else "$xDp,$yDp • $wDp×$hDp dp"
    Box(
        modifier = Modifier
            .offset { IntOffset(pillX, pillY) }
            .background(Color(0xD9000000), RoundedCornerShape(10.dp))
            .border(1.dp, Color.White, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text = label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun ResizeHandlesOverlay(
    rect: CanvasRect,
    hitSizePx: Float,
    onBeginGesture: () -> Unit,
    onResize: (ResizeHandle, Float, Float) -> Unit,
    onEndGesture: () -> Unit
) {
    val half = hitSizePx / 2f
    val handles = listOf(
        ResizeHandle.TOP_LEFT to Offset(rect.x, rect.y),
        ResizeHandle.TOP to Offset(rect.centerX, rect.y),
        ResizeHandle.TOP_RIGHT to Offset(rect.right, rect.y),
        ResizeHandle.RIGHT to Offset(rect.right, rect.centerY),
        ResizeHandle.BOTTOM_RIGHT to Offset(rect.right, rect.bottom),
        ResizeHandle.BOTTOM to Offset(rect.centerX, rect.bottom),
        ResizeHandle.BOTTOM_LEFT to Offset(rect.x, rect.bottom),
        ResizeHandle.LEFT to Offset(rect.x, rect.centerY)
    )

    handles.forEach { (handle, pos) ->
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset { IntOffset((pos.x - half).roundToInt(), (pos.y - half).roundToInt()) }
                .size(40.dp)
                .pointerInput(handle) {
                    detectDragGestures(
                        onDragStart = { onBeginGesture() },
                        onDragEnd = { onEndGesture() },
                        onDragCancel = { onEndGesture() },
                        onDrag = { change, amount ->
                            change.consume()
                            onResize(handle, amount.x, amount.y)
                        }
                    )
                }
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(Color.Black, CircleShape)
                    .border(2.dp, Color.White, CircleShape)
            )
        }
    }
}
