package com.vitaldeck.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.vitaldeck.app.data.createPlatformServices
import com.vitaldeck.app.domain.model.WidgetType
import com.vitaldeck.app.state.VitalDeckStateHolder
import com.vitaldeck.app.ui.components.GadgetbridgeHubContent
import com.vitaldeck.app.ui.navigation.PlatformBackHandler
import com.vitaldeck.app.ui.screens.AiCoachScreen
import com.vitaldeck.app.ui.screens.DashboardScreen
import com.vitaldeck.app.ui.screens.MetricDetailScreen
import com.vitaldeck.app.ui.screens.OnboardingScreen
import com.vitaldeck.app.ui.screens.SettingsAndSourcesContent
import com.vitaldeck.app.ui.screens.TabManagerContent
import com.vitaldeck.app.ui.screens.WidgetCatalogContent
import com.vitaldeck.app.ui.theme.LocalVitalDeckTokens
import com.vitaldeck.app.ui.theme.VitalDeckTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AppForegroundNotifier {
    private val _resumeCounter = MutableStateFlow(0L)
    val resumeCounter: StateFlow<Long> = _resumeCounter.asStateFlow()

    fun notifyResumed() {
        _resumeCounter.value = _resumeCounter.value + 1L
    }
}

private enum class ActiveSheet {
    GADGETBRIDGE,
    TAB_MANAGER,
    WIDGET_CATALOG,
    SETTINGS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VitalDeckApp() {
    val scope = rememberCoroutineScope()
    val services = remember { createPlatformServices() }
    val stateHolder = remember(services) {
        VitalDeckStateHolder(
            healthDataSource = services.healthDataSource,
            gadgetbridgeController = services.gadgetbridgeController,
            aiCoachEngine = services.aiCoachEngine,
            configStore = services.configStore,
            scope = scope
        )
    }

    val uiState by stateHolder.uiState.collectAsState()
    val gadgetbridgeStatus by stateHolder.gadgetbridgeStatus.collectAsState()
    val aiEngineStatus by stateHolder.aiEngineStatus.collectAsState()
    val historySyncStatus by stateHolder.historySyncStatus.collectAsState()
    val resumeTick by AppForegroundNotifier.resumeCounter.collectAsState()

    // Silently refresh live telemetry whenever returning to foreground so tiles & Day view stay up-to-date.
    LaunchedEffect(resumeTick) {
        if (resumeTick > 1L && !uiState.config.demoModeEnabled && !uiState.shouldShowOnboarding) {
            stateHolder.refreshHealthData(showStatusBanner = false)
        }
    }

    // Proper LIFO sheet stack so nested sheets (e.g. Settings -> Gadgetbridge Hub) pop back cleanly.
    var sheetStack by remember { mutableStateOf<List<ActiveSheet>>(emptyList()) }
    fun pushSheet(sheet: ActiveSheet) {
        if (sheetStack.lastOrNull() != sheet) {
            sheetStack = sheetStack + sheet
        }
    }
    fun popSheet() {
        if (sheetStack.isNotEmpty()) {
            sheetStack = sheetStack.dropLast(1)
        }
    }

    // Keep last non-null metric briefly so the slide-out exit animation renders cleanly.
    var lastRenderedMetric by remember { mutableStateOf<WidgetType?>(null) }
    if (uiState.selectedMetric != null) {
        lastRenderedMetric = uiState.selectedMetric
    }

    val hasInternalBackDestination =
        sheetStack.isNotEmpty() ||
            uiState.isAiCoachOpen ||
            uiState.selectedMetric != null ||
            uiState.onboardingOpenedFromSettings ||
            uiState.isEditMode ||
            uiState.tabBackStack.isNotEmpty()

    // Single authoritative BackHandler with strict layered priority:
    // 1. Sheet stack -> 2. AI Coach -> 3. Metric Detail -> 4. Reopened Onboarding -> 5. Edit Mode -> 6. Tab history
    PlatformBackHandler(enabled = hasInternalBackDestination) {
        when {
            sheetStack.isNotEmpty() -> popSheet()
            uiState.isAiCoachOpen -> stateHolder.closeAiCoach()
            uiState.selectedMetric != null -> stateHolder.closeMetricDetail()
            uiState.onboardingOpenedFromSettings -> stateHolder.dismissReopenedOnboarding()
            uiState.isEditMode -> stateHolder.toggleEditMode(false)
            uiState.tabBackStack.isNotEmpty() -> stateHolder.popTabBack()
        }
    }

    VitalDeckTheme(
        preset = uiState.config.visualPreset,
        themeMode = uiState.config.themeMode,
        compactSpacing = uiState.config.compactSpacing
    ) {
        val tokens = LocalVitalDeckTokens.current

        Box(modifier = Modifier.fillMaxSize()) {
            if (uiState.shouldShowOnboarding) {
                OnboardingScreen(
                    platform = services.healthDataSource.platform,
                    permissionState = uiState.permissionState,
                    selectedPreset = uiState.config.visualPreset,
                    isGadgetbridgeSupported = gadgetbridgeStatus.isSupportedPlatform,
                    statusMessage = uiState.statusMessage,
                    onSelectPreset = { preset -> stateHolder.applyVisualPreset(preset, replaceTabs = true) },
                    onConnectHealth = stateHolder::requestHealthPermissions,
                    onOpenHealthSettings = stateHolder::openPlatformHealthSettings,
                    onOpenGadgetbridgeSetup = { pushSheet(ActiveSheet.GADGETBRIDGE) },
                    onStartDemoMode = stateHolder::startDemoModeFromOnboarding,
                    onSkipToEmptyDashboard = stateHolder::skipOnboardingToEmptyDashboard
                )
            } else {
                // Keep DashboardScreen mounted beneath overlays so scroll state never resets!
                DashboardScreen(
                    uiState = uiState,
                    gadgetbridgeStatus = gadgetbridgeStatus,
                    aiEngineStatus = aiEngineStatus,
                    historySyncStatus = historySyncStatus,
                    onSelectTab = stateHolder::selectTab,
                    onToggleEditMode = { stateHolder.toggleEditMode() },
                    onRefreshHealth = { stateHolder.refreshHealthData(showStatusBanner = true) },
                    onOpenAiCoach = stateHolder::openAiCoach,
                    onWidgetClick = { widgetType ->
                        when (widgetType) {
                            WidgetType.GADGETBRIDGE_SYNC -> pushSheet(ActiveSheet.GADGETBRIDGE)
                            WidgetType.AI_COACH_BRIEF -> stateHolder.openAiCoach()
                            else -> stateHolder.openMetricDetail(widgetType)
                        }
                    },
                    onQuickSyncGadgetbridge = { stateHolder.triggerGadgetbridgeSync(null) },
                    onTriggerGadgetbridgeExport = stateHolder::triggerGadgetbridgeDbExport,
                    onOpenGadgetbridgeHub = { pushSheet(ActiveSheet.GADGETBRIDGE) },
                    onOpenTabManager = { pushSheet(ActiveSheet.TAB_MANAGER) },
                    onOpenWidgetCatalog = { pushSheet(ActiveSheet.WIDGET_CATALOG) },
                    onOpenSettings = { pushSheet(ActiveSheet.SETTINGS) },
                    onQuickSwitchPreset = { preset -> stateHolder.applyVisualPreset(preset, replaceTabs = true) },
                    onMoveWidget = stateHolder::moveWidget,
                    onCycleWidgetSize = stateHolder::cycleWidgetSize,
                    onRemoveWidget = stateHolder::removeWidget,
                    onConnectHealth = stateHolder::requestHealthPermissions,
                    onRequestFullHistory = stateHolder::requestFullHistoryPermission,
                    onDismissBanner = stateHolder::clearStatusMessage
                )

                AnimatedVisibility(
                    visible = uiState.selectedMetric != null,
                    enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                    exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
                ) {
                    val detailMetric = uiState.selectedMetric ?: lastRenderedMetric
                    if (detailMetric != null) {
                        MetricDetailScreen(
                            metric = detailMetric,
                            sourceLabel = services.healthDataSource.platform.displayName,
                            isDemoMode = uiState.config.demoModeEnabled,
                            range = uiState.historyRange,
                            periodOffset = uiState.historyOffset,
                            historyData = uiState.historyData,
                            isLoading = uiState.isHistoryLoading,
                            recentSleepSessions = uiState.snapshot.sleepSummary.recentSessions,
                            hasFullHistoryAccess = uiState.hasFullHistoryAccess,
                            hasBackgroundSyncAccess = uiState.hasBackgroundSyncAccess,
                            historySyncStatus = historySyncStatus,
                            onRequestFullHistory = stateHolder::requestFullHistoryPermission,
                            onBack = stateHolder::closeMetricDetail,
                            onSelectRange = stateHolder::selectHistoryRange,
                            onStepPeriod = stateHolder::stepHistoryPeriod,
                            onJumpToCurrent = stateHolder::jumpToCurrentHistoryPeriod
                        )
                    }
                }

                AnimatedVisibility(
                    visible = uiState.isAiCoachOpen,
                    enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                    exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
                ) {
                    AiCoachScreen(
                        snapshot = uiState.snapshot,
                        insights = uiState.insights,
                        patternReport = uiState.patternReport,
                        brief = uiState.aiBrief,
                        engineStatus = aiEngineStatus,
                        memory = uiState.aiMemory,
                        chatMessages = uiState.aiChatMessages,
                        isChatStreaming = uiState.isAiChatStreaming,
                        onBack = stateHolder::closeAiCoach,
                        onRefreshBrief = { stateHolder.refreshAiBrief(forceRegenerate = true) },
                        onDownloadModel = stateHolder::downloadAiModel,
                        onRecheckModel = stateHolder::recheckAiModelAvailability,
                        onSelectTone = stateHolder::setCoachingTone,
                        onApplyQuickAdjustment = stateHolder::applyQuickAdjustment,
                        onRemoveTodayFeedback = stateHolder::removeTodayFeedback,
                        onAddPreference = stateHolder::addAiPreference,
                        onRemovePreference = stateHolder::removeAiPreference,
                        onSendMessage = stateHolder::sendAiChatMessage,
                        onClearChat = stateHolder::clearAiChat
                    )
                }
            }
        }

        val currentSheet = sheetStack.lastOrNull()
        if (currentSheet != null) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { popSheet() },
                sheetState = sheetState,
                containerColor = tokens.cardBackground,
                contentColor = tokens.textPrimary
            ) {
                when (currentSheet) {
                    ActiveSheet.GADGETBRIDGE -> GadgetbridgeHubContent(
                        status = gadgetbridgeStatus,
                        onClose = { popSheet() },
                        onRefreshFlavors = stateHolder::refreshGadgetbridgeFlavors,
                        onSelectFlavor = stateHolder::selectGadgetbridgeFlavor,
                        onUpdateDataTypes = stateHolder::setGadgetbridgeDataTypes,
                        onAddDevice = stateHolder::addOrUpdateGadgetbridgeDevice,
                        onRemoveDevice = stateHolder::removeGadgetbridgeDevice,
                        onTriggerSync = stateHolder::triggerGadgetbridgeSync,
                        onTriggerConnect = stateHolder::triggerGadgetbridgeConnect,
                        onTriggerDisconnect = stateHolder::triggerGadgetbridgeDisconnect,
                        onTriggerDbExport = stateHolder::triggerGadgetbridgeDbExport,
                        onTriggerZipExport = stateHolder::triggerGadgetbridgeZipExport,
                        onConfigureAutoSync = stateHolder::configureGadgetbridgeAutoSync,
                        onOpenGadgetbridge = stateHolder::openGadgetbridgeApp
                    )

                    ActiveSheet.TAB_MANAGER -> TabManagerContent(
                        tabs = uiState.config.tabs,
                        activeTabId = uiState.config.activeTabId,
                        onClose = { popSheet() },
                        onSelectTab = stateHolder::selectTab,
                        onCreateTab = { title, icon -> stateHolder.createTab(title, icon) },
                        onRenameTab = stateHolder::renameTab,
                        onDuplicateTab = stateHolder::duplicateTab,
                        onMoveTab = stateHolder::moveTab,
                        onDeleteTab = stateHolder::deleteTab
                    )

                    ActiveSheet.WIDGET_CATALOG -> WidgetCatalogContent(
                        activeTabTitle = uiState.activeTab.title,
                        existingTypesInTab = uiState.activeTab.widgets.map { it.type }.toSet(),
                        onClose = { popSheet() },
                        onAddWidget = { type, size -> stateHolder.addWidgetToActiveTab(type, size) }
                    )

                    ActiveSheet.SETTINGS -> SettingsAndSourcesContent(
                        config = uiState.config,
                        platform = services.healthDataSource.platform,
                        permissionState = uiState.permissionState,
                        hasFullHistoryAccess = uiState.hasFullHistoryAccess,
                        hasBackgroundSyncAccess = uiState.hasBackgroundSyncAccess,
                        historySyncStatus = historySyncStatus,
                        onClose = { popSheet() },
                        onApplyPreset = stateHolder::applyVisualPreset,
                        onSelectThemeMode = stateHolder::setThemeMode,
                        onToggleCompactSpacing = stateHolder::setCompactSpacing,
                        onToggleDemoMode = stateHolder::setDemoModeEnabled,
                        onRequestHealthPermissions = stateHolder::requestHealthPermissions,
                        onRequestFullHistory = stateHolder::requestFullHistoryPermission,
                        onSyncHistoryNow = { force -> stateHolder.triggerManualHistorySync(force) },
                        onOpenPlatformHealthSettings = stateHolder::openPlatformHealthSettings,
                        onReopenOnboarding = {
                            sheetStack = emptyList()
                            stateHolder.reopenOnboarding()
                        },
                        onOpenGadgetbridgeHub = { pushSheet(ActiveSheet.GADGETBRIDGE) },
                        onResetLayout = stateHolder::resetToDefaultLayout
                    )
                }
            }
        }
    }
}
