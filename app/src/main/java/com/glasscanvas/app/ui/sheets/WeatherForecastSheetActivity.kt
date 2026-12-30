package com.glasscanvas.app.ui.sheets

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.glasscanvas.app.GlassCanvasApp
import com.glasscanvas.app.data.telemetry.DailyForecastItem
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType
import com.glasscanvas.app.domain.model.PresetConfig
import com.glasscanvas.app.domain.model.ScreenProfile
import com.glasscanvas.app.domain.model.ThemeConfig
import com.glasscanvas.app.engine.ForegroundOverlayTracker
import com.glasscanvas.app.engine.GlassWallpaperService
import com.glasscanvas.app.engine.WeatherSymbolRenderer
import com.glasscanvas.app.ui.editor.WeatherCityPickerSection
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

object WeatherForecastFormatter {
    fun formatRange(item: DailyForecastItem, useFahrenheit: Boolean): String {
        val unit = if (useFahrenheit) "°F" else "°C"
        return "${item.tempMin.roundToInt()}$unit / ${item.tempMax.roundToInt()}$unit"
    }

    fun resolveWeatherModule(
        preset: PresetConfig?,
        moduleId: String?,
        profileName: String?
    ): ModuleInstance? {
        if (preset == null) return null
        val profile = runCatching { ScreenProfile.valueOf(profileName.orEmpty()) }
            .getOrDefault(ScreenProfile.COMPACT)
        if (!moduleId.isNullOrBlank()) {
            return preset.modulesFor(profile).firstOrNull { it.id == moduleId }
                ?: preset.compactModules.firstOrNull { it.id == moduleId }
                ?: preset.expandedModules.firstOrNull { it.id == moduleId }
        }
        return preset.modulesFor(profile).firstOrNull { it.type == ModuleType.WEATHER }
            ?: preset.compactModules.firstOrNull { it.type == ModuleType.WEATHER }
            ?: preset.expandedModules.firstOrNull { it.type == ModuleType.WEATHER }
    }
}

class WeatherForecastSheetActivity : ComponentActivity() {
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

        val moduleId = intent.getStringExtra(GlassWallpaperService.EXTRA_MODULE_ID)
        val profileName = intent.getStringExtra(GlassWallpaperService.EXTRA_PROFILE)
        val originX = intent.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_X, 0.5f)
        val originY = intent.getFloatExtra(GlassWallpaperService.EXTRA_ORIGIN_Y, 0.5f)

        setContent {
            val activePreset by app.presetRepository.activePresetFlow.collectAsState(initial = null)
            val weatherState by app.weatherRepository.weatherFlow.collectAsState()
            val theme = activePreset?.theme ?: ThemeConfig()
            val snap = weatherState.snapshot
            val module = WeatherForecastFormatter.resolveWeatherModule(activePreset, moduleId, profileName)
            val hasConfiguredCoords = module?.config?.weatherLat != null && module.config.weatherLon != null
            var showLocationPicker by remember { mutableStateOf(false) }
            val scope = rememberCoroutineScope()
            val accentColor = SheetColors.of(theme).accent

            TranslucentSheetScaffold(
                title = snap?.locationName
                    ?: module?.config?.weatherCity?.takeIf { it.isNotBlank() }
                    ?: "Weather Forecast",
                theme = theme,
                onDismiss = { finishWithoutWindowTransition() },
                originXFraction = originX,
                originYFraction = originY,
                headerActionLabel = if (showLocationPicker) {
                    "Done"
                } else if (weatherState.isLoading) {
                    "Refreshing..."
                } else {
                    "Refresh"
                },
                onHeaderAction = {
                    if (showLocationPicker) {
                        showLocationPicker = false
                    } else {
                        val lat = module?.config?.weatherLat ?: snap?.latitude
                        val lon = module?.config?.weatherLon ?: snap?.longitude
                        val name = module?.config?.weatherCity?.takeIf { it.isNotBlank() }
                            ?: snap?.locationName.orEmpty()
                        val useF = module?.config?.useFahrenheit ?: snap?.useFahrenheit ?: false
                        if (lat != null && lon != null) {
                            lifecycleScope.launch {
                                app.weatherRepository.fetchForecast(
                                    latitude = lat,
                                    longitude = lon,
                                    locationName = name,
                                    useFahrenheit = useF,
                                    forceRefresh = true
                                )
                            }
                        } else if (name.isNotBlank()) {
                            lifecycleScope.launch {
                                val first = app.weatherRepository.searchCities(name)?.firstOrNull()
                                if (first != null) {
                                    app.weatherRepository.fetchForecast(
                                        latitude = first.latitude,
                                        longitude = first.longitude,
                                        locationName = first.name,
                                        useFahrenheit = useF,
                                        forceRefresh = true
                                    )
                                } else {
                                    showLocationPicker = true
                                }
                            }
                        } else {
                            showLocationPicker = true
                        }
                    }
                }
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (hasConfiguredCoords) {
                                "City: ${module.config.weatherCity.ifBlank { snap?.locationName ?: "Custom" }}"
                            } else {
                                "No city selected"
                            },
                            color = sheetInk(0xCC / 255f),
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showLocationPicker = !showLocationPicker }) {
                            Text(
                                text = if (showLocationPicker) "Hide Location" else "Change Location",
                                color = accentColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (showLocationPicker || (!hasConfiguredCoords && snap == null)) {
                        WeatherCityPickerSection(
                            currentCity = module?.config?.weatherCity.orEmpty(),
                            weatherRepository = app.weatherRepository,
                            locationResolver = app.locationResolver,
                            accentColor = accentColor,
                            onLocationSelected = { cityName, lat, lon ->
                                val preset = activePreset
                                val useF = module?.config?.useFahrenheit ?: false
                                if (preset != null && module != null) {
                                    val profile = runCatching { ScreenProfile.valueOf(profileName.orEmpty()) }
                                        .getOrDefault(ScreenProfile.COMPACT)
                                    val updatedModules = preset.modulesFor(profile).map { m ->
                                        if (m.id == module.id) {
                                            m.copy(
                                                config = m.config.copy(
                                                    weatherCity = cityName,
                                                    weatherLat = lat,
                                                    weatherLon = lon
                                                )
                                            )
                                        } else {
                                            m
                                        }
                                    }
                                    val updatedPreset = preset
                                        .withModules(profile, updatedModules)
                                        .copy(updatedAtEpochMs = System.currentTimeMillis())
                                    scope.launch {
                                        if (app.presetRepository.savePreset(updatedPreset) == null) showSaveFailed()
                                    }
                                }
                                lifecycleScope.launch {
                                    app.weatherRepository.fetchForecast(
                                        latitude = lat,
                                        longitude = lon,
                                        locationName = cityName,
                                        useFahrenheit = useF,
                                        forceRefresh = true
                                    )
                                }
                                showLocationPicker = false
                            }
                        )
                    }

                    if (snap != null) {
                        val unit = if (snap.useFahrenheit) "°F" else "°C"
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(sheetInk(0x22 / 255f), RoundedCornerShape(14.dp))
                                .border(1.dp, sheetInk(0x33 / 255f), RoundedCornerShape(14.dp))
                                .padding(14.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${snap.temperature.roundToInt()}$unit • ${snap.condition.label}",
                                    color = sheetInk(),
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
                                    color = sheetInk(0xCC / 255f),
                                    fontSize = 12.sp
                                )
                            }
                            Canvas(modifier = Modifier.size(56.dp)) {
                                drawIntoCanvas { canvas ->
                                    WeatherSymbolRenderer.drawSymbol(
                                        canvas = canvas.nativeCanvas,
                                        iconKey = snap.condition.iconKey,
                                        cx = size.width / 2f,
                                        cy = size.height / 2f,
                                        radius = size.minDimension * 0.44f,
                                        accentArgb = theme.accentArgb.toInt(),
                                        primaryArgb = theme.textPrimaryArgb.toInt()
                                    )
                                }
                            }
                        }

                        weatherState.lastError?.let { error ->
                            Text(text = error, color = sheetInk(0xCC / 255f), fontSize = 12.sp)
                        }

                        snap.daily.take(5).forEach { day ->
                            FlowRow(
                                itemVerticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(sheetInk(0x18 / 255f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Text(text = day.dateIso, color = sheetInk(), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    text = day.condition.label,
                                    color = sheetInk(0xCC / 255f),
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                                Text(
                                    text = WeatherForecastFormatter.formatRange(day, snap.useFahrenheit),
                                    color = accentColor,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else if (!showLocationPicker && hasConfiguredCoords) {
                        Text(
                            text = weatherState.lastError ?: "Tap Refresh to load the 5-day Open-Meteo forecast.",
                            color = sheetInk(0xCC / 255f),
                            fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                }
            }
        }
    }
}
