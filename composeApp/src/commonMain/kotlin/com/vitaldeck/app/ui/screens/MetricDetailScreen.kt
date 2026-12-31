package com.vitaldeck.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import com.vitaldeck.app.domain.model.HistoryRange
import com.vitaldeck.app.domain.model.HistorySyncStatus
import com.vitaldeck.app.domain.model.MetricHistoryData
import com.vitaldeck.app.domain.model.SleepSessionDetail
import com.vitaldeck.app.domain.model.WidgetType
import com.vitaldeck.app.ui.components.BarTrendChart
import com.vitaldeck.app.ui.components.FormatUtils
import com.vitaldeck.app.ui.components.SmoothTrendLineChart
import com.vitaldeck.app.ui.theme.LocalVitalDeckTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MetricDetailScreen(
    metric: WidgetType,
    sourceLabel: String,
    isDemoMode: Boolean,
    range: HistoryRange,
    periodOffset: Int,
    historyData: MetricHistoryData?,
    isLoading: Boolean,
    recentSleepSessions: List<SleepSessionDetail> = emptyList(),
    hasFullHistoryAccess: Boolean = true,
    hasBackgroundSyncAccess: Boolean = true,
    historySyncStatus: HistorySyncStatus = HistorySyncStatus(),
    onRequestFullHistory: () -> Unit = {},
    onBack: () -> Unit,
    onSelectRange: (HistoryRange) -> Unit,
    onStepPeriod: (Int) -> Unit,
    onJumpToCurrent: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    val accent = accentColorForMetric(metric)
    val useLineChart = metric in setOf(
        WidgetType.HEART_RATE,
        WidgetType.HRV_STATUS,
        WidgetType.SPO2_RESPIRATION,
        WidgetType.BODY_COMPOSITION,
        WidgetType.BODY_BATTERY
    )

    val cardBorder = if (tokens.cardBorderWidth > 0.dp) {
        BorderStroke(tokens.cardBorderWidth, tokens.cardBorder)
    } else {
        null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvasBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top navigation bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = tokens.textPrimary
                    )
                }
                Column {
                    Text(
                        text = metric.displayName,
                        style = MaterialTheme.typography.headlineSmall,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val detectedApps = historyData?.sourceApps.orEmpty()
                    val headerSub = when {
                        isDemoMode -> "Demo Mode"
                        detectedApps.isNotEmpty() -> "$sourceLabel • ${detectedApps.joinToString(", ")}"
                        else -> sourceLabel
                    }
                    Text(
                        text = headerSub,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isDemoMode) tokens.cardioLoadColor else accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (periodOffset < 0 && range != HistoryRange.ALL) {
                Surface(
                    onClick = onJumpToCurrent,
                    shape = RoundedCornerShape(999.dp),
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Text(
                        text = "Today",
                        style = MaterialTheme.typography.labelMedium,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // Thumb-friendly Segmented Timeframe Selector: D | W | M | 6M | Y | All
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(tokens.cardElevated)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            HistoryRange.entries.forEach { item ->
                val selected = item == range
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) accent else Color.Transparent)
                        .clickable { onSelectRange(item) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.shortLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textSecondary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        // Non-blocking background history archive progress indicator
        if (!isDemoMode && historySyncStatus.isBusy) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp),
                color = tokens.cardElevated
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = historySyncStatus.statusDetail.ifBlank { "Importing history in background..." },
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${historySyncStatus.progressPercent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (historySyncStatus.progressPercent / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = accent,
                        trackColor = accent.copy(alpha = 0.16f)
                    )
                }
            }
        }

        // 1-tap Full History (>30 days) & Background Sync unlock prompt
        if (!isDemoMode && (!hasFullHistoryAccess || !hasBackgroundSyncAccess)) {
            val missingBoth = !hasFullHistoryAccess && !hasBackgroundSyncAccess
            val promptTitle = when {
                missingBoth -> "Unlock All-Time & Background Sync"
                !hasFullHistoryAccess -> "Unlock All-Time History (>30 days)"
                else -> "Enable Automatic Background Sync"
            }
            val promptSub = when {
                missingBoth -> "Allow past-data & background access so your full history stays cached automatically."
                !hasFullHistoryAccess -> "Allow Health Connect past-data access to import older months & years."
                else -> "Allow background read so VitalDeck keeps your local archive synced every 6h."
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(14.dp),
                color = accent.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.32f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = promptTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = promptSub,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        onClick = onRequestFullHistory,
                        shape = RoundedCornerShape(999.dp),
                        color = accent
                    ) {
                        Text(
                            text = "Allow",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        // Period Navigator (< Previous | Period Title | Next >) — centered span header for All Time
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (range == HistoryRange.ALL) Arrangement.Center else Arrangement.SpaceBetween
        ) {
            if (range != HistoryRange.ALL) {
                Surface(
                    onClick = { onStepPeriod(-1) },
                    shape = CircleShape,
                    color = tokens.cardElevated,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Previous period",
                            tint = tokens.textPrimary
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = historyData?.periodTitle ?: range.fullLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (range == HistoryRange.ALL) "Multi-Year Health History" else range.fullLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textMuted
                )
            }
            if (range != HistoryRange.ALL) {
                Surface(
                    onClick = { if (periodOffset < 0) onStepPeriod(1) },
                    enabled = periodOffset < 0,
                    shape = CircleShape,
                    color = if (periodOffset < 0) tokens.cardElevated else tokens.cardElevated.copy(alpha = 0.45f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Next period",
                            tint = if (periodOffset < 0) tokens.textPrimary else tokens.textMuted.copy(alpha = 0.35f)
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Summary & Chart Card
            item {
                Surface(
                    shape = RoundedCornerShape(tokens.cardCornerRadius),
                    color = tokens.cardBackground,
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (isLoading && historyData == null) {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(180.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = accent, modifier = Modifier.size(32.dp))
                            }
                        } else if (historyData != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Column {
                                    Text(
                                        text = historyData.primarySummaryLabel.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.textMuted
                                    )
                                    Text(
                                        text = historyData.primarySummaryValue,
                                        style = MaterialTheme.typography.headlineLarge,
                                        color = tokens.textPrimary
                                    )
                                }
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        color = accent,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            // Summary stats row (Avg / Low / High)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SummaryStatTile("Average", historyData.avgLabel, accent, Modifier.weight(1f))
                                SummaryStatTile("Low", historyData.minLabel, tokens.textSecondary, Modifier.weight(1f))
                                SummaryStatTile("High", historyData.maxLabel, tokens.readinessColor, Modifier.weight(1f))
                            }

                            if (historyData.sourceApps.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    historyData.sourceApps.forEach { app ->
                                        SourceAppPill(name = app, accent = accent)
                                    }
                                }
                            }

                            Spacer(Modifier.height(2.dp))

                            if (!historyData.hasData) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(tokens.cardElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(16.dp)
                                    ) {
                                        Text(
                                            text = "No recorded data for this period",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = tokens.textSecondary
                                        )
                                        Text(
                                            text = "Try stepping to another date or syncing your wearable.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.textMuted
                                        )
                                    }
                                }
                            } else if (useLineChart && historyData.points.count { it.value > 0 } >= 2) {
                                SmoothTrendLineChart(
                                    points = historyData.points.filter { it.value > 0 },
                                    lineColor = accent,
                                    height = 156.dp,
                                    showLabels = true
                                )
                            } else {
                                BarTrendChart(
                                    points = historyData.points,
                                    barColor = accent,
                                    highlightLastBar = periodOffset == 0,
                                    height = 156.dp
                                )
                            }
                        }
                    }
                }
            }

            // Recent Sleep Sessions breakdown (shows ALL sessions & their source apps if multiple exist)
            if (metric == WidgetType.SLEEP_STAGES && recentSleepSessions.isNotEmpty() && periodOffset == 0) {
                item {
                    Text(
                        text = "Latest Sleep Sessions (${recentSleepSessions.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.textSecondary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(recentSleepSessions, key = { it.id }) { session ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = tokens.cardBackground,
                        border = cardBorder,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${session.bedtimeLabel} → ${session.wakeLabel}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.textPrimary
                                )
                                Text(
                                    text = FormatUtils.formatDurationMinutes(session.asleepMinutes),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = accent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Deep ${FormatUtils.formatDurationMinutes(session.deepMinutes)} • " +
                                        "REM ${FormatUtils.formatDurationMinutes(session.remMinutes)} • " +
                                        "Awake ${FormatUtils.formatDurationMinutes(session.awakeMinutes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                if (session.sourceApp != null) {
                                    Spacer(Modifier.width(8.dp))
                                    SourceAppPill(name = session.sourceApp, accent = accent)
                                }
                            }
                        }
                    }
                }
            }

            // Period Breakdown Header
            item {
                Text(
                    text = "Recorded Breakdown",
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.textSecondary,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            val entries = historyData?.entries.orEmpty()
            if (entries.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = tokens.cardBackground,
                        border = cardBorder,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No individual entries found in ${historyData?.periodTitle ?: "this timeframe"}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textMuted,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(entries) { entry ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = tokens.cardBackground,
                        border = cardBorder,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = entry.detailLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = tokens.textPrimary
                                    )
                                    val subLine = buildString {
                                        if (entry.subtitle.isNotBlank()) append(entry.subtitle)
                                        if (!entry.sourceApp.isNullOrBlank()) {
                                            if (isNotEmpty()) append(" • ")
                                            append(entry.sourceApp)
                                        }
                                    }
                                    if (subLine.isNotEmpty()) {
                                        Text(
                                            text = subLine,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = entry.formattedValue,
                                style = MaterialTheme.typography.titleMedium,
                                color = accent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun SourceAppPill(name: String, accent: Color) {
    val tokens = LocalVitalDeckTokens.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(tokens.cardElevated)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = "Source: $name",
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            maxLines = 1
        )
    }
}

@Composable
private fun SummaryStatTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.cardElevated)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun accentColorForMetric(metric: WidgetType): Color {
    val tokens = LocalVitalDeckTokens.current
    return when (metric) {
        WidgetType.READINESS_GAUGE -> tokens.readinessColor
        WidgetType.ACTIVITY_RINGS -> tokens.moveRingColor
        WidgetType.BODY_BATTERY -> tokens.bodyBatteryColor
        WidgetType.STEPS_CARD -> tokens.stepsColor
        WidgetType.HEART_RATE -> tokens.heartColor
        WidgetType.SLEEP_STAGES -> tokens.sleepColor
        WidgetType.HRV_STATUS -> tokens.accentPrimary
        WidgetType.CARDIO_LOAD -> tokens.cardioLoadColor
        WidgetType.STRESS_LEVEL -> tokens.stressMedColor
        WidgetType.SPO2_RESPIRATION -> tokens.spo2Color
        WidgetType.RECENT_WORKOUTS -> tokens.exerciseRingColor
        WidgetType.BODY_COMPOSITION -> tokens.accentSecondary
        WidgetType.GADGETBRIDGE_SYNC -> tokens.accentPrimary
        WidgetType.AI_COACH_BRIEF -> tokens.accentPrimary
    }
}
