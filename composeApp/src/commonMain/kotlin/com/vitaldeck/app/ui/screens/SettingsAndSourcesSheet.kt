package com.vitaldeck.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vitaldeck.app.domain.model.DashboardConfig
import com.vitaldeck.app.domain.model.HealthPermissionState
import com.vitaldeck.app.domain.model.HealthPlatform
import com.vitaldeck.app.domain.model.HistorySyncStatus
import com.vitaldeck.app.domain.model.ThemeMode
import com.vitaldeck.app.domain.model.VisualPreset
import com.vitaldeck.app.ui.theme.LocalVitalDeckTokens

@Composable
fun SettingsAndSourcesContent(
    config: DashboardConfig,
    platform: HealthPlatform,
    permissionState: HealthPermissionState,
    hasFullHistoryAccess: Boolean = true,
    hasBackgroundSyncAccess: Boolean = true,
    historySyncStatus: HistorySyncStatus = HistorySyncStatus(),
    onClose: () -> Unit,
    onApplyPreset: (VisualPreset, Boolean) -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onToggleCompactSpacing: (Boolean) -> Unit,
    onToggleDemoMode: (Boolean) -> Unit,
    onRequestHealthPermissions: () -> Unit,
    onRequestFullHistory: () -> Unit = {},
    onSyncHistoryNow: (Boolean) -> Unit = {},
    onOpenPlatformHealthSettings: () -> Unit,
    onReopenOnboarding: () -> Unit,
    onOpenGadgetbridgeHub: () -> Unit,
    onResetLayout: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    var replaceTabsOnPreset by remember { mutableStateOf(true) }
    val isConnected = permissionState == HealthPermissionState.GRANTED ||
        permissionState == HealthPermissionState.PARTIAL

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Appearance & Data Sources", style = MaterialTheme.typography.headlineSmall, color = tokens.textPrimary)
                Text("Customize visual presets, Health Connect/HealthKit, and wearable sync", style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = tokens.textSecondary)
            }
        }

        // Health Data Source Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = tokens.cardElevated,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, tint = tokens.readinessColor)
                    Column {
                        Text(platform.displayName, style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                        Text(
                            text = when {
                                config.demoModeEnabled -> "Demo Mode enabled — displaying sample data"
                                permissionState == HealthPermissionState.GRANTED && hasFullHistoryAccess && hasBackgroundSyncAccess ->
                                    "Connected — full history & automatic background sync active"
                                permissionState == HealthPermissionState.GRANTED && hasFullHistoryAccess ->
                                    "Connected — full history enabled (allow background sync below)"
                                permissionState == HealthPermissionState.GRANTED ->
                                    "Connected — tap below to unlock history older than 30 days"
                                permissionState == HealthPermissionState.PARTIAL -> "Partially connected — grant remaining metrics"
                                permissionState == HealthPermissionState.NOT_GRANTED -> "Not connected — tap below to grant read access"
                                permissionState == HealthPermissionState.NEEDS_INSTALL -> "Health Connect needs installation or update"
                                else -> "Unavailable on this device"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onRequestHealthPermissions,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.readinessColor)
                    ) {
                        Text("Connect ${platform.displayName}")
                    }
                    OutlinedButton(
                        onClick = onOpenPlatformHealthSettings,
                        border = BorderStroke(1.dp, tokens.cardBorder)
                    ) {
                        Text("Settings")
                    }
                }
                if (!config.demoModeEnabled && isConnected && (!hasFullHistoryAccess || !hasBackgroundSyncAccess)) {
                    Button(
                        onClick = onRequestFullHistory,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accentPrimary)
                    ) {
                        Text(
                            when {
                                !hasFullHistoryAccess && !hasBackgroundSyncAccess -> "Allow Past Data & Background Sync"
                                !hasFullHistoryAccess -> "Unlock All-Time History (>30 days)"
                                else -> "Enable Background History Sync"
                            }
                        )
                    }
                }

                // On-device Background History Archive status & controls
                if (!config.demoModeEnabled && isConnected) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.cardBackground,
                        border = BorderStroke(0.8.dp, tokens.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "On-Device History Archive",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (historySyncStatus.isBusy) {
                                        "${historySyncStatus.progressPercent}%"
                                    } else if (hasBackgroundSyncAccess) {
                                        "Auto 6h"
                                    } else {
                                        "Foreground"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accentPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = when {
                                    historySyncStatus.statusDetail.isNotBlank() -> historySyncStatus.statusDetail
                                    historySyncStatus.daysImported > 0 && historySyncStatus.dateSpanLabel.isNotBlank() ->
                                        "${historySyncStatus.daysImported} days cached (${historySyncStatus.dateSpanLabel}) for instant charts & AI trends"
                                    historySyncStatus.daysImported > 0 ->
                                        "${historySyncStatus.daysImported} days cached locally"
                                    else -> "Imports multi-year history in the background for instant charts & AI baselines"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                            if (historySyncStatus.isBusy) {
                                LinearProgressIndicator(
                                    progress = { (historySyncStatus.progressPercent / 100f).coerceIn(0.05f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = tokens.accentPrimary,
                                    trackColor = tokens.accentPrimary.copy(alpha = 0.16f)
                                )
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onSyncHistoryNow(false) },
                                        modifier = Modifier.weight(1f),
                                        border = BorderStroke(1.dp, tokens.cardBorder)
                                    ) {
                                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Sync Changes")
                                    }
                                    OutlinedButton(
                                        onClick = { onSyncHistoryNow(true) },
                                        modifier = Modifier.weight(1f),
                                        border = BorderStroke(1.dp, tokens.cardBorder)
                                    ) {
                                        Text("Full Re-Import")
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Demo Mode", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                        Text(
                            "Preview dashboards and history with sample telemetry",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                    }
                    Switch(
                        checked = config.demoModeEnabled,
                        onCheckedChange = onToggleDemoMode
                    )
                }
                OutlinedButton(
                    onClick = onReopenOnboarding,
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, tokens.cardBorder)
                ) {
                    Text("Open Setup Onboarding")
                }
            }
        }

        // Wearable Sync Hub shortcut
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = tokens.cardElevated,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Watch, contentDescription = null, tint = tokens.accentPrimary)
                    Column {
                        Text("Wearable Sync Hub", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                        Text("OpenWatch, Fitbit, Health Sync, Gadgetbridge & more", style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                    }
                }
                OutlinedButton(onClick = onOpenGadgetbridgeHub) {
                    Text("Configure")
                }
            }
        }

        // Visual Presets (Garmin / Apple / Google)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = tokens.cardElevated,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = tokens.accentPrimary)
                    Text("Design & Layout Presets", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Also load preset's curated tabs & cards",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = replaceTabsOnPreset,
                        onCheckedChange = { replaceTabsOnPreset = it }
                    )
                }

                VisualPreset.entries.forEach { preset ->
                    val selected = config.visualPreset == preset
                    Surface(
                        onClick = { onApplyPreset(preset, replaceTabsOnPreset) },
                        shape = RoundedCornerShape(14.dp),
                        color = tokens.cardBackground,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 0.8.dp,
                            color = if (selected) tokens.accentPrimary else tokens.cardBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = if (selected) "${preset.displayName} • Active" else preset.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) tokens.accentPrimary else tokens.textPrimary
                            )
                            Text(preset.subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                        }
                    }
                }

                Text("Theme Mode", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = config.themeMode == mode,
                            onClick = { onSelectThemeMode(mode) },
                            label = { Text(mode.displayName) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Compact telemetry spacing", style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
                    Switch(
                        checked = config.compactSpacing,
                        onCheckedChange = onToggleCompactSpacing
                    )
                }
            }
        }

        // Reset button
        OutlinedButton(
            onClick = onResetLayout,
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, tokens.cardBorder)
        ) {
            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Reset Active Preset to Default Layout")
        }

        Spacer(Modifier.height(24.dp))
    }
}
