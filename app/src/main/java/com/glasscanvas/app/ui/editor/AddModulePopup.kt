package com.glasscanvas.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.domain.model.ModuleType

@Composable
fun GlassPopupContainer(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth(0.90f)
            .background(Color(0xD60A0F18), RoundedCornerShape(22.dp))
            .border(1.dp, Color.White, RoundedCornerShape(22.dp))
            .padding(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
        ) {
            Text(text = title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            TextButton(onClick = onDismiss) {
                Text(text = "Done", color = Color(0xFF7DD3FC), fontWeight = FontWeight.SemiBold)
            }
        }
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            content()
        }
    }
}

@Composable
fun AddModulePopup(
    onAddModule: (ModuleType) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val entries = listOf(
        ModuleType.CLOCK to "Clock & Date",
        ModuleType.WEATHER to "Weather (Open-Meteo)",
        ModuleType.SYSTEM_STATS to "System Stats (CPU/RAM/Storage)",
        ModuleType.BATTERY_CARD to "Battery Ring & Wattage",
        ModuleType.MEDIA_PLAYER to "Media Player Controls",
        ModuleType.NOTIFICATIONS to "Notifications Feed",
        ModuleType.QUICK_DOCK to "Quick Dock",
        ModuleType.APP_FOLDER to "App Folder",
        ModuleType.WEB_SHORTCUTS to "Web / LAN Shortcuts",
        ModuleType.CALENDAR_DATE to "Calendar Day Card"
    )
    GlassPopupContainer(title = "Add Module", onDismiss = onDismiss, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            entries.forEach { (type, label) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0x22FFFFFF), RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(12.dp))
                        .clickable { onAddModule(type) }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text(text = label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(text = "+", color = Color(0xFF7DD3FC), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
