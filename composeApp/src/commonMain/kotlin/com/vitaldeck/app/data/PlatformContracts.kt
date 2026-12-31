package com.vitaldeck.app.data

import com.vitaldeck.app.domain.model.AiChatMessage
import com.vitaldeck.app.domain.model.AiCoachBrief
import com.vitaldeck.app.domain.model.AiCoachMemory
import com.vitaldeck.app.domain.model.AiEngineStatus
import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.DashboardConfig
import com.vitaldeck.app.domain.model.DerivedInsights
import com.vitaldeck.app.domain.model.GadgetbridgeDataType
import com.vitaldeck.app.domain.model.GadgetbridgeDevice
import com.vitaldeck.app.domain.model.GadgetbridgeFlavor
import com.vitaldeck.app.domain.model.GadgetbridgeStatus
import com.vitaldeck.app.domain.model.HealthPatternReport
import com.vitaldeck.app.domain.model.HealthPermissionState
import com.vitaldeck.app.domain.model.HealthPlatform
import com.vitaldeck.app.domain.model.HistoryRange
import com.vitaldeck.app.domain.model.HistorySyncStatus
import com.vitaldeck.app.domain.model.LongTermTrendSummary
import com.vitaldeck.app.domain.model.MetricHistoryData
import com.vitaldeck.app.domain.model.WidgetType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

interface HealthDataSource {
    val platform: HealthPlatform
    val historySyncStatus: StateFlow<HistorySyncStatus>
        get() = MutableStateFlow(HistorySyncStatus())
    suspend fun getPermissionState(): HealthPermissionState
    suspend fun requestPermissions(): HealthPermissionState
    suspend fun hasFullHistoryAccess(): Boolean = true
    suspend fun hasBackgroundSyncAccess(): Boolean = true
    suspend fun requestFullHistoryPermission(): Boolean = true
    fun triggerBackgroundHistoryImport(forceFullRescan: Boolean = false) = Unit
    fun schedulePeriodicBackgroundSync() = Unit
    suspend fun getLongTermTrendSummary(): LongTermTrendSummary? = null
    suspend fun readTodaySnapshot(): DailyHealthSnapshot?
    suspend fun readMetricHistory(
        metric: WidgetType,
        range: HistoryRange,
        periodOffset: Int
    ): MetricHistoryData?
    fun openPlatformHealthSettings()
}

interface GadgetbridgeController {
    val status: StateFlow<GadgetbridgeStatus>
    fun refreshInstalledFlavors()
    fun selectFlavor(flavor: GadgetbridgeFlavor)
    fun setSelectedDataTypes(types: Set<GadgetbridgeDataType>)
    fun addOrUpdateDevice(device: GadgetbridgeDevice)
    fun removeDevice(deviceId: String)
    fun triggerActivitySync(deviceMac: String? = null)
    fun triggerBluetoothConnect(deviceMac: String)
    fun triggerBluetoothDisconnect(deviceMac: String)
    fun triggerDatabaseExport()
    fun triggerZipExport()
    fun configureAutoSync(enabled: Boolean, intervalMinutes: Int, refreshHealthAfterSync: Boolean)
    fun openGadgetbridgeApp()
    fun setOnSyncCompletedCallback(callback: () -> Unit)
}

interface AiCoachEngine {
    val status: StateFlow<AiEngineStatus>
    suspend fun checkAvailability()
    suspend fun downloadModel()
    suspend fun warmup()
    fun streamDailyBrief(
        report: HealthPatternReport,
        memory: AiCoachMemory,
        snapshot: DailyHealthSnapshot,
        insights: DerivedInsights
    ): Flow<String>

    fun streamChatReply(
        userMessage: String,
        history: List<AiChatMessage>,
        report: HealthPatternReport,
        memory: AiCoachMemory,
        snapshot: DailyHealthSnapshot,
        insights: DerivedInsights
    ): Flow<String>
}

interface DashboardConfigStore {
    fun loadConfig(): DashboardConfig?
    fun saveConfig(config: DashboardConfig)
    fun clearConfig()
    fun loadCachedSnapshot(): DailyHealthSnapshot? = null
    fun saveCachedSnapshot(snapshot: DailyHealthSnapshot) = Unit
    fun loadAiMemory(): AiCoachMemory = AiCoachMemory()
    fun saveAiMemory(memory: AiCoachMemory) = Unit
    fun loadCachedAiBrief(): AiCoachBrief? = null
    fun saveCachedAiBrief(brief: AiCoachBrief) = Unit
}

data class PlatformServices(
    val healthDataSource: HealthDataSource,
    val gadgetbridgeController: GadgetbridgeController,
    val aiCoachEngine: AiCoachEngine,
    val configStore: DashboardConfigStore,
    val platformName: String
)

expect fun createPlatformServices(): PlatformServices
