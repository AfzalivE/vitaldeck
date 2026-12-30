package com.vitaldeck.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.vitaldeck.app.data.PresetLayouts
import com.vitaldeck.app.data.SampleHealthDataProvider
import com.vitaldeck.app.domain.HealthInsightsEngine
import com.vitaldeck.app.domain.HealthPatternAnalyzer
import com.vitaldeck.app.domain.model.AiChatMessage
import com.vitaldeck.app.domain.model.AiChatRole
import com.vitaldeck.app.domain.model.AiCoachMemory
import com.vitaldeck.app.domain.model.AiEngineState
import com.vitaldeck.app.domain.model.AiEngineStatus
import com.vitaldeck.app.domain.model.AutoSyncConfig
import com.vitaldeck.app.domain.model.CoachingTone
import com.vitaldeck.app.domain.model.GadgetbridgeDataType
import com.vitaldeck.app.domain.model.GadgetbridgeDevice
import com.vitaldeck.app.domain.model.GadgetbridgeFlavor
import com.vitaldeck.app.domain.model.GadgetbridgeStatus
import com.vitaldeck.app.domain.model.HealthPermissionState
import com.vitaldeck.app.domain.model.HealthPlatform
import com.vitaldeck.app.domain.model.HistoryRange
import com.vitaldeck.app.domain.model.SyncLogEntry
import com.vitaldeck.app.domain.model.ThemeMode
import com.vitaldeck.app.domain.model.VisualPreset
import com.vitaldeck.app.domain.model.WidgetType
import com.vitaldeck.app.state.VitalDeckUiState
import com.vitaldeck.app.ui.components.GadgetbridgeHubContent
import com.vitaldeck.app.ui.screens.AiCoachScreen
import com.vitaldeck.app.ui.screens.AiCoachTab
import com.vitaldeck.app.ui.screens.DashboardScreen
import com.vitaldeck.app.ui.screens.MetricDetailScreen
import com.vitaldeck.app.ui.screens.OnboardingScreen
import com.vitaldeck.app.ui.theme.LocalVitalDeckTokens
import com.vitaldeck.app.ui.theme.VitalDeckTheme
import kotlinx.datetime.Clock
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

class ScreenshotGeneratorTest {

    @OptIn(ExperimentalComposeUiApi::class)
    private fun renderPng(
        outputFile: File,
        width: Int = 1080,
        height: Int = 2280,
        density: Float = 2.75f,
        content: @Composable () -> Unit
    ) {
        val scene = ImageComposeScene(
            width = width,
            height = height,
            density = Density(density),
            content = content
        )
        try {
            val image = scene.render()
            val data = image.encodeToData(EncodedImageFormat.PNG)
                ?: error("Failed to encode PNG for ${outputFile.name}")
            outputFile.parentFile?.mkdirs()
            outputFile.writeBytes(data.bytes)
        } finally {
            scene.close()
        }
        assertTrue(outputFile.exists() && outputFile.length() > 10_000L, "Screenshot too small: ${outputFile.name}")
    }

    @Test
    fun renderAllShowcaseScreenshots() {
        val outDir = File(System.getProperty("screenshot.outDir") ?: "../docs/screenshots")
        val now = Clock.System.now().toEpochMilliseconds()

        val liveSnapshot = SampleHealthDataProvider.createDemoSnapshot(HealthPlatform.ANDROID_HEALTH_CONNECT)
            .copy(isDemoData = false, dateLabel = "Wed, Dec 30")
        val insights = HealthInsightsEngine.compute(liveSnapshot)
        val demoMemory = AiCoachMemory(
            preferences = listOf("10K race prep", "Morning workouts"),
            todayFeedback = listOf("Legs slightly tight from yesterday"),
            coachingTone = CoachingTone.PERFORMANCE
        )
        val patternReport = HealthPatternAnalyzer.analyze(liveSnapshot, insights, demoMemory)
        val aiEngineStatus = AiEngineStatus(
            state = AiEngineState.READY_AICORE_FAST,
            activeModelLabel = "Gemini Nano 4 Fast",
            statusDetail = "On-device AICore ready (Gemma 4 E2B)"
        )
        val aiBrief = HealthPatternAnalyzer.buildFallbackBrief(
            snapshot = liveSnapshot,
            insights = insights,
            report = patternReport,
            memory = demoMemory,
            engineLabel = "Gemini Nano 4 Fast"
        )

        val gbStatus = GadgetbridgeStatus(
            isSupportedPlatform = true,
            installedFlavors = listOf(GadgetbridgeFlavor.MAINLINE, GadgetbridgeFlavor.OPENWATCH, GadgetbridgeFlavor.HEALTH_SYNC),
            selectedFlavor = GadgetbridgeFlavor.MAINLINE,
            isSyncing = false,
            lastSyncEpochMillis = now - 180_000L,
            lastSyncMessage = "Ready to sync via Gadgetbridge",
            devices = listOf(
                GadgetbridgeDevice(
                    id = "d1",
                    name = "Garmin Forerunner 265",
                    macAddress = "E4:5F:01:8B:9C:12",
                    deviceTypeLabel = "Garmin Watch",
                    isConnected = true,
                    lastSyncedEpochMillis = now - 180_000L
                ),
                GadgetbridgeDevice(
                    id = "d2",
                    name = "Amazfit Helio Ring",
                    macAddress = "A8:12:4D:77:0F:31",
                    deviceTypeLabel = "Smart Ring",
                    isConnected = true,
                    lastSyncedEpochMillis = now - 900_000L
                )
            ),
            selectedDataTypes = GadgetbridgeDataType.defaultSet,
            autoSync = AutoSyncConfig(enabled = true, intervalMinutes = 60, refreshHealthAfterSync = true),
            logs = listOf(
                SyncLogEntry(now - 180_000L, "Sync Complete", "Updated metrics from your wearable", true),
                SyncLogEntry(now - 195_000L, "Sync Triggered", "Requested sync for Garmin Forerunner 265", true),
                SyncLogEntry(now - 3_600_000L, "Wearable Connected", "Garmin Forerunner 265", true)
            )
        )

        // 1. Garmin Performance (Dark)
        val garminCfg = PresetLayouts.forPreset(VisualPreset.GARMIN_PERFORMANCE, ThemeMode.DARK)
            .copy(hasCompletedOnboarding = true)
        renderPng(File(outDir, "01_garmin_performance_dark.png")) {
            VitalDeckTheme(garminCfg.visualPreset, garminCfg.themeMode, garminCfg.compactSpacing) {
                DashboardScreen(
                    uiState = VitalDeckUiState(
                        config = garminCfg,
                        snapshot = liveSnapshot,
                        insights = insights,
                        patternReport = patternReport,
                        aiBrief = aiBrief,
                        aiMemory = demoMemory,
                        permissionState = HealthPermissionState.GRANTED
                    ),
                    gadgetbridgeStatus = gbStatus,
                    aiEngineStatus = aiEngineStatus,
                    onSelectTab = {}, onToggleEditMode = {}, onRefreshHealth = {}, onOpenAiCoach = {},
                    onWidgetClick = {}, onQuickSyncGadgetbridge = {}, onTriggerGadgetbridgeExport = {},
                    onOpenGadgetbridgeHub = {}, onOpenTabManager = {}, onOpenWidgetCatalog = {},
                    onOpenSettings = {}, onQuickSwitchPreset = {}, onMoveWidget = { _, _, _ -> },
                    onCycleWidgetSize = { _, _ -> }, onRemoveWidget = { _, _ -> },
                    onConnectHealth = {}, onDismissBanner = {}
                )
            }
        }

        // 2. Apple Health Clean (Light)
        val appleCfg = PresetLayouts.forPreset(VisualPreset.APPLE_HEALTH_CLEAN, ThemeMode.LIGHT)
            .copy(hasCompletedOnboarding = true)
        renderPng(File(outDir, "02_apple_health_clean_light.png")) {
            VitalDeckTheme(appleCfg.visualPreset, appleCfg.themeMode, appleCfg.compactSpacing) {
                DashboardScreen(
                    uiState = VitalDeckUiState(
                        config = appleCfg,
                        snapshot = liveSnapshot.copy(sourcePlatform = HealthPlatform.IOS_HEALTHKIT),
                        insights = insights,
                        patternReport = patternReport,
                        aiBrief = aiBrief,
                        aiMemory = demoMemory,
                        permissionState = HealthPermissionState.GRANTED
                    ),
                    gadgetbridgeStatus = gbStatus,
                    aiEngineStatus = aiEngineStatus,
                    onSelectTab = {}, onToggleEditMode = {}, onRefreshHealth = {}, onOpenAiCoach = {},
                    onWidgetClick = {}, onQuickSyncGadgetbridge = {}, onTriggerGadgetbridgeExport = {},
                    onOpenGadgetbridgeHub = {}, onOpenTabManager = {}, onOpenWidgetCatalog = {},
                    onOpenSettings = {}, onQuickSwitchPreset = {}, onMoveWidget = { _, _, _ -> },
                    onCycleWidgetSize = { _, _ -> }, onRemoveWidget = { _, _ -> },
                    onConnectHealth = {}, onDismissBanner = {}
                )
            }
        }

        // 3. Google Health Focus (Dark)
        val googleCfg = PresetLayouts.forPreset(VisualPreset.GOOGLE_HEALTH_FOCUS, ThemeMode.DARK)
            .copy(hasCompletedOnboarding = true)
        renderPng(File(outDir, "03_google_health_focus_dark.png")) {
            VitalDeckTheme(googleCfg.visualPreset, googleCfg.themeMode, googleCfg.compactSpacing) {
                DashboardScreen(
                    uiState = VitalDeckUiState(
                        config = googleCfg,
                        snapshot = liveSnapshot,
                        insights = insights,
                        patternReport = patternReport,
                        aiBrief = aiBrief,
                        aiMemory = demoMemory,
                        permissionState = HealthPermissionState.GRANTED
                    ),
                    gadgetbridgeStatus = gbStatus,
                    aiEngineStatus = aiEngineStatus,
                    onSelectTab = {}, onToggleEditMode = {}, onRefreshHealth = {}, onOpenAiCoach = {},
                    onWidgetClick = {}, onQuickSyncGadgetbridge = {}, onTriggerGadgetbridgeExport = {},
                    onOpenGadgetbridgeHub = {}, onOpenTabManager = {}, onOpenWidgetCatalog = {},
                    onOpenSettings = {}, onQuickSwitchPreset = {}, onMoveWidget = { _, _, _ -> },
                    onCycleWidgetSize = { _, _ -> }, onRemoveWidget = { _, _ -> },
                    onConnectHealth = {}, onDismissBanner = {}
                )
            }
        }

        // 4. Custom Layout Edit Mode
        renderPng(File(outDir, "04_custom_layout_edit_mode.png")) {
            VitalDeckTheme(garminCfg.visualPreset, garminCfg.themeMode, garminCfg.compactSpacing) {
                DashboardScreen(
                    uiState = VitalDeckUiState(
                        config = garminCfg,
                        snapshot = liveSnapshot,
                        insights = insights,
                        patternReport = patternReport,
                        aiBrief = aiBrief,
                        aiMemory = demoMemory,
                        permissionState = HealthPermissionState.GRANTED,
                        isEditMode = true
                    ),
                    gadgetbridgeStatus = gbStatus,
                    aiEngineStatus = aiEngineStatus,
                    onSelectTab = {}, onToggleEditMode = {}, onRefreshHealth = {}, onOpenAiCoach = {},
                    onWidgetClick = {}, onQuickSyncGadgetbridge = {}, onTriggerGadgetbridgeExport = {},
                    onOpenGadgetbridgeHub = {}, onOpenTabManager = {}, onOpenWidgetCatalog = {},
                    onOpenSettings = {}, onQuickSwitchPreset = {}, onMoveWidget = { _, _, _ -> },
                    onCycleWidgetSize = { _, _ -> }, onRemoveWidget = { _, _ -> },
                    onConnectHealth = {}, onDismissBanner = {}
                )
            }
        }

        // 5. Gadgetbridge Sync Hub (clean friendly copy)
        renderPng(File(outDir, "05_gadgetbridge_sync_hub.png")) {
            VitalDeckTheme(garminCfg.visualPreset, garminCfg.themeMode, garminCfg.compactSpacing) {
                val tokens = LocalVitalDeckTokens.current
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(tokens.canvasBackground)
                        .padding(top = 24.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        color = tokens.cardBackground,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        GadgetbridgeHubContent(
                            status = gbStatus,
                            onClose = {}, onRefreshFlavors = {}, onSelectFlavor = {},
                            onUpdateDataTypes = {}, onAddDevice = {}, onRemoveDevice = {},
                            onTriggerSync = {}, onTriggerConnect = {}, onTriggerDisconnect = {},
                            onTriggerDbExport = {}, onTriggerZipExport = {},
                            onConfigureAutoSync = { _, _, _ -> }, onOpenGadgetbridge = {}
                        )
                    }
                }
            }
        }

        // 6. Fresh Install Onboarding Screen
        renderPng(File(outDir, "06_onboarding_health_connect.png")) {
            VitalDeckTheme(garminCfg.visualPreset, garminCfg.themeMode, garminCfg.compactSpacing) {
                OnboardingScreen(
                    platform = HealthPlatform.ANDROID_HEALTH_CONNECT,
                    permissionState = HealthPermissionState.NOT_GRANTED,
                    selectedPreset = VisualPreset.GARMIN_PERFORMANCE,
                    isGadgetbridgeSupported = true,
                    statusMessage = null,
                    onSelectPreset = {},
                    onConnectHealth = {},
                    onOpenHealthSettings = {},
                    onOpenGadgetbridgeSetup = {},
                    onStartDemoMode = {},
                    onSkipToEmptyDashboard = {}
                )
            }
        }

        // 7. Metric Detail & Multi-Period History (Steps - Day view default)
        val stepsHistory = SampleHealthDataProvider.createDemoHistory(
            metric = WidgetType.STEPS_CARD,
            range = HistoryRange.DAY,
            periodOffset = 0
        )
        renderPng(File(outDir, "07_metric_detail_history.png")) {
            VitalDeckTheme(garminCfg.visualPreset, garminCfg.themeMode, garminCfg.compactSpacing) {
                MetricDetailScreen(
                    metric = WidgetType.STEPS_CARD,
                    sourceLabel = "Health Connect",
                    isDemoMode = false,
                    range = HistoryRange.DAY,
                    periodOffset = 0,
                    historyData = stepsHistory,
                    isLoading = false,
                    onBack = {},
                    onSelectRange = {},
                    onStepPeriod = {},
                    onJumpToCurrent = {}
                )
            }
        }

        // 8. AI Coach Brief & Cross-Metric Patterns (Gemini Nano 4 Fast)
        renderPng(File(outDir, "08_ai_coach_brief.png")) {
            VitalDeckTheme(garminCfg.visualPreset, garminCfg.themeMode, garminCfg.compactSpacing) {
                AiCoachScreen(
                    snapshot = liveSnapshot,
                    insights = insights,
                    patternReport = patternReport,
                    brief = aiBrief,
                    engineStatus = aiEngineStatus,
                    memory = demoMemory,
                    chatMessages = emptyList(),
                    isChatStreaming = false,
                    initialTab = AiCoachTab.BRIEF,
                    onBack = {}, onRefreshBrief = {}, onDownloadModel = {}, onRecheckModel = {},
                    onSelectTone = {}, onApplyQuickAdjustment = {}, onRemoveTodayFeedback = {},
                    onAddPreference = {}, onRemovePreference = {}, onSendMessage = {}, onClearChat = {}
                )
            }
        }

        // 9. AI Coach Interactive Chat & Feedback Adaptation
        val demoChat = listOf(
            AiChatMessage(
                id = "m1",
                role = AiChatRole.USER,
                text = "My legs feel slightly tight from yesterday's run and I only have 35 minutes before work. How should I adjust today?",
                timestampMillis = now - 60_000L
            ),
            AiChatMessage(
                id = "m2",
                role = AiChatRole.ASSISTANT,
                text = "Your parasympathetic readiness (${insights.readinessScore}/100, HRV +${com.vitaldeck.app.ui.components.FormatUtils.formatOneDecimal(patternReport.hrvDeltaPercent)}%) is strong, so systemic fatigue isn't the limiter — local lower-body tissue soreness is.\n\nAdjusted 35-min protocol:\n• 8m hip/calf mobility + dynamic warmup\n• 22m Zone 2 cadence spin or brisk incline walk (cap HR <138 bpm to flush legs without eccentric pounding)\n• 5m nasal breathing cooldown\n\nI've saved your tightness note to today's context — tap Update Brief to refresh your daily card.",
                timestampMillis = now - 55_000L
            )
        )
        renderPng(File(outDir, "09_ai_coach_chat.png")) {
            VitalDeckTheme(garminCfg.visualPreset, garminCfg.themeMode, garminCfg.compactSpacing) {
                AiCoachScreen(
                    snapshot = liveSnapshot,
                    insights = insights,
                    patternReport = patternReport,
                    brief = aiBrief,
                    engineStatus = aiEngineStatus,
                    memory = demoMemory.copy(
                        todayFeedback = listOf("Legs slightly tight from yesterday", "Only 35 minutes before work")
                    ),
                    chatMessages = demoChat,
                    isChatStreaming = false,
                    initialTab = AiCoachTab.CHAT,
                    onBack = {}, onRefreshBrief = {}, onDownloadModel = {}, onRecheckModel = {},
                    onSelectTone = {}, onApplyQuickAdjustment = {}, onRemoveTodayFeedback = {},
                    onAddPreference = {}, onRemovePreference = {}, onSendMessage = {}, onClearChat = {}
                )
            }
        }
    }
}
