package com.glasscanvas.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.domain.model.ModuleInstance
import com.glasscanvas.app.domain.model.ModuleType

internal val ADDABLE_CARDS = listOf(
    ModuleType.CLOCK to "Clock & Date",
    ModuleType.WEATHER to "Weather (Open-Meteo)",
    ModuleType.SYSTEM_STATS to "System Stats (Battery/RAM/Storage)",
    ModuleType.BATTERY_CARD to "Battery Ring & Wattage",
    ModuleType.MEDIA_PLAYER to "Media Player Controls",
    ModuleType.NOTIFICATIONS to "Notifications Feed",
    ModuleType.QUICK_DOCK to "Quick Dock",
    ModuleType.APP_FOLDER to "App Folder",
    ModuleType.WEB_SHORTCUTS to "Web Shortcuts",
    ModuleType.CALENDAR_DATE to "Calendar Day Card",
    ModuleType.GLOBAL_SEARCH to "Global Search Bar"
)

@Composable
fun GlassPopupContainer(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .imePadding()
            .systemBarsPadding()
            .fillMaxWidth(0.92f)
            .heightIn(max = 620.dp)
            .background(Color(0xE00A0F18), RoundedCornerShape(22.dp))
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
            Text(
                text = title,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDismiss) {
                Text(text = "Done", color = Color(0xFF7DD3FC), fontWeight = FontWeight.SemiBold, softWrap = false)
            }
        }
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            content()
        }
    }
}

@Composable
fun AddModulePopup(
    activeModules: List<ModuleInstance>,
    onAddModule: (ModuleType) -> Unit,
    onRemoveModule: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    GlassPopupContainer(title = "Manage Cards", onDismiss = onDismiss, modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (activeModules.isNotEmpty()) {
                Text(
                    text = "Active Cards (${activeModules.size})",
                    color = Color(0xCCFFFFFF),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                activeModules.forEach { mod ->
                    val label = mod.styleOverride.customTitle?.takeIf { it.isNotBlank() }
                        ?: mod.config.title.takeIf { it.isNotBlank() }
                        ?: mod.type.name.replace('_', ' ')
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0x18FFFFFF), RoundedCornerShape(12.dp))
                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = label,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { onRemoveModule(mod.id) },
                            modifier = Modifier.clearAndSetSemantics {
                                role = Role.Button
                                contentDescription = "Remove $label"
                                onClick { onRemoveModule(mod.id); true }
                            }
                        ) {
                            Text(text = "×", color = Color(0xFFF87171), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Text(
                text = "Add Card",
                color = Color(0xCCFFFFFF),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp)
            )
            ADDABLE_CARDS.forEach { (type, label) ->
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
                    Text(
                        text = label,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(text = "+", color = Color(0xFF7DD3FC), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
