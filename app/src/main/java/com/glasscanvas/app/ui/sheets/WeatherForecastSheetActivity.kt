package com.glasscanvas.app.ui.sheets

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.telemetry.DailyForecastItem
import com.glasscanvas.app.domain.model.ThemeConfig
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

object WeatherForecastFormatter {
    fun formatRange(item: DailyForecastItem, useFahrenheit: Boolean): String {
        val unit = if (useFahrenheit) "°F" else "°C"
        return "${item.tempMin.roundToInt()}$unit / ${item.tempMax.roundToInt()}$unit"
    }
}

class WeatherForecastSheetActivity : ComponentActivity() {
    private val app: GlassCanvasApp by lazy { application as GlassCanvasApp }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val activePreset by app.presetRepository.activePresetFlow.collectAsState(initial = null)
            val weatherState by app.weatherRepository.weatherFlow.collectAsState()
            val theme = activePreset?.theme ?: ThemeConfig()
            val snap = weatherState.snapshot

            TranslucentSheetScaffold(
                title = snap?.locationName ?: "Weather Forecast",
                theme = theme,
                onDismiss = { finish() },
                headerActionLabel = if (weatherState.isLoading) "Refreshing..." else "Refresh",
                onHeaderAction = {
                    val lat = snap?.latitude ?: DEFAULT_LAT
                    val lon = snap?.longitude ?: DEFAULT_LON
                    val name = snap?.locationName ?: DEFAULT_CITY
                    val useF = snap?.useFahrenheit ?: false
                    lifecycleScope.launch {
                        app.weatherRepository.fetchForecast(
                            latitude = lat,
                            longitude = lon,
                            locationName = name,
                            useFahrenheit = useF,
                            forceRefresh = true
                        )
                    }
                }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (snap != null) {
                        val unit = if (snap.useFahrenheit) "°F" else "°C"
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0x22FFFFFF), RoundedCornerShape(14.dp))
                                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(14.dp))
                                .padding(14.dp)
                        ) {
                            Text(
                                text = "${snap.temperature.roundToInt()}$unit • ${snap.condition.label}",
                                color = Color.White,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Feels like %.0f%s • Humidity %d%% • Wind %.0f",
                                    snap.apparentTemperature,
                                    unit,
                                    snap.humidityPercent,
                                    snap.windSpeed
                                ),
                                color = Color(0xCCFFFFFF),
                                fontSize = 12.sp
                            )
                        }

                        snap.daily.take(5).forEach { day ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0x18FFFFFF), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(text = day.dateIso, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(text = day.condition.label, color = Color(0xCCFFFFFF), fontSize = 12.sp)
                                Text(
                                    text = WeatherForecastFormatter.formatRange(day, snap.useFahrenheit),
                                    color = Color(theme.accentArgb.toInt()),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else {
                        Text(
                            text = weatherState.lastError ?: "Tap Refresh to load the 5-day Open-Meteo forecast.",
                            color = Color(0xCCFFFFFF),
                            fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 18.dp)
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val DEFAULT_LAT = 37.7749
        private const val DEFAULT_LON = -122.4194
        private const val DEFAULT_CITY = "San Francisco"
    }
}
