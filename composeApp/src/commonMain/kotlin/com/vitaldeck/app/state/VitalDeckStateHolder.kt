package com.vitaldeck.app.state

import com.vitaldeck.app.data.AiCoachEngine
import com.vitaldeck.app.data.DashboardConfigStore
import com.vitaldeck.app.data.GadgetbridgeController
import com.vitaldeck.app.data.HealthDataSource
import com.vitaldeck.app.data.PresetLayouts
import com.vitaldeck.app.data.SampleHealthDataProvider
import com.vitaldeck.app.domain.HealthInsightsEngine
import com.vitaldeck.app.domain.HealthPatternAnalyzer
import com.vitaldeck.app.domain.model.AiChatMessage
import com.vitaldeck.app.domain.model.AiChatRole
import com.vitaldeck.app.domain.model.AiCoachBrief
import com.vitaldeck.app.domain.model.AiCoachMemory
import com.vitaldeck.app.domain.model.AiEngineState
import com.vitaldeck.app.domain.model.AiEngineStatus
import com.vitaldeck.app.domain.model.CoachingTone
import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.DashboardConfig
import com.vitaldeck.app.domain.model.DashboardTab
import com.vitaldeck.app.domain.model.DashboardWidget
import com.vitaldeck.app.domain.model.DerivedInsights
import com.vitaldeck.app.domain.model.GadgetbridgeDataType
import com.vitaldeck.app.domain.model.GadgetbridgeDevice
import com.vitaldeck.app.domain.model.GadgetbridgeFlavor
import com.vitaldeck.app.domain.model.GadgetbridgeStatus
import com.vitaldeck.app.domain.model.HealthPatternReport
import com.vitaldeck.app.domain.model.HealthPermissionState
import com.vitaldeck.app.domain.model.HistoryRange
import com.vitaldeck.app.domain.model.HistorySyncState
import com.vitaldeck.app.domain.model.HistorySyncStatus
import com.vitaldeck.app.domain.model.LongTermTrendSummary
import com.vitaldeck.app.domain.model.MetricHistoryData
import com.vitaldeck.app.domain.model.TabIcon
import com.vitaldeck.app.domain.model.ThemeMode
import com.vitaldeck.app.domain.model.VisualPreset
import com.vitaldeck.app.domain.model.WidgetSize
import com.vitaldeck.app.domain.model.WidgetType
import com.vitaldeck.app.domain.model.emptyHealthSnapshot
import com.vitaldeck.app.domain.model.hasAnyTelemetry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
    val patternReport: HealthPatternReport,
    val longTermSummary: LongTermTrendSummary? = null,
    val aiBrief: AiCoachBrief? = null,
    val aiMemory: AiCoachMemory = AiCoachMemory(),
    val aiChatMessages: List<AiChatMessage> = emptyList(),
    val isAiCoachOpen: Boolean = false,
    val isAiChatStreaming: Boolean = false,
    val permissionState: HealthPermissionState = HealthPermissionState.NOT_GRANTED,
    val hasFullHistoryAccess: Boolean = true,
    val hasBackgroundSyncAccess: Boolean = true,
    val isRefreshing: Boolean = false,
    val isEditMode: Boolean = false,
    val statusMessage: String? = null,
    val selectedMetric: WidgetType? = null,
    val historyRange: HistoryRange = HistoryRange.WEEK,
    val historyOffset: Int = 0,
    val historyData: MetricHistoryData? = null,
    val isHistoryLoading: Boolean = false,
    val tabBackStack: List<String> = emptyList(),
    val onboardingOpenedFromSettings: Boolean = false
) {
    val activeTab: DashboardTab
        get() = config.tabs.firstOrNull { it.id == config.activeTabId } ?: config.tabs.first()

    val shouldShowOnboarding: Boolean
        get() = onboardingOpenedFromSettings || (
            !config.hasCompletedOnboarding &&
                !config.demoModeEnabled &&
                permissionState != HealthPermissionState.GRANTED &&
                permissionState != HealthPermissionState.PARTIAL
            )
}

/**
 * Central multiplatform state manager for onboarding, opt-in Demo Mode, instant cached live data,
 * multi-tab backstack navigation, Health Connect / HealthKit telemetry, background history archive sync,
 * wearable companion sync, and on-device AICore Gemini Nano 4 Fast coaching.
 */
class VitalDeckStateHolder(
    private val healthDataSource: HealthDataSource,
    private val gadgetbridgeController: GadgetbridgeController,
    private val aiCoachEngine: AiCoachEngine,
    private val configStore: DashboardConfigStore,
    private val scope: CoroutineScope
) {
    private var refreshCounter = 0
    private var autoHistorySyncTriggered = false
    private var historyJob: Job? = null
    private var aiBriefJob: Job? = null
    private var aiChatJob: Job? = null
    private val json = Json { prettyPrint = true; encodeDefaults = true }

    val gadgetbridgeStatus: StateFlow<GadgetbridgeStatus> = gadgetbridgeController.status
    val aiEngineStatus: StateFlow<AiEngineStatus> = aiCoachEngine.status
    val historySyncStatus: StateFlow<HistorySyncStatus> = healthDataSource.historySyncStatus

    private val _uiState: MutableStateFlow<VitalDeckUiState>
    val uiState: StateFlow<VitalDeckUiState>

    init {
        val loadedConfig = configStore.loadConfig()
            ?.takeIf { it.tabs.isNotEmpty() }
            ?: PresetLayouts.defaultConfig()

        val loadedAiMemory = configStore.loadAiMemory()

        // Hydrate immediately from cached live telemetry (if present) so cold starts render
        // real metrics in 0ms instead of waiting seconds for Health Connect IPC!
        val cachedLive = if (!loadedConfig.demoModeEnabled) {
            configStore.loadCachedSnapshot()?.takeIf { !it.isDemoData }
        } else {
            null
        }

        val initialSnapshot = when {
            loadedConfig.demoModeEnabled ->
                SampleHealthDataProvider.createDemoSnapshot(healthDataSource.platform)
            cachedLive != null -> cachedLive
            else -> emptyHealthSnapshot(
                platform = healthDataSource.platform,
                nowMillis = Clock.System.now().toEpochMilliseconds()
            )
        }

        val initialInsights = HealthInsightsEngine.compute(initialSnapshot)
        val initialPatternReport = HealthPatternAnalyzer.analyze(
            snapshot = initialSnapshot,
            insights = initialInsights,
            memory = loadedAiMemory
        )
        val initialBrief = configStore.loadCachedAiBrief()?.takeIf { initialSnapshot.hasAnyTelemetry() }
            ?: if (initialSnapshot.hasAnyTelemetry()) {
                HealthPatternAnalyzer.buildFallbackBrief(
                    snapshot = initialSnapshot,
                    insights = initialInsights,
                    report = initialPatternReport,
                    memory = loadedAiMemory,
                    engineLabel = aiCoachEngine.status.value.activeModelLabel
                )
            } else {
                null
            }

        val initialPermission = if (cachedLive != null) {
            HealthPermissionState.GRANTED
        } else {
            HealthPermissionState.NOT_GRANTED
        }

        _uiState = MutableStateFlow(
            VitalDeckUiState(
                config = loadedConfig,
                snapshot = initialSnapshot,
                insights = initialInsights,
                patternReport = initialPatternReport,
                aiBrief = initialBrief,
                aiMemory = loadedAiMemory,
                permissionState = initialPermission,
                isRefreshing = !loadedConfig.demoModeEnabled && loadedConfig.hasCompletedOnboarding
            )
        )
        uiState = _uiState.asStateFlow()

        gadgetbridgeController.setOnSyncCompletedCallback {
            refreshHealthData(showStatusBanner = false)
        }

        // Observe background history archive sync completion to refresh cached charts & AI long-term baselines
        scope.launch {
            var lastSyncStamp: Long? = null
            historySyncStatus.collect { status ->
                if (status.state == HistorySyncState.SYNCED &&
                    status.lastSyncedEpochMillis != null &&
                    status.lastSyncedEpochMillis != lastSyncStamp
                ) {
                    lastSyncStamp = status.lastSyncedEpochMillis
                    historyCache.clear()
                    val summary = healthDataSource.getLongTermTrendSummary()
                    _uiState.update { current ->
                        val updatedReport = HealthPatternAnalyzer.analyze(
                            snapshot = current.snapshot,
                            insights = current.insights,
                            memory = current.aiMemory,
                            longTermSummary = summary
                        )
                        current.copy(
                            longTermSummary = summary,
                            patternReport = updatedReport
                        )
                    }
                    val activeMetric = _uiState.value.selectedMetric
                    val activeRange = _uiState.value.historyRange
                    if (activeMetric != null && activeRange != HistoryRange.DAY && !_uiState.value.config.demoModeEnabled) {
                        loadMetricHistory(
                            metric = activeMetric,
                            range = activeRange,
                            offset = _uiState.value.historyOffset,
                            showSpinner = false
                        )
                    }
                }
            }
        }

        // Probe Android AICore for Gemini Nano 4 Fast in background
        scope.launch {
            aiCoachEngine.checkAvailability()
            if (_uiState.value.snapshot.hasAnyTelemetry()) {
                val engineState = aiCoachEngine.status.value.state
                if (engineState == AiEngineState.READY_AICORE_FAST || engineState == AiEngineState.READY_AICORE_DEFAULT) {
                    refreshAiBrief(forceRegenerate = false)
                }
            }
        }

        scope.launch {
            val perm = healthDataSource.getPermissionState()
            if ((perm == HealthPermissionState.GRANTED || perm == HealthPermissionState.PARTIAL) &&
                !_uiState.value.config.hasCompletedOnboarding
            ) {
                updateConfig { it.copy(hasCompletedOnboarding = true) }
            }
            _uiState.update { it.copy(permissionState = perm) }
            if (!_uiState.value.config.demoModeEnabled &&
                (perm == HealthPermissionState.GRANTED || perm == HealthPermissionState.PARTIAL)
            ) {
                refreshHealthData(showStatusBanner = false)
            } else {
                _uiState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    // ---- Onboarding & Permissions ----

    fun requestHealthPermissions() {
        scope.launch {
            val newState = healthDataSource.requestPermissions()
            val connected = newState == HealthPermissionState.GRANTED || newState == HealthPermissionState.PARTIAL
            if (connected) {
                updateConfig { it.copy(hasCompletedOnboarding = true, demoModeEnabled = false) }
                _uiState.update { it.copy(onboardingOpenedFromSettings = false) }
            }
            val hasFullHistory = if (connected) healthDataSource.hasFullHistoryAccess() else true
            val hasBgSync = if (connected) healthDataSource.hasBackgroundSyncAccess() else true
            _uiState.update {
                it.copy(
                    permissionState = newState,
                    hasFullHistoryAccess = hasFullHistory,
                    hasBackgroundSyncAccess = hasBgSync,
                    statusMessage = when (newState) {
                        HealthPermissionState.GRANTED -> if (hasFullHistory && hasBgSync) {
                            "Connected to ${healthDataSource.platform.displayName} — importing history in background"
                        } else if (hasFullHistory) {
                            "Connected to ${healthDataSource.platform.displayName} (full history)"
                        } else {
                            "Connected to ${healthDataSource.platform.displayName}"
                        }
                        HealthPermissionState.PARTIAL -> "Connected to ${healthDataSource.platform.displayName} (partial access)"
                        HealthPermissionState.NEEDS_INSTALL -> "Install or update Health Connect to sync live data"
                        HealthPermissionState.UNAVAILABLE -> "${healthDataSource.platform.displayName} is unavailable on this device"
                        HealthPermissionState.NOT_GRANTED -> "Permission not granted. You can try again or enable Demo Mode."
                    }
                )
            }
            if (connected) {
                historyCache.clear()
                autoHistorySyncTriggered = true
                healthDataSource.schedulePeriodicBackgroundSync()
                healthDataSource.triggerBackgroundHistoryImport(forceFullRescan = false)
                refreshHealthData(showStatusBanner = false)
            }
        }
    }

    fun requestFullHistoryPermission() {
        scope.launch {
            val granted = healthDataSource.requestFullHistoryPermission()
            val perm = healthDataSource.getPermissionState()
            val hasBgSync = healthDataSource.hasBackgroundSyncAccess()
            historyCache.clear()
            _uiState.update {
                it.copy(
                    permissionState = perm,
                    hasFullHistoryAccess = granted,
                    hasBackgroundSyncAccess = hasBgSync,
                    statusMessage = when {
                        granted && hasBgSync -> "Full history & background sync unlocked — importing archive now"
                        granted -> "Full multi-year ${healthDataSource.platform.displayName} history unlocked"
                        else -> "Allow 'Read past data' & background read in ${healthDataSource.platform.displayName}"
                    }
                )
            }
            refreshHealthData(showStatusBanner = false, showProgressBar = false)
            val currentMetric = _uiState.value.selectedMetric
            if (currentMetric != null) {
                loadMetricHistory(
                    metric = currentMetric,
                    range = _uiState.value.historyRange,
                    offset = _uiState.value.historyOffset,
                    showSpinner = true
                )
            }
        }
    }

    fun triggerManualHistorySync(forceFullRescan: Boolean = false) {
        if (_uiState.value.config.demoModeEnabled) return
        healthDataSource.schedulePeriodicBackgroundSync()
        healthDataSource.triggerBackgroundHistoryImport(forceFullRescan = forceFullRescan)
        _uiState.update {
            it.copy(
                statusMessage = if (forceFullRescan) {
                    "Re-importing full Health Connect history in the background..."
                } else {
                    "Syncing latest Health Connect changes in the background..."
                }
            )
        }
    }

    fun startDemoModeFromOnboarding() {
        updateConfig { it.copy(hasCompletedOnboarding = true, demoModeEnabled = true) }
        _uiState.update { it.copy(onboardingOpenedFromSettings = false) }
        refreshHealthData(showStatusBanner = false)
    }

    fun skipOnboardingToEmptyDashboard() {
        updateConfig { it.copy(hasCompletedOnboarding = true, demoModeEnabled = false) }
        _uiState.update { it.copy(onboardingOpenedFromSettings = false) }
        refreshHealthData(showStatusBanner = false)
    }

    fun reopenOnboarding() {
        _uiState.update {
            it.copy(
                onboardingOpenedFromSettings = true,
                selectedMetric = null,
                statusMessage = null
            )
        }
    }

    fun dismissReopenedOnboarding() {
        _uiState.update { it.copy(onboardingOpenedFromSettings = false) }
    }

    fun setDemoModeEnabled(enabled: Boolean) {
        historyCache.clear()
        updateConfig { it.copy(demoModeEnabled = enabled, hasCompletedOnboarding = true) }
        _uiState.update { it.copy(onboardingOpenedFromSettings = false) }
        refreshHealthData(showStatusBanner = true)
        val currentMetric = _uiState.value.selectedMetric
        if (currentMetric != null) {
            loadMetricHistory(currentMetric, _uiState.value.historyRange, _uiState.value.historyOffset)
        }
    }

    fun openPlatformHealthSettings() {
        healthDataSource.openPlatformHealthSettings()
    }

    fun refreshHealthData(
        showStatusBanner: Boolean = true,
        showProgressBar: Boolean = showStatusBanner
    ) {
        scope.launch {
            if (showProgressBar) {
                _uiState.update { it.copy(isRefreshing = true) }
            }
            refreshCounter++
            val perm = healthDataSource.getPermissionState()
            val connected = perm == HealthPermissionState.GRANTED || perm == HealthPermissionState.PARTIAL
            val fullHistory = if (connected) healthDataSource.hasFullHistoryAccess() else true
            val bgSync = if (connected) healthDataSource.hasBackgroundSyncAccess() else true

            // Automatically schedule periodic 6h delta sync + run initial background backfill once per session
            if (connected && !_uiState.value.config.demoModeEnabled && !autoHistorySyncTriggered) {
                autoHistorySyncTriggered = true
                healthDataSource.schedulePeriodicBackgroundSync()
                healthDataSource.triggerBackgroundHistoryImport(forceFullRescan = false)
            }

            val finalSnapshot = if (_uiState.value.config.demoModeEnabled) {
                SampleHealthDataProvider.createDemoSnapshot(healthDataSource.platform, refreshCounter)
            } else {
                val live = if (connected) {
                    healthDataSource.readTodaySnapshot()
                } else {
                    null
                }
                if (live != null) {
                    configStore.saveCachedSnapshot(live)
                    live
                } else {
                    emptyHealthSnapshot(
                        platform = healthDataSource.platform,
                        nowMillis = Clock.System.now().toEpochMilliseconds()
                    )
                }
            }

            val longTermSummary = if (_uiState.value.config.demoModeEnabled || !connected) {
                null
            } else {
                healthDataSource.getLongTermTrendSummary()
            }

            val message = if (showStatusBanner) {
                when {
                    _uiState.value.config.demoModeEnabled -> "Demo Mode active — showing sample telemetry"
                    !connected ->
                        "Connect ${healthDataSource.platform.displayName} to sync live metrics"
                    else -> "Synced latest data from ${healthDataSource.platform.displayName}"
                }
            } else {
                null
            }

            val computedInsights = HealthInsightsEngine.compute(finalSnapshot)
            val currentMemory = _uiState.value.aiMemory
            val computedReport = HealthPatternAnalyzer.analyze(
                snapshot = finalSnapshot,
                insights = computedInsights,
                memory = currentMemory,
                longTermSummary = longTermSummary
            )
            val updatedBrief = if (!finalSnapshot.hasAnyTelemetry()) {
                null
            } else {
                _uiState.value.aiBrief ?: HealthPatternAnalyzer.buildFallbackBrief(
                    snapshot = finalSnapshot,
                    insights = computedInsights,
                    report = computedReport,
                    memory = currentMemory,
                    engineLabel = aiCoachEngine.status.value.activeModelLabel
                )
            }

            _uiState.update { current ->
                val refreshedHistory = if (current.selectedMetric != null &&
                    current.historyRange == HistoryRange.DAY &&
                    current.historyOffset == 0 &&
                    current.historyData != null
                ) {
                    reconcileTodayHistoryWithSnapshot(
                        metric = current.selectedMetric,
                        history = current.historyData,
                        snapshot = finalSnapshot,
                        insights = computedInsights,
                        isDemoMode = current.config.demoModeEnabled
                    )
                } else {
                    current.historyData
                }
                current.copy(
                    permissionState = perm,
                    hasFullHistoryAccess = fullHistory,
                    hasBackgroundSyncAccess = bgSync,
                    longTermSummary = longTermSummary,
                    snapshot = finalSnapshot,
                    insights = computedInsights,
                    patternReport = computedReport,
                    aiBrief = updatedBrief,
                    historyData = refreshedHistory,
                    isRefreshing = false,
                    statusMessage = message
                )
            }

            if (finalSnapshot.hasAnyTelemetry() && _uiState.value.isAiCoachOpen) {
                refreshAiBrief(forceRegenerate = true)
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    // ---- Metric Detail & Multi-Period History (Day / Week / Month / 6M / Year) ----

    private val historyCache = mutableMapOf<Triple<WidgetType, HistoryRange, Int>, MetricHistoryData>()

    fun openMetricDetail(metric: WidgetType) {
        val defaultRange = HistoryRange.DAY
        val state = _uiState.value
        val cachedOrSeed = historyCache[Triple(metric, defaultRange, 0)]
            ?: buildInstantTodaySeed(metric, state.snapshot, state.insights)
        _uiState.update {
            it.copy(
                selectedMetric = metric,
                historyRange = defaultRange,
                historyOffset = 0,
                historyData = cachedOrSeed,
                isHistoryLoading = cachedOrSeed == null
            )
        }
        val now = Clock.System.now().toEpochMilliseconds()
        if (!state.config.demoModeEnabled &&
            (now - state.snapshot.lastUpdatedEpochMillis) > 10_000L
        ) {
            refreshHealthData(showStatusBanner = false, showProgressBar = false)
        }
        loadMetricHistory(metric, defaultRange, 0, showSpinner = cachedOrSeed == null)
    }

    fun closeMetricDetail() {
        historyJob?.cancel()
        _uiState.update {
            it.copy(
                selectedMetric = null,
                historyData = null,
                isHistoryLoading = false
            )
        }
    }

    fun selectHistoryRange(range: HistoryRange) {
        val metric = _uiState.value.selectedMetric ?: return
        val cached = historyCache[Triple(metric, range, 0)]
        _uiState.update {
            it.copy(
                historyRange = range,
                historyOffset = 0,
                historyData = cached ?: it.historyData,
                isHistoryLoading = cached == null
            )
        }
        loadMetricHistory(metric, range, 0, showSpinner = cached == null)
    }

    fun stepHistoryPeriod(delta: Int) {
        val metric = _uiState.value.selectedMetric ?: return
        val newOffset = (_uiState.value.historyOffset + delta).coerceAtMost(0)
        if (newOffset == _uiState.value.historyOffset) return
        val range = _uiState.value.historyRange
        val cached = historyCache[Triple(metric, range, newOffset)]
        _uiState.update {
            it.copy(
                historyOffset = newOffset,
                historyData = cached ?: it.historyData,
                isHistoryLoading = cached == null
            )
        }
        loadMetricHistory(metric, range, newOffset, showSpinner = cached == null)
    }

    fun jumpToCurrentHistoryPeriod() {
        val metric = _uiState.value.selectedMetric ?: return
        val range = _uiState.value.historyRange
        val cached = historyCache[Triple(metric, range, 0)]
        _uiState.update {
            it.copy(
                historyOffset = 0,
                historyData = cached ?: it.historyData,
                isHistoryLoading = cached == null
            )
        }
        loadMetricHistory(metric, range, 0, showSpinner = cached == null)
    }

    private fun buildInstantTodaySeed(
        metric: WidgetType,
        snapshot: DailyHealthSnapshot,
        insights: DerivedInsights
    ): MetricHistoryData? {
        if (!snapshot.hasAnyTelemetry()) return null
        val base = com.vitaldeck.app.data.MetricHistoryHelper.build(
            metric = metric,
            range = HistoryRange.DAY,
            periodOffset = 0,
            periodTitle = snapshot.dateLabel,
            buckets = emptyList()
        )
        return reconcileTodayHistoryWithSnapshot(
            metric = metric,
            history = base,
            snapshot = snapshot,
            insights = insights,
            isDemoMode = snapshot.isDemoData
        ).takeIf { it.hasData }
    }

    private fun loadMetricHistory(
        metric: WidgetType,
        range: HistoryRange,
        offset: Int,
        showSpinner: Boolean = true
    ) {
        historyJob?.cancel()
        if (showSpinner) {
            _uiState.update { it.copy(isHistoryLoading = true) }
        }
        historyJob = scope.launch {
            val isDemo = _uiState.value.config.demoModeEnabled
            val data = if (isDemo) {
                SampleHealthDataProvider.createDemoHistory(metric, range, offset)
            } else {
                healthDataSource.readMetricHistory(metric, range, offset)
            }
            _uiState.update { current ->
                if (current.selectedMetric == metric &&
                    current.historyRange == range &&
                    current.historyOffset == offset
                ) {
                    // 1. If Health Connect returned a fresher authoritative Today aggregate for Steps/Calories,
                    //    push it straight back into the Home snapshot so the Dashboard tile is never stale.
                    val syncedSnapshot = if (!isDemo &&
                        range == HistoryRange.DAY &&
                        offset == 0 &&
                        data != null &&
                        data.hasData &&
                        data.primaryNumericValue != null
                    ) {
                        val value = data.primaryNumericValue
                        val freshSnap = when (metric) {
                            WidgetType.STEPS_CARD -> {
                                val freshSteps = kotlin.math.round(value).toInt()
                                val updatedWeekly = if (current.snapshot.weeklySteps.isNotEmpty()) {
                                    current.snapshot.weeklySteps.dropLast(1) +
                                        current.snapshot.weeklySteps.last().copy(value = freshSteps.toDouble())
                                } else current.snapshot.weeklySteps
                                current.snapshot.copy(
                                    steps = freshSteps,
                                    weeklySteps = updatedWeekly,
                                    lastUpdatedEpochMillis = Clock.System.now().toEpochMilliseconds()
                                )
                            }
                            WidgetType.ACTIVITY_RINGS -> {
                                current.snapshot.copy(
                                    activeCaloriesKcal = kotlin.math.round(value).toInt(),
                                    lastUpdatedEpochMillis = Clock.System.now().toEpochMilliseconds()
                                )
                            }
                            else -> current.snapshot
                        }
                        if (freshSnap != current.snapshot) {
                            configStore.saveCachedSnapshot(freshSnap)
                        }
                        freshSnap
                    } else {
                        current.snapshot
                    }

                    val updatedInsights = if (syncedSnapshot != current.snapshot) {
                        HealthInsightsEngine.compute(syncedSnapshot)
                    } else {
                        current.insights
                    }
                    val updatedReport = if (syncedSnapshot != current.snapshot) {
                        HealthPatternAnalyzer.analyze(syncedSnapshot, updatedInsights, current.aiMemory)
                    } else {
                        current.patternReport
                    }

                    // 2. Guarantee 1:1 parity between Home screen tiles and Today's Day detail view
                    //    across EVERY metric (derived scores, primary sleep, latest HR/HRV/SpO2/weight, Demo Mode).
                    val reconciledHistory = if (range == HistoryRange.DAY && offset == 0 && data != null) {
                        reconcileTodayHistoryWithSnapshot(
                            metric = metric,
                            history = data,
                            snapshot = syncedSnapshot,
                            insights = updatedInsights,
                            isDemoMode = isDemo
                        )
                    } else {
                        data
                    }

                    if (reconciledHistory != null) {
                        historyCache[Triple(metric, range, offset)] = reconciledHistory
                    }

                    current.copy(
                        snapshot = syncedSnapshot,
                        insights = updatedInsights,
                        patternReport = updatedReport,
                        historyData = reconciledHistory ?: current.historyData,
                        isHistoryLoading = false
                    )
                } else {
                    current
                }
            }
        }
    }

    private fun reconcileTodayHistoryWithSnapshot(
        metric: WidgetType,
        history: MetricHistoryData,
        snapshot: DailyHealthSnapshot,
        insights: DerivedInsights,
        isDemoMode: Boolean
    ): MetricHistoryData {
        val meta = com.vitaldeck.app.data.MetricHistoryHelper.metaFor(metric)
        val sourceList = history.sourceApps.ifEmpty {
            listOfNotNull(snapshot.metricSources[metric]).flatMap { it.split("•").map(String::trim) }.filter(String::isNotBlank)
        }
        return when (metric) {
            WidgetType.STEPS_CARD -> if (snapshot.steps > 0) {
                history.copy(
                    hasData = true,
                    primarySummaryLabel = "Total",
                    primarySummaryValue = meta.formatValue(snapshot.steps.toDouble()),
                    primaryNumericValue = snapshot.steps.toDouble(),
                    sourceApps = sourceList
                )
            } else history

            WidgetType.ACTIVITY_RINGS -> if (snapshot.activeCaloriesKcal > 0) {
                history.copy(
                    hasData = true,
                    primarySummaryLabel = "Total",
                    primarySummaryValue = meta.formatValue(snapshot.activeCaloriesKcal.toDouble()),
                    primaryNumericValue = snapshot.activeCaloriesKcal.toDouble(),
                    sourceApps = sourceList
                )
            } else history

            WidgetType.READINESS_GAUGE -> if (insights.readinessScore > 0) {
                history.copy(
                    hasData = true,
                    primarySummaryLabel = "Today's Score",
                    primarySummaryValue = "${insights.readinessScore} / 100",
                    primaryNumericValue = insights.readinessScore.toDouble(),
                    sourceApps = sourceList
                )
            } else history

            WidgetType.BODY_BATTERY -> if (insights.bodyBatteryCurrent > 0) {
                val lowVal = (insights.bodyBatteryPeak - insights.bodyBatteryDrain).coerceIn(5, insights.bodyBatteryCurrent)
                history.copy(
                    hasData = true,
                    primarySummaryLabel = "Current",
                    primarySummaryValue = "${insights.bodyBatteryCurrent} / 100",
                    minLabel = "$lowVal / 100",
                    maxLabel = "${insights.bodyBatteryPeak} / 100",
                    primaryNumericValue = insights.bodyBatteryCurrent.toDouble(),
                    sourceApps = sourceList
                )
            } else history

            WidgetType.STRESS_LEVEL -> if (snapshot.stressAverage > 0) {
                val points = if (history.points.any { it.value > 0.0 }) history.points else snapshot.stressHourly
                history.copy(
                    hasData = true,
                    primarySummaryLabel = "Today Average",
                    primarySummaryValue = "${snapshot.stressAverage}",
                    avgLabel = "${snapshot.stressAverage}",
                    points = points,
                    primaryNumericValue = snapshot.stressAverage.toDouble(),
                    sourceApps = sourceList
                )
            } else history

            WidgetType.CARDIO_LOAD -> if (insights.cardioLoadToday > 0) {
                history.copy(
                    hasData = true,
                    primarySummaryLabel = "Today's Load",
                    primarySummaryValue = "${insights.cardioLoadToday}",
                    primaryNumericValue = insights.cardioLoadToday.toDouble(),
                    sourceApps = sourceList
                )
            } else history

            WidgetType.SLEEP_STAGES -> if (snapshot.sleepSummary.totalMinutes > 0) {
                val hours = snapshot.sleepSummary.totalMinutes / 60.0
                history.copy(
                    hasData = true,
                    primarySummaryLabel = "Last Night",
                    primarySummaryValue = com.vitaldeck.app.ui.components.FormatUtils.formatDurationMinutes(snapshot.sleepSummary.totalMinutes),
                    primaryNumericValue = hours,
                    sourceApps = sourceList
                )
            } else history

            WidgetType.HEART_RATE -> if (snapshot.currentHeartRateBpm > 0) {
                history.copy(
                    hasData = true,
                    primarySummaryLabel = "Latest",
                    primarySummaryValue = "${snapshot.currentHeartRateBpm} bpm",
                    minLabel = if (snapshot.minHeartRateBpm > 0) "${snapshot.minHeartRateBpm} bpm" else history.minLabel,
                    maxLabel = if (snapshot.maxHeartRateBpm > 0) "${snapshot.maxHeartRateBpm} bpm" else history.maxLabel,
                    primaryNumericValue = snapshot.currentHeartRateBpm.toDouble(),
                    sourceApps = sourceList
                )
            } else history

            WidgetType.HRV_STATUS -> if (snapshot.hrvMs > 0.0) {
                history.copy(
                    hasData = true,
                    primarySummaryLabel = "Latest",
                    primarySummaryValue = meta.formatValue(snapshot.hrvMs),
                    primaryNumericValue = snapshot.hrvMs,
                    sourceApps = sourceList
                )
            } else history

            WidgetType.SPO2_RESPIRATION -> if (snapshot.spo2Percent > 0.0) {
                history.copy(
                    hasData = true,
                    primarySummaryLabel = "Latest",
                    primarySummaryValue = meta.formatValue(snapshot.spo2Percent),
                    primaryNumericValue = snapshot.spo2Percent,
                    sourceApps = sourceList
                )
            } else history

            WidgetType.BODY_COMPOSITION -> if (snapshot.weightKg != null && snapshot.weightKg > 0.0) {
                history.copy(
                    hasData = true,
                    primarySummaryLabel = "Latest",
                    primarySummaryValue = meta.formatValue(snapshot.weightKg),
                    primaryNumericValue = snapshot.weightKg,
                    sourceApps = sourceList
                )
            } else history

            else -> if (isDemoMode) history else history
        }
    }

    // ---- Visual Preset & Theme Customization ----

    fun applyVisualPreset(preset: VisualPreset, replaceTabs: Boolean) {
        updateConfig { current ->
            if (replaceTabs) {
                PresetLayouts.forPreset(preset, currentThemeMode = current.themeMode)
                    .copy(
                        demoModeEnabled = current.demoModeEnabled,
                        hasCompletedOnboarding = current.hasCompletedOnboarding
                    )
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

    fun toggleEditMode(force: Boolean? = null) {
        _uiState.update { it.copy(isEditMode = force ?: !it.isEditMode) }
    }

    // ---- Multi-Tab Customization ----

    fun selectTab(tabId: String) {
        val currentTabId = _uiState.value.config.activeTabId
        if (currentTabId == tabId) return
        if (_uiState.value.config.tabs.none { it.id == tabId }) return

        val updatedStack = (_uiState.value.tabBackStack.filterNot { it == currentTabId || it == tabId } + currentTabId)
            .takeLast(8)
        updateConfig { current -> current.copy(activeTabId = tabId) }
        _uiState.update { it.copy(tabBackStack = updatedStack) }
    }

    fun popTabBack(): Boolean {
        val validIds = _uiState.value.config.tabs.map { it.id }.toSet()
        val stack = _uiState.value.tabBackStack.filter { it in validIds && it != _uiState.value.config.activeTabId }
        val previous = stack.lastOrNull() ?: return false
        updateConfig { current -> current.copy(activeTabId = previous) }
        _uiState.update { it.copy(tabBackStack = stack.dropLast(1)) }
        return true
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
        val current = _uiState.value.config
        val fresh = PresetLayouts.forPreset(current.visualPreset, current.themeMode).copy(
            demoModeEnabled = current.demoModeEnabled,
            hasCompletedOnboarding = current.hasCompletedOnboarding
        )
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

    // ---- AI Coach (AICore Gemini Nano 4 Fast + Cross-Metric Pattern Engine) ----

    fun openAiCoach() {
        _uiState.update {
            it.copy(
                isAiCoachOpen = true,
                selectedMetric = null
            )
        }
        scope.launch {
            if (aiCoachEngine.status.value.state == AiEngineState.CHECKING) {
                aiCoachEngine.checkAvailability()
            }
            aiCoachEngine.warmup()
        }
        val state = _uiState.value
        if (state.snapshot.hasAnyTelemetry() &&
            (state.aiBrief == null || state.aiBrief.engineUsed.startsWith("Checking"))
        ) {
            refreshAiBrief(forceRegenerate = false)
        }
    }

    fun closeAiCoach() {
        _uiState.update { it.copy(isAiCoachOpen = false) }
    }

    fun recheckAiModelAvailability() {
        scope.launch {
            aiCoachEngine.checkAvailability()
            val engineState = aiCoachEngine.status.value.state
            if (engineState == AiEngineState.READY_AICORE_FAST || engineState == AiEngineState.READY_AICORE_DEFAULT) {
                aiCoachEngine.warmup()
                if (_uiState.value.snapshot.hasAnyTelemetry()) {
                    refreshAiBrief(forceRegenerate = true)
                }
            }
        }
    }

    fun downloadAiModel() {
        scope.launch {
            aiCoachEngine.downloadModel()
            val engineState = aiCoachEngine.status.value.state
            if (engineState == AiEngineState.READY_AICORE_FAST || engineState == AiEngineState.READY_AICORE_DEFAULT) {
                aiCoachEngine.warmup()
                if (_uiState.value.snapshot.hasAnyTelemetry()) {
                    refreshAiBrief(forceRegenerate = true)
                }
            }
        }
    }

    fun refreshAiBrief(forceRegenerate: Boolean = true) {
        val current = _uiState.value
        if (!current.snapshot.hasAnyTelemetry()) {
            val emptyBrief = HealthPatternAnalyzer.buildFallbackBrief(
                snapshot = current.snapshot,
                insights = current.insights,
                report = current.patternReport,
                memory = current.aiMemory,
                engineLabel = aiCoachEngine.status.value.activeModelLabel
            )
            _uiState.update { it.copy(aiBrief = emptyBrief) }
            return
        }
        if (!forceRegenerate && current.aiBrief != null && !current.aiBrief.isGenerating &&
            current.aiBrief.engineUsed == aiCoachEngine.status.value.activeModelLabel
        ) {
            return
        }

        aiBriefJob?.cancel()
        val report = HealthPatternAnalyzer.analyze(
            snapshot = current.snapshot,
            insights = current.insights,
            memory = current.aiMemory,
            longTermSummary = current.longTermSummary
        )
        val engineLabel = aiCoachEngine.status.value.activeModelLabel
        val fallbackSeed = HealthPatternAnalyzer.buildFallbackBrief(
            snapshot = current.snapshot,
            insights = current.insights,
            report = report,
            memory = current.aiMemory,
            engineLabel = engineLabel
        )

        _uiState.update {
            it.copy(
                patternReport = report,
                aiBrief = (it.aiBrief ?: fallbackSeed).copy(
                    engineUsed = engineLabel,
                    isGenerating = true,
                    streamingMarkdown = ""
                )
            )
        }

        aiBriefJob = scope.launch {
            val rawBuffer = StringBuilder()
            try {
                aiCoachEngine.streamDailyBrief(
                    report = report,
                    memory = current.aiMemory,
                    snapshot = current.snapshot,
                    insights = current.insights
                ).collect { chunk ->
                    rawBuffer.append(chunk)
                    val parsed = parseStructuredBrief(
                        rawText = rawBuffer.toString(),
                        fallback = fallbackSeed,
                        engineLabel = aiCoachEngine.status.value.activeModelLabel,
                        isGenerating = true
                    )
                    _uiState.update { it.copy(aiBrief = parsed) }
                }
            } finally {
                val finalBrief = parseStructuredBrief(
                    rawText = rawBuffer.toString(),
                    fallback = fallbackSeed,
                    engineLabel = aiCoachEngine.status.value.activeModelLabel,
                    isGenerating = false
                )
                configStore.saveCachedAiBrief(finalBrief)
                _uiState.update { it.copy(aiBrief = finalBrief) }
            }
        }
    }

    fun sendAiChatMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || _uiState.value.isAiChatStreaming) return

        val now = Clock.System.now().toEpochMilliseconds()
        val userMsg = AiChatMessage(
            id = "u_$now",
            role = AiChatRole.USER,
            text = text,
            timestampMillis = now
        )

        // Automatically capture actionable coaching constraints / feedback so the AI adapts!
        val extractedAdjustment = HealthPatternAnalyzer.extractAdjustmentNote(text)
        val updatedMemory = if (extractedAdjustment != null &&
            _uiState.value.aiMemory.todayFeedback.none { it.equals(extractedAdjustment, ignoreCase = true) }
        ) {
            val nextMemory = _uiState.value.aiMemory.copy(
                todayFeedback = (_uiState.value.aiMemory.todayFeedback + extractedAdjustment).takeLast(5)
            )
            configStore.saveAiMemory(nextMemory)
            nextMemory
        } else {
            _uiState.value.aiMemory
        }

        val updatedReport = HealthPatternAnalyzer.analyze(
            snapshot = _uiState.value.snapshot,
            insights = _uiState.value.insights,
            memory = updatedMemory,
            longTermSummary = _uiState.value.longTermSummary
        )

        val priorHistory = _uiState.value.aiChatMessages
        val assistantId = "a_${now + 1}"
        val assistantPlaceholder = AiChatMessage(
            id = assistantId,
            role = AiChatRole.ASSISTANT,
            text = "",
            timestampMillis = now + 1,
            isStreaming = true
        )

        _uiState.update {
            it.copy(
                aiMemory = updatedMemory,
                patternReport = updatedReport,
                aiChatMessages = it.aiChatMessages + userMsg + assistantPlaceholder,
                isAiChatStreaming = true
            )
        }

        aiChatJob?.cancel()
        aiChatJob = scope.launch {
            val replyBuffer = StringBuilder()
            try {
                aiCoachEngine.streamChatReply(
                    userMessage = text,
                    history = priorHistory,
                    report = updatedReport,
                    memory = updatedMemory,
                    snapshot = _uiState.value.snapshot,
                    insights = _uiState.value.insights
                ).collect { chunk ->
                    replyBuffer.append(chunk)
                    val streamed = replyBuffer.toString()
                    _uiState.update { state ->
                        state.copy(
                            aiChatMessages = state.aiChatMessages.map { msg ->
                                if (msg.id == assistantId) msg.copy(text = streamed, isStreaming = true) else msg
                            }
                        )
                    }
                }
            } finally {
                val finalReply = replyBuffer.toString().trim().ifEmpty {
                    HealthPatternAnalyzer.buildFallbackChatReply(
                        userMessage = text,
                        snapshot = _uiState.value.snapshot,
                        insights = _uiState.value.insights,
                        report = updatedReport,
                        memory = updatedMemory
                    )
                }
                _uiState.update { state ->
                    state.copy(
                        isAiChatStreaming = false,
                        aiChatMessages = state.aiChatMessages.map { msg ->
                            if (msg.id == assistantId) msg.copy(text = finalReply, isStreaming = false) else msg
                        }
                    )
                }
            }
        }
    }

    fun applyQuickAdjustment(note: String) {
        val clean = note.trim()
        if (clean.isEmpty()) return
        updateAiMemory { mem ->
            if (mem.todayFeedback.any { it.equals(clean, ignoreCase = true) }) {
                mem
            } else {
                mem.copy(todayFeedback = (mem.todayFeedback + clean).takeLast(5))
            }
        }
        refreshAiBrief(forceRegenerate = true)
    }

    fun removeTodayFeedback(note: String) {
        updateAiMemory { mem ->
            mem.copy(todayFeedback = mem.todayFeedback.filterNot { it == note })
        }
        refreshAiBrief(forceRegenerate = true)
    }

    fun addAiPreference(note: String) {
        val clean = note.trim()
        if (clean.isEmpty()) return
        updateAiMemory { mem ->
            if (mem.preferences.any { it.equals(clean, ignoreCase = true) }) {
                mem
            } else {
                mem.copy(preferences = (mem.preferences + clean).takeLast(6))
            }
        }
        refreshAiBrief(forceRegenerate = true)
    }

    fun removeAiPreference(note: String) {
        updateAiMemory { mem ->
            mem.copy(preferences = mem.preferences.filterNot { it == note })
        }
        refreshAiBrief(forceRegenerate = true)
    }

    fun setCoachingTone(tone: CoachingTone) {
        if (_uiState.value.aiMemory.coachingTone == tone) return
        updateAiMemory { it.copy(coachingTone = tone) }
        refreshAiBrief(forceRegenerate = true)
    }

    fun clearAiChat() {
        aiChatJob?.cancel()
        _uiState.update { it.copy(aiChatMessages = emptyList(), isAiChatStreaming = false) }
    }

    private fun updateAiMemory(transform: (AiCoachMemory) -> AiCoachMemory) {
        val updated = transform(_uiState.value.aiMemory)
        configStore.saveAiMemory(updated)
        val report = HealthPatternAnalyzer.analyze(
            snapshot = _uiState.value.snapshot,
            insights = _uiState.value.insights,
            memory = updated,
            longTermSummary = _uiState.value.longTermSummary
        )
        _uiState.update { it.copy(aiMemory = updated, patternReport = report) }
    }

    private fun parseStructuredBrief(
        rawText: String,
        fallback: AiCoachBrief,
        engineLabel: String,
        isGenerating: Boolean
    ): AiCoachBrief {
        val cleaned = rawText.trim()
        if (cleaned.isEmpty()) {
            return fallback.copy(
                engineUsed = engineLabel,
                isGenerating = isGenerating,
                streamingMarkdown = ""
            )
        }

        val sections = mutableMapOf<String, StringBuilder>()
        var currentKey: String? = null
        val keys = listOf("HEADLINE", "SO_FAR", "TODAY", "SLEEP", "RECOVERY", "WORKOUT")

        cleaned.lineSequence().forEach { rawLine ->
            val stripped = rawLine.trim().trimStart('*', '-', '#').trim()
            val matchedKey = keys.firstOrNull { key ->
                stripped.uppercase().startsWith("$key:") || stripped.uppercase().startsWith("**$key**:")
            }
            if (matchedKey != null) {
                currentKey = matchedKey
                val afterColon = stripped.substringAfter(':', "").trim().trim('*').trim()
                val sb = sections.getOrPut(matchedKey) { StringBuilder() }
                if (afterColon.isNotEmpty()) {
                    if (sb.isNotEmpty()) sb.append(' ')
                    sb.append(afterColon)
                }
            } else if (currentKey != null && stripped.isNotEmpty()) {
                val sb = sections.getOrPut(currentKey!!) { StringBuilder() }
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(stripped)
            }
        }

        val headline = sections["HEADLINE"]?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: fallback.headline
        val soFar = sections["SO_FAR"]?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: fallback.daySoFarInsight
        val today = sections["TODAY"]?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (sections.isEmpty() && !isGenerating) cleaned else fallback.todayStrategy
        val sleep = sections["SLEEP"]?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: fallback.sleepInsight
        val recovery = sections["RECOVERY"]?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: fallback.recoveryInsight
        val workout = sections["WORKOUT"]?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            ?: fallback.workoutInsight

        return AiCoachBrief(
            headline = headline,
            todayStrategy = today,
            sleepInsight = sleep,
            recoveryInsight = recovery,
            workoutInsight = workout,
            daySoFarInsight = soFar,
            streamingMarkdown = cleaned,
            engineUsed = engineLabel,
            generatedAtMillis = Clock.System.now().toEpochMilliseconds(),
            isGenerating = isGenerating
        )
    }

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
