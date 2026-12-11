package com.glasscanvas.app.ui.sheets

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.telemetry.MediaPlaybackSnapshot
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.engine.BalLaunchHelper
import java.util.Locale

data class MediaHubSheetState(
    val title: String,
    val subtitle: String,
    val statusLabel: String,
    val playPauseLabel: String,
    val durationLabel: String?,
    val canControl: Boolean,
    val canOpenPlayer: Boolean
)

object MediaHubSheetMapper {
    fun map(snapshot: MediaPlaybackSnapshot): MediaHubSheetState {
        val title = snapshot.title.ifBlank {
            if (snapshot.hasActiveSession) "Unknown Track" else "No Active Media"
        }
        val subtitle = listOf(snapshot.artist, snapshot.album)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
            .ifBlank {
                if (snapshot.hasActiveSession) snapshot.packageName.ifBlank { "Active Session" }
                else "Start playback in any media app to control it here."
            }
        val statusLabel = when {
            !snapshot.hasActiveSession -> "Idle"
            snapshot.isPlaying -> "Playing"
            else -> "Paused"
        }
        val durationLabel = if (snapshot.durationMs > 0L) {
            "${formatDuration(snapshot.positionMs)} / ${formatDuration(snapshot.durationMs)}"
        } else {
            null
        }
        return MediaHubSheetState(
            title = title,
            subtitle = subtitle,
            statusLabel = statusLabel,
            playPauseLabel = if (snapshot.isPlaying) "Pause" else "Play",
            durationLabel = durationLabel,
            canControl = snapshot.hasActiveSession,
            canOpenPlayer = snapshot.packageName.isNotBlank()
        )
    }

    fun formatDuration(ms: Long): String {
        val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

class MediaHubSheetActivity : ComponentActivity() {
    private val app: GlassCanvasApp by lazy { application as GlassCanvasApp }

    override fun onStart() {
        super.onStart()
        app.telemetryHub.start()
        app.mediaSessionController.refreshActiveSession()
    }

    override fun onStop() {
        app.telemetryHub.stop()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val activePreset by app.presetRepository.activePresetFlow.collectAsState(initial = null)
            val telemetry by app.telemetryHub.snapshotFlow.collectAsState()
            val theme = activePreset?.theme ?: ThemeConfig()
            val accentColor = Color(theme.accentArgb.toInt())
            val media = telemetry.media
            val state = MediaHubSheetMapper.map(media)

            TranslucentSheetScaffold(
                title = "Media Hub",
                theme = theme,
                onDismiss = { finish() }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(164.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0x26FFFFFF))
                            .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(18.dp))
                    ) {
                        val art = media.albumArt
                        if (art != null) {
                            Image(
                                bitmap = art.asImageBitmap(),
                                contentDescription = state.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(164.dp)
                            )
                        } else {
                            Text(
                                text = "♫",
                                color = accentColor,
                                fontSize = 52.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.title,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = state.subtitle,
                            color = Color(0xCCFFFFFF),
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val metaLine = listOfNotNull(state.statusLabel, state.durationLabel)
                            .joinToString(" • ")
                        Text(
                            text = metaLine,
                            color = accentColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { app.mediaSessionController.skipToPrevious() },
                            enabled = state.canControl,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Prev", color = Color.White)
                        }
                        Button(
                            onClick = { app.mediaSessionController.playPause() },
                            enabled = state.canControl,
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Text(state.playPauseLabel, color = Color(0xFF0A0F1A), fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { app.mediaSessionController.skipToNext() },
                            enabled = state.canControl,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Next", color = Color.White)
                        }
                    }

                    if (state.canOpenPlayer) {
                        OutlinedButton(
                            onClick = { openPlayer(media.packageName) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Open Player", color = Color.White, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }

    private fun openPlayer(packageName: String) {
        if (packageName.isBlank()) return
        val launchIntent = app.quickDockResolver.buildLaunchIntent(packageName) ?: return
        if (BalLaunchHelper.startActivitySafely(this, launchIntent)) {
            finish()
        }
    }
}
