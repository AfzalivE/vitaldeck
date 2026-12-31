package com.vitaldeck.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vitaldeck.app.domain.model.AiEngineStatus
import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.DashboardTab
import com.vitaldeck.app.domain.model.DashboardWidget
import com.vitaldeck.app.domain.model.DerivedInsights
import com.vitaldeck.app.domain.model.GadgetbridgeStatus
import com.vitaldeck.app.domain.model.HealthPermissionState
import com.vitaldeck.app.domain.model.HistorySyncState
import com.vitaldeck.app.domain.model.HistorySyncStatus
import com.vitaldeck.app.domain.model.VisualPreset
import com.vitaldeck.app.domain.model.WidgetType
import com.vitaldeck.app.state.VitalDeckUiState
import com.vitaldeck.app.ui.components.FormatUtils
import com.vitaldeck.app.ui.components.HealthWidgetCard
import com.vitaldeck.app.ui.components.MetricProgressBar
import com.vitaldeck.app.ui.theme.LocalVitalDeckTokens

private sealed interface DashboardFeedItem {
    val key: String

    data class SectionHeader(
        override val key: String,
        val title: String
    ) : DashboardFeedItem

    data class GoogleQuickGlance(
        override val key: String = "google_quick_glance"
    ) : DashboardFeedItem

    data class FullWidth(
        val widget: DashboardWidget,
        val index: Int,
        val isFeaturedHero: Boolean = false
    ) : DashboardFeedItem {
        override val key: String = widget.id
    }

    data class TwoColumn(
        val left: DashboardWidget,
        val leftIndex: Int,
        val right: DashboardWidget?,
        val rightIndex: Int?
    ) : DashboardFeedItem {
        override val key: String = "${left.id}_${right?.id ?: "empty"}"
    }
}

private fun packWidgetsIntoRows(
    widgets: List<DashboardWidget>,
    startIndex: Int = 0
): List<DashboardFeedItem> {
    val rows = mutableListOf<DashboardFeedItem>()
    var i = 0
    while (i < widgets.size) {
        val current = widgets[i]
        if (current.size.spanColumns >= 2) {
            rows.add(DashboardFeedItem.FullWidth(current, startIndex + i))
            i++
        } else {
            val next = widgets.getOrNull(i + 1)
            if (next != null && next.size.spanColumns == 1) {
                rows.add(DashboardFeedItem.TwoColumn(current, startIndex + i, next, startIndex + i + 1))
                i += 2
            } else {
                rows.add(DashboardFeedItem.TwoColumn(current, startIndex + i, null, null))
                i++
            }
        }
    }
    return rows
}

private fun buildPresetFeedItems(
    preset: VisualPreset,
    widgets: List<DashboardWidget>,
    isEditMode: Boolean
): List<DashboardFeedItem> {
    if (widgets.isEmpty()) return emptyList()
    if (isEditMode) return packWidgetsIntoRows(widgets)

    return when (preset) {
        VisualPreset.GARMIN_PERFORMANCE -> {
            val items = mutableListOf<DashboardFeedItem>()
            val first = widgets.first()
            if (first.size.spanColumns >= 2 && widgets.size > 1) {
                items.add(DashboardFeedItem.SectionHeader("hdr_garmin_focus", "IN FOCUS"))
                items.add(DashboardFeedItem.FullWidth(first, 0, isFeaturedHero = true))
                items.add(DashboardFeedItem.SectionHeader("hdr_garmin_glance", "AT A GLANCE"))
                items.addAll(packWidgetsIntoRows(widgets.drop(1), startIndex = 1))
            } else {
                items.add(DashboardFeedItem.SectionHeader("hdr_garmin_glance", "AT A GLANCE"))
                items.addAll(packWidgetsIntoRows(widgets))
            }
            items
        }

        VisualPreset.APPLE_HEALTH_CLEAN -> {
            // Authentic Apple Health Summary: single-column full-width Pinned + Highlights feed
            val items = mutableListOf<DashboardFeedItem>()
            val pinnedCount = if (widgets.size >= 3) 2 else widgets.size
            items.add(DashboardFeedItem.SectionHeader("hdr_apple_pinned", "Pinned"))
            widgets.take(pinnedCount).forEachIndexed { idx, widget ->
                items.add(DashboardFeedItem.FullWidth(widget, idx, isFeaturedHero = idx == 0))
            }
            val remaining = widgets.drop(pinnedCount)
            if (remaining.isNotEmpty()) {
                items.add(DashboardFeedItem.SectionHeader("hdr_apple_highlights", "Highlights"))
                remaining.forEachIndexed { idx, widget ->
                    items.add(DashboardFeedItem.FullWidth(widget, pinnedCount + idx))
                }
            }
            items
        }

        VisualPreset.GOOGLE_HEALTH_FOCUS -> {
            // Expressive Material 3 / Fitbit Focus: 3-stat quick-glance tonal strip -> Today's Focus hero -> spacious M3 grid
            val items = mutableListOf<DashboardFeedItem>()
            items.add(DashboardFeedItem.GoogleQuickGlance())
            val first = widgets.first()
            items.add(DashboardFeedItem.SectionHeader("hdr_google_focus", "Today's Focus"))
            items.add(DashboardFeedItem.FullWidth(first, 0, isFeaturedHero = true))
            val remaining = widgets.drop(1)
            if (remaining.isNotEmpty()) {
                items.add(DashboardFeedItem.SectionHeader("hdr_google_metrics", "Your Metrics"))
                items.addAll(packWidgetsIntoRows(remaining, startIndex = 1))
            }
            items
        }
    }
}

@Composable
fun DashboardScreen(
    uiState: VitalDeckUiState,
    gadgetbridgeStatus: GadgetbridgeStatus,
    aiEngineStatus: AiEngineStatus = AiEngineStatus(),
    historySyncStatus: HistorySyncStatus = HistorySyncStatus(),
    onSelectTab: (String) -> Unit,
    onToggleEditMode: () -> Unit,
    onRefreshHealth: () -> Unit,
    onOpenAiCoach: () -> Unit = {},
    onWidgetClick: (WidgetType) -> Unit,
    onQuickSyncGadgetbridge: () -> Unit,
    onTriggerGadgetbridgeExport: () -> Unit,
    onOpenGadgetbridgeHub: () -> Unit,
    onOpenTabManager: () -> Unit,
    onOpenWidgetCatalog: () -> Unit,
    onOpenSettings: () -> Unit,
    onQuickSwitchPreset: (VisualPreset) -> Unit,
    onMoveWidget: (String, String, Int) -> Unit,
    onCycleWidgetSize: (String, String) -> Unit,
    onRemoveWidget: (String, String) -> Unit,
    onConnectHealth: () -> Unit,
    onRequestFullHistory: () -> Unit = {},
    onDismissBanner: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    val activeTab = uiState.activeTab
    val visibleWidgets = activeTab.widgets.filter { it.visible }
    val feedItems = buildPresetFeedItems(
        preset = tokens.preset,
        widgets = visibleWidgets,
        isEditMode = uiState.isEditMode
    )
    val isHealthConnected = uiState.permissionState == HealthPermissionState.GRANTED ||
        uiState.permissionState == HealthPermissionState.PARTIAL
    val sourceLabel = when {
        uiState.config.demoModeEnabled -> "Demo Mode"
        isHealthConnected -> uiState.snapshot.sourcePlatform.displayName
        else -> "Not Connected"
    }
    val isLiveSource = !uiState.config.demoModeEnabled && isHealthConnected

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvasBackground)
            .statusBarsPadding()
    ) {
        // Preset-specific Top Header Architecture
        when (tokens.preset) {
            VisualPreset.GARMIN_PERFORMANCE -> GarminDashboardHeader(
                tabTitle = activeTab.title,
                sourceLabel = sourceLabel,
                isLive = isLiveSource,
                dateLabel = uiState.snapshot.dateLabel,
                isSyncing = gadgetbridgeStatus.isSyncing,
                isEditMode = uiState.isEditMode,
                onOpenAiCoach = onOpenAiCoach,
                onOpenWearableHub = onOpenGadgetbridgeHub,
                onRefreshHealth = onRefreshHealth,
                onToggleEditMode = onToggleEditMode,
                onOpenSettings = onOpenSettings
            )

            VisualPreset.APPLE_HEALTH_CLEAN -> AppleDashboardHeader(
                tabTitle = activeTab.title,
                sourceLabel = sourceLabel,
                isLive = isLiveSource,
                dateLabel = uiState.snapshot.dateLabel,
                isSyncing = gadgetbridgeStatus.isSyncing,
                isEditMode = uiState.isEditMode,
                onOpenAiCoach = onOpenAiCoach,
                onOpenWearableHub = onOpenGadgetbridgeHub,
                onRefreshHealth = onRefreshHealth,
                onToggleEditMode = onToggleEditMode,
                onOpenSettings = onOpenSettings
            )

            VisualPreset.GOOGLE_HEALTH_FOCUS -> GoogleDashboardHeader(
                tabTitle = activeTab.title,
                sourceLabel = sourceLabel,
                isLive = isLiveSource,
                dateLabel = uiState.snapshot.dateLabel,
                isSyncing = gadgetbridgeStatus.isSyncing,
                isEditMode = uiState.isEditMode,
                onOpenAiCoach = onOpenAiCoach,
                onOpenWearableHub = onOpenGadgetbridgeHub,
                onRefreshHealth = onRefreshHealth,
                onToggleEditMode = onToggleEditMode,
                onOpenSettings = onOpenSettings
            )
        }

        if (uiState.isRefreshing) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .height(2.5.dp),
                color = tokens.accentPrimary,
                trackColor = tokens.cardElevated
            )
        }

        // Live Background History Archive progress pill (shown during multi-year import, auto-hides when done)
        if (isLiveSource && !uiState.isEditMode && historySyncStatus.state == HistorySyncState.IMPORTING) {
            Surface(
                onClick = onOpenSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 5.dp),
                shape = RoundedCornerShape(14.dp),
                color = tokens.cardElevated,
                border = BorderStroke(1.dp, tokens.accentPrimary.copy(alpha = 0.28f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = null,
                                tint = tokens.accentPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = historySyncStatus.statusDetail.ifBlank { "Importing Health Connect history..." },
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${historySyncStatus.progressPercent}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.accentPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (historySyncStatus.progressPercent / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = tokens.accentPrimary,
                        trackColor = tokens.accentPrimary.copy(alpha = 0.16f)
                    )
                }
            }
        } else if (isLiveSource &&
            !uiState.isEditMode &&
            (!uiState.hasFullHistoryAccess || !uiState.hasBackgroundSyncAccess)
        ) {
            val missingBoth = !uiState.hasFullHistoryAccess && !uiState.hasBackgroundSyncAccess
            val promptLabel = when {
                missingBoth -> "Allow past data & background history sync"
                !uiState.hasFullHistoryAccess -> "Allow past data (>30 days) for All-Time history"
                else -> "Allow background read for auto 6h history sync"
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 5.dp),
                shape = RoundedCornerShape(14.dp),
                color = tokens.accentPrimary.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, tokens.accentPrimary.copy(alpha = 0.28f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = promptLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        onClick = onRequestFullHistory,
                        shape = RoundedCornerShape(999.dp),
                        color = tokens.accentPrimary
                    ) {
                        Text(
                            text = "Allow",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        // Status banner or Connect Health prompt
        if (uiState.statusMessage != null) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clickable(onClick = onDismissBanner),
                shape = RoundedCornerShape(12.dp),
                color = tokens.accentPrimary.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, tokens.accentPrimary.copy(alpha = 0.4f))
            ) {
                Text(
                    text = uiState.statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        } else if (uiState.permissionState == HealthPermissionState.NOT_GRANTED &&
            !uiState.config.demoModeEnabled &&
            !uiState.isEditMode
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(14.dp),
                color = tokens.cardElevated,
                border = BorderStroke(1.dp, tokens.cardBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Connect ${uiState.snapshot.sourcePlatform.displayName} for live metrics, or enable Demo Mode in Settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onConnectHealth,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accentPrimary)
                    ) {
                        Text("Connect", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Live Edit Mode Toolbar
        if (uiState.isEditMode) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(16.dp),
                color = tokens.cardElevated,
                border = BorderStroke(1.dp, tokens.accentPrimary.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Editing \"${activeTab.title}\"",
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.accentPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = onOpenWidgetCatalog,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Rounded.Add, null, Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Widget", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(
                                onClick = onOpenTabManager,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Rounded.ViewCarousel, null, Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Tabs", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VisualPreset.entries.forEach { preset ->
                            val selected = uiState.config.visualPreset == preset
                            val shortLabel = when (preset) {
                                VisualPreset.GARMIN_PERFORMANCE -> "Garmin"
                                VisualPreset.APPLE_HEALTH_CLEAN -> "Apple"
                                VisualPreset.GOOGLE_HEALTH_FOCUS -> "Google"
                            }
                            Surface(
                                onClick = { onQuickSwitchPreset(preset) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) tokens.accentPrimary else tokens.cardBackground,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = shortLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textSecondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Main Adaptive Dashboard Feed
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = if (tokens.preset == VisualPreset.APPLE_HEALTH_CLEAN) 2.dp else 6.dp,
                bottom = 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.gridSpacing)
        ) {
            if (feedItems.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(tokens.cardCornerRadius),
                        color = tokens.cardBackground,
                        border = if (tokens.cardBorderWidth > 0.dp) BorderStroke(tokens.cardBorderWidth, tokens.cardBorder) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("This tab is empty", style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                            Text(
                                "Add widgets from the catalog to build your custom health view.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                            Button(onClick = onOpenWidgetCatalog) {
                                Icon(Icons.Rounded.Add, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Add Widgets")
                            }
                        }
                    }
                }
            } else {
                items(
                    items = feedItems,
                    key = { it.key }
                ) { item ->
                    when (item) {
                        is DashboardFeedItem.SectionHeader -> PresetSectionHeader(
                            title = item.title,
                            preset = tokens.preset
                        )

                        is DashboardFeedItem.GoogleQuickGlance -> GoogleQuickGlanceStrip(
                            snapshot = uiState.snapshot,
                            insights = uiState.insights,
                            onMetricClick = onWidgetClick
                        )

                        is DashboardFeedItem.FullWidth -> {
                            HealthWidgetCard(
                                widget = item.widget,
                                snapshot = uiState.snapshot,
                                insights = uiState.insights,
                                gadgetbridgeStatus = gadgetbridgeStatus,
                                patternReport = uiState.patternReport,
                                aiBrief = uiState.aiBrief,
                                aiEngineStatus = aiEngineStatus,
                                isEditMode = uiState.isEditMode,
                                isFeaturedHero = item.isFeaturedHero,
                                canMoveUp = item.index > 0,
                                canMoveDown = item.index < visibleWidgets.lastIndex,
                                onMoveUp = { onMoveWidget(activeTab.id, item.widget.id, -1) },
                                onMoveDown = { onMoveWidget(activeTab.id, item.widget.id, 1) },
                                onCycleSize = { onCycleWidgetSize(activeTab.id, item.widget.id) },
                                onRemove = { onRemoveWidget(activeTab.id, item.widget.id) },
                                onClick = { onWidgetClick(item.widget.type) },
                                onTriggerGadgetbridgeSync = onQuickSyncGadgetbridge,
                                onTriggerGadgetbridgeExport = onTriggerGadgetbridgeExport,
                                onOpenGadgetbridgeSheet = onOpenGadgetbridgeHub
                            )
                        }

                        is DashboardFeedItem.TwoColumn -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(tokens.gridSpacing)
                            ) {
                                HealthWidgetCard(
                                    widget = item.left,
                                    snapshot = uiState.snapshot,
                                    insights = uiState.insights,
                                    gadgetbridgeStatus = gadgetbridgeStatus,
                                    patternReport = uiState.patternReport,
                                    aiBrief = uiState.aiBrief,
                                    aiEngineStatus = aiEngineStatus,
                                    isEditMode = uiState.isEditMode,
                                    canMoveUp = item.leftIndex > 0,
                                    canMoveDown = item.leftIndex < visibleWidgets.lastIndex,
                                    onMoveUp = { onMoveWidget(activeTab.id, item.left.id, -1) },
                                    onMoveDown = { onMoveWidget(activeTab.id, item.left.id, 1) },
                                    onCycleSize = { onCycleWidgetSize(activeTab.id, item.left.id) },
                                    onRemove = { onRemoveWidget(activeTab.id, item.left.id) },
                                    onClick = { onWidgetClick(item.left.type) },
                                    onTriggerGadgetbridgeSync = onQuickSyncGadgetbridge,
                                    onTriggerGadgetbridgeExport = onTriggerGadgetbridgeExport,
                                    onOpenGadgetbridgeSheet = onOpenGadgetbridgeHub,
                                    modifier = Modifier.weight(1f)
                                )

                                if (item.right != null && item.rightIndex != null) {
                                    HealthWidgetCard(
                                        widget = item.right,
                                        snapshot = uiState.snapshot,
                                        insights = uiState.insights,
                                        gadgetbridgeStatus = gadgetbridgeStatus,
                                        patternReport = uiState.patternReport,
                                        aiBrief = uiState.aiBrief,
                                        aiEngineStatus = aiEngineStatus,
                                        isEditMode = uiState.isEditMode,
                                        canMoveUp = item.rightIndex > 0,
                                        canMoveDown = item.rightIndex < visibleWidgets.lastIndex,
                                        onMoveUp = { onMoveWidget(activeTab.id, item.right.id, -1) },
                                        onMoveDown = { onMoveWidget(activeTab.id, item.right.id, 1) },
                                        onCycleSize = { onCycleWidgetSize(activeTab.id, item.right.id) },
                                        onRemove = { onRemoveWidget(activeTab.id, item.right.id) },
                                        onClick = { onWidgetClick(item.right.type) },
                                        onTriggerGadgetbridgeSync = onQuickSyncGadgetbridge,
                                        onTriggerGadgetbridgeExport = onTriggerGadgetbridgeExport,
                                        onOpenGadgetbridgeSheet = onOpenGadgetbridgeHub,
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.isEditMode) {
                item {
                    OutlinedButton(
                        onClick = onOpenWidgetCatalog,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        border = BorderStroke(1.dp, tokens.accentPrimary)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = tokens.accentPrimary)
                        Spacer(Modifier.width(6.dp))
                        Text("Add Another Widget to \"${activeTab.title}\"", color = tokens.accentPrimary)
                    }
                }
            }
        }

        // Preset-specific Bottom Navigation Bar
        VitalDeckBottomNavBar(
            tabs = uiState.config.tabs,
            activeTabId = activeTab.id,
            onSelectTab = onSelectTab,
            onOpenTabManager = onOpenTabManager
        )
    }
}

// =========================================================================
// 1. GARMIN PERFORMANCE HEADER — Compact athletic command bar
// =========================================================================
@Composable
private fun GarminDashboardHeader(
    tabTitle: String,
    sourceLabel: String,
    isLive: Boolean,
    dateLabel: String,
    isSyncing: Boolean,
    isEditMode: Boolean,
    onOpenAiCoach: () -> Unit,
    onOpenWearableHub: () -> Unit,
    onRefreshHealth: () -> Unit,
    onToggleEditMode: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = tabTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CoachHeaderPill(onClick = onOpenAiCoach)
                    HeaderIconAction(
                        if (isSyncing) Icons.Rounded.Sync else Icons.Rounded.Watch,
                        "Wearable Sync",
                        tokens.textSecondary,
                        onOpenWearableHub
                    )
                    HeaderIconAction(
                        if (isEditMode) Icons.Rounded.Check else Icons.Rounded.DashboardCustomize,
                        "Customize layout",
                        if (isEditMode) tokens.readinessColor else tokens.textSecondary,
                        onToggleEditMode
                    )
                    HeaderIconAction(Icons.Rounded.Tune, "Appearance & Sources", tokens.textSecondary, onOpenSettings)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SourceBadgePill(
                        label = sourceLabel,
                        isLive = isLive,
                        onClick = onOpenSettings
                    )
                    Surface(
                        onClick = onRefreshHealth,
                        shape = CircleShape,
                        color = tokens.cardElevated,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh telemetry",
                                tint = tokens.textSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
                Text(
                    text = dateLabel.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.7.sp),
                    color = tokens.textMuted,
                    maxLines = 1
                )
            }
        }
        HorizontalDivider(thickness = 0.8.dp, color = tokens.cardBorder.copy(alpha = 0.6f))
    }
}

// =========================================================================
// 2. APPLE HEALTH HEADER — Authentic iOS Large Navigation Title + Date Kicker
// =========================================================================
@Composable
private fun AppleDashboardHeader(
    tabTitle: String,
    sourceLabel: String,
    isLive: Boolean,
    dateLabel: String,
    isSyncing: Boolean,
    isEditMode: Boolean,
    onOpenAiCoach: () -> Unit,
    onOpenWearableHub: () -> Unit,
    onRefreshHealth: () -> Unit,
    onToggleEditMode: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // iOS Top Navigation Bar: Live Source pill on left, Coach pill + circular utilities on right
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SourceBadgePill(
                    label = sourceLabel,
                    isLive = isLive,
                    onClick = onOpenSettings
                )
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Refresh",
                    tint = tokens.textMuted,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onRefreshHealth)
                        .padding(3.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CoachHeaderPill(onClick = onOpenAiCoach)
                AppleCircleIconButton(
                    if (isSyncing) Icons.Rounded.Sync else Icons.Rounded.Watch,
                    "Wearable Sync",
                    tokens.textSecondary,
                    onOpenWearableHub
                )
                AppleCircleIconButton(
                    if (isEditMode) Icons.Rounded.Check else Icons.Rounded.DashboardCustomize,
                    "Edit",
                    if (isEditMode) tokens.readinessColor else tokens.textSecondary,
                    onToggleEditMode
                )
                AppleCircleIconButton(Icons.Rounded.Tune, "Settings", tokens.textSecondary, onOpenSettings)
            }
        }

        // Authentic iOS Date Kicker + Full-Width 34sp Bold Large Title (zero truncation)
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = dateLabel.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = tokens.textMuted,
                maxLines = 1
            )
            Text(
                text = tabTitle,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 34.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.7).sp
                ),
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AppleCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = tokens.cardBackground,
        shadowElevation = if (!tokens.isDark) 1.dp else 0.dp,
        modifier = Modifier.size(34.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(17.dp))
        }
    }
}

// =========================================================================
// 3. GOOGLE HEALTH FOCUS HEADER — Material 3 Expressive Top Bar + Quick-Glance Strip
// =========================================================================
@Composable
private fun GoogleDashboardHeader(
    tabTitle: String,
    sourceLabel: String,
    isLive: Boolean,
    dateLabel: String,
    isSyncing: Boolean,
    isEditMode: Boolean,
    onOpenAiCoach: () -> Unit,
    onOpenWearableHub: () -> Unit,
    onRefreshHealth: () -> Unit,
    onToggleEditMode: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = tabTitle,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp
                ),
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CoachHeaderPill(onClick = onOpenAiCoach)
                GoogleTonalIconButton(
                    if (isSyncing) Icons.Rounded.Sync else Icons.Rounded.Watch,
                    "Wearable Sync",
                    tokens.textSecondary,
                    highlighted = false,
                    onOpenWearableHub
                )
                GoogleTonalIconButton(
                    if (isEditMode) Icons.Rounded.Check else Icons.Rounded.DashboardCustomize,
                    "Customize",
                    if (isEditMode) tokens.readinessColor else tokens.textSecondary,
                    highlighted = isEditMode,
                    onToggleEditMode
                )
                GoogleTonalIconButton(Icons.Rounded.Tune, "Settings", tokens.textSecondary, highlighted = false, onOpenSettings)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = dateLabel,
                style = MaterialTheme.typography.labelMedium,
                color = tokens.textSecondary,
                maxLines = 1
            )
            Text("•", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
            SourceBadgePill(
                label = sourceLabel,
                isLive = isLive,
                onClick = onOpenSettings
            )
            Surface(
                onClick = onRefreshHealth,
                shape = CircleShape,
                color = tokens.cardElevated,
                modifier = Modifier.size(24.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh",
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CoachHeaderPill(onClick: () -> Unit) {
    val tokens = LocalVitalDeckTokens.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = tokens.accentPrimary.copy(alpha = 0.16f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = "AI Coach",
                tint = tokens.accentPrimary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "Coach",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.accentPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GoogleTonalIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) tokens.accentPrimary.copy(alpha = 0.16f) else tokens.cardElevated,
        modifier = Modifier.size(36.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun GoogleQuickGlanceStrip(
    snapshot: DailyHealthSnapshot,
    insights: DerivedInsights,
    onMetricClick: (WidgetType) -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    val stepProgress = (snapshot.steps.toFloat() / snapshot.stepGoal.coerceAtLeast(1)).coerceIn(0f, 1f)
    val readinessProgress = (insights.readinessScore / 100f).coerceIn(0f, 1f)
    val sleepProgress = (snapshot.sleepSummary.totalMinutes / 480f).coerceIn(0f, 1f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GoogleGlancePill(
            icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
            label = "Steps",
            value = FormatUtils.formatIntWithCommas(snapshot.steps),
            progress = stepProgress,
            tint = tokens.stepsColor,
            onClick = { onMetricClick(WidgetType.STEPS_CARD) },
            modifier = Modifier.weight(1f)
        )
        GoogleGlancePill(
            icon = Icons.Rounded.Speed,
            label = "Readiness",
            value = "${insights.readinessScore}",
            progress = readinessProgress,
            tint = tokens.readinessColor,
            onClick = { onMetricClick(WidgetType.READINESS_GAUGE) },
            modifier = Modifier.weight(1f)
        )
        GoogleGlancePill(
            icon = Icons.Rounded.Bedtime,
            label = "Sleep",
            value = FormatUtils.formatDurationMinutes(snapshot.sleepSummary.totalMinutes),
            progress = sleepProgress,
            tint = tokens.sleepColor,
            onClick = { onMetricClick(WidgetType.SLEEP_STAGES) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun GoogleGlancePill(
    icon: ImageVector,
    label: String,
    value: String,
    progress: Float,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = tokens.cardElevated,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                color = tokens.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            MetricProgressBar(
                progress = progress,
                color = tint,
                height = 5.dp
            )
        }
    }
}

@Composable
private fun PresetSectionHeader(
    title: String,
    preset: VisualPreset
) {
    val tokens = LocalVitalDeckTokens.current
    when (preset) {
        VisualPreset.GARMIN_PERFORMANCE -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 11.sp,
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = tokens.accentPrimary
                )
                HorizontalDivider(
                    modifier = Modifier.weight(1f),
                    thickness = 1.dp,
                    color = tokens.cardBorder
                )
            }
        }

        VisualPreset.APPLE_HEALTH_CLEAN -> {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp
                ),
                color = tokens.textPrimary,
                modifier = Modifier.padding(start = 2.dp, top = 6.dp, bottom = 0.dp)
            )
        }

        VisualPreset.GOOGLE_HEALTH_FOCUS -> {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = tokens.textSecondary,
                modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 0.dp)
            )
        }
    }
}

@Composable
private fun HeaderIconAction(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    IconButton(onClick = onClick, modifier = Modifier.size(34.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
    }
}

// =========================================================================
// PRESET-SPECIFIC BOTTOM NAVIGATION BAR
// - Garmin: Dark docked bar with sharp 2.5dp top-edge cyan accent bar
// - Apple: Classic clean iOS tab bar, 0.5dp top divider, zero active pill
// - Google: Material 3 NavigationBar with wide 64x32dp tonal pill indicator
// =========================================================================
@Composable
private fun VitalDeckBottomNavBar(
    tabs: List<DashboardTab>,
    activeTabId: String,
    onSelectTab: (String) -> Unit,
    onOpenTabManager: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    val scrollable = tabs.size > 4
    val navSurfaceColor = when (tokens.preset) {
        VisualPreset.GOOGLE_HEALTH_FOCUS -> if (tokens.isDark) tokens.cardBackground else tokens.cardBackground
        VisualPreset.APPLE_HEALTH_CLEAN -> if (tokens.isDark) Color(0xFF161618) else Color(0xFFF9F9FB)
        VisualPreset.GARMIN_PERFORMANCE -> tokens.cardBackground
    }

    Surface(
        color = navSurfaceColor,
        shadowElevation = if (tokens.preset == VisualPreset.GOOGLE_HEALTH_FOCUS && !tokens.isDark) 2.dp else 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            if (tokens.preset != VisualPreset.GOOGLE_HEALTH_FOCUS) {
                HorizontalDivider(
                    thickness = if (tokens.preset == VisualPreset.APPLE_HEALTH_CLEAN) 0.5.dp else 1.dp,
                    color = tokens.cardBorder
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                    .padding(
                        horizontal = 8.dp,
                        vertical = if (tokens.preset == VisualPreset.GARMIN_PERFORMANCE) 0.dp else 6.dp
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (scrollable) Arrangement.spacedBy(4.dp) else Arrangement.SpaceEvenly
            ) {
                tabs.forEach { tab ->
                    val selected = tab.id == activeTabId
                    BottomNavItem(
                        tab = tab,
                        selected = selected,
                        preset = tokens.preset,
                        onClick = { onSelectTab(tab.id) },
                        modifier = if (scrollable) Modifier.width(82.dp) else Modifier.weight(1f)
                    )
                }

                // Manage / Add custom tabs button right in the bottom bar
                BottomNavTabsButton(
                    preset = tokens.preset,
                    onClick = onOpenTabManager
                )
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    tab: DashboardTab,
    selected: Boolean,
    preset: VisualPreset,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    when (preset) {
        VisualPreset.GARMIN_PERFORMANCE -> {
            Column(
                modifier = modifier
                    .clickable(onClick = onClick)
                    .padding(bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.65f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp))
                        .background(if (selected) tokens.accentPrimary else Color.Transparent)
                )
                Spacer(Modifier.height(6.dp))
                Icon(
                    imageVector = tabIconVector(tab.icon),
                    contentDescription = tab.title,
                    tint = if (selected) tokens.accentPrimary else tokens.textMuted,
                    modifier = Modifier.size(21.dp)
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = tab.title.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.5.sp),
                    color = if (selected) tokens.accentPrimary else tokens.textSecondary,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        VisualPreset.APPLE_HEALTH_CLEAN -> {
            Column(
                modifier = modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onClick)
                    .padding(vertical = 4.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = tabIconVector(tab.icon),
                    contentDescription = tab.title,
                    tint = if (selected) tokens.accentPrimary else tokens.textMuted,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = tab.title,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (selected) tokens.accentPrimary else tokens.textMuted,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        VisualPreset.GOOGLE_HEALTH_FOCUS -> {
            Column(
                modifier = modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onClick)
                    .padding(vertical = 4.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 32.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) tokens.accentPrimary.copy(alpha = 0.22f) else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = tabIconVector(tab.icon),
                        contentDescription = tab.title,
                        tint = if (selected) tokens.accentPrimary else tokens.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = tab.title,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = if (selected) tokens.textPrimary else tokens.textSecondary,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun BottomNavTabsButton(
    preset: VisualPreset,
    onClick: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(
                horizontal = 10.dp,
                vertical = if (preset == VisualPreset.GARMIN_PERFORMANCE) 8.dp else 4.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        when (preset) {
            VisualPreset.APPLE_HEALTH_CLEAN -> {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Manage custom tabs",
                    tint = tokens.textMuted,
                    modifier = Modifier.size(24.dp)
                )
            }

            VisualPreset.GOOGLE_HEALTH_FOCUS -> {
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 32.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(tokens.cardElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Manage custom tabs",
                        tint = tokens.accentPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            VisualPreset.GARMIN_PERFORMANCE -> {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Manage custom tabs",
                    tint = tokens.textMuted,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        Text(
            text = if (preset == VisualPreset.GARMIN_PERFORMANCE) "TABS" else "Tabs",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = if (preset == VisualPreset.GARMIN_PERFORMANCE) 9.5.sp else 10.sp
            ),
            color = tokens.textMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun SourceBadgePill(
    label: String,
    isLive: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    val badgeColor = if (isLive) tokens.readinessColor else tokens.cardioLoadColor
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(badgeColor.copy(alpha = 0.16f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(badgeColor))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = badgeColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}
