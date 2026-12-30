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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vitaldeck.app.domain.model.AiEngineStatus
import com.vitaldeck.app.domain.model.DashboardTab
import com.vitaldeck.app.domain.model.DashboardWidget
import com.vitaldeck.app.domain.model.GadgetbridgeStatus
import com.vitaldeck.app.domain.model.HealthPermissionState
import com.vitaldeck.app.domain.model.VisualPreset
import com.vitaldeck.app.domain.model.WidgetType
import com.vitaldeck.app.state.VitalDeckUiState
import com.vitaldeck.app.ui.components.HealthWidgetCard
import com.vitaldeck.app.ui.theme.LocalVitalDeckTokens

private sealed interface DashboardRow {
    data class FullWidth(val widget: DashboardWidget, val index: Int) : DashboardRow
    data class TwoColumn(
        val left: DashboardWidget,
        val leftIndex: Int,
        val right: DashboardWidget?,
        val rightIndex: Int?
    ) : DashboardRow
}

private fun packWidgetsIntoRows(widgets: List<DashboardWidget>): List<DashboardRow> {
    val rows = mutableListOf<DashboardRow>()
    var i = 0
    while (i < widgets.size) {
        val current = widgets[i]
        if (current.size.spanColumns >= 2) {
            rows.add(DashboardRow.FullWidth(current, i))
            i++
        } else {
            val next = widgets.getOrNull(i + 1)
            if (next != null && next.size.spanColumns == 1) {
                rows.add(DashboardRow.TwoColumn(current, i, next, i + 1))
                i += 2
            } else {
                rows.add(DashboardRow.TwoColumn(current, i, null, null))
                i++
            }
        }
    }
    return rows
}

@Composable
fun DashboardScreen(
    uiState: VitalDeckUiState,
    gadgetbridgeStatus: GadgetbridgeStatus,
    aiEngineStatus: AiEngineStatus = AiEngineStatus(),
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
    onDismissBanner: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    val activeTab = uiState.activeTab
    val visibleWidgets = activeTab.widgets.filter { it.visible }
    val packedRows = packWidgetsIntoRows(visibleWidgets)
    val isHealthConnected = uiState.permissionState == HealthPermissionState.GRANTED ||
        uiState.permissionState == HealthPermissionState.PARTIAL

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvasBackground)
            .statusBarsPadding()
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = activeTab.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SourceBadgePill(
                        label = when {
                            uiState.config.demoModeEnabled -> "Demo Mode"
                            isHealthConnected -> uiState.snapshot.sourcePlatform.displayName
                            else -> "Not Connected"
                        },
                        isLive = !uiState.config.demoModeEnabled && isHealthConnected,
                        onClick = onOpenSettings
                    )
                    Text(
                        text = uiState.snapshot.dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenAiCoach, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "AI Coach",
                        tint = tokens.accentPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(onClick = onOpenGadgetbridgeHub, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (gadgetbridgeStatus.isSyncing) Icons.Rounded.Sync else Icons.Rounded.Watch,
                        contentDescription = "Gadgetbridge Sync",
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(onClick = onRefreshHealth, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh telemetry",
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(onClick = onToggleEditMode, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (uiState.isEditMode) Icons.Rounded.Check else Icons.Rounded.DashboardCustomize,
                        contentDescription = "Customize layout",
                        tint = if (uiState.isEditMode) tokens.readinessColor else tokens.textSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Appearance & Sources",
                        tint = tokens.textSecondary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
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

        // Main Adaptive Dashboard Grid (takes remaining height above Bottom Navigation Bar)
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 6.dp,
                bottom = 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.gridSpacing)
        ) {
            if (packedRows.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(tokens.cardCornerRadius),
                        color = tokens.cardBackground,
                        border = BorderStroke(1.dp, tokens.cardBorder),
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
                    items = packedRows,
                    key = { row ->
                        when (row) {
                            is DashboardRow.FullWidth -> row.widget.id
                            is DashboardRow.TwoColumn -> "${row.left.id}_${row.right?.id ?: "empty"}"
                        }
                    }
                ) { row ->
                    when (row) {
                        is DashboardRow.FullWidth -> {
                            HealthWidgetCard(
                                widget = row.widget,
                                snapshot = uiState.snapshot,
                                insights = uiState.insights,
                                gadgetbridgeStatus = gadgetbridgeStatus,
                                patternReport = uiState.patternReport,
                                aiBrief = uiState.aiBrief,
                                aiEngineStatus = aiEngineStatus,
                                isEditMode = uiState.isEditMode,
                                canMoveUp = row.index > 0,
                                canMoveDown = row.index < visibleWidgets.lastIndex,
                                onMoveUp = { onMoveWidget(activeTab.id, row.widget.id, -1) },
                                onMoveDown = { onMoveWidget(activeTab.id, row.widget.id, 1) },
                                onCycleSize = { onCycleWidgetSize(activeTab.id, row.widget.id) },
                                onRemove = { onRemoveWidget(activeTab.id, row.widget.id) },
                                onClick = { onWidgetClick(row.widget.type) },
                                onTriggerGadgetbridgeSync = onQuickSyncGadgetbridge,
                                onTriggerGadgetbridgeExport = onTriggerGadgetbridgeExport,
                                onOpenGadgetbridgeSheet = onOpenGadgetbridgeHub
                            )
                        }

                        is DashboardRow.TwoColumn -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(tokens.gridSpacing)
                            ) {
                                HealthWidgetCard(
                                    widget = row.left,
                                    snapshot = uiState.snapshot,
                                    insights = uiState.insights,
                                    gadgetbridgeStatus = gadgetbridgeStatus,
                                    patternReport = uiState.patternReport,
                                    aiBrief = uiState.aiBrief,
                                    aiEngineStatus = aiEngineStatus,
                                    isEditMode = uiState.isEditMode,
                                    canMoveUp = row.leftIndex > 0,
                                    canMoveDown = row.leftIndex < visibleWidgets.lastIndex,
                                    onMoveUp = { onMoveWidget(activeTab.id, row.left.id, -1) },
                                    onMoveDown = { onMoveWidget(activeTab.id, row.left.id, 1) },
                                    onCycleSize = { onCycleWidgetSize(activeTab.id, row.left.id) },
                                    onRemove = { onRemoveWidget(activeTab.id, row.left.id) },
                                    onClick = { onWidgetClick(row.left.type) },
                                    onTriggerGadgetbridgeSync = onQuickSyncGadgetbridge,
                                    onTriggerGadgetbridgeExport = onTriggerGadgetbridgeExport,
                                    onOpenGadgetbridgeSheet = onOpenGadgetbridgeHub,
                                    modifier = Modifier.weight(1f)
                                )

                                if (row.right != null && row.rightIndex != null) {
                                    HealthWidgetCard(
                                        widget = row.right,
                                        snapshot = uiState.snapshot,
                                        insights = uiState.insights,
                                        gadgetbridgeStatus = gadgetbridgeStatus,
                                        patternReport = uiState.patternReport,
                                        aiBrief = uiState.aiBrief,
                                        aiEngineStatus = aiEngineStatus,
                                        isEditMode = uiState.isEditMode,
                                        canMoveUp = row.rightIndex > 0,
                                        canMoveDown = row.rightIndex < visibleWidgets.lastIndex,
                                        onMoveUp = { onMoveWidget(activeTab.id, row.right.id, -1) },
                                        onMoveDown = { onMoveWidget(activeTab.id, row.right.id, 1) },
                                        onCycleSize = { onCycleWidgetSize(activeTab.id, row.right.id) },
                                        onRemove = { onRemoveWidget(activeTab.id, row.right.id) },
                                        onClick = { onWidgetClick(row.right.type) },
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

        // Bottom Navigation Bar for User-Defined Custom Tabs
        VitalDeckBottomNavBar(
            tabs = uiState.config.tabs,
            activeTabId = activeTab.id,
            onSelectTab = onSelectTab,
            onOpenTabManager = onOpenTabManager
        )
    }
}

@Composable
private fun VitalDeckBottomNavBar(
    tabs: List<DashboardTab>,
    activeTabId: String,
    onSelectTab: (String) -> Unit,
    onOpenTabManager: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    val scrollable = tabs.size > 4

    Surface(
        color = tokens.cardBackground,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(thickness = 0.8.dp, color = tokens.cardBorder)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (scrollable) Arrangement.spacedBy(4.dp) else Arrangement.SpaceEvenly
            ) {
                tabs.forEach { tab ->
                    val selected = tab.id == activeTabId
                    BottomNavItem(
                        tab = tab,
                        selected = selected,
                        onClick = { onSelectTab(tab.id) },
                        modifier = if (scrollable) Modifier.width(82.dp) else Modifier.weight(1f)
                    )
                }

                // Manage / Add custom tabs button right in the bottom bar
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenTabManager)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 28.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.cardElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Manage custom tabs",
                            tint = tokens.accentPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "Tabs",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    tab: DashboardTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 28.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (selected) tokens.accentPrimary.copy(alpha = 0.18f) else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = tabIconVector(tab.icon),
                contentDescription = tab.title,
                tint = if (selected) tokens.accentPrimary else tokens.textMuted,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = tab.title,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) tokens.accentPrimary else tokens.textSecondary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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
