package com.glasscanvas.app.ui.editor

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.data.telemetry.GeocodingCity
import com.glasscanvas.app.data.telemetry.LocationResolver
import com.glasscanvas.app.data.telemetry.WeatherRepository
import com.glasscanvas.app.ui.sheets.sheetInk
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun WeatherCityPickerSection(
    currentCity: String,
    weatherRepository: WeatherRepository,
    locationResolver: LocationResolver,
    accentColor: Color,
    onLocationSelected: (cityName: String, lat: Double, lon: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember(currentCity) { mutableStateOf(currentCity) }
    var results by remember { mutableStateOf<List<GeocodingCity>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var isUnreachable by remember { mutableStateOf(false) }
    var isLocating by remember { mutableStateOf(false) }
    var locationHint by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val resolveCurrent: () -> Unit = {
        scope.launch {
            isLocating = true
            locationHint = null
            val resolved = locationResolver.resolveCurrentLocation()
            isLocating = false
            if (resolved != null) {
                query = resolved.cityName
                results = emptyList()
                hasSearched = false
                onLocationSelected(resolved.cityName, resolved.latitude, resolved.longitude)
            } else {
                locationHint = "Location unavailable — search a city above"
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            resolveCurrent()
        } else {
            locationHint = "Location unavailable — search a city above"
        }
    }

    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.length < 2 || trimmed == currentCity.trim()) {
            results = emptyList()
            isSearching = false
            hasSearched = false
            return@LaunchedEffect
        }
        isSearching = true
        delay(300L)
        val found = weatherRepository.searchCities(trimmed)
        results = found.orEmpty()
        isUnreachable = found == null
        isSearching = false
        hasSearched = true
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = {
                query = it
                locationHint = null
            },
            label = { Text("Search city") },
            singleLine = true,
            trailingIcon = {
                if (isSearching) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )

        if (hasSearched && !isSearching && results.isEmpty() && query.trim().length >= 2) {
            Text(
                text = if (isUnreachable) {
                    "Can't search right now. Check your internet connection."
                } else {
                    "No matching cities"
                },
                color = sheetInk(0x99 / 255f),
                fontSize = 12.sp
            )
        }

        if (results.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                results.forEach { city ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(sheetInk(0x18 / 255f), RoundedCornerShape(10.dp))
                            .border(1.dp, sheetInk(0x28 / 255f), RoundedCornerShape(10.dp))
                            .clickable {
                                query = city.name
                                results = emptyList()
                                hasSearched = false
                                locationHint = null
                                onLocationSelected(city.name, city.latitude, city.longitude)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = city.displayLabel,
                            color = sheetInk(),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Select",
                            color = accentColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        Button(
            enabled = !isLocating,
            onClick = {
                if (locationResolver.hasCoarseLocationPermission()) {
                    resolveCurrent()
                } else {
                    permissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isLocating) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = sheetInk(),
                    modifier = Modifier.size(16.dp)
                )
            } else {
                Text("Use Current Location")
            }
        }

        locationHint?.let { hint ->
            Text(
                text = hint,
                color = sheetInk(0xCC / 255f),
                fontSize = 12.sp
            )
        }
    }
}
