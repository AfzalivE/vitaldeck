package com.vitaldeck.app.data

import com.vitaldeck.app.domain.model.GadgetbridgeDataType
import com.vitaldeck.app.domain.model.GadgetbridgeDevice
import com.vitaldeck.app.domain.model.GadgetbridgeFlavor
import com.vitaldeck.app.domain.model.GadgetbridgeStatus
import com.vitaldeck.app.domain.model.SyncLogEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.Clock

/**
 * iOS counterpart for GadgetbridgeController.
 * Gadgetbridge is Android-only; on iOS this gracefully explains that and allows triggering
 * an Apple HealthKit refresh instead.
 */
class IosGadgetbridgeController : GadgetbridgeController {

    private var onSyncCompleted: (() -> Unit)? = null

    private val _status = MutableStateFlow(
        GadgetbridgeStatus(
            isSupportedPlatform = false,
            installedFlavors = emptyList(),
            lastSyncMessage = "Gadgetbridge intents are Android-only. On iOS, wearables sync through Apple HealthKit."
        )
    )
    override val status: StateFlow<GadgetbridgeStatus> = _status.asStateFlow()

    override fun refreshInstalledFlavors() = Unit
    override fun selectFlavor(flavor: GadgetbridgeFlavor) = Unit
    override fun setSelectedDataTypes(types: Set<GadgetbridgeDataType>) {
        _status.update { it.copy(selectedDataTypes = types) }
    }

    override fun addOrUpdateDevice(device: GadgetbridgeDevice) {
        _status.update { it.copy(devices = it.devices + device) }
    }

    override fun removeDevice(deviceId: String) {
        _status.update { it.copy(devices = it.devices.filterNot { d -> d.id == deviceId }) }
    }

    override fun triggerActivitySync(deviceMac: String?) {
        val now = Clock.System.now().toEpochMilliseconds()
        _status.update {
            it.copy(
                lastSyncEpochMillis = now,
                lastSyncMessage = "Refreshed Apple HealthKit telemetry",
                logs = (listOf(SyncLogEntry(now, "HEALTHKIT_REFRESH", "Polled Apple HealthKit", true)) + it.logs).take(20)
            )
        }
        onSyncCompleted?.invoke()
    }

    override fun triggerBluetoothConnect(deviceMac: String) = Unit
    override fun triggerBluetoothDisconnect(deviceMac: String) = Unit
    override fun triggerDatabaseExport() = Unit
    override fun triggerZipExport() = Unit
    override fun configureAutoSync(enabled: Boolean, intervalMinutes: Int, refreshHealthAfterSync: Boolean) = Unit
    override fun openGadgetbridgeApp() = Unit
    override fun setOnSyncCompletedCallback(callback: () -> Unit) {
        onSyncCompleted = callback
    }
}
