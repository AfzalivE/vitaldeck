package com.vitaldeck.app.data

import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.DashboardConfig
import com.vitaldeck.app.domain.model.GadgetbridgeDataType
import com.vitaldeck.app.domain.model.GadgetbridgeDevice
import com.vitaldeck.app.domain.model.GadgetbridgeFlavor
import com.vitaldeck.app.domain.model.GadgetbridgeStatus
import com.vitaldeck.app.domain.model.HealthPermissionState
import com.vitaldeck.app.domain.model.HealthPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private class DesktopDemoHealthDataSource : HealthDataSource {
    override val platform: HealthPlatform = HealthPlatform.DEMO_SIMULATOR
    override suspend fun getPermissionState(): HealthPermissionState = HealthPermissionState.GRANTED
    override suspend fun requestPermissions(): HealthPermissionState = HealthPermissionState.GRANTED
    override suspend fun readTodaySnapshot(): DailyHealthSnapshot =
        SampleHealthDataProvider.createDemoSnapshot(HealthPlatform.DEMO_SIMULATOR)
    override suspend fun readMetricHistory(
        metric: com.vitaldeck.app.domain.model.WidgetType,
        range: com.vitaldeck.app.domain.model.HistoryRange,
        periodOffset: Int
    ): com.vitaldeck.app.domain.model.MetricHistoryData =
        SampleHealthDataProvider.createDemoHistory(metric, range, periodOffset)
    override fun openPlatformHealthSettings() = Unit
}

private class DesktopDemoGadgetbridgeController : GadgetbridgeController {
    private val _status = MutableStateFlow(
        GadgetbridgeStatus(
            isSupportedPlatform = true,
            installedFlavors = listOf(GadgetbridgeFlavor.MAINLINE),
            selectedFlavor = GadgetbridgeFlavor.MAINLINE,
            lastSyncMessage = "Detected Mainline (F-Droid) • Ready to sync"
        )
    )
    override val status: StateFlow<GadgetbridgeStatus> = _status.asStateFlow()
    override fun refreshInstalledFlavors() = Unit
    override fun selectFlavor(flavor: GadgetbridgeFlavor) = Unit
    override fun setSelectedDataTypes(types: Set<GadgetbridgeDataType>) = Unit
    override fun addOrUpdateDevice(device: GadgetbridgeDevice) = Unit
    override fun removeDevice(deviceId: String) = Unit
    override fun triggerActivitySync(deviceMac: String?) = Unit
    override fun triggerBluetoothConnect(deviceMac: String) = Unit
    override fun triggerBluetoothDisconnect(deviceMac: String) = Unit
    override fun triggerDatabaseExport() = Unit
    override fun triggerZipExport() = Unit
    override fun configureAutoSync(enabled: Boolean, intervalMinutes: Int, refreshHealthAfterSync: Boolean) = Unit
    override fun openGadgetbridgeApp() = Unit
    override fun setOnSyncCompletedCallback(callback: () -> Unit) = Unit
}

private class DesktopInMemoryConfigStore : DashboardConfigStore {
    private var config: DashboardConfig? = null
    override fun loadConfig(): DashboardConfig? = config
    override fun saveConfig(config: DashboardConfig) { this.config = config }
    override fun clearConfig() { config = null }
}

actual fun createPlatformServices(): PlatformServices = PlatformServices(
    healthDataSource = DesktopDemoHealthDataSource(),
    gadgetbridgeController = DesktopDemoGadgetbridgeController(),
    aiCoachEngine = FallbackAiCoachEngine("Desktop preview mode — using local pattern analyzer."),
    configStore = DesktopInMemoryConfigStore(),
    platformName = "Desktop"
)
