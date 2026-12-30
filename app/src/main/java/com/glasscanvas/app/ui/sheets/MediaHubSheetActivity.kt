package com.glasscanvas.app.ui.sheets

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.prefs.EditorDisplayPrefsSnapshot
import com.glasscanvas.app.data.telemetry.MediaPlaybackSnapshot
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.engine.BalLaunchHelper
import com.glasscanvas.app.engine.ForegroundOverlayTracker
import com.glasscanvas.app.engine.GlassWallpaperService
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class MediaHubSheetState(
    val title: String,
    val subtitle: String,
    val statusLabel: String,
    val playPauseLabel: String,
    val durationLabel: String?,
    val canControl: Boolean,
    val canPlayPause: Boolean,
    val canOpenPlayer: Boolean
)

object MediaHubSheetMapper {
    fun map(snapshot: MediaPlaybackSnapshot): MediaHubSheetState {
        val hasSelectedPackage = snapshot.packageName.isNotBlank()
        val title = snapshot.title.ifBlank {
            when {
                snapshot.hasActiveSession -> "Unknown Track"
                hasSelectedPackage -> snapshot.packageName
                else -> "No Active Media"
            }
        }
        val subtitle = listOf(snapshot.artist, snapshot.album)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
            .ifBlank {
                when {
                    snapshot.hasActiveSession -> snapshot.packageName.ifBlank { "Active Session" }
                    hasSelectedPackage -> "Ready to play"
                    else -> "Select a media app above or start playback to control it here."
                }
            }
        val statusLabel = when {
            snapshot.hasActiveSession && snapshot.isPlaying -> "Playing"
            snapshot.hasActiveSession -> "Paused"
            hasSelectedPackage -> "Ready"
            else -> "Idle"
        }
        val durationLabel = if (snapshot.durationMs > 0L) {
            "${formatDuration(snapshot.positionMs)} / ${formatDuration(snapshot.durationMs)}"
        } else null
        return MediaHubSheetState(
            title = title,
            subtitle = subtitle,
            statusLabel = statusLabel,
            playPauseLabel = if (snapshot.isPlaying) "Pause" else "Play",
            durationLabel = durationLabel,
            canControl = snapshot.hasActiveSession,
            canPlayPause = snapshot.hasActiveSession || hasSelectedPackage,
            canOpenPlayer = hasSelectedPackage
        )
    }

    fun formatDuration(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }
}

class MediaHubSheetActivity : ComponentActivity() {
    private val app: GlassCanvasApp by lazy { application as GlassCanvasApp }

    override fun onStart() {
        super.onStart()
        app.telemetryHub.start()
        app.mediaSessionController.refreshActiveSession()
    }

    override fun onResume() {
        super.onResume()
        ForegroundOverlayTracker.onOverlayResumed(System.identityHashCode(this))
    }

    override fun onPause() {
        ForegroundOverlayTracker.onOverlayPaused(System.identityHashCode(this))
        super.onPause()
    }

    override fun onStop() {
        app.telemetryHub.stop()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val originX = intent.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_X, 0.5f)
        val originY = intent.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_Y, 0.5f)

        setContent {
            val activePreset by app.presetRepository.activePresetFlow.collectAsState(initial = null)
            val telemetry by app.telemetryHub.snapshotFlow.collectAsState()
            val prefs by app.displayPreferences.snapshotFlow.collectAsState(initial = EditorDisplayPrefsSnapshot())
            val theme = activePreset?.theme ?: ThemeConfig()
            val accentColor = SheetColors.of(theme).accent
            val media = telemetry.media
            val state = MediaHubSheetMapper.map(media)

            var showManageDialog by remember { mutableStateOf(false) }
            var tickerPositionMs by remember(media.positionMs, media.durationMs, media.isPlaying, media.lastPositionUpdateElapsedMs) {
                mutableLongStateOf(media.interpolatedPositionMs(SystemClock.elapsedRealtime()))
            }
            var isScrubbing by remember { mutableStateOf(false) }
            var scrubPositionMs by remember { mutableLongStateOf(0L) }

            LaunchedEffect(media.isPlaying, media.positionMs, media.durationMs, media.lastPositionUpdateElapsedMs) {
                tickerPositionMs = media.interpolatedPositionMs(SystemClock.elapsedRealtime())
                while (media.isPlaying && media.durationMs > 0L) {
                    delay(500L)
                    tickerPositionMs = media.interpolatedPositionMs(SystemClock.elapsedRealtime())
                }
            }

            val mediaApps = remember(prefs.pinnedMediaPackages, prefs.hiddenMediaPackages, media.packageName) {
                val activePkgs = app.mediaSessionController.activeSessionPackages() +
                    setOfNotNull(media.packageName.takeIf { it.isNotBlank() })
                app.installedMediaAppScanner.scanInstalledMediaApps(
                    pinned = prefs.pinnedMediaPackages,
                    hidden = prefs.hiddenMediaPackages,
                    activePackages = activePkgs
                )
            }

            TranslucentSheetScaffold(
                title = "Media Hub",
                theme = theme,
                onDismiss = { finishWithoutWindowTransition() },
                originXFraction = originX,
                originYFraction = originY
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        items(mediaApps, key = { it.packageName }) { appInfo ->
                            val selected = appInfo.packageName == media.packageName
                            Text(
                                text = appInfo.displayName,
                                color = if (selected) accentColor else sheetInk(),
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) accentColor.copy(alpha = 0.28f) else sheetInk(0x1E / 255f))
                                    .border(1.dp, if (selected) accentColor else sheetInk(0x38 / 255f), RoundedCornerShape(14.dp))
                                    .clickable {
                                        lifecycleScope.launch {
                                            app.displayPreferences.setLastMediaPackage(appInfo.packageName)
                                            app.mediaSessionController.switchToPackage(appInfo.packageName)
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                        item(key = "manage_sources") {
                            Text(
                                text = "Manage",
                                color = accentColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(sheetInk(0x16 / 255f))
                                    .border(1.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                                    .clickable { showManageDialog = true }
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(152.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(sheetInk(0x26 / 255f))
                            .border(1.dp, sheetInk(0x40 / 255f), RoundedCornerShape(18.dp))
                    ) {
                        val art = media.albumArt
                        if (art != null) {
                            Image(
                                bitmap = art.asImageBitmap(),
                                contentDescription = state.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(152.dp)
                            )
                        } else {
                            Text(text = "♫", color = accentColor, fontSize = 48.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.title,
                            color = sheetInk(),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = state.subtitle,
                            color = sheetInk(0xCC / 255f),
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOfNotNull(state.statusLabel, state.durationLabel).joinToString(" • "),
                            color = accentColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (media.durationMs > 0L) {
                        val shownPositionMs = if (isScrubbing) scrubPositionMs else tickerPositionMs
                        val durationFloat = media.durationMs.toFloat().coerceAtLeast(1f)
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Slider(
                                value = shownPositionMs.toFloat().coerceIn(0f, durationFloat),
                                onValueChange = { value ->
                                    isScrubbing = true
                                    scrubPositionMs = value.toLong().coerceIn(0L, media.durationMs)
                                },
                                onValueChangeFinished = {
                                    val targetMs = scrubPositionMs
                                    isScrubbing = false
                                    tickerPositionMs = targetMs
                                    app.mediaSessionController.seekTo(targetMs)
                                },
                                valueRange = 0f..durationFloat,
                                enabled = state.canControl,
                                colors = SliderDefaults.colors(
                                    thumbColor = accentColor,
                                    activeTrackColor = accentColor,
                                    inactiveTrackColor = sheetInk(0x38 / 255f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp)
                            ) {
                                Text(
                                    text = MediaHubSheetMapper.formatDuration(shownPositionMs),
                                    color = sheetInk(0xCC / 255f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = MediaHubSheetMapper.formatDuration(media.durationMs),
                                    color = sheetInk(0x99 / 255f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val transportColors = ButtonDefaults.outlinedButtonColors(
                            contentColor = sheetInk(),
                            disabledContentColor = sheetInk(0x55 / 255f)
                        )
                        OutlinedButton(
                            onClick = { app.mediaSessionController.skipToPrevious() },
                            enabled = state.canControl,
                            colors = transportColors,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous Track",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        OutlinedButton(
                            onClick = { app.mediaSessionController.seekBy(-15_000L) },
                            enabled = state.canControl,
                            colors = transportColors,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "-15s",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                        Button(
                            onClick = { app.mediaSessionController.playPause() },
                            enabled = state.canPlayPause || media.packageName.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1.35f)
                        ) {
                            Icon(
                                imageVector = if (media.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = state.playPauseLabel,
                                tint = LocalSheetColors.current.onAccent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        OutlinedButton(
                            onClick = { app.mediaSessionController.seekBy(15_000L) },
                            enabled = state.canControl,
                            colors = transportColors,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "+15s",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = { app.mediaSessionController.skipToNext() },
                            enabled = state.canControl,
                            colors = transportColors,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next Track",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    if (state.canOpenPlayer) {
                        OutlinedButton(
                            onClick = { openPlayer(media.packageName) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Open Player", color = sheetInk(), fontWeight = FontWeight.SemiBold) }
                    }
                }
            }

            if (showManageDialog) {
                val installedApps = remember { app.quickDockResolver.listLaunchableApps() }
                MediaSourceManagerDialog(
                    visibleApps = mediaApps,
                    hiddenPackages = prefs.hiddenMediaPackages,
                    installedApps = installedApps,
                    accentColor = Color(theme.accentArgb.toInt()),
                    onUpdatePinned = { updated -> lifecycleScope.launch { app.displayPreferences.setPinnedMediaPackages(updated) } },
                    onUpdateHidden = { updated -> lifecycleScope.launch { app.displayPreferences.setHiddenMediaPackages(updated) } },
                    onDismiss = { showManageDialog = false }
                )
            }
        }
    }

    private fun openPlayer(packageName: String) {
        if (packageName.isBlank()) return
        val launchIntent = app.quickDockResolver.buildLaunchIntent(packageName) ?: return
        if (BalLaunchHelper.startActivitySafely(this, launchIntent)) {
            finishWithoutWindowTransition()
        }
    }
}
