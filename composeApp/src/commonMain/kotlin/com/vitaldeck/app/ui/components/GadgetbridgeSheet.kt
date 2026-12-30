package com.vitaldeck.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.vitaldeck.app.domain.model.GadgetbridgeDataType
import com.vitaldeck.app.domain.model.GadgetbridgeDevice
import com.vitaldeck.app.domain.model.GadgetbridgeFlavor
import com.vitaldeck.app.domain.model.GadgetbridgeStatus
import com.vitaldeck.app.ui.theme.LocalVitalDeckTokens
import kotlinx.datetime.Clock

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GadgetbridgeHubContent(
    status: GadgetbridgeStatus,
    onClose: () -> Unit,
    onRefreshFlavors: () -> Unit,
    onSelectFlavor: (GadgetbridgeFlavor) -> Unit,
    onUpdateDataTypes: (Set<GadgetbridgeDataType>) -> Unit,
    onAddDevice: (GadgetbridgeDevice) -> Unit,
    onRemoveDevice: (String) -> Unit,
    onTriggerSync: (String?) -> Unit,
    onTriggerConnect: (String) -> Unit,
    onTriggerDisconnect: (String) -> Unit,
    onTriggerDbExport: () -> Unit,
    onTriggerZipExport: () -> Unit,
    onConfigureAutoSync: (Boolean, Int, Boolean) -> Unit,
    onOpenGadgetbridge: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    var newDeviceName by remember { mutableStateOf("") }
    var newDeviceMac by remember { mutableStateOf("") }
    var showAddDeviceForm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Gadgetbridge Sync Hub",
                    style = MaterialTheme.typography.headlineSmall,
                    color = tokens.textPrimary
                )
                Text(
                    text = status.lastSyncMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = tokens.textSecondary)
            }
        }

        // Primary trigger bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onTriggerSync(null) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = tokens.accentPrimary)
            ) {
                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (status.isSupportedPlatform) "Sync All Gadgets" else "Refresh HealthKit")
            }
            if (status.isSupportedPlatform) {
                OutlinedButton(
                    onClick = onOpenGadgetbridge,
                    border = BorderStroke(1.dp, tokens.cardBorder)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open")
                }
            }
        }

        val chipColors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = tokens.accentPrimary.copy(alpha = 0.22f),
            selectedLabelColor = tokens.accentPrimary,
            labelColor = tokens.textSecondary
        )

        if (status.isSupportedPlatform) {
            // Export actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onTriggerDbExport,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, tokens.cardBorder)
                ) {
                    Icon(Icons.Rounded.Storage, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export DB", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onTriggerZipExport,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, tokens.cardBorder)
                ) {
                    Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export ZIP", maxLines = 1)
                }
            }

            // Package Flavor picker
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tokens.cardElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Gadgetbridge Package", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                        IconButton(onClick = onRefreshFlavors, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Rescan", tint = tokens.accentPrimary, modifier = Modifier.size(18.dp))
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        GadgetbridgeFlavor.entries.forEach { flavor ->
                            val installed = flavor in status.installedFlavors
                            FilterChip(
                                selected = status.selectedFlavor == flavor,
                                onClick = { onSelectFlavor(flavor) },
                                colors = chipColors,
                                label = {
                                    Text(
                                        if (installed) "${flavor.displayName} ✓" else flavor.displayName,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                    Text(
                        text = if (status.selectedFlavor in status.installedFlavors) {
                            "${status.selectedFlavor.displayName} is installed and ready"
                        } else {
                            "${status.selectedFlavor.displayName} is not installed on this device"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )
                }
            }

            // Metrics to Sync
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tokens.cardElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Metrics to Sync", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                        Text(
                            text = "${status.selectedDataTypes.size} selected",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.accentPrimary
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        GadgetbridgeDataType.entries.forEach { type ->
                            val selected = type in status.selectedDataTypes
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = if (selected) {
                                        status.selectedDataTypes - type
                                    } else {
                                        status.selectedDataTypes + type
                                    }
                                    onUpdateDataTypes(next)
                                },
                                colors = chipColors,
                                label = { Text(type.displayName, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            // Background Auto-Sync (WorkManager)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tokens.cardElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Background Auto-Sync", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                            Text(
                                "Automatically sync wearable data on a schedule in the background",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary
                            )
                        }
                        Switch(
                            checked = status.autoSync.enabled,
                            onCheckedChange = { enabled ->
                                onConfigureAutoSync(
                                    enabled,
                                    status.autoSync.intervalMinutes,
                                    status.autoSync.refreshHealthAfterSync
                                )
                            }
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(15, 30, 60, 180, 360).forEach { mins ->
                            val label = if (mins < 60) "${mins}m" else "${mins / 60}h"
                            FilterChip(
                                selected = status.autoSync.intervalMinutes == mins,
                                onClick = {
                                    onConfigureAutoSync(
                                        status.autoSync.enabled,
                                        mins,
                                        status.autoSync.refreshHealthAfterSync
                                    )
                                },
                                colors = chipColors,
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Auto-refresh Health Connect on sync finish",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = status.autoSync.refreshHealthAfterSync,
                            onCheckedChange = { refresh ->
                                onConfigureAutoSync(
                                    status.autoSync.enabled,
                                    status.autoSync.intervalMinutes,
                                    refresh
                                )
                            }
                        )
                    }
                }
            }

            // Saved Devices (MAC addresses for targeted sync / BT connect)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tokens.cardElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Paired Wearable Targets", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                        OutlinedButton(onClick = { showAddDeviceForm = !showAddDeviceForm }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add MAC")
                        }
                    }

                    if (showAddDeviceForm) {
                        OutlinedTextField(
                            value = newDeviceName,
                            onValueChange = { newDeviceName = it },
                            label = { Text("Device Name (e.g. Garmin Fenix / Amazfit)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newDeviceMac,
                            onValueChange = { newDeviceMac = it },
                            label = { Text("Bluetooth MAC (e.g. AA:BB:CC:11:22:33)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                if (newDeviceName.isNotBlank()) {
                                    onAddDevice(
                                        GadgetbridgeDevice(
                                            id = "dev_${Clock.System.now().toEpochMilliseconds()}",
                                            name = newDeviceName.trim(),
                                            macAddress = newDeviceMac.trim().uppercase(),
                                            deviceTypeLabel = "Custom Gadget"
                                        )
                                    )
                                    newDeviceName = ""
                                    newDeviceMac = ""
                                    showAddDeviceForm = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Device")
                        }
                    }

                    status.devices.forEach { device ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.cardBackground)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(device.name, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                                Text(
                                    text = device.macAddress.ifBlank { "Broadcasts to all connected devices" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textMuted
                                )
                            }
                            Row {
                                if (device.macAddress.isNotBlank()) {
                                    IconButton(onClick = { onTriggerConnect(device.macAddress) }) {
                                        Icon(Icons.Rounded.Bluetooth, contentDescription = "Connect", tint = tokens.accentPrimary, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { onTriggerDisconnect(device.macAddress) }) {
                                        Icon(Icons.Rounded.BluetoothDisabled, contentDescription = "Disconnect", tint = tokens.textMuted, modifier = Modifier.size(18.dp))
                                    }
                                }
                                IconButton(onClick = { onTriggerSync(device.macAddress.ifBlank { null }) }) {
                                    Icon(Icons.Rounded.Sync, contentDescription = "Sync device", tint = tokens.readinessColor, modifier = Modifier.size(18.dp))
                                }
                                if (status.devices.size > 1) {
                                    IconButton(onClick = { onRemoveDevice(device.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = tokens.heartColor, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Setup checklist
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tokens.cardElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Gadgetbridge Setup Checklist", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                    Text(
                        "1. In Gadgetbridge, open Settings → Developer options → Intent API and enable Sync, Export, and Bluetooth intents.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                    Text(
                        "2. Enable Health Connect integration in Gadgetbridge so synced watch metrics appear automatically in VitalDeck.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                }
            }
        }

        // Sync Event Log
        if (status.logs.isNotEmpty()) {
            HorizontalDivider(color = tokens.cardBorder)
            Text("Recent Sync Activity", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
            val now = Clock.System.now().toEpochMilliseconds()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                status.logs.take(8).forEach { log ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(tokens.cardElevated)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (log.isSuccess) tokens.readinessColor else tokens.heartColor,
                            modifier = Modifier.size(15.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(log.action, style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
                            Text(log.detail, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                        }
                        Text(
                            FormatUtils.formatRelativeTime(log.timestampEpochMillis, now),
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}
