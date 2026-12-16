package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ActionType
import com.example.data.model.AgentStatus
import com.example.data.model.PlannedAction
import com.example.ui.theme.AmberTertiary
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.MonoMetricStyle
import com.example.viewmodel.SandboxState

@Composable
fun TelemetryStrip(
    status: AgentStatus,
    captureMs: Long,
    inferenceMs: Long,
    haltMs: Long,
    modelLabel: String,
    modifier: Modifier = Modifier
) {
    val statusColor by animateColorAsState(
        targetValue = when (status) {
            AgentStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
            AgentStatus.CAPTURING, AgentStatus.PLANNING -> CyanPrimary
            AgentStatus.AWAITING_CONFIRM -> AmberTertiary
            AgentStatus.EXECUTING, AgentStatus.COMPLETED -> EmeraldSecondary
            AgentStatus.HALTED, AgentStatus.ERROR -> CrimsonError
        },
        label = "statusColor"
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Text(
                        text = status.label,
                        style = MonoMetricStyle,
                        color = statusColor
                    )
                }
                Text(
                    text = modelLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricPill(
                    label = "CAPTURE",
                    value = if (captureMs > 0) "${captureMs}ms" else "--",
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = "INFER",
                    value = if (inferenceMs > 0) "${inferenceMs}ms" else "--",
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = "HALT",
                    value = if (haltMs > 0) "${haltMs}ms" else "--",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MonoMetricStyle,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun HudReticleOverlay(
    plannedAction: PlannedAction?,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "reticlePulse")
    val pulseRadius by infiniteTransition.animateFloat(
        initialValue = 18f,
        targetValue = 30f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseRadius"
    )

    val accent = when {
        plannedAction == null -> CyanPrimary
        plannedAction.isHighRisk -> AmberTertiary
        else -> CyanPrimary
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Subtle tactical HUD grid
            val stepX = w / 4f
            val stepY = h / 4f
            val gridColor = Color(0x1822D3EE)
            for (i in 1..3) {
                drawLine(gridColor, Offset(stepX * i, 0f), Offset(stepX * i, h), strokeWidth = 1f)
                drawLine(gridColor, Offset(0f, stepY * i), Offset(w, stepY * i), strokeWidth = 1f)
            }

            // Corner HUD brackets
            val bracketLen = 22.dp.toPx()
            val pad = 8.dp.toPx()
            val bracketColor = Color(0x8822D3EE)
            val strokeW = 2.dp.toPx()
            // Top-left
            drawLine(bracketColor, Offset(pad, pad), Offset(pad + bracketLen, pad), strokeW)
            drawLine(bracketColor, Offset(pad, pad), Offset(pad, pad + bracketLen), strokeW)
            // Top-right
            drawLine(bracketColor, Offset(w - pad, pad), Offset(w - pad - bracketLen, pad), strokeW)
            drawLine(bracketColor, Offset(w - pad, pad), Offset(w - pad, pad + bracketLen), strokeW)
            // Bottom-left
            drawLine(bracketColor, Offset(pad, h - pad), Offset(pad + bracketLen, h - pad), strokeW)
            drawLine(bracketColor, Offset(pad, h - pad), Offset(pad, h - pad - bracketLen), strokeW)
            // Bottom-right
            drawLine(bracketColor, Offset(w - pad, h - pad), Offset(w - pad - bracketLen, h - pad), strokeW)
            drawLine(bracketColor, Offset(w - pad, h - pad), Offset(w - pad, h - pad - bracketLen), strokeW)

            if (plannedAction != null && plannedAction.actionType != ActionType.DONE) {
                val cx = (plannedAction.xNorm / 1000f) * w
                val cy = (plannedAction.yNorm / 1000f) * h

                if (plannedAction.actionType == ActionType.SWIPE) {
                    val ex = (plannedAction.endXNorm / 1000f) * w
                    val ey = (plannedAction.endYNorm / 1000f) * h
                    drawLine(
                        color = accent,
                        start = Offset(cx, cy),
                        end = Offset(ex, ey),
                        strokeWidth = 3.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                    drawCircle(color = accent, radius = 7.dp.toPx(), center = Offset(ex, ey))
                }

                drawCircle(
                    color = accent.copy(alpha = 0.22f),
                    radius = pulseRadius.dp.toPx(),
                    center = Offset(cx, cy)
                )
                drawCircle(
                    color = accent,
                    radius = 15.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.5.dp.toPx())
                )
                drawLine(accent, Offset(cx - 22.dp.toPx(), cy), Offset(cx + 22.dp.toPx(), cy), 1.5.dp.toPx())
                drawLine(accent, Offset(cx, cy - 22.dp.toPx()), Offset(cx, cy + 22.dp.toPx()), 1.5.dp.toPx())
                drawCircle(color = Color.White, radius = 3.5.dp.toPx(), center = Offset(cx, cy))
            }
        }

        if (plannedAction != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp),
                shape = RoundedCornerShape(8.dp),
                color = Color(0xDD0B0F14),
                border = BorderStroke(1.dp, accent)
            ) {
                Text(
                    text = "${plannedAction.actionType.wireName} (${plannedAction.xNorm}, ${plannedAction.yNorm})",
                    style = MonoCodeStyle,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
fun ConfirmGateCard(
    action: PlannedAction,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer
        ),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.tertiary)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = "Local Confirm Gate Warning",
                    tint = MaterialTheme.colorScheme.tertiary
                )
                Text(
                    text = "LOCAL CONFIRM GATE",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }

            Text(
                text = "Intercepted ${action.actionType.wireName} on \"${action.targetLabel}\" at (${action.xNorm}, ${action.yNorm}).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )

            if (action.riskReason.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "Gate Policy",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = action.riskReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onReject,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("confirm_reject_button"),
                    border = BorderStroke(1.dp, CrimsonError),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonError)
                ) {
                    Text("Reject & Halt")
                }
                Button(
                    onClick = onApprove,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("confirm_approve_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldSecondary,
                        contentColor = Color(0xFF032419)
                    )
                ) {
                    Text("Approve & Run")
                }
            }
        }
    }
}

@Composable
fun SandboxTargetSurface(
    sandbox: SandboxState,
    onToggleWifi: () -> Unit,
    onToggleSync: () -> Unit,
    onToggleDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Fixed dark-slate mock device screen so Gemini Vision gets consistent high-contrast elements
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF131A24))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Mock OS Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Device Workspace",
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFFEAF1F8),
                fontWeight = FontWeight.Bold
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = if (sandbox.wifiEnabled) Color(0xFF0D382B) else Color(0xFF2D3B4E)
            ) {
                Text(
                    text = if (sandbox.wifiEnabled) "CONNECTED" else "OFFLINE",
                    style = MonoCodeStyle,
                    color = if (sandbox.wifiEnabled) EmeraldSecondary else Color(0xFF94A3B8),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Row 1: Wi-Fi Toggle (~y=240)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleWifi),
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF1C2634),
            border = BorderStroke(1.dp, Color(0xFF2B394C))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (sandbox.wifiEnabled) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                        contentDescription = "Wi-Fi",
                        tint = if (sandbox.wifiEnabled) CyanPrimary else Color(0xFF94A3B8)
                    )
                    Column {
                        Text("Wi-Fi Network", color = Color(0xFFEAF1F8), style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (sandbox.wifiEnabled) "Lab-5GHz Connected" else "Radio Disabled",
                            color = Color(0xFF94A3B8),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Switch(checked = sandbox.wifiEnabled, onCheckedChange = { onToggleWifi() })
            }
        }

        // Row 2: Auto-Sync Toggle (~y=380)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleSync),
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF1C2634),
            border = BorderStroke(1.dp, Color(0xFF2B394C))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Sync,
                        contentDescription = "Auto-Sync",
                        tint = if (sandbox.syncEnabled) EmeraldSecondary else Color(0xFF94A3B8)
                    )
                    Column {
                        Text("Auto-Sync", color = Color(0xFFEAF1F8), style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (sandbox.syncEnabled) "Background sync active" else "Manual sync only",
                            color = Color(0xFF94A3B8),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                Switch(checked = sandbox.syncEnabled, onCheckedChange = { onToggleSync() })
            }
        }

        // Row 3: Search Bar (~y=520)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF0E141C),
            border = BorderStroke(1.dp, Color(0xFF2B394C))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Search Box",
                    tint = CyanPrimary
                )
                Text(
                    text = sandbox.searchQuery.ifBlank { "Search workspace files..." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (sandbox.searchQuery.isBlank()) Color(0xFF64748B) else Color(0xFFEAF1F8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Row 4: Two Action Tiles (~y=690)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onToggleDiagnostics),
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF1C2634),
                border = BorderStroke(
                    1.dp,
                    if (sandbox.diagnosticsExpanded) CyanPrimary else Color(0xFF2B394C)
                )
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Analytics, contentDescription = "Diagnostics", tint = CyanPrimary)
                    Column {
                        Text("Diagnostics", style = MaterialTheme.typography.labelLarge, color = Color(0xFFEAF1F8))
                        Text(
                            if (sandbox.diagnosticsExpanded) "Open" else "Inspect",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF2E2210),
                border = BorderStroke(1.dp, AmberTertiary.copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Send, contentDescription = "Send Transfer", tint = AmberTertiary)
                    Column {
                        Text("Send \$250", style = MaterialTheme.typography.labelLarge, color = Color(0xFFFDE68A))
                        Text(
                            "Sent: ${sandbox.transferCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFCD34D)
                        )
                    }
                }
            }
        }

        // Row 5: Destructive Button (~y=855)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF3E1216),
            border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.8f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteForever,
                    contentDescription = "Delete Workspace Data",
                    tint = Color(0xFFFECACA),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Delete Workspace Data (${sandbox.workspaceResetCount})",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFFFECACA)
                )
            }
        }
    }
}
