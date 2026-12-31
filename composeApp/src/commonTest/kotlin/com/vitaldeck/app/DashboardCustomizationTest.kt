package com.vitaldeck.app

import com.vitaldeck.app.data.DashboardConfigStore
import com.vitaldeck.app.data.FallbackAiCoachEngine
import com.vitaldeck.app.data.GadgetbridgeController
import com.vitaldeck.app.data.HealthDataSource
import com.vitaldeck.app.domain.model.AiCoachBrief
import com.vitaldeck.app.domain.model.AiCoachMemory
import com.vitaldeck.app.domain.model.CoachingTone
import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.DashboardConfig
import com.vitaldeck.app.domain.model.GadgetbridgeDataType
import com.vitaldeck.app.domain.model.GadgetbridgeDevice
import com.vitaldeck.app.domain.model.GadgetbridgeFlavor
import com.vitaldeck.app.domain.model.GadgetbridgeStatus
import com.vitaldeck.app.domain.model.HealthPermissionState
import com.vitaldeck.app.domain.model.HealthPlatform
import com.vitaldeck.app.domain.model.HistoryRange
import com.vitaldeck.app.domain.model.TabIcon
import com.vitaldeck.app.domain.model.VisualPreset
import com.vitaldeck.app.domain.model.WidgetSize
import com.vitaldeck.app.domain.model.WidgetType
import com.vitaldeck.app.state.VitalDeckStateHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DashboardCustomizationTest {

    private class InMemoryConfigStore : DashboardConfigStore {
        var stored: DashboardConfig? = null
        var memory: AiCoachMemory = AiCoachMemory()
        var brief: AiCoachBrief? = null
        override fun loadConfig(): DashboardConfig? = stored
        override fun saveConfig(config: DashboardConfig) { stored = config }
        override fun clearConfig() { stored = null; memory = AiCoachMemory(); brief = null }
        override fun loadAiMemory(): AiCoachMemory = memory
        override fun saveAiMemory(memory: AiCoachMemory) { this.memory = memory }
        override fun loadCachedAiBrief(): AiCoachBrief? = brief
        override fun saveCachedAiBrief(brief: AiCoachBrief) { this.brief = brief }
    }

    private class FakeHealthDataSource : HealthDataSource {
        override val platform: HealthPlatform = HealthPlatform.ANDROID_HEALTH_CONNECT
        override suspend fun getPermissionState(): HealthPermissionState = HealthPermissionState.NOT_GRANTED
        override suspend fun requestPermissions(): HealthPermissionState = HealthPermissionState.NOT_GRANTED
        override suspend fun readTodaySnapshot(): DailyHealthSnapshot? = null
        override suspend fun readMetricHistory(
            metric: WidgetType,
            range: HistoryRange,
            periodOffset: Int
        ): com.vitaldeck.app.domain.model.MetricHistoryData? = null
        override fun openPlatformHealthSettings() = Unit
    }

    private class FakeGadgetbridgeController : GadgetbridgeController {
        override val status: StateFlow<GadgetbridgeStatus> = MutableStateFlow(
            GadgetbridgeStatus(isSupportedPlatform = true, installedFlavors = emptyList())
        )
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

    private fun createHolder(
        store: InMemoryConfigStore = InMemoryConfigStore(),
        scope: TestScope = TestScope()
    ) = VitalDeckStateHolder(
        healthDataSource = FakeHealthDataSource(),
        gadgetbridgeController = FakeGadgetbridgeController(),
        aiCoachEngine = FallbackAiCoachEngine(),
        configStore = store,
        scope = scope
    )

    @Test
    fun freshInstallShowsOnboardingAndNoDemoDataByDefault() {
        val holder = createHolder()

        assertTrue(holder.uiState.value.shouldShowOnboarding)
        assertEquals(false, holder.uiState.value.config.demoModeEnabled)
        assertEquals(false, holder.uiState.value.snapshot.isDemoData)
        assertEquals(0, holder.uiState.value.snapshot.steps)

        holder.startDemoModeFromOnboarding()
        assertEquals(false, holder.uiState.value.shouldShowOnboarding)
        assertTrue(holder.uiState.value.config.demoModeEnabled)
    }

    @Test
    fun tabBackStackPopsVisitedTabsInOrderAndReopenedOnboardingDismissesCleanly() {
        val holder = createHolder()

        val tabs = holder.uiState.value.config.tabs
        assertTrue(tabs.size >= 3)
        val first = tabs[0].id
        val second = tabs[1].id
        val third = tabs[2].id

        holder.selectTab(second)
        holder.selectTab(third)
        assertEquals(third, holder.uiState.value.activeTab.id)

        assertTrue(holder.popTabBack())
        assertEquals(second, holder.uiState.value.activeTab.id)

        assertTrue(holder.popTabBack())
        assertEquals(first, holder.uiState.value.activeTab.id)

        assertEquals(false, holder.popTabBack())

        holder.reopenOnboarding()
        assertTrue(holder.uiState.value.shouldShowOnboarding)
        holder.dismissReopenedOnboarding()
        assertEquals(false, holder.uiState.value.onboardingOpenedFromSettings)
    }

    @Test
    fun metricDetailOpensToDayByDefaultAndStepsThroughPastPeriods() {
        val holder = createHolder()

        holder.startDemoModeFromOnboarding()
        holder.openMetricDetail(WidgetType.STEPS_CARD)
        assertEquals(WidgetType.STEPS_CARD, holder.uiState.value.selectedMetric)
        assertEquals(HistoryRange.DAY, holder.uiState.value.historyRange)

        holder.selectHistoryRange(HistoryRange.YEAR)
        assertEquals(HistoryRange.YEAR, holder.uiState.value.historyRange)

        holder.stepHistoryPeriod(-1)
        assertEquals(-1, holder.uiState.value.historyOffset)

        holder.stepHistoryPeriod(5) // clamped at 0 (cannot go into the future)
        assertEquals(0, holder.uiState.value.historyOffset)

        holder.selectHistoryRange(HistoryRange.ALL)
        assertEquals(HistoryRange.ALL, holder.uiState.value.historyRange)

        holder.closeMetricDetail()
        assertEquals(null, holder.uiState.value.selectedMetric)
    }

    @Test
    fun canCreateRenameReorderDuplicateAndDeleteCustomTabs() {
        val store = InMemoryConfigStore()
        val holder = createHolder(store)

        val initialCount = holder.uiState.value.config.tabs.size
        val createdId = holder.createTab("Marathon Prep", TabIcon.FITNESS)

        assertEquals(initialCount + 1, holder.uiState.value.config.tabs.size)
        assertEquals(createdId, holder.uiState.value.activeTab.id)
        assertEquals("Marathon Prep", holder.uiState.value.activeTab.title)

        holder.renameTab(createdId, "Race Week", TabIcon.BOLT)
        assertEquals("Race Week", holder.uiState.value.activeTab.title)
        assertEquals(TabIcon.BOLT, holder.uiState.value.activeTab.icon)

        holder.moveTab(createdId, -1)
        val movedIndex = holder.uiState.value.config.tabs.indexOfFirst { it.id == createdId }
        assertEquals(initialCount - 1, movedIndex)

        holder.duplicateTab(createdId)
        assertEquals(initialCount + 2, holder.uiState.value.config.tabs.size)

        holder.deleteTab(createdId)
        assertEquals(initialCount + 1, holder.uiState.value.config.tabs.size)
        assertNotNull(store.stored)
    }

    @Test
    fun canAddResizeReorderAndRemoveWidgetsInActiveTab() {
        val holder = createHolder()

        val tabId = holder.uiState.value.activeTab.id
        val initialSize = holder.uiState.value.activeTab.widgets.size

        holder.addWidgetToActiveTab(WidgetType.BODY_COMPOSITION, WidgetSize.HALF)
        val added = holder.uiState.value.activeTab.widgets.last()
        assertEquals(initialSize + 1, holder.uiState.value.activeTab.widgets.size)
        assertEquals(WidgetSize.HALF, added.size)

        holder.cycleWidgetSize(tabId, added.id)
        val resized = holder.uiState.value.activeTab.widgets.first { it.id == added.id }
        assertEquals(WidgetSize.WIDE, resized.size)

        holder.moveWidget(tabId, added.id, -1)
        assertEquals(added.id, holder.uiState.value.activeTab.widgets[initialSize - 1].id)

        holder.removeWidget(tabId, added.id)
        assertEquals(initialSize, holder.uiState.value.activeTab.widgets.size)
    }

    @Test
    fun presetSwitchCanPreserveOrReplaceTabsAndExportsValidJson() {
        val holder = createHolder()

        val customTabId = holder.createTab("Custom Lab", TabIcon.STAR)
        holder.applyVisualPreset(VisualPreset.APPLE_HEALTH_CLEAN, replaceTabs = false)
        assertEquals(VisualPreset.APPLE_HEALTH_CLEAN, holder.uiState.value.config.visualPreset)
        assertTrue(holder.uiState.value.config.tabs.any { it.id == customTabId })

        holder.applyVisualPreset(VisualPreset.GOOGLE_HEALTH_FOCUS, replaceTabs = true)
        assertEquals(VisualPreset.GOOGLE_HEALTH_FOCUS, holder.uiState.value.config.visualPreset)
        assertNotEquals(customTabId, holder.uiState.value.activeTab.id)

        val exported = holder.exportConfigJson()
        assertTrue(exported.contains("GOOGLE_HEALTH_FOCUS"))
    }

    @Test
    fun aiCoachPersistsPreferencesToneAndCapturesChatFeedback() {
        val store = InMemoryConfigStore()
        val holder = createHolder(store)

        holder.openAiCoach()
        assertTrue(holder.uiState.value.isAiCoachOpen)

        holder.setCoachingTone(CoachingTone.PERFORMANCE)
        assertEquals(CoachingTone.PERFORMANCE, store.memory.coachingTone)

        holder.addAiPreference("Training for half marathon in October")
        assertTrue(store.memory.preferences.contains("Training for half marathon in October"))

        holder.applyQuickAdjustment("Legs feel sore today")
        assertTrue(store.memory.todayFeedback.contains("Legs feel sore today"))

        holder.removeTodayFeedback("Legs feel sore today")
        assertEquals(false, store.memory.todayFeedback.contains("Legs feel sore today"))

        holder.closeAiCoach()
        assertEquals(false, holder.uiState.value.isAiCoachOpen)
    }
}
