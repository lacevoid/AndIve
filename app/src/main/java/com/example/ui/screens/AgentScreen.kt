package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TabletMac
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AgentStatus
import com.example.data.model.ModelProfileEntity
import com.example.data.model.SafetySettings
import com.example.ui.components.ConfirmGateCard
import com.example.ui.components.HudReticleOverlay
import com.example.ui.components.SandboxTargetSurface
import com.example.ui.components.TelemetryStrip
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.MonoCodeStyle
import com.example.viewmodel.AgentUiState
import com.example.viewmodel.TargetSource
import kotlinx.coroutines.launch

@Composable
fun AgentScreen(
    agentState: AgentUiState,
    activeProfile: ModelProfileEntity?,
    safetySettings: SafetySettings,
    accessibilityConnected: Boolean,
    onPromptChange: (String) -> Unit,
    onSelectTargetSource: (TargetSource) -> Unit,
    onPickGalleryImage: (android.net.Uri) -> Unit,
    onCameraBitmap: (Bitmap) -> Unit,
    onRunAgent: (captureProvider: suspend () -> Bitmap?) -> Unit,
    onEmergencyStop: () -> Unit,
    onPhysicalTakeover: () -> Unit,
    onApproveConfirm: () -> Unit,
    onRejectConfirm: () -> Unit,
    onToggleAccessibilityExec: (Boolean) -> Unit,
    onToggleSandboxWifi: () -> Unit,
    onToggleSandboxSync: () -> Unit,
    onToggleSandboxDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val targetGraphicsLayer = rememberGraphicsLayer()
    val fullGraphicsLayer = rememberGraphicsLayer()
    var showRawJson by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let { onPickGalleryImage(it) } }
    )

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview(),
        onResult = { bmp -> bmp?.let { onCameraBitmap(it) } }
    )

    val isRunning = agentState.status == AgentStatus.CAPTURING ||
        agentState.status == AgentStatus.PLANNING ||
        agentState.status == AgentStatus.EXECUTING

    val quickPrompts = listOf(
        "Toggle Wi-Fi off",
        "Turn on Auto-Sync",
        "Type deskdive into search",
        "Send \$250 transfer",
        "Delete workspace data"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(
            modifier = Modifier.widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Compact Hero HUD Header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(MaterialTheme.shapes.large)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_desk_hud_hero_1797431641849),
                    contentDescription = "DeskDive Tactical HUD Banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xE60B0F14), Color(0x990B0F14), Color(0x440B0F14))
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "DeskDive HUD",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = agentState.statusNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFBAE6FD),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (accessibilityConnected) Color(0xCC0D382B) else Color(0xCC19222E),
                        border = BorderStroke(
                            1.dp,
                            if (accessibilityConnected) EmeraldSecondary else Color(0xFF2D3B4E)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AccessibilityNew,
                                contentDescription = "Accessibility Bridge Status",
                                tint = if (accessibilityConnected) EmeraldSecondary else Color(0xFF94A3B8),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (accessibilityConnected) "OS BRIDGE" else "SANDBOX",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (accessibilityConnected) EmeraldSecondary else Color(0xFFCBD5E1)
                            )
                        }
                    }
                }
            }

            // Telemetry Strip
            TelemetryStrip(
                status = agentState.status,
                captureMs = agentState.captureMs,
                inferenceMs = agentState.inferenceMs,
                haltMs = agentState.haltMs,
                modelLabel = activeProfile?.modelName ?: "gemini-4-hydrogen"
            )

            // Confirm Gate Banner (when high-risk action is paused)
            AnimatedVisibility(visible = agentState.pendingConfirmAction != null) {
                agentState.pendingConfirmAction?.let { pending ->
                    ConfirmGateCard(
                        action = pending,
                        onApprove = onApproveConfirm,
                        onReject = onRejectConfirm
                    )
                }
            }

            // Error Alert
            AnimatedVisibility(visible = agentState.errorMessage != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                ) {
                    Text(
                        text = agentState.errorMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Target Source Selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = agentState.targetSource == TargetSource.SANDBOX,
                    onClick = { onSelectTargetSource(TargetSource.SANDBOX) },
                    label = { Text("Sandbox") },
                    leadingIcon = {
                        Icon(Icons.Filled.TabletMac, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.testTag("source_sandbox_chip")
                )
                FilterChip(
                    selected = agentState.targetSource == TargetSource.GALLERY,
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    label = { Text("Pick Screenshot") },
                    leadingIcon = {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.testTag("pick_image_button")
                )
                FilterChip(
                    selected = agentState.targetSource == TargetSource.CAMERA,
                    onClick = { cameraLauncher.launch(null) },
                    label = { Text("Camera") },
                    leadingIcon = {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.testTag("camera_capture_button")
                )
            }

            // Target Viewport with Capture-Excluded HUD Overlay & Physical Takeover Detector
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.86f)
                    .pointerInput(isRunning, safetySettings.physicalTakeoverGuard) {
                        if (isRunning && safetySettings.physicalTakeoverGuard) {
                            detectTapGestures(
                                onPress = {
                                    onPhysicalTakeover()
                                }
                            )
                        }
                    },
                shape = MaterialTheme.shapes.large,
                color = Color(0xFF0E141C),
                border = BorderStroke(
                    1.5.dp,
                    if (isRunning) CyanPrimary else MaterialTheme.colorScheme.outline
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            fullGraphicsLayer.record {
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(fullGraphicsLayer)
                        }
                ) {
                    // Inner Target Surface Layer (recorded cleanly without HUD when hudCaptureExclusion = true)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                targetGraphicsLayer.record {
                                    this@drawWithContent.drawContent()
                                }
                                drawLayer(targetGraphicsLayer)
                            }
                    ) {
                        when (agentState.targetSource) {
                            TargetSource.SANDBOX -> {
                                SandboxTargetSurface(
                                    sandbox = agentState.sandbox,
                                    onToggleWifi = onToggleSandboxWifi,
                                    onToggleSync = onToggleSandboxSync,
                                    onToggleDiagnostics = onToggleSandboxDiagnostics
                                )
                            }
                            TargetSource.GALLERY, TargetSource.CAMERA -> {
                                val bmp = agentState.importedBitmap
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Target Screen Frame",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "No image selected. Tap Pick Screenshot or Camera.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color(0xFF94A3B8)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Click-through Visual HUD Overlay (excluded from capture when hudCaptureExclusion is true)
                    HudReticleOverlay(plannedAction = agentState.lastAction)
                }
            }

            if (agentState.targetSource == TargetSource.SANDBOX) {
                Text(
                    text = agentState.sandbox.lastSandboxEvent,
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Optional Accessibility OS Execution Switch (visible when Accessibility Service is connected)
            if (accessibilityConnected) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Dispatch via OS Accessibility",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Sends approved taps/swipes to system screen",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = agentState.executeViaAccessibility,
                            onCheckedChange = onToggleAccessibilityExec
                        )
                    }
                }
            }

            // Prompt Input & Quick Command Chips
            OutlinedTextField(
                value = agentState.promptText,
                onValueChange = onPromptChange,
                label = { Text("Agent Goal / Instruction") },
                placeholder = { Text("e.g. Toggle Wi-Fi off, or Test Confirm Gate") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("prompt_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickPrompts.forEach { preset ->
                    FilterChip(
                        selected = agentState.promptText == preset,
                        onClick = { onPromptChange(preset) },
                        label = { Text(preset, maxLines = 1) }
                    )
                }
            }

            // Run Agent + Emergency Stop Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        onRunAgent {
                            if (agentState.targetSource != TargetSource.SANDBOX && agentState.importedBitmap != null) {
                                agentState.importedBitmap
                            } else {
                                try {
                                    val layer = if (safetySettings.hudCaptureExclusion) targetGraphicsLayer else fullGraphicsLayer
                                    layer.toImageBitmap().asAndroidBitmap()
                                } catch (_: Exception) {
                                    agentState.importedBitmap
                                }
                            }
                        }
                    },
                    enabled = !isRunning,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("run_agent_button"),
                    contentPadding = PaddingValues(horizontal = 16.dp)
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Planning...")
                    } else {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Run DeskDive")
                    }
                }

                Button(
                    onClick = {
                        scope.launch { onEmergencyStop() }
                    },
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("emergency_stop_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonError,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp)
                ) {
                    Icon(Icons.Filled.Stop, contentDescription = "Emergency Stop")
                    Spacer(Modifier.width(6.dp))
                    Text("STOP")
                }
            }

            // Planned Action Reasoning & Raw JSON Inspector
            agentState.lastAction?.let { action ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Last Planned Step: ${action.actionType.wireName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            OutlinedButton(
                                onClick = { showRawJson = !showRawJson },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Filled.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (showRawJson) "Hide JSON" else "JSON")
                            }
                        }
                        Text(
                            text = "${action.targetLabel} — ${action.reasoning}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        AnimatedVisibility(visible = showRawJson) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = action.rawJson,
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
