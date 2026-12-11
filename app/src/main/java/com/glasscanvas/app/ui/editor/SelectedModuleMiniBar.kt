package com.glasscanvas.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlipToBack
import androidx.compose.material.icons.filled.FlipToFront
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glasscanvas.app.domain.model.ModuleInstance

@Composable
fun SelectedModuleMiniBar(
    module: ModuleInstance,
    onEdit: () -> Unit,
    onBringForward: () -> Unit,
    onSendBackward: () -> Unit,
    onToggleLock: () -> Unit,
    onNudge: (Float, Float) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .background(Color(0xE6000000), RoundedCornerShape(18.dp))
            .border(1.25.dp, Color.White, RoundedCornerShape(18.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            MiniBarButton(Icons.Filled.Edit, "Edit", onClick = onEdit)
            MiniBarButton(Icons.Filled.FlipToFront, "Up", onClick = onBringForward)
            MiniBarButton(Icons.Filled.FlipToBack, "Down", onClick = onSendBackward)
            MiniBarButton(
                icon = if (module.locked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                label = if (module.locked) "Locked" else "Lock",
                tint = if (module.locked) Color(0xFFFBBF24) else Color.White,
                onClick = onToggleLock
            )
            MiniBarButton(Icons.Filled.ContentCopy, "Copy", onClick = onDuplicate)
            MiniBarButton(Icons.Filled.Delete, "Delete", tint = Color(0xFFF87171), onClick = onDelete)
        }

        if (!module.locked) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(text = "1dp", color = Color(0xB3FFFFFF), fontSize = 10.sp)
                NudgeIcon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Left") { onNudge(-1f, 0f) }
                NudgeIcon(Icons.Filled.KeyboardArrowUp, "Up") { onNudge(0f, -1f) }
                NudgeIcon(Icons.Filled.KeyboardArrowDown, "Down") { onNudge(0f, 1f) }
                NudgeIcon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Right") { onNudge(1f, 0f) }
            }
        }
    }
}

@Composable
private fun MiniBarButton(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick, modifier = Modifier.size(34.dp)) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        }
        Text(text = label, color = tint, fontSize = 9.sp)
    }
}

@Composable
private fun NudgeIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(28.dp)) {
        Icon(icon, contentDescription = description, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}
