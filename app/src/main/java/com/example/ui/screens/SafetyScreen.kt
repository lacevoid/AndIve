package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.SafetySettings
import com.example.ui.theme.EmeraldSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SafetyScreen(
    safetySettings: SafetySettings,
    accessibilityConnected: Boolean,
    activePackage: String,
    onUpdateSafety: ((SafetySettings) -> SafetySettings) -> Unit,
    onAddKeyword: (String) -> Unit,
    onRemoveKeyword: (String) -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var keywordInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 640.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Safety & Guardrails",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Local-first execution gates, physical takeover protection, and Android Accessibility bridge controls.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Accessibility Bridge Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    1.dp,
                    if (accessibilityConnected) EmeraldSecondary else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            Icon(
                                imageVector = Icons.Filled.AccessibilityNew,
                                contentDescription = "Accessibility Bridge",
                                tint = if (accessibilityConnected) EmeraldSecondary else MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Android Accessibility Bridge",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = if (accessibilityConnected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = if (accessibilityConnected) "ACTIVE" else "INACTIVE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (accessibilityConnected) EmeraldSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = if (accessibilityConnected) {
                            "Connected to OS Accessibility. Active window: $activePackage. Approved gestures can be dispatched across apps."
                        } else {
                            "Optional: Enable DeskDive Local Gesture Bridge in Android Accessibility Settings to dispatch approved taps and swipes across other apps."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = {
                            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_accessibility_settings_button")
                    ) {
                        Text("Open Accessibility Settings")
                    }
                }
            }

            // Guardrail Toggles
            SafetyToggleRow(
                icon = Icons.Filled.Security,
                title = "Strict Confirm Gate (All Actions)",
                subtitle = "Pause every pointer action behind local Approve / Reject confirmation.",
                checked = safetySettings.confirmGateAllActions,
                onCheckedChange = { enabled ->
                    onUpdateSafety { it.copy(confirmGateAllActions = enabled) }
                }
            )

            SafetyToggleRow(
                icon = Icons.Filled.Security,
                title = "Gate Destructive & High-Risk Actions",
                subtitle = "Intercept actions matching sensitive keywords or flagged high-risk by the model.",
                checked = safetySettings.confirmDestructiveOnly,
                onCheckedChange = { enabled ->
                    onUpdateSafety { it.copy(confirmDestructiveOnly = enabled) }
                }
            )

            SafetyToggleRow(
                icon = Icons.Filled.TouchApp,
                title = "Physical Takeover Guard",
                subtitle = "Touching the viewport during planning or execution immediately halts the agent.",
                checked = safetySettings.physicalTakeoverGuard,
                onCheckedChange = { enabled ->
                    onUpdateSafety { it.copy(physicalTakeoverGuard = enabled) }
                }
            )

            SafetyToggleRow(
                icon = Icons.Filled.VisibilityOff,
                title = "HUD Capture Exclusion",
                subtitle = "Exclude the DeskDive reticle overlay from screen frames sent to the vision model.",
                checked = safetySettings.hudCaptureExclusion,
                onCheckedChange = { enabled ->
                    onUpdateSafety { it.copy(hudCaptureExclusion = enabled) }
                }
            )

            SafetyToggleRow(
                icon = Icons.Filled.DarkMode,
                title = "Obsidian Dark HUD Theme",
                subtitle = "Use DeskDive high-contrast dark terminal theme.",
                checked = safetySettings.darkThemePreferred,
                onCheckedChange = { enabled ->
                    onUpdateSafety { it.copy(darkThemePreferred = enabled) }
                }
            )

            // Sensitive Keywords Policy
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Confirm Gate Keywords",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = keywordInput,
                            onValueChange = { keywordInput = it },
                            label = { Text("Add keyword (e.g. wipe)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                onAddKeyword(keywordInput)
                                keywordInput = ""
                            },
                            modifier = Modifier.testTag("add_keyword_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Add Keyword")
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        safetySettings.sensitiveKeywords.forEach { kw ->
                            InputChip(
                                selected = false,
                                onClick = { onRemoveKeyword(kw) },
                                label = { Text(kw) },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Remove $kw",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onResetDefaults,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Reset Safety Defaults")
            }
        }
    }
}

@Composable
private fun SafetyToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(text = title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
