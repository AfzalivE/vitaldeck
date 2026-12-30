package com.vitaldeck.app

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.vitaldeck.app.data.createPlatformServices
import com.vitaldeck.app.domain.model.WidgetType
import com.vitaldeck.app.state.VitalDeckStateHolder
import com.vitaldeck.app.ui.components.GadgetbridgeHubContent
import com.vitaldeck.app.ui.screens.DashboardScreen
import com.vitaldeck.app.ui.screens.MetricDetailScreen
import com.vitaldeck.app.ui.screens.OnboardingScreen
import com.vitaldeck.app.ui.screens.SettingsAndSourcesContent
import com.vitaldeck.app.ui.screens.TabManagerContent
import com.vitaldeck.app.ui.screens.WidgetCatalogContent
import com.vitaldeck.app.ui.theme.LocalVitalDeckTokens
import com.vitaldeck.app.ui.theme.VitalDeckTheme

private enum class ActiveSheet {
    NONE,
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
            configStore = services.configStore,
            scope = scope
        )
    }

    val uiState by stateHolder.uiState.collectAsState()
    val gadgetbridgeStatus by stateHolder.gadgetbridgeStatus.collectAsState()
    var activeSheet by remember { mutableStateOf(ActiveSheet.NONE) }

    VitalDeckTheme(
        preset = uiState.config.visualPreset,
        themeMode = uiState.config.themeMode,
        compactSpacing = uiState.config.compactSpacing
    ) {
        val tokens = LocalVitalDeckTokens.current
        val selectedMetric = uiState.selectedMetric

        when {
            uiState.shouldShowOnboarding -> {
                OnboardingScreen(
                    platform = services.healthDataSource.platform,
                    permissionState = uiState.permissionState,
                    selectedPreset = uiState.config.visualPreset,
                    isGadgetbridgeSupported = gadgetbridgeStatus.isSupportedPlatform,
                    statusMessage = uiState.statusMessage,
                    onSelectPreset = { preset -> stateHolder.applyVisualPreset(preset, replaceTabs = true) },
                    onConnectHealth = stateHolder::requestHealthPermissions,
                    onOpenHealthSettings = stateHolder::openPlatformHealthSettings,
                    onOpenGadgetbridgeSetup = { activeSheet = ActiveSheet.GADGETBRIDGE },
                    onStartDemoMode = stateHolder::startDemoModeFromOnboarding,
                    onSkipToEmptyDashboard = stateHolder::skipOnboardingToEmptyDashboard
                )
            }

            selectedMetric != null -> {
                MetricDetailScreen(
                    metric = selectedMetric,
                    sourceLabel = services.healthDataSource.platform.displayName,
                    isDemoMode = uiState.config.demoModeEnabled,
                    range = uiState.historyRange,
                    periodOffset = uiState.historyOffset,
                    historyData = uiState.historyData,
                    isLoading = uiState.isHistoryLoading,
                    onBack = stateHolder::closeMetricDetail,
                    onSelectRange = stateHolder::selectHistoryRange,
                    onStepPeriod = stateHolder::stepHistoryPeriod,
                    onJumpToCurrent = stateHolder::jumpToCurrentHistoryPeriod
                )
            }

            else -> {
                DashboardScreen(
                    uiState = uiState,
                    gadgetbridgeStatus = gadgetbridgeStatus,
                    onSelectTab = stateHolder::selectTab,
                    onToggleEditMode = { stateHolder.toggleEditMode() },
                    onRefreshHealth = { stateHolder.refreshHealthData(showStatusBanner = true) },
                    onWidgetClick = { widgetType ->
                        if (widgetType == WidgetType.GADGETBRIDGE_SYNC) {
                            activeSheet = ActiveSheet.GADGETBRIDGE
                        } else {
                            stateHolder.openMetricDetail(widgetType)
                        }
                    },
                    onQuickSyncGadgetbridge = { stateHolder.triggerGadgetbridgeSync(null) },
                    onTriggerGadgetbridgeExport = stateHolder::triggerGadgetbridgeDbExport,
                    onOpenGadgetbridgeHub = { activeSheet = ActiveSheet.GADGETBRIDGE },
                    onOpenTabManager = { activeSheet = ActiveSheet.TAB_MANAGER },
                    onOpenWidgetCatalog = { activeSheet = ActiveSheet.WIDGET_CATALOG },
                    onOpenSettings = { activeSheet = ActiveSheet.SETTINGS },
                    onQuickSwitchPreset = { preset -> stateHolder.applyVisualPreset(preset, replaceTabs = false) },
                    onMoveWidget = stateHolder::moveWidget,
                    onCycleWidgetSize = stateHolder::cycleWidgetSize,
                    onRemoveWidget = stateHolder::removeWidget,
                    onConnectHealth = stateHolder::requestHealthPermissions,
                    onDismissBanner = stateHolder::clearStatusMessage
                )
            }
        }

        if (activeSheet != ActiveSheet.NONE) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { activeSheet = ActiveSheet.NONE },
                sheetState = sheetState,
                containerColor = tokens.cardBackground,
                contentColor = tokens.textPrimary
            ) {
                when (activeSheet) {
                    ActiveSheet.GADGETBRIDGE -> GadgetbridgeHubContent(
                        status = gadgetbridgeStatus,
                        onClose = { activeSheet = ActiveSheet.NONE },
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
                        onClose = { activeSheet = ActiveSheet.NONE },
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
                        onClose = { activeSheet = ActiveSheet.NONE },
                        onAddWidget = { type, size -> stateHolder.addWidgetToActiveTab(type, size) }
                    )

                    ActiveSheet.SETTINGS -> SettingsAndSourcesContent(
                        config = uiState.config,
                        platform = services.healthDataSource.platform,
                        permissionState = uiState.permissionState,
                        onClose = { activeSheet = ActiveSheet.NONE },
                        onApplyPreset = stateHolder::applyVisualPreset,
                        onSelectThemeMode = stateHolder::setThemeMode,
                        onToggleCompactSpacing = stateHolder::setCompactSpacing,
                        onToggleDemoMode = stateHolder::setDemoModeEnabled,
                        onRequestHealthPermissions = stateHolder::requestHealthPermissions,
                        onOpenPlatformHealthSettings = stateHolder::openPlatformHealthSettings,
                        onReopenOnboarding = {
                            activeSheet = ActiveSheet.NONE
                            stateHolder.reopenOnboarding()
                        },
                        onOpenGadgetbridgeHub = { activeSheet = ActiveSheet.GADGETBRIDGE },
                        onResetLayout = stateHolder::resetToDefaultLayout
                    )

                    ActiveSheet.NONE -> Unit
                }
            }
        }
    }
}
