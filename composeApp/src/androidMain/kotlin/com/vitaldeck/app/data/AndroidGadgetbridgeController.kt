package com.vitaldeck.app.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.vitaldeck.app.domain.model.AutoSyncConfig
import com.vitaldeck.app.domain.model.GadgetbridgeDataType
import com.vitaldeck.app.domain.model.GadgetbridgeDevice
import com.vitaldeck.app.domain.model.GadgetbridgeFlavor
import com.vitaldeck.app.domain.model.GadgetbridgeIntentContract
import com.vitaldeck.app.domain.model.GadgetbridgeStatus
import com.vitaldeck.app.domain.model.SyncLogEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Triggers Gadgetbridge's native device sync and Bluetooth connection commands via
 * Gadgetbridge's Intent API without pulling raw data directly from Gadgetbridge.
 */
class AndroidGadgetbridgeController(
    private val context: Context
) : GadgetbridgeController {

    private val prefs = context.getSharedPreferences(GadgetbridgeSyncWorker.PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var syncResetJob: Job? = null
    private var onSyncCompleted: (() -> Unit)? = null
    private var receiverRegistered = false

    private val _status = MutableStateFlow(loadInitialStatus())
    override val status: StateFlow<GadgetbridgeStatus> = _status.asStateFlow()

    private val completionReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val now = System.currentTimeMillis()
            when (action) {
                GadgetbridgeIntentContract.ACTION_ACTIVITY_SYNC_FINISH -> {
                    syncResetJob?.cancel()
                    _status.update { current ->
                        current.copy(
                            isSyncing = false,
                            lastSyncEpochMillis = now,
                            lastSyncMessage = "Gadgetbridge finished syncing",
                            devices = current.devices.map { it.copy(lastSyncedEpochMillis = now) },
                            logs = appendLog(
                                current.logs,
                                SyncLogEntry(now, "Sync Complete", "Gadgetbridge reported sync finished", true)
                            )
                        )
                    }
                    if (_status.value.autoSync.refreshHealthAfterSync) {
                        onSyncCompleted?.invoke()
                    }
                }

                GadgetbridgeIntentContract.ACTION_BLUETOOTH_CONNECTED -> {
                    val mac = intent.getStringExtra(GadgetbridgeIntentContract.EXTRA_DEVICE_ADDRESS)
                    val matchedName = _status.value.devices
                        .firstOrNull { mac != null && it.macAddress.equals(mac, ignoreCase = true) }
                        ?.name
                    _status.update { current ->
                        current.copy(
                            lastSyncMessage = if (matchedName != null) "Connected to $matchedName" else "Device connected",
                            devices = current.devices.map { device ->
                                if (mac != null && device.macAddress.equals(mac, ignoreCase = true)) {
                                    device.copy(isConnected = true)
                                } else {
                                    device
                                }
                            },
                            logs = appendLog(
                                current.logs,
                                SyncLogEntry(now, "Device Connected", matchedName ?: "Bluetooth connected", true)
                            )
                        )
                    }
                }
            }
        }
    }

    init {
        registerReceiverIfNeeded()
    }

    private fun registerReceiverIfNeeded() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(GadgetbridgeIntentContract.ACTION_ACTIVITY_SYNC_FINISH)
            addAction(GadgetbridgeIntentContract.ACTION_BLUETOOTH_CONNECTED)
        }
        ContextCompat.registerReceiver(
            context.applicationContext,
            completionReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        receiverRegistered = true
    }

    private fun loadInitialStatus(): GadgetbridgeStatus {
        val installed = detectInstalledFlavors()
        val savedFlavorName = prefs.getString(KEY_SELECTED_FLAVOR, null)
        val selectedFlavor = GadgetbridgeFlavor.entries.firstOrNull { it.name == savedFlavorName }
            ?: installed.firstOrNull()
            ?: GadgetbridgeFlavor.MAINLINE

        val savedDevices = prefs.getString(KEY_DEVICES_JSON, null)?.let { raw ->
            runCatching { json.decodeFromString<List<GadgetbridgeDevice>>(raw) }.getOrNull()
        } ?: listOf(
            GadgetbridgeDevice(
                id = "gb_default_watch",
                name = "All Paired Devices",
                macAddress = "",
                deviceTypeLabel = "Gadgetbridge default",
                isConnected = installed.isNotEmpty()
            )
        )

        val savedDataTypes = prefs.getStringSet(KEY_DATA_TYPES, null)?.mapNotNull { name ->
            GadgetbridgeDataType.entries.firstOrNull { it.name == name }
        }?.toSet()?.takeIf { it.isNotEmpty() } ?: GadgetbridgeDataType.defaultSet

        val autoSync = AutoSyncConfig(
            enabled = prefs.getBoolean(KEY_AUTOSYNC_ENABLED, false),
            intervalMinutes = prefs.getInt(KEY_AUTOSYNC_INTERVAL, 60),
            refreshHealthAfterSync = prefs.getBoolean(KEY_AUTOSYNC_REFRESH_HEALTH, true)
        )

        val lastBgSync = prefs.getLong(GadgetbridgeSyncWorker.KEY_LAST_BG_SYNC, 0L).takeIf { it > 0L }
        val statusMsg = if (installed.isNotEmpty()) {
            "Ready to trigger device sync"
        } else {
            "Gadgetbridge not detected on this device"
        }

        return GadgetbridgeStatus(
            isSupportedPlatform = true,
            installedFlavors = installed,
            selectedFlavor = selectedFlavor,
            isSyncing = false,
            lastSyncEpochMillis = lastBgSync,
            lastSyncMessage = statusMsg,
            devices = savedDevices,
            selectedDataTypes = savedDataTypes,
            autoSync = autoSync,
            logs = emptyList()
        )
    }

    private fun detectInstalledFlavors(): List<GadgetbridgeFlavor> {
        val pm = context.packageManager
        return GadgetbridgeFlavor.entries.filter { flavor ->
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(flavor.packageName, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(flavor.packageName, 0)
                }
                true
            }.getOrDefault(false)
        }
    }

    override fun refreshInstalledFlavors() {
        val installed = detectInstalledFlavors()
        _status.update { current ->
            val flavor = if (current.selectedFlavor in installed || installed.isEmpty()) {
                current.selectedFlavor
            } else {
                installed.first()
            }
            current.copy(
                installedFlavors = installed,
                selectedFlavor = flavor,
                lastSyncMessage = if (installed.isNotEmpty()) {
                    "Ready (${flavor.displayName})"
                } else {
                    "Gadgetbridge not detected on this device"
                }
            )
        }
    }

    override fun selectFlavor(flavor: GadgetbridgeFlavor) {
        prefs.edit().putString(KEY_SELECTED_FLAVOR, flavor.name).apply()
        _status.update { it.copy(selectedFlavor = flavor) }
        rescheduleAutoSyncIfEnabled()
    }

    override fun setSelectedDataTypes(types: Set<GadgetbridgeDataType>) {
        val effective = types.ifEmpty { setOf(GadgetbridgeDataType.ACTIVITY) }
        prefs.edit().putStringSet(KEY_DATA_TYPES, effective.map { it.name }.toSet()).apply()
        _status.update { it.copy(selectedDataTypes = effective) }
        rescheduleAutoSyncIfEnabled()
    }

    override fun addOrUpdateDevice(device: GadgetbridgeDevice) {
        _status.update { current ->
            val existingIdx = current.devices.indexOfFirst { it.id == device.id }
            val updated = if (existingIdx >= 0) {
                current.devices.toMutableList().apply { set(existingIdx, device) }
            } else {
                current.devices + device
            }
            persistDevices(updated)
            current.copy(devices = updated)
        }
    }

    override fun removeDevice(deviceId: String) {
        _status.update { current ->
            val updated = current.devices.filterNot { it.id == deviceId }
            persistDevices(updated)
            current.copy(devices = updated)
        }
    }

    override fun triggerActivitySync(deviceMac: String?) {
        val installed = detectInstalledFlavors()
        val current = _status.value.copy(installedFlavors = installed)
        val now = System.currentTimeMillis()

        if (current.selectedFlavor !in installed) {
            _status.update { state ->
                state.copy(
                    installedFlavors = installed,
                    isSyncing = false,
                    lastSyncMessage = if (installed.isEmpty()) {
                        "Gadgetbridge isn't installed on this phone"
                    } else {
                        "Select ${installed.first().displayName} in Gadgetbridge Sync Hub"
                    },
                    logs = appendLog(
                        state.logs,
                        SyncLogEntry(now, "Sync Skipped", "${current.selectedFlavor.displayName} not installed", false)
                    )
                )
            }
            return
        }

        val pkg = current.selectedFlavor.packageName
        val cleanMac = deviceMac?.trim()?.takeIf { it.isNotEmpty() }
        val deviceLabel = current.devices
            .firstOrNull { cleanMac != null && it.macAddress.equals(cleanMac, ignoreCase = true) }
            ?.name ?: "paired devices"

        // Omit dataTypesHex when using the default set so Gadgetbridge executes its exact native
        // default sync (TYPE_SYNC), matching tapping Sync inside Gadgetbridge itself.
        val isCustomSubset = current.selectedDataTypes != GadgetbridgeDataType.defaultSet
        val intent = Intent(GadgetbridgeIntentContract.ACTION_ACTIVITY_SYNC).apply {
            setPackage(pkg)
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            if (isCustomSubset) {
                putExtra(
                    GadgetbridgeIntentContract.EXTRA_DATA_TYPES_HEX,
                    GadgetbridgeDataType.toHexBitmask(current.selectedDataTypes)
                )
            }
            if (cleanMac != null) {
                putExtra(GadgetbridgeIntentContract.EXTRA_DEVICE, cleanMac)
            }
        }

        runCatching {
            context.applicationContext.sendBroadcast(intent)
        }.onSuccess {
            _status.update { state ->
                state.copy(
                    installedFlavors = installed,
                    isSyncing = true,
                    lastSyncEpochMillis = now,
                    lastSyncMessage = "Triggering sync for $deviceLabel...",
                    logs = appendLog(
                        state.logs,
                        SyncLogEntry(now, "Sync Triggered", "Sent to Gadgetbridge for $deviceLabel", true)
                    )
                )
            }
            syncResetJob?.cancel()
            syncResetJob = scope.launch {
                delay(SYNC_RESET_MS)
                if (_status.value.isSyncing) {
                    _status.update { state ->
                        state.copy(
                            isSyncing = false,
                            lastSyncMessage = "Sync triggered in Gadgetbridge"
                        )
                    }
                    if (_status.value.autoSync.refreshHealthAfterSync) {
                        onSyncCompleted?.invoke()
                    }
                }
            }
        }.onFailure {
            _status.update { state ->
                state.copy(
                    isSyncing = false,
                    lastSyncMessage = "Couldn't send sync command to Gadgetbridge",
                    logs = appendLog(
                        state.logs,
                        SyncLogEntry(now, "Sync Failed", "Check Gadgetbridge Intent API settings", false)
                    )
                )
            }
        }
    }

    override fun triggerBluetoothConnect(deviceMac: String) {
        val cleanMac = deviceMac.trim()
        if (cleanMac.isEmpty()) return
        val pkg = _status.value.selectedFlavor.packageName
        val deviceName = _status.value.devices
            .firstOrNull { it.macAddress.equals(cleanMac, ignoreCase = true) }
            ?.name ?: "device"
        val intent = Intent(GadgetbridgeIntentContract.ACTION_BLUETOOTH_CONNECT).apply {
            setPackage(pkg)
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            putExtra(GadgetbridgeIntentContract.EXTRA_DEVICE_ADDRESS, cleanMac)
        }
        val now = System.currentTimeMillis()
        context.applicationContext.sendBroadcast(intent)
        _status.update { state ->
            state.copy(
                lastSyncMessage = "Connecting to $deviceName...",
                logs = appendLog(
                    state.logs,
                    SyncLogEntry(now, "Connect Device", "Requested connection to $deviceName", true)
                )
            )
        }
    }

    override fun triggerBluetoothDisconnect(deviceMac: String) {
        val cleanMac = deviceMac.trim()
        if (cleanMac.isEmpty()) return
        val pkg = _status.value.selectedFlavor.packageName
        val deviceName = _status.value.devices
            .firstOrNull { it.macAddress.equals(cleanMac, ignoreCase = true) }
            ?.name ?: "device"
        val intent = Intent(GadgetbridgeIntentContract.ACTION_BLUETOOTH_DISCONNECT).apply {
            setPackage(pkg)
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            putExtra(GadgetbridgeIntentContract.EXTRA_DEVICE_ADDRESS, cleanMac)
        }
        val now = System.currentTimeMillis()
        context.applicationContext.sendBroadcast(intent)
        _status.update { state ->
            state.copy(
                lastSyncMessage = "Disconnected $deviceName",
                devices = state.devices.map {
                    if (it.macAddress.equals(cleanMac, ignoreCase = true)) it.copy(isConnected = false) else it
                },
                logs = appendLog(
                    state.logs,
                    SyncLogEntry(now, "Disconnect Device", "Requested disconnect for $deviceName", true)
                )
            )
        }
    }

    override fun triggerDatabaseExport() = Unit
    override fun triggerZipExport() = Unit

    override fun configureAutoSync(
        enabled: Boolean,
        intervalMinutes: Int,
        refreshHealthAfterSync: Boolean
    ) {
        val safeInterval = intervalMinutes.coerceAtLeast(15)
        prefs.edit()
            .putBoolean(KEY_AUTOSYNC_ENABLED, enabled)
            .putInt(KEY_AUTOSYNC_INTERVAL, safeInterval)
            .putBoolean(KEY_AUTOSYNC_REFRESH_HEALTH, refreshHealthAfterSync)
            .apply()

        val updatedConfig = AutoSyncConfig(enabled, safeInterval, refreshHealthAfterSync)
        val intervalLabel = if (safeInterval < 60) "${safeInterval}m" else "${safeInterval / 60}h"
        _status.update { state ->
            state.copy(
                autoSync = updatedConfig,
                lastSyncMessage = if (enabled) {
                    "Scheduled sync every $intervalLabel"
                } else {
                    "Scheduled sync turned off"
                }
            )
        }

        if (enabled) {
            GadgetbridgeSyncWorker.schedule(
                context = context.applicationContext,
                intervalMinutes = safeInterval,
                packageName = _status.value.selectedFlavor.packageName,
                dataTypesHex = if (_status.value.selectedDataTypes != GadgetbridgeDataType.defaultSet) {
                    GadgetbridgeDataType.toHexBitmask(_status.value.selectedDataTypes)
                } else ""
            )
        } else {
            GadgetbridgeSyncWorker.cancel(context.applicationContext)
        }
    }

    override fun openGadgetbridgeApp() {
        val pkg = _status.value.selectedFlavor.packageName
        val launch = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (launch != null) {
            runCatching { context.startActivity(launch) }
        }
    }

    override fun setOnSyncCompletedCallback(callback: () -> Unit) {
        onSyncCompleted = callback
    }

    private fun rescheduleAutoSyncIfEnabled() {
        val cfg = _status.value.autoSync
        if (cfg.enabled) {
            GadgetbridgeSyncWorker.schedule(
                context = context.applicationContext,
                intervalMinutes = cfg.intervalMinutes,
                packageName = _status.value.selectedFlavor.packageName,
                dataTypesHex = if (_status.value.selectedDataTypes != GadgetbridgeDataType.defaultSet) {
                    GadgetbridgeDataType.toHexBitmask(_status.value.selectedDataTypes)
                } else ""
            )
        }
    }

    private fun persistDevices(devices: List<GadgetbridgeDevice>) {
        prefs.edit().putString(KEY_DEVICES_JSON, json.encodeToString(devices)).apply()
    }

    private fun appendLog(existing: List<SyncLogEntry>, entry: SyncLogEntry): List<SyncLogEntry> {
        return (listOf(entry) + existing).take(25)
    }

    companion object {
        private const val SYNC_RESET_MS = 4_000L
        private const val KEY_SELECTED_FLAVOR = "selected_flavor"
        private const val KEY_DEVICES_JSON = "devices_json"
        private const val KEY_DATA_TYPES = "data_types"
        private const val KEY_AUTOSYNC_ENABLED = "autosync_enabled"
        private const val KEY_AUTOSYNC_INTERVAL = "autosync_interval"
        private const val KEY_AUTOSYNC_REFRESH_HEALTH = "autosync_refresh_health"
    }
}
