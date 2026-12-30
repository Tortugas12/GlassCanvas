package com.glasscanvas.app.ui.editor

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.DevicesFold
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.domain.model.ScreenProfile
import com.glasscanvas.app.engine.LauncherOverlayTracker
import kotlin.math.roundToInt

private val GRID_STEP_OPTIONS_DP = listOf(8, 16, 24, 32)

@Composable
fun FloatingToolPill(
    state: EditorUiState,
    onExpandedChange: (Boolean) -> Unit,
    onOpenPopup: (ActivePopup) -> Unit,
    onToggleMagnetic: () -> Unit,
    onToggleGrid: () -> Unit,
    onSetGridStepDp: (Float) -> Unit,
    onToggleGuides: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleFoldProfile: () -> Unit,
    onApplyWallpaper: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val marginPx = with(density) { 14.dp.toPx() }
    val circlePx = with(density) { 52.dp.toPx() }
    val expandedWidthPx = with(density) { 156.dp.toPx() }

    val maxCollapsedX = (state.canvasWidthPx - circlePx - marginPx).coerceAtLeast(marginPx)
    val maxExpandedX = (state.canvasWidthPx - expandedWidthPx - marginPx).coerceAtLeast(marginPx)
    val maxY = (state.canvasHeightPx - circlePx - marginPx * 2f).coerceAtLeast(marginPx)

    var hasInitializedAnchor by remember { mutableStateOf(false) }
    var anchorX by remember { mutableFloatStateOf(maxCollapsedX) }
    var anchorY by remember { mutableFloatStateOf(maxY) }

    LaunchedEffect(state.canvasWidthPx, state.canvasHeightPx) {
        if (state.canvasWidthPx > 0f && state.canvasHeightPx > 0f) {
            if (!hasInitializedAnchor) {
                anchorX = maxCollapsedX
                anchorY = (maxY - with(density) { 24.dp.toPx() }).coerceAtLeast(marginPx)
                hasInitializedAnchor = true
            } else {
                anchorX = anchorX.coerceIn(marginPx, maxCollapsedX)
                anchorY = anchorY.coerceIn(marginPx, maxY)
            }
        }
    }

    val targetX = if (state.isToolPillExpanded) {
        anchorX.coerceIn(marginPx, maxExpandedX)
    } else {
        anchorX.coerceIn(marginPx, maxCollapsedX)
    }
    val targetY = anchorY.coerceIn(marginPx, maxY)

    // The open menu must fit between the system bars, wherever the button was left.
    val menuTop = state.safeAreaPx.y + marginPx
    val menuBottom = (state.safeAreaPx.bottom - marginPx).coerceAtLeast(menuTop + circlePx)
    val menuMaxHeight = with(density) { (menuBottom - menuTop).toDp() }

    val animatedX by animateFloatAsState(targetValue = targetX, label = "pillX")
    val animatedAlpha by animateFloatAsState(
        targetValue = if (state.isToolPillExpanded) 1.0f else 0.28f,
        label = "pillAlpha"
    )

    Box(
        modifier = modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    val fitX = state.canvasWidthPx - placeable.width - marginPx
                    val fitY = if (placeable.height > circlePx.roundToInt() + 1) {
                        targetY.coerceIn(menuTop, (menuBottom - placeable.height).coerceAtLeast(menuTop))
                    } else {
                        targetY
                    }
                    placeable.placeRelativeWithLayer(
                        x = animatedX.coerceAtMost(fitX.coerceAtLeast(marginPx)).roundToInt(),
                        y = fitY.roundToInt()
                    )
                }
            }
            .alpha(animatedAlpha)
            .pointerInput(state.canvasWidthPx, state.canvasHeightPx) {
                detectDragGestures(
                    onDragEnd = {
                        val mid = state.canvasWidthPx / 2f
                        anchorX = if (anchorX + circlePx / 2f < mid) marginPx else maxCollapsedX
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        anchorX = (anchorX + amount.x).coerceIn(marginPx, maxCollapsedX)
                        anchorY = (anchorY + amount.y).coerceIn(marginPx, maxY)
                    }
                )
            }
    ) {
        AnimatedContent(targetState = state.isToolPillExpanded, label = "toolPillExpand") { expanded ->
            if (!expanded) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(52.dp)
                        .background(Color.Black, CircleShape)
                        .border(1.5.dp, Color.White, CircleShape)
                        .clickable { onExpandedChange(true) }
                ) {
                    Icon(
                        imageVector = Icons.Filled.Build,
                        contentDescription = "Open Editor Tools",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            } else {
                val snap = state.preset.snapSettings
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .widthIn(min = 148.dp)
                        .heightIn(max = menuMaxHeight)
                        .background(Color.Black, RoundedCornerShape(24.dp))
                        .border(1.5.dp, Color.White, RoundedCornerShape(24.dp))
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                ) {
                    PillActionRow(Icons.Filled.Close, "Close") { onExpandedChange(false) }
                    // Close and Apply stay put; everything between them scrolls when space is short.
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                    ) {
                        PillActionRow(Icons.Filled.DashboardCustomize, "Cards") { onOpenPopup(ActivePopup.ADD_MODULE) }
                        PillActionRow(
                            icon = Icons.Filled.CenterFocusStrong,
                            label = if (snap.magneticEnabled) "Magnetic ON" else "Magnetic OFF",
                            accent = snap.magneticEnabled
                        ) { onToggleMagnetic() }
                        PillActionRow(
                            icon = Icons.Filled.GridOn,
                            label = if (snap.gridEnabled) "Grid ON" else "Grid OFF",
                            accent = snap.gridEnabled
                        ) { onToggleGrid() }
                        if (snap.gridEnabled) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                            ) {
                                GRID_STEP_OPTIONS_DP.forEach { step ->
                                    val selected = snap.gridStepDp.roundToInt() == step
                                    Text(
                                        text = "${step}dp",
                                        color = if (selected) Color(0xFF0A0F1A) else Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) Color(0xFF7DD3FC) else Color(0x28FFFFFF))
                                            .minimumInteractiveComponentSize()
                                            .clickable { onSetGridStepDp(step.toFloat()) }
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        PillActionRow(
                            icon = Icons.Filled.CropFree,
                            label = if (snap.showSafeAreaGuides) "Guides ON" else "Guides OFF",
                            accent = snap.showSafeAreaGuides
                        ) { onToggleGuides() }
                        PillActionRow(Icons.Filled.Wallpaper, "Background") { onOpenPopup(ActivePopup.BACKGROUND) }
                        PillActionRow(Icons.Filled.Palette, "Global Theme") { onOpenPopup(ActivePopup.THEME) }
                        PillActionRow(Icons.Filled.Layers, "Presets") { onOpenPopup(ActivePopup.PRESETS) }
                        PillActionRow(
                            icon = Icons.Filled.Shield,
                            label = "Touch Guard",
                            accent = LauncherOverlayTracker.isGuardConnected()
                        ) { onOpenPopup(ActivePopup.TOUCH_GUARD) }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PillCompactIcon(Icons.AutoMirrored.Filled.Undo, "Undo", enabled = state.canUndo, onClick = onUndo)
                            PillCompactIcon(Icons.AutoMirrored.Filled.Redo, "Redo", enabled = state.canRedo, onClick = onRedo)
                        }
                        if (state.displayProfile.isFoldable) {
                            val profileLabel = if (state.activeProfile == ScreenProfile.COMPACT) "Cover" else "Inner"
                            PillActionRow(Icons.Filled.DevicesFold, profileLabel, accent = true) {
                                onToggleFoldProfile()
                            }
                        }
                    }
                    PillActionRow(Icons.Filled.Check, "Apply", accent = true) { onApplyWallpaper() }
                }
            }
        }
    }
}

@Composable
private fun PillActionRow(
    icon: ImageVector,
    label: String,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    val tint = if (accent) Color(0xFF7DD3FC) else Color.White
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp, horizontal = 4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        Text(text = label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun PillCompactIcon(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val tint = if (enabled) Color.White else Color(0x55FFFFFF)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
    }
}
