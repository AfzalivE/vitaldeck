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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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

/**
 * Provider-agnostic Wearable Sync Hub.
 * Auto-detects installed companion apps (Gadgetbridge, OpenWatch, Fitbit, Health Sync,
 * Garmin Connect, Samsung Health, Zepp, Oura) and simplifies syncing into one clean flow.
 */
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

    val selected = status.selectedFlavor
    val selectedInstalled = selected in status.installedFlavors
    val supportsDirectBackgroundSync = selected.supportsDirectSync

    // Show all installed companion apps + primary well-known companion options (hiding niche variants unless installed)
    val primaryProviders = listOf(
        GadgetbridgeFlavor.OPENWATCH,
        GadgetbridgeFlavor.FITBIT,
        GadgetbridgeFlavor.HEALTH_SYNC,
        GadgetbridgeFlavor.MAINLINE,
        GadgetbridgeFlavor.GARMIN_CONNECT,
        GadgetbridgeFlavor.SAMSUNG_HEALTH,
        GadgetbridgeFlavor.ZEPP,
        GadgetbridgeFlavor.OURA
    )
    val displayedProviders = buildList {
        status.installedFlavors.forEach { if (it !in this) add(it) }
        if (selected !in this) add(selected)
        primaryProviders.forEach { if (it !in this) add(it) }
    }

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
                    text = "Wearable Sync Hub",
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

        // Primary Sync Action Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onTriggerSync(null) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = tokens.accentPrimary)
            ) {
                Icon(
                    imageVector = if (supportsDirectBackgroundSync) Icons.Rounded.Sync else Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                val actionLabel = when {
                    !status.isSupportedPlatform -> "Refresh HealthKit"
                    status.isSyncing -> "Syncing..."
                    supportsDirectBackgroundSync -> "Sync Watch Now"
                    else -> "Open ${selected.displayName}"
                }
                Text(actionLabel)
            }
            if (status.isSupportedPlatform && supportsDirectBackgroundSync && selectedInstalled) {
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
            // Companion App Selector (Provider-Agnostic)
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
                        Text("Companion Sync App", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                        IconButton(onClick = onRefreshFlavors, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Rescan", tint = tokens.accentPrimary, modifier = Modifier.size(18.dp))
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        displayedProviders.forEach { provider ->
                            val installed = provider in status.installedFlavors
                            FilterChip(
                                selected = selected == provider,
                                onClick = { onSelectFlavor(provider) },
                                colors = chipColors,
                                label = {
                                    Text(
                                        if (installed) "${provider.displayName} ✓" else provider.displayName,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }
                    Text(
                        text = when {
                            selectedInstalled && supportsDirectBackgroundSync ->
                                "${selected.displayName} is installed — supports direct background sync triggers"
                            selectedInstalled ->
                                "${selected.displayName} is installed — syncs your wearable into Health Connect"
                            else ->
                                "${selected.displayName} is not installed on this device"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )
                }
            }

            // Direct Background Auto-Sync & Device Controls (only for providers supporting background intent triggers)
            if (supportsDirectBackgroundSync) {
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
                                    "Trigger scheduled wearable syncs automatically in the background",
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
                        if (status.autoSync.enabled) {
                            val intervals = listOf(15 to "15m", 30 to "30m", 60 to "1h", 180 to "3h", 360 to "6h")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                intervals.forEach { (mins, label) ->
                                    FilterChip(
                                        selected = status.autoSync.intervalMinutes == mins,
                                        onClick = { onConfigureAutoSync(true, mins, status.autoSync.refreshHealthAfterSync) },
                                        colors = chipColors,
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Optional Paired Devices (MAC targets)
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
                            Text("Paired Devices (Optional)", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                            OutlinedButton(
                                onClick = { showAddDeviceForm = !showAddDeviceForm },
                                border = BorderStroke(1.dp, tokens.cardBorder)
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                        }

                        if (showAddDeviceForm) {
                            OutlinedTextField(
                                value = newDeviceName,
                                onValueChange = { newDeviceName = it },
                                label = { Text("Device Name (e.g. Garmin Forerunner)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = newDeviceMac,
                                onValueChange = { newDeviceMac = it },
                                label = { Text("Bluetooth MAC (e.g. AA:BB:CC:DD:EE:FF)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Button(
                                onClick = {
                                    if (newDeviceName.isNotBlank() && newDeviceMac.isNotBlank()) {
                                        onAddDevice(
                                            GadgetbridgeDevice(
                                                id = "dev_${Clock.System.now().toEpochMilliseconds()}",
                                                name = newDeviceName.trim(),
                                                macAddress = newDeviceMac.trim().uppercase()
                                            )
                                        )
                                        newDeviceName = ""
                                        newDeviceMac = ""
                                        showAddDeviceForm = false
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.accentPrimary)
                            ) {
                                Text("Save Device")
                            }
                        }

                        if (status.devices.isEmpty()) {
                            Text(
                                text = "Optional: add a watch MAC address to target a specific device, or leave empty to sync all paired devices.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        } else {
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
                                        Text(device.macAddress, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { onTriggerSync(device.macAddress) }, modifier = Modifier.size(34.dp)) {
                                            Icon(Icons.Rounded.Sync, contentDescription = "Sync device", tint = tokens.accentPrimary, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onTriggerConnect(device.macAddress) }, modifier = Modifier.size(34.dp)) {
                                            Icon(Icons.Rounded.Bluetooth, contentDescription = "Connect", tint = tokens.readinessColor, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onTriggerDisconnect(device.macAddress) }, modifier = Modifier.size(34.dp)) {
                                            Icon(Icons.Rounded.BluetoothDisabled, contentDescription = "Disconnect", tint = tokens.textMuted, modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onRemoveDevice(device.id) }, modifier = Modifier.size(34.dp)) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = tokens.heartColor, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Context-aware Setup Note
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = tokens.accentPrimary.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, tokens.accentPrimary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("How Wearable Sync Works", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                    val tipBody = when {
                        selected.isGadgetbridgeVariant ->
                            "Enable Sync Data under Settings → Developer options → Intent API in Gadgetbridge, and enable Health Connect export so synced metrics flow automatically into VitalDeck."
                        selected.providerFamily == "OpenWatch" ->
                            "Pair your watch or scale in OpenWatch and enable Health Connect sync. VitalDeck reads all synced metrics directly from Health Connect automatically."
                        selected.providerFamily == "Fitbit" ->
                            "Enable Health Connect inside Fitbit settings. Tap Open Fitbit above anytime to force a fresh watch sync — VitalDeck refreshes automatically when you return."
                        selected.providerFamily == "Health Sync" ->
                            "Configure Health Connect as your destination inside Health Sync. Health Sync runs automatically in the background, and VitalDeck pulls fresh data as soon as it lands."
                        else ->
                            "Enable Health Connect sync inside ${selected.displayName}. VitalDeck reads all metrics directly from Health Connect and refreshes automatically when you return."
                    }
                    Text(
                        text = tipBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )
                }
            }
        }

        // Recent Activity
        if (status.logs.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Recent Activity", style = MaterialTheme.typography.titleSmall, color = tokens.textSecondary)
                val now = Clock.System.now().toEpochMilliseconds()
                status.logs.take(5).forEach { log ->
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
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = if (log.isSuccess) tokens.readinessColor else tokens.heartColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(log.action, style = MaterialTheme.typography.labelMedium, color = tokens.textPrimary)
                            Text(log.detail, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
                        }
                        Text(
                            text = FormatUtils.formatRelativeTime(log.timestampEpochMillis, now),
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
