package com.glasscanvas.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType

@Composable
fun ModuleEditorPopup(
    module: ModuleInstance,
    onMutate: ((ModuleInstance) -> ModuleInstance) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassPopupContainer(
        title = "Edit ${module.type.name.replace('_', ' ')}",
        onDismiss = onDismiss,
        modifier = modifier
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ToggleRow(
                label = "Hide on Lock Screen",
                checked = module.hideOnLockScreen,
                onCheckedChange = { checked -> onMutate { it.copy(hideOnLockScreen = checked) } }
            )
            ToggleRow(
                label = "Show Card Border",
                checked = module.styleOverride.showBorder,
                onCheckedChange = { checked ->
                    onMutate { it.copy(styleOverride = it.styleOverride.copy(showBorder = checked)) }
                }
            )

            val alpha = module.styleOverride.customAlpha ?: 0.28f
            Text(text = "Custom Opacity: ${(alpha * 100).toInt()}%", color = Color.White, fontSize = 12.sp)
            Slider(
                value = alpha,
                onValueChange = { v ->
                    onMutate { it.copy(styleOverride = it.styleOverride.copy(customAlpha = v)) }
                },
                valueRange = 0.05f..0.95f
            )

            when (module.type) {
                ModuleType.CLOCK -> {
                    ToggleRow(
                        label = "24-Hour Clock",
                        checked = module.config.use24HourClock,
                        onCheckedChange = { v -> onMutate { it.copy(config = it.config.copy(use24HourClock = v)) } }
                    )
                    ToggleRow(
                        label = "Show Seconds",
                        checked = module.config.showSeconds,
                        onCheckedChange = { v -> onMutate { it.copy(config = it.config.copy(showSeconds = v)) } }
                    )
                }
                ModuleType.WEATHER -> {
                    OutlinedTextField(
                        value = module.config.weatherCity,
                        onValueChange = { city -> onMutate { it.copy(config = it.config.copy(weatherCity = city)) } },
                        label = { Text("City Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ToggleRow(
                        label = "Use Fahrenheit (°F)",
                        checked = module.config.useFahrenheit,
                        onCheckedChange = { v -> onMutate { it.copy(config = it.config.copy(useFahrenheit = v)) } }
                    )
                }
                ModuleType.SYSTEM_STATS, ModuleType.BATTERY_CARD -> {
                    ToggleRow(
                        label = "Show Wattage",
                        checked = module.config.showBatteryWattage,
                        onCheckedChange = { v -> onMutate { it.copy(config = it.config.copy(showBatteryWattage = v)) } }
                    )
                    ToggleRow(
                        label = "Show RAM",
                        checked = module.config.showRam,
                        onCheckedChange = { v -> onMutate { it.copy(config = it.config.copy(showRam = v)) } }
                    )
                    ToggleRow(
                        label = "Show Storage",
                        checked = module.config.showStorage,
                        onCheckedChange = { v -> onMutate { it.copy(config = it.config.copy(showStorage = v)) } }
                    )
                }
                ModuleType.APP_FOLDER -> {
                    OutlinedTextField(
                        value = module.config.folderName,
                        onValueChange = { name -> onMutate { it.copy(config = it.config.copy(folderName = name)) } },
                        label = { Text("Folder Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(text = label, color = Color.White, fontSize = 13.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
