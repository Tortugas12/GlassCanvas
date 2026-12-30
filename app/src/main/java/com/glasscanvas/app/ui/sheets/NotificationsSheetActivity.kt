package com.glasscanvas.app.ui.sheets

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.telemetry.NotificationGroup
import com.glasscanvas.app.data.telemetry.NotificationItem
import com.glasscanvas.app.data.telemetry.NotificationStore
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.engine.BalLaunchHelper
import com.glasscanvas.app.engine.ForegroundOverlayTracker
import com.glasscanvas.app.engine.GlassWallpaperService
import com.glasscanvas.app.ui.editor.ApplyWallpaperHelper

object NotificationSheetReducer {
    fun toggleExpanded(expandedPackages: Set<String>, packageName: String): Set<String> =
        if (packageName in expandedPackages) expandedPackages - packageName else expandedPackages + packageName
}

class NotificationsSheetActivity : ComponentActivity() {
    private val app: GlassCanvasApp by lazy { application as GlassCanvasApp }

    override fun onResume() {
        super.onResume()
        ForegroundOverlayTracker.onOverlayResumed(System.identityHashCode(this))
    }

    override fun onPause() {
        ForegroundOverlayTracker.onOverlayPaused(System.identityHashCode(this))
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val originX = intent.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_X, 0.5f)
        val originY = intent.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_Y, 0.5f)

        setContent {
            val activePreset by app.presetRepository.activePresetFlow.collectAsState(initial = null)
            val groups by NotificationStore.groupsFlow.collectAsState()
            val connected by NotificationStore.isConnectedFlow.collectAsState()
            val theme = activePreset?.theme ?: ThemeConfig()

            TranslucentSheetScaffold(
                title = "Notifications",
                theme = theme,
                onDismiss = { finishWithoutWindowTransition() },
                originXFraction = originX,
                originYFraction = originY,
                headerActionLabel = if (groups.isNotEmpty()) "Clear All" else null,
                onHeaderAction = { NotificationStore.clearAll() }
            ) {
                if (!connected) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Notification access is not enabled yet.",
                            color = sheetInk(0xCC / 255f),
                            fontSize = 14.sp
                        )
                        Button(
                            onClick = { ApplyWallpaperHelper.openNotificationListenerSettings(this@NotificationsSheetActivity) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Enable Notification Access")
                        }
                    }
                } else if (groups.isEmpty()) {
                    Text(
                        text = "You're all caught up.",
                        color = sheetInk(0xB3 / 255f),
                        fontSize = 14.sp,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    NotificationGroupsList(
                        groups = groups,
                        onOpenItem = ::openNotification,
                        onDismissItem = { NotificationStore.dismissOne(it.key) },
                        onDismissGroup = { NotificationStore.dismissGroup(it.packageName) }
                    )
                }
            }
        }
    }

    private fun openNotification(item: NotificationItem) {
        val intent = NotificationStore.getContentIntent(item.key)
        val launched = if (intent != null) {
            BalLaunchHelper.sendPendingIntent(intent)
        } else {
            app.quickDockResolver.buildLaunchIntent(item.packageName)?.let {
                BalLaunchHelper.startActivitySafely(this, it)
            } ?: false
        }
        if (launched) finish()
    }
}

@Composable
private fun NotificationGroupsList(
    groups: List<NotificationGroup>,
    onOpenItem: (NotificationItem) -> Unit,
    onDismissItem: (NotificationItem) -> Unit,
    onDismissGroup: (NotificationGroup) -> Unit
) {
    var expanded by remember { mutableStateOf(groups.take(2).map { it.packageName }.toSet()) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(groups, key = { it.packageName }) { group ->
            val isExpanded = group.packageName in expanded
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(sheetInk(0x1F / 255f), RoundedCornerShape(14.dp))
                    .border(1.dp, sheetInk(0x33 / 255f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expanded = NotificationSheetReducer.toggleExpanded(expanded, group.packageName) }
                ) {
                    Text(
                        text = "${group.appLabel} (${group.count})",
                        color = sheetInk(),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { onDismissGroup(group) }) {
                        Text(text = "Clear", color = sheetTone(Color(0xFFF87171)), fontSize = 12.sp, softWrap = false)
                    }
                }

                if (isExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        group.items.forEach { item ->
                            val dismissState = rememberSwipeToDismissBoxState()
                            if (dismissState.currentValue != SwipeToDismissBoxValue.Settled && item.isClearable) {
                                onDismissItem(item)
                            }
                            SwipeToDismissBox(
                                state = dismissState,
                                enableDismissFromStartToEnd = item.isClearable,
                                enableDismissFromEndToStart = item.isClearable,
                                backgroundContent = {}
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0x28000000), RoundedCornerShape(10.dp))
                                        .clickable { onOpenItem(item) }
                                        .padding(10.dp)
                                ) {
                                    if (item.title.isNotBlank()) {
                                        Text(text = item.title, color = sheetInk(), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                    }
                                    if (item.text.isNotBlank()) {
                                        Text(text = item.text, color = sheetInk(0xCC / 255f), fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
