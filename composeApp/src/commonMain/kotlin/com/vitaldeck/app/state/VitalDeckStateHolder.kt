package com.vitaldeck.app.state

import com.vitaldeck.app.data.DashboardConfigStore
import com.vitaldeck.app.data.GadgetbridgeController
import com.vitaldeck.app.data.HealthDataSource
import com.vitaldeck.app.data.PresetLayouts
import com.vitaldeck.app.data.SampleHealthDataProvider
import com.vitaldeck.app.domain.HealthInsightsEngine
import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.DashboardConfig
import com.vitaldeck.app.domain.model.DashboardTab
import com.vitaldeck.app.domain.model.DashboardWidget
import com.vitaldeck.app.domain.model.DerivedInsights
import com.vitaldeck.app.domain.model.GadgetbridgeDataType
import com.vitaldeck.app.domain.model.GadgetbridgeDevice
import com.vitaldeck.app.domain.model.GadgetbridgeFlavor
import com.vitaldeck.app.domain.model.GadgetbridgeStatus
import com.vitaldeck.app.domain.model.HealthPermissionState
import com.vitaldeck.app.domain.model.TabIcon
import com.vitaldeck.app.domain.model.ThemeMode
import com.vitaldeck.app.domain.model.VisualPreset
import com.vitaldeck.app.domain.model.WidgetSize
import com.vitaldeck.app.domain.model.WidgetType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class VitalDeckUiState(
    val config: DashboardConfig,
    val snapshot: DailyHealthSnapshot,
    val insights: DerivedInsights,
    val permissionState: HealthPermissionState = HealthPermissionState.NOT_GRANTED,
    val isRefreshing: Boolean = false,
    val isEditMode: Boolean = false,
    val statusMessage: String? = null
) {
    val activeTab: DashboardTab
        get() = config.tabs.firstOrNull { it.id == config.activeTabId } ?: config.tabs.first()
}

/**
 * Central multiplatform state manager for dashboard customization, multi-tab editing,
 * Health Connect / HealthKit refresh, and Gadgetbridge synchronization.
 */
class VitalDeckStateHolder(
    private val healthDataSource: HealthDataSource,
    private val gadgetbridgeController: GadgetbridgeController,
    private val configStore: DashboardConfigStore,
    private val scope: CoroutineScope
) {
    private var refreshCounter = 0
    private val json = Json { prettyPrint = true; encodeDefaults = true }

    val gadgetbridgeStatus: StateFlow<GadgetbridgeStatus> = gadgetbridgeController.status

    private val _uiState: MutableStateFlow<VitalDeckUiState>
    val uiState: StateFlow<VitalDeckUiState>

    init {
        val loadedConfig = configStore.loadConfig()
            ?.takeIf { it.tabs.isNotEmpty() }
            ?: PresetLayouts.defaultConfig()
        val initialSnapshot = SampleHealthDataProvider.createDemoSnapshot(healthDataSource.platform)
        _uiState = MutableStateFlow(
            VitalDeckUiState(
                config = loadedConfig,
                snapshot = initialSnapshot,
                insights = HealthInsightsEngine.compute(initialSnapshot)
            )
        )
        uiState = _uiState.asStateFlow()

        gadgetbridgeController.setOnSyncCompletedCallback {
            refreshHealthData(showStatusBanner = true)
        }

        scope.launch {
            val perm = healthDataSource.getPermissionState()
            _uiState.update { it.copy(permissionState = perm) }
            if (perm == HealthPermissionState.GRANTED || perm == HealthPermissionState.PARTIAL) {
                refreshHealthData(showStatusBanner = false)
            }
        }
    }

    fun requestHealthPermissions() {
        scope.launch {
            val newState = healthDataSource.requestPermissions()
            _uiState.update {
                it.copy(
                    permissionState = newState,
                    statusMessage = when (newState) {
                        HealthPermissionState.GRANTED -> "Connected to ${healthDataSource.platform.displayName}"
                        HealthPermissionState.PARTIAL -> "Partial ${healthDataSource.platform.displayName} access granted"
                        HealthPermissionState.NEEDS_INSTALL -> "Install or update Health Connect to sync live telemetry"
                        HealthPermissionState.UNAVAILABLE -> "${healthDataSource.platform.displayName} is unavailable on this device"
                        HealthPermissionState.NOT_GRANTED -> "Permissions not granted — showing demo telemetry"
                    }
                )
            }
            if (newState == HealthPermissionState.GRANTED || newState == HealthPermissionState.PARTIAL) {
                refreshHealthData(showStatusBanner = false)
            }
        }
    }

    fun openPlatformHealthSettings() {
        healthDataSource.openPlatformHealthSettings()
    }

    fun refreshHealthData(showStatusBanner: Boolean = true) {
        scope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            refreshCounter++
            val perm = healthDataSource.getPermissionState()
            val liveSnapshot = if (perm == HealthPermissionState.GRANTED || perm == HealthPermissionState.PARTIAL) {
                healthDataSource.readTodaySnapshot()
            } else {
                null
            }

            val finalSnapshot = when {
                liveSnapshot != null -> liveSnapshot
                _uiState.value.config.useDemoDataWhenEmpty ->
                    SampleHealthDataProvider.createDemoSnapshot(healthDataSource.platform, refreshCounter)
                else -> SampleHealthDataProvider.createDemoSnapshot(healthDataSource.platform, 0)
            }

            val message = if (showStatusBanner) {
                if (liveSnapshot != null) {
                    "Synced live metrics from ${healthDataSource.platform.displayName}"
                } else {
                    "Refreshed demo telemetry (connect ${healthDataSource.platform.displayName} for live data)"
                }
            } else {
                null
            }

            _uiState.update {
                it.copy(
                    permissionState = perm,
                    snapshot = finalSnapshot,
                    insights = HealthInsightsEngine.compute(finalSnapshot),
                    isRefreshing = false,
                    statusMessage = message
                )
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    // ---- Visual Preset & Theme Customization ----

    fun applyVisualPreset(preset: VisualPreset, replaceTabs: Boolean) {
        updateConfig { current ->
            if (replaceTabs) {
                PresetLayouts.forPreset(preset, currentThemeMode = current.themeMode)
                    .copy(useDemoDataWhenEmpty = current.useDemoDataWhenEmpty)
            } else {
                current.copy(
                    visualPreset = preset,
                    compactSpacing = preset == VisualPreset.GARMIN_PERFORMANCE
                )
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        updateConfig { it.copy(themeMode = mode) }
    }

    fun setCompactSpacing(compact: Boolean) {
        updateConfig { it.copy(compactSpacing = compact) }
    }

    fun setUseDemoDataWhenEmpty(enabled: Boolean) {
        updateConfig { it.copy(useDemoDataWhenEmpty = enabled) }
    }

    fun toggleEditMode(force: Boolean? = null) {
        _uiState.update { it.copy(isEditMode = force ?: !it.isEditMode) }
    }

    // ---- Multi-Tab Customization ----

    fun selectTab(tabId: String) {
        updateConfig { current ->
            if (current.tabs.any { it.id == tabId }) {
                current.copy(activeTabId = tabId)
            } else {
                current
            }
        }
    }

    fun createTab(
        title: String,
        icon: TabIcon,
        initialWidgets: List<WidgetType> = listOf(
            WidgetType.READINESS_GAUGE,
            WidgetType.STEPS_CARD,
            WidgetType.HEART_RATE
        )
    ): String {
        val cleanTitle = title.trim().ifEmpty { "Custom Tab" }
        val tabId = "tab_${Clock.System.now().toEpochMilliseconds()}_${_uiState.value.config.tabs.size}"
        val widgets = initialWidgets.mapIndexed { idx, type ->
            DashboardWidget(
                id = "${tabId}_w_$idx",
                type = type,
                size = type.defaultSize,
                visible = true
            )
        }
        val newTab = DashboardTab(
            id = tabId,
            title = cleanTitle,
            icon = icon,
            widgets = widgets
        )
        updateConfig { current ->
            current.copy(
                tabs = current.tabs + newTab,
                activeTabId = tabId
            )
        }
        return tabId
    }

    fun renameTab(tabId: String, newTitle: String, newIcon: TabIcon) {
        val clean = newTitle.trim()
        if (clean.isEmpty()) return
        updateConfig { current ->
            current.copy(
                tabs = current.tabs.map { tab ->
                    if (tab.id == tabId) tab.copy(title = clean, icon = newIcon) else tab
                }
            )
        }
    }

    fun duplicateTab(tabId: String) {
        updateConfig { current ->
            val source = current.tabs.firstOrNull { it.id == tabId } ?: return@updateConfig current
            val suffix = Clock.System.now().toEpochMilliseconds()
            val copyId = "tab_copy_$suffix"
            val copyTab = source.copy(
                id = copyId,
                title = "${source.title} Copy",
                widgets = source.widgets.mapIndexed { idx, w -> w.copy(id = "${copyId}_w_$idx") }
            )
            current.copy(
                tabs = current.tabs + copyTab,
                activeTabId = copyId
            )
        }
    }

    fun moveTab(tabId: String, delta: Int) {
        updateConfig { current ->
            val list = current.tabs.toMutableList()
            val index = list.indexOfFirst { it.id == tabId }
            val target = (index + delta).coerceIn(0, list.lastIndex)
            if (index < 0 || index == target) return@updateConfig current
            val item = list.removeAt(index)
            list.add(target, item)
            current.copy(tabs = list)
        }
    }

    fun deleteTab(tabId: String) {
        updateConfig { current ->
            if (current.tabs.size <= 1) return@updateConfig current
            val remaining = current.tabs.filterNot { it.id == tabId }
            val newActive = if (current.activeTabId == tabId) remaining.first().id else current.activeTabId
            current.copy(tabs = remaining, activeTabId = newActive)
        }
    }

    // ---- Per-Tab Widget Editing ----

    fun moveWidget(tabId: String, widgetId: String, delta: Int) {
        updateTabWidgets(tabId) { widgets ->
            val mutable = widgets.toMutableList()
            val index = mutable.indexOfFirst { it.id == widgetId }
            val target = (index + delta).coerceIn(0, mutable.lastIndex)
            if (index < 0 || index == target) return@updateTabWidgets widgets
            val item = mutable.removeAt(index)
            mutable.add(target, item)
            mutable
        }
    }

    fun cycleWidgetSize(tabId: String, widgetId: String) {
        val order = listOf(WidgetSize.COMPACT, WidgetSize.HALF, WidgetSize.WIDE, WidgetSize.HERO)
        updateTabWidgets(tabId) { widgets ->
            widgets.map { w ->
                if (w.id == widgetId) {
                    val next = order[(order.indexOf(w.size) + 1) % order.size]
                    w.copy(size = next)
                } else {
                    w
                }
            }
        }
    }

    fun setWidgetSize(tabId: String, widgetId: String, size: WidgetSize) {
        updateTabWidgets(tabId) { widgets ->
            widgets.map { w -> if (w.id == widgetId) w.copy(size = size) else w }
        }
    }

    fun toggleWidgetVisibility(tabId: String, widgetId: String) {
        updateTabWidgets(tabId) { widgets ->
            widgets.map { w -> if (w.id == widgetId) w.copy(visible = !w.visible) else w }
        }
    }

    fun addWidgetToActiveTab(type: WidgetType, size: WidgetSize = type.defaultSize) {
        val tabId = _uiState.value.activeTab.id
        val widgetId = "${tabId}_${type.name.lowercase()}_${Clock.System.now().toEpochMilliseconds()}"
        updateTabWidgets(tabId) { widgets ->
            widgets + DashboardWidget(id = widgetId, type = type, size = size, visible = true)
        }
    }

    fun removeWidget(tabId: String, widgetId: String) {
        updateTabWidgets(tabId) { widgets ->
            widgets.filterNot { it.id == widgetId }
        }
    }

    fun resetToDefaultLayout() {
        val fresh = PresetLayouts.forPreset(_uiState.value.config.visualPreset)
        configStore.saveConfig(fresh)
        _uiState.update { it.copy(config = fresh, statusMessage = "Dashboard layout reset to preset defaults") }
    }

    fun exportConfigJson(): String = json.encodeToString(_uiState.value.config)

    // ---- Gadgetbridge Delegation ----

    fun refreshGadgetbridgeFlavors() = gadgetbridgeController.refreshInstalledFlavors()
    fun selectGadgetbridgeFlavor(flavor: GadgetbridgeFlavor) = gadgetbridgeController.selectFlavor(flavor)
    fun setGadgetbridgeDataTypes(types: Set<GadgetbridgeDataType>) = gadgetbridgeController.setSelectedDataTypes(types)
    fun addOrUpdateGadgetbridgeDevice(device: GadgetbridgeDevice) = gadgetbridgeController.addOrUpdateDevice(device)
    fun removeGadgetbridgeDevice(id: String) = gadgetbridgeController.removeDevice(id)
    fun triggerGadgetbridgeSync(deviceMac: String? = null) = gadgetbridgeController.triggerActivitySync(deviceMac)
    fun triggerGadgetbridgeConnect(mac: String) = gadgetbridgeController.triggerBluetoothConnect(mac)
    fun triggerGadgetbridgeDisconnect(mac: String) = gadgetbridgeController.triggerBluetoothDisconnect(mac)
    fun triggerGadgetbridgeDbExport() = gadgetbridgeController.triggerDatabaseExport()
    fun triggerGadgetbridgeZipExport() = gadgetbridgeController.triggerZipExport()
    fun configureGadgetbridgeAutoSync(enabled: Boolean, intervalMinutes: Int, refreshHealthAfterSync: Boolean) =
        gadgetbridgeController.configureAutoSync(enabled, intervalMinutes, refreshHealthAfterSync)

    fun openGadgetbridgeApp() = gadgetbridgeController.openGadgetbridgeApp()

    private fun updateTabWidgets(
        tabId: String,
        transform: (List<DashboardWidget>) -> List<DashboardWidget>
    ) {
        updateConfig { current ->
            current.copy(
                tabs = current.tabs.map { tab ->
                    if (tab.id == tabId) tab.copy(widgets = transform(tab.widgets)) else tab
                }
            )
        }
    }

    private fun updateConfig(transform: (DashboardConfig) -> DashboardConfig) {
        val updated = transform(_uiState.value.config)
        configStore.saveConfig(updated)
        _uiState.update { it.copy(config = updated) }
    }
}
