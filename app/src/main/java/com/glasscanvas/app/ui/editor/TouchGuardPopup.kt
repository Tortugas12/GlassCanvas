package com.glasscanvas.app.ui.editor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.engine.LauncherOverlayTracker
import com.glasscanvas.app.engine.TouchGuardDiagnostics
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun TouchGuardPopup(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var diagnostics by remember { mutableStateOf(LauncherOverlayTracker.diagnosticsSnapshot()) }

    LaunchedEffect(Unit) {
        while (true) {
            diagnostics = LauncherOverlayTracker.diagnosticsSnapshot()
            delay(500L)
        }
    }

    GlassPopupContainer(title = "Touch Guard", onDismiss = onDismiss, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Layer 1: Automatic zero-permission WallpaperService.Engine guards
            TouchGuardSectionCard(
                title = "Layer 1 • Automatic Wallpaper Guard",
                badgeText = "Active",
                badgeColor = Color(0xFF34D399)
            ) {
                Text(
                    text = "Always on with 0ms home-screen tap delay. Blocks taps while the launcher zooms the wallpaper out, while scrolling pages, while the keyboard is open, or inside system-bar gesture edges.",
                    color = Color(0xCCFFFFFF),
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
                DiagnosticsReadoutRow(
                    diagnostics = diagnostics,
                    onResetPeakZoom = {
                        LauncherOverlayTracker.resetZoomDiagnostics()
                        diagnostics = LauncherOverlayTracker.diagnosticsSnapshot()
                    }
                )
            }

            // Layer 2: Opt-in OneUI App Drawer Guard (Accessibility Service)
            val l2Connected = diagnostics.isAccessibilityGuardConnected
            TouchGuardSectionCard(
                title = "Layer 2 • One UI App Drawer Guard",
                badgeText = if (l2Connected) "Active" else "Optional",
                badgeColor = if (l2Connected) Color(0xFF34D399) else Color(0xFFFBBF24)
            ) {
                Text(
                    text = "Recommended for Samsung One UI. Authoritatively blocks bleed-through taps in the App Drawer, Home Folders, Finder, Edge Panel, and Quick Panel even when animations are reduced—while keeping home taps instant.",
                    color = Color(0xCCFFFFFF),
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
                Text(
                    text = "Privacy: read-only window & container ID check. Never reads text input, passwords, or notifications.",
                    color = Color(0x99FFFFFF),
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0x18FFFFFF), RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Detected state: ${diagnostics.stateReason}",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (diagnostics.detectedHomePackage.isNotBlank()) {
                        Text(
                            text = "Home launcher: ${diagnostics.detectedHomePackage}",
                            color = Color(0xAAFFFFFF),
                            fontSize = 10.sp
                        )
                    }
                }

                Button(
                    onClick = { openAccessibilitySettings(context) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF7DD3FC),
                        contentColor = Color(0xFF0A0F18)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (l2Connected) {
                            "Manage in Accessibility Settings"
                        } else {
                            "Enable GlassCanvas Home Screen Guard"
                        },
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                }

                if (!l2Connected) {
                    OutlinedButton(
                        onClick = { openAppDetailsSettings(context) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "App Info (Allow Restricted Settings)",
                            color = Color.White,
                            fontSize = 11.sp
                        )
                    }
                    Text(
                        text = "Tip for sideloaded installs: if Android grays out the toggle in Installed Apps, open App Info -> 3-dot menu -> Allow restricted settings first.",
                        color = Color(0x88FFFFFF),
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    )
                }
            }

            // Lock Screen Policy
            TouchGuardSectionCard(
                title = "Lock Screen Protection",
                badgeText = "Active",
                badgeColor = Color(0xFF7DD3FC)
            ) {
                Text(
                    text = "Only non-sensitive cards (Media controls, Weather, Clock, Battery, System Stats) respond on the lock screen. Notifications, Calendar, Quick Dock, Folders, Shortcuts, and Search stay locked.",
                    color = Color(0xCCFFFFFF),
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
private fun TouchGuardSectionCard(
    title: String,
    badgeText: String,
    badgeColor: Color,
    content: @Composable () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0x16FFFFFF), RoundedCornerShape(14.dp))
            .border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .background(badgeColor.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                    .border(1.dp, badgeColor.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badgeText,
                    color = badgeColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        content()
    }
}

@Composable
private fun DiagnosticsReadoutRow(
    diagnostics: TouchGuardDiagnostics,
    onResetPeakZoom: () -> Unit
) {
    val lastZoomStr = String.format(Locale.US, "%.2f", diagnostics.lastObservedZoom)
    val peakZoomStr = String.format(Locale.US, "%.2f", diagnostics.peakObservedZoom)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0x18FFFFFF), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = "Zoom live: $lastZoomStr  •  Peak: $peakZoomStr",
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "Reset",
            softWrap = false,
            color = Color(0xFF7DD3FC),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clickable(onClick = onResetPeakZoom)
                .padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }
}

private fun openAccessibilitySettings(context: Context) {
    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun openAppDetailsSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
