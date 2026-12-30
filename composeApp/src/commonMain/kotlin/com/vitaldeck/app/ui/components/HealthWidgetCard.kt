package com.vitaldeck.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vitaldeck.app.domain.model.AiCoachBrief
import com.vitaldeck.app.domain.model.AiEngineStatus
import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.DashboardWidget
import com.vitaldeck.app.domain.model.DerivedInsights
import com.vitaldeck.app.domain.model.GadgetbridgeStatus
import com.vitaldeck.app.domain.model.HealthPatternReport
import com.vitaldeck.app.domain.model.SignalSeverity
import com.vitaldeck.app.domain.model.VisualPreset
import com.vitaldeck.app.domain.model.WidgetSize
import com.vitaldeck.app.domain.model.WidgetType
import com.vitaldeck.app.ui.theme.LocalVitalDeckTokens
import kotlinx.datetime.Clock

@Composable
fun HealthWidgetCard(
    widget: DashboardWidget,
    snapshot: DailyHealthSnapshot,
    insights: DerivedInsights,
    gadgetbridgeStatus: GadgetbridgeStatus,
    patternReport: HealthPatternReport? = null,
    aiBrief: AiCoachBrief? = null,
    aiEngineStatus: AiEngineStatus = AiEngineStatus(),
    isEditMode: Boolean,
    isFeaturedHero: Boolean = false,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onCycleSize: () -> Unit,
    onRemove: () -> Unit,
    onClick: () -> Unit,
    onTriggerGadgetbridgeSync: () -> Unit,
    onTriggerGadgetbridgeExport: () -> Unit,
    onOpenGadgetbridgeSheet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    val isGoogle = tokens.preset == VisualPreset.GOOGLE_HEALTH_FOCUS
    val isApple = tokens.preset == VisualPreset.APPLE_HEALTH_CLEAN
    val isGarmin = tokens.preset == VisualPreset.GARMIN_PERFORMANCE

    val cardColor = when {
        isGoogle && isFeaturedHero -> lerp(tokens.cardBackground, tokens.accentPrimary, if (tokens.isDark) 0.14f else 0.08f)
        isGoogle && widget.type == WidgetType.AI_COACH_BRIEF -> tokens.cardElevated
        else -> tokens.cardBackground
    }

    val borderStroke = when {
        isEditMode -> BorderStroke(1.5.dp, tokens.accentPrimary.copy(alpha = 0.75f))
        isGoogle -> null
        isApple && !tokens.isDark -> null
        widget.type == WidgetType.AI_COACH_BRIEF -> BorderStroke(
            width = if (tokens.cardBorderWidth > 0.dp) tokens.cardBorderWidth else 0.8.dp,
            color = tokens.accentPrimary.copy(alpha = 0.42f)
        )
        tokens.cardBorderWidth > 0.dp -> BorderStroke(tokens.cardBorderWidth, tokens.cardBorder)
        else -> null
    }

    val elevation = when {
        isApple && !tokens.isDark && !isEditMode -> 1.5.dp
        isGoogle && !tokens.isDark && !isEditMode -> 0.5.dp
        else -> 0.dp
    }

    val contentPadding = when {
        widget.size == WidgetSize.COMPACT -> 12.dp
        isGoogle -> 18.dp
        isGarmin -> 14.dp
        else -> 16.dp
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (!isEditMode) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(tokens.cardCornerRadius),
        color = cardColor,
        shadowElevation = elevation,
        border = borderStroke
    ) {
        Column {
            // Garmin athletic top accent bar on featured "In Focus" hero card
            if (isGarmin && isFeaturedHero && !isEditMode) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(tokens.accentPrimary)
                )
            }
            Column(modifier = Modifier.padding(contentPadding)) {
                if (isEditMode) {
                    WidgetEditControlsBar(
                        size = widget.size,
                        canMoveUp = canMoveUp,
                        canMoveDown = canMoveDown,
                        onMoveUp = onMoveUp,
                        onMoveDown = onMoveDown,
                        onCycleSize = onCycleSize,
                        onRemove = onRemove
                    )
                    Spacer(Modifier.height(8.dp))
                }

                when (widget.type) {
                    WidgetType.READINESS_GAUGE -> ReadinessWidgetContent(widget.size, snapshot, insights)
                    WidgetType.ACTIVITY_RINGS -> ActivityRingsWidgetContent(widget.size, snapshot, insights)
                    WidgetType.BODY_BATTERY -> BodyBatteryWidgetContent(widget.size, insights)
                    WidgetType.STEPS_CARD -> StepsWidgetContent(widget.size, snapshot)
                    WidgetType.HEART_RATE -> HeartRateWidgetContent(widget.size, snapshot)
                    WidgetType.SLEEP_STAGES -> SleepStagesWidgetContent(widget.size, snapshot, insights)
                    WidgetType.HRV_STATUS -> HrvWidgetContent(widget.size, snapshot)
                    WidgetType.CARDIO_LOAD -> CardioLoadWidgetContent(widget.size, snapshot, insights)
                    WidgetType.STRESS_LEVEL -> StressWidgetContent(widget.size, snapshot)
                    WidgetType.SPO2_RESPIRATION -> Spo2RespirationWidgetContent(widget.size, snapshot)
                    WidgetType.RECENT_WORKOUTS -> RecentWorkoutsWidgetContent(widget.size, snapshot)
                    WidgetType.BODY_COMPOSITION -> BodyCompositionWidgetContent(widget.size, snapshot)
                    WidgetType.GADGETBRIDGE_SYNC -> GadgetbridgeWidgetContent(
                        size = widget.size,
                        status = gadgetbridgeStatus,
                        onSyncNow = onTriggerGadgetbridgeSync,
                        onExportDb = onTriggerGadgetbridgeExport,
                        onOpenManager = onOpenGadgetbridgeSheet
                    )
                    WidgetType.AI_COACH_BRIEF -> AiCoachBriefWidgetContent(
                        size = widget.size,
                        patternReport = patternReport,
                        aiBrief = aiBrief,
                        aiEngineStatus = aiEngineStatus
                    )
                }

                val sourceApp = snapshot.metricSources[widget.type]
                if (sourceApp != null &&
                    widget.type != WidgetType.GADGETBRIDGE_SYNC &&
                    widget.type != WidgetType.AI_COACH_BRIEF &&
                    widget.size != WidgetSize.COMPACT
                ) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Source: $sourceApp",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (widget.type == WidgetType.SLEEP_STAGES && snapshot.sleepSummary.recentSessions.size > 1) {
                            Text(
                                text = "${snapshot.sleepSummary.recentSessions.size} sessions",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.sleepColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetEditControlsBar(
    size: WidgetSize,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onCycleSize: () -> Unit,
    onRemove: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(tokens.cardElevated)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onMoveUp,
                enabled = canMoveUp,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    Icons.Rounded.ArrowUpward,
                    contentDescription = "Move earlier",
                    tint = if (canMoveUp) tokens.textPrimary else tokens.textMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(
                onClick = onMoveDown,
                enabled = canMoveDown,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    Icons.Rounded.ArrowDownward,
                    contentDescription = "Move later",
                    tint = if (canMoveDown) tokens.textPrimary else tokens.textMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(tokens.accentPrimary.copy(alpha = 0.16f))
                .clickable(onClick = onCycleSize)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                Icons.Rounded.AspectRatio,
                contentDescription = "Resize widget",
                tint = tokens.accentPrimary,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = size.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.accentPrimary,
                fontWeight = FontWeight.Bold
            )
        }

        IconButton(
            onClick = onRemove,
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "Remove widget",
                tint = tokens.heartColor,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun WidgetHeader(
    title: String,
    icon: ImageVector,
    tint: Color,
    trailingBadge: String? = null
) {
    val tokens = LocalVitalDeckTokens.current
    when (tokens.preset) {
        VisualPreset.APPLE_HEALTH_CLEAN -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = tint,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (trailingBadge != null) {
                        Text(
                            text = trailingBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = tokens.textMuted.copy(alpha = 0.7f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        VisualPreset.GOOGLE_HEALTH_FOCUS -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(tint.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (trailingBadge != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = tint.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = trailingBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        VisualPreset.GARMIN_PERFORMANCE -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(tint.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
                    }
                    Text(
                        text = title.uppercase(),
                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.7.sp),
                        color = tokens.textSecondary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (trailingBadge != null) {
                    Text(
                        text = trailingBadge,
                        style = MaterialTheme.typography.labelSmall,
                        color = tint,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadinessWidgetContent(
    size: WidgetSize,
    snapshot: DailyHealthSnapshot,
    insights: DerivedInsights
) {
    val tokens = LocalVitalDeckTokens.current
    WidgetHeader(
        title = "Training Readiness",
        icon = Icons.Rounded.Speed,
        tint = tokens.readinessColor,
        trailingBadge = insights.readinessLabel
    )
    Spacer(Modifier.height(10.dp))

    when (size) {
        WidgetSize.COMPACT, WidgetSize.HALF -> {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                ReadinessArcGauge(
                    score = insights.readinessScore,
                    label = insights.readinessLabel,
                    accentColor = tokens.readinessColor,
                    secondaryColor = tokens.accentPrimary,
                    size = if (size == WidgetSize.COMPACT) 88.dp else 108.dp
                )
                if (size == WidgetSize.HALF) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "HRV ${FormatUtils.formatOneDecimal(snapshot.hrvMs)} ms • Sleep ${insights.sleepScore}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        WidgetSize.WIDE, WidgetSize.HERO -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                ReadinessArcGauge(
                    score = insights.readinessScore,
                    label = insights.readinessLabel,
                    accentColor = tokens.readinessColor,
                    secondaryColor = tokens.accentPrimary,
                    size = if (size == WidgetSize.HERO) 128.dp else 106.dp
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = insights.readinessSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                        maxLines = if (size == WidgetSize.HERO) 3 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MiniPillMetric("Sleep", "${insights.sleepScore}", tokens.sleepColor, Modifier.weight(1f))
                        MiniPillMetric("HRV", "${FormatUtils.formatOneDecimal(snapshot.hrvMs)}ms", tokens.accentPrimary, Modifier.weight(1f))
                        MiniPillMetric("RHR", "${snapshot.restingHeartRateBpm}", tokens.heartColor, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityRingsWidgetContent(
    size: WidgetSize,
    snapshot: DailyHealthSnapshot,
    insights: DerivedInsights
) {
    val tokens = LocalVitalDeckTokens.current
    WidgetHeader(
        title = "Activity Rings",
        icon = Icons.Rounded.LocalFireDepartment,
        tint = tokens.moveRingColor,
        trailingBadge = "${snapshot.activeCaloriesKcal} kcal"
    )
    Spacer(Modifier.height(10.dp))

    if (size == WidgetSize.COMPACT || size == WidgetSize.HALF) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            ActivityRingsGraphic(
                moveProgress = insights.moveRingProgress,
                exerciseProgress = insights.exerciseRingProgress,
                stepsProgress = insights.stepsRingProgress,
                size = if (size == WidgetSize.COMPACT) 82.dp else 98.dp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${snapshot.activeMinutes}m • ${FormatUtils.formatIntWithCommas(snapshot.steps)} stp",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textSecondary
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            ActivityRingsGraphic(
                moveProgress = insights.moveRingProgress,
                exerciseProgress = insights.exerciseRingProgress,
                stepsProgress = insights.stepsRingProgress,
                size = if (size == WidgetSize.HERO) 120.dp else 102.dp
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RingStatRow(
                    label = "Move",
                    value = "${snapshot.activeCaloriesKcal} / ${snapshot.activeCaloriesGoal} kcal",
                    color = tokens.moveRingColor
                )
                RingStatRow(
                    label = "Exercise",
                    value = "${snapshot.activeMinutes} / ${snapshot.activeMinutesGoal} min",
                    color = tokens.exerciseRingColor
                )
                RingStatRow(
                    label = "Steps",
                    value = "${FormatUtils.formatIntWithCommas(snapshot.steps)} / ${FormatUtils.formatIntWithCommas(snapshot.stepGoal)}",
                    color = tokens.stepsRingColor
                )
            }
        }
    }
}

@Composable
private fun RingStatRow(label: String, value: String, color: Color) {
    val tokens = LocalVitalDeckTokens.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
            Text(value, style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
        }
    }
}

@Composable
private fun BodyBatteryWidgetContent(
    size: WidgetSize,
    insights: DerivedInsights
) {
    val tokens = LocalVitalDeckTokens.current
    val isNarrow = size == WidgetSize.COMPACT || size == WidgetSize.HALF
    WidgetHeader(
        title = "Body Battery",
        icon = Icons.Rounded.BatteryChargingFull,
        tint = tokens.bodyBatteryColor,
        trailingBadge = if (isNarrow) null else "Peak ${insights.bodyBatteryPeak}"
    )
    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "${insights.bodyBatteryCurrent}",
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.textPrimary
            )
            Text(
                text = "/ 100",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textMuted,
                modifier = Modifier.padding(bottom = 3.dp)
            )
        }
        if (isNarrow) {
            Text(
                text = "Peak ${insights.bodyBatteryPeak}",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.bodyBatteryColor,
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    MetricProgressBar(
        progress = insights.bodyBatteryCurrent / 100f,
        color = tokens.bodyBatteryColor,
        height = 10.dp
    )
    if (size != WidgetSize.COMPACT) {
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("+${insights.bodyBatteryPeak - 35} chg", style = MaterialTheme.typography.labelSmall, color = tokens.readinessColor)
            Text("-${insights.bodyBatteryDrain} drn", style = MaterialTheme.typography.labelSmall, color = tokens.stressMedColor)
        }
    }
}

@Composable
private fun StepsWidgetContent(
    size: WidgetSize,
    snapshot: DailyHealthSnapshot
) {
    val tokens = LocalVitalDeckTokens.current
    val pct = ((snapshot.steps.toFloat() / snapshot.stepGoal.coerceAtLeast(1)) * 100f).toInt()
    WidgetHeader(
        title = "Steps",
        icon = Icons.AutoMirrored.Rounded.DirectionsWalk,
        tint = tokens.stepsColor,
        trailingBadge = "$pct%"
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = FormatUtils.formatIntWithCommas(snapshot.steps),
        style = MaterialTheme.typography.headlineMedium,
        color = tokens.textPrimary
    )
    Text(
        text = "${FormatUtils.formatOneDecimal(snapshot.distanceKm)} km • Goal ${FormatUtils.formatIntWithCommas(snapshot.stepGoal)}",
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textSecondary
    )
    Spacer(Modifier.height(8.dp))
    if (size == WidgetSize.WIDE || size == WidgetSize.HERO) {
        BarTrendChart(
            points = snapshot.weeklySteps,
            barColor = tokens.stepsColor,
            goalLineValue = snapshot.stepGoal.toDouble(),
            height = if (size == WidgetSize.HERO) 96.dp else 68.dp
        )
    } else {
        MetricProgressBar(
            progress = snapshot.steps.toFloat() / snapshot.stepGoal.coerceAtLeast(1),
            color = tokens.stepsColor
        )
    }
}

@Composable
private fun HeartRateWidgetContent(
    size: WidgetSize,
    snapshot: DailyHealthSnapshot
) {
    val tokens = LocalVitalDeckTokens.current
    WidgetHeader(
        title = "Heart Rate",
        icon = Icons.Rounded.Favorite,
        tint = tokens.heartColor,
        trailingBadge = "RHR ${snapshot.restingHeartRateBpm}"
    )
    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "${snapshot.currentHeartRateBpm}",
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.textPrimary
            )
            Text(
                text = "bpm",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.heartColor,
                modifier = Modifier.padding(bottom = 3.dp)
            )
        }
        Text(
            text = "Min ${snapshot.minHeartRateBpm} • Max ${snapshot.maxHeartRateBpm}",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary
        )
    }
    if (size != WidgetSize.COMPACT) {
        Spacer(Modifier.height(10.dp))
        SmoothTrendLineChart(
            points = snapshot.heartRateSamples,
            lineColor = tokens.heartColor,
            height = when (size) {
                WidgetSize.HERO -> 108.dp
                WidgetSize.WIDE -> 76.dp
                else -> 54.dp
            },
            showLabels = size != WidgetSize.HALF
        )
    }
}

@Composable
private fun SleepStagesWidgetContent(
    size: WidgetSize,
    snapshot: DailyHealthSnapshot,
    insights: DerivedInsights
) {
    val tokens = LocalVitalDeckTokens.current
    val sleep = snapshot.sleepSummary
    WidgetHeader(
        title = "Sleep Stages",
        icon = Icons.Rounded.Bedtime,
        tint = tokens.sleepColor,
        trailingBadge = "Score ${insights.sleepScore}"
    )
    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            text = FormatUtils.formatDurationMinutes(sleep.totalMinutes),
            style = MaterialTheme.typography.headlineMedium,
            color = tokens.textPrimary
        )
        Text(
            text = "${sleep.bedtimeLabel} → ${sleep.wakeLabel}",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary
        )
    }
    Spacer(Modifier.height(10.dp))
    if (sleep.stages.isNotEmpty()) {
        SleepStagesTimeline(stages = sleep.stages)
    }
    if (size != WidgetSize.COMPACT) {
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MiniPillMetric("Deep", FormatUtils.formatDurationMinutes(sleep.deepMinutes), tokens.sleepColor, Modifier.weight(1f))
            MiniPillMetric("REM", FormatUtils.formatDurationMinutes(sleep.remMinutes), tokens.spo2Color, Modifier.weight(1f))
            MiniPillMetric("Light", FormatUtils.formatDurationMinutes(sleep.lightMinutes), tokens.textSecondary, Modifier.weight(1f))
            if (size == WidgetSize.WIDE || size == WidgetSize.HERO) {
                MiniPillMetric("Eff.", "${sleep.efficiencyPercent}%", tokens.readinessColor, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HrvWidgetContent(
    size: WidgetSize,
    snapshot: DailyHealthSnapshot
) {
    val tokens = LocalVitalDeckTokens.current
    val delta = snapshot.hrvMs - snapshot.hrvBaselineMs
    val status = if (delta >= -2.0) "Balanced" else "Strained"
    WidgetHeader(
        title = if (size == WidgetSize.HALF || size == WidgetSize.COMPACT) "HRV" else "HRV Status",
        icon = Icons.Rounded.MonitorHeart,
        tint = tokens.accentPrimary,
        trailingBadge = status
    )
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = FormatUtils.formatOneDecimal(snapshot.hrvMs),
            style = MaterialTheme.typography.headlineMedium,
            color = tokens.textPrimary
        )
        Text(
            text = "ms",
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textMuted,
            modifier = Modifier.padding(bottom = 3.dp)
        )
    }
    Text(
        text = "Baseline ${FormatUtils.formatOneDecimal(snapshot.hrvBaselineMs)} ms",
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textSecondary
    )
    if (size != WidgetSize.COMPACT && snapshot.hrvWeeklyTrend.size >= 2) {
        Spacer(Modifier.height(8.dp))
        SmoothTrendLineChart(
            points = snapshot.hrvWeeklyTrend,
            lineColor = tokens.accentPrimary,
            height = if (size == WidgetSize.HALF) 48.dp else 72.dp,
            showLabels = size != WidgetSize.HALF
        )
    }
}

@Composable
private fun CardioLoadWidgetContent(
    size: WidgetSize,
    snapshot: DailyHealthSnapshot,
    insights: DerivedInsights
) {
    val tokens = LocalVitalDeckTokens.current
    WidgetHeader(
        title = "Cardio Load",
        icon = Icons.AutoMirrored.Rounded.DirectionsRun,
        tint = tokens.cardioLoadColor,
        trailingBadge = insights.cardioLoadStatus
    )
    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom
    ) {
        Text(
            text = "${insights.cardioLoadToday}",
            style = MaterialTheme.typography.headlineMedium,
            color = tokens.textPrimary
        )
        Text(
            text = "Target ${insights.cardioLoadTargetMin}–${insights.cardioLoadTargetMax}",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.readinessColor
        )
    }
    Spacer(Modifier.height(8.dp))
    CardioLoadZoneBar(
        current = insights.cardioLoadToday,
        targetMin = insights.cardioLoadTargetMin,
        targetMax = insights.cardioLoadTargetMax
    )
    if ((size == WidgetSize.WIDE || size == WidgetSize.HERO) && snapshot.weeklyCardioLoad.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        BarTrendChart(
            points = snapshot.weeklyCardioLoad,
            barColor = tokens.cardioLoadColor,
            height = if (size == WidgetSize.HERO) 84.dp else 58.dp
        )
    }
}

@Composable
private fun StressWidgetContent(
    size: WidgetSize,
    snapshot: DailyHealthSnapshot
) {
    val tokens = LocalVitalDeckTokens.current
    val stressLabel = when {
        snapshot.stressAverage < 30 -> "Rest"
        snapshot.stressAverage < 55 -> "Low"
        snapshot.stressAverage < 75 -> "Medium"
        else -> "High"
    }
    WidgetHeader(
        title = "Stress",
        icon = Icons.Rounded.SelfImprovement,
        tint = tokens.stressMedColor,
        trailingBadge = stressLabel
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = "${snapshot.stressAverage}",
        style = MaterialTheme.typography.headlineMedium,
        color = tokens.textPrimary
    )
    if (size != WidgetSize.COMPACT && snapshot.stressHourly.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        BarTrendChart(
            points = snapshot.stressHourly,
            barColor = tokens.stressMedColor,
            height = if (size == WidgetSize.HALF) 52.dp else 72.dp,
            colorForValue = { v ->
                when {
                    v < 30 -> tokens.stressLowColor
                    v < 60 -> tokens.stressMedColor
                    else -> tokens.stressHighColor
                }
            }
        )
    }
}

@Composable
private fun Spo2RespirationWidgetContent(
    size: WidgetSize,
    snapshot: DailyHealthSnapshot
) {
    val tokens = LocalVitalDeckTokens.current
    WidgetHeader(
        title = "SpO2 & Vitals",
        icon = Icons.Rounded.Air,
        tint = tokens.spo2Color,
        trailingBadge = "VO2 ${FormatUtils.formatOneDecimal(snapshot.vo2Max)}"
    )
    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MiniPillMetric(
            label = "SpO2",
            value = "${FormatUtils.formatOneDecimal(snapshot.spo2Percent)}%",
            color = tokens.spo2Color,
            modifier = Modifier.weight(1f)
        )
        MiniPillMetric(
            label = "Resp",
            value = "${FormatUtils.formatOneDecimal(snapshot.respiratoryRateBrpm)}/m",
            color = tokens.accentSecondary,
            modifier = Modifier.weight(1f)
        )
        if (size == WidgetSize.WIDE || size == WidgetSize.HERO) {
            MiniPillMetric(
                label = "VO2 Max",
                value = FormatUtils.formatOneDecimal(snapshot.vo2Max),
                color = tokens.readinessColor,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun RecentWorkoutsWidgetContent(
    size: WidgetSize,
    snapshot: DailyHealthSnapshot
) {
    val tokens = LocalVitalDeckTokens.current
    WidgetHeader(
        title = "Recent Workouts",
        icon = Icons.AutoMirrored.Rounded.DirectionsRun,
        tint = tokens.exerciseRingColor,
        trailingBadge = "${snapshot.recentWorkouts.size} logged"
    )
    Spacer(Modifier.height(10.dp))

    val limit = when (size) {
        WidgetSize.COMPACT, WidgetSize.HALF -> 1
        WidgetSize.WIDE -> 2
        WidgetSize.HERO -> 3
    }

    val list = snapshot.recentWorkouts.take(limit)
    if (list.isEmpty()) {
        Text("No workouts recorded in the last 7 days", style = MaterialTheme.typography.bodySmall, color = tokens.textMuted)
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEach { w ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(tokens.cardElevated)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = w.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (w.sourceApp != null) "${w.startLabel} • ${w.sourceApp}" else w.startLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${w.durationMinutes}m • ${w.caloriesKcal} kcal",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.exerciseRingColor
                    )
                    val extra = buildString {
                        w.distanceKm?.let { append("${FormatUtils.formatOneDecimal(it)} km") }
                        w.avgHeartRateBpm?.let {
                            if (isNotEmpty()) append(" • ")
                            append("$it bpm")
                        }
                    }
                    if (extra.isNotEmpty()) {
                        Text(extra, style = MaterialTheme.typography.labelSmall, color = tokens.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun BodyCompositionWidgetContent(
    size: WidgetSize,
    snapshot: DailyHealthSnapshot
) {
    val tokens = LocalVitalDeckTokens.current
    WidgetHeader(
        title = "Body & Hydration",
        icon = Icons.Rounded.Scale,
        tint = tokens.accentSecondary,
        trailingBadge = snapshot.weightKg?.let { "${FormatUtils.formatOneDecimal(it)} kg" }
    )
    Spacer(Modifier.height(10.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = "Water ${FormatUtils.formatOneDecimal(snapshot.hydrationLiters)}L",
            style = MaterialTheme.typography.titleSmall,
            color = tokens.textPrimary
        )
        Text(
            text = "Goal ${FormatUtils.formatOneDecimal(snapshot.hydrationGoalLiters)}L",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textMuted
        )
    }
    Spacer(Modifier.height(6.dp))
    MetricProgressBar(
        progress = (snapshot.hydrationLiters / snapshot.hydrationGoalLiters.coerceAtLeast(0.1)).toFloat(),
        color = tokens.spo2Color
    )
    if (size != WidgetSize.COMPACT && snapshot.bodyFatPercent != null) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Body Fat: ${FormatUtils.formatOneDecimal(snapshot.bodyFatPercent)}%",
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary
        )
    }
}

@Composable
private fun GadgetbridgeWidgetContent(
    size: WidgetSize,
    status: GadgetbridgeStatus,
    onSyncNow: () -> Unit,
    onExportDb: () -> Unit,
    onOpenManager: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    val now = Clock.System.now().toEpochMilliseconds()
    val hasInstalled = status.installedFlavors.isNotEmpty()
    val selected = status.selectedFlavor
    val detectedLabel = when {
        !status.isSupportedPlatform -> "Apple HealthKit"
        hasInstalled -> selected.providerFamily
        else -> "Not Configured"
    }
    val primaryActionLabel = when {
        !status.isSupportedPlatform -> "Refresh"
        status.isSyncing -> "Syncing..."
        selected.supportsDirectSync -> "Sync Watch"
        else -> "Open Sync App"
    }

    WidgetHeader(
        title = "Wearable Sync",
        icon = Icons.Rounded.Watch,
        tint = tokens.accentPrimary,
        trailingBadge = detectedLabel
    )
    Spacer(Modifier.height(8.dp))

    Text(
        text = status.lastSyncMessage,
        style = MaterialTheme.typography.bodySmall,
        color = tokens.textSecondary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = "Last sync: ${FormatUtils.formatRelativeTime(status.lastSyncEpochMillis, now)}" +
            if (selected.supportsDirectSync && status.autoSync.enabled) " • Auto every ${status.autoSync.intervalMinutes}m" else "",
        style = MaterialTheme.typography.labelSmall,
        color = tokens.textMuted
    )

    Spacer(Modifier.height(10.dp))
    if (size == WidgetSize.COMPACT || size == WidgetSize.HALF) {
        Button(
            onClick = onSyncNow,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = tokens.accentPrimary)
        ) {
            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (status.isSyncing) "Syncing..." else "Sync")
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onSyncNow,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = tokens.accentPrimary)
            ) {
                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(primaryActionLabel)
            }
            OutlinedButton(
                onClick = onOpenManager,
                border = BorderStroke(1.dp, tokens.cardBorder)
            ) {
                Text("Sync Hub")
            }
        }
    }
}

@Composable
private fun AiCoachBriefWidgetContent(
    size: WidgetSize,
    patternReport: HealthPatternReport?,
    aiBrief: AiCoachBrief?,
    aiEngineStatus: AiEngineStatus
) {
    val tokens = LocalVitalDeckTokens.current
    val topSignal = patternReport?.signals?.firstOrNull()
    val headline = aiBrief?.headline ?: patternReport?.dayArchetype ?: "AI Coach Ready"
    val strategy = aiBrief?.todayStrategy
        ?: "Tap to synthesize non-obvious patterns across sleep, HRV recovery, and workout load."

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = tokens.accentPrimary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "AI Coach Brief",
                style = MaterialTheme.typography.labelLarge,
                color = tokens.accentPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = tokens.accentPrimary.copy(alpha = 0.14f)
        ) {
            Text(
                text = aiEngineStatus.state.badgeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.accentPrimary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }

    Spacer(Modifier.height(8.dp))
    Text(
        text = headline,
        style = MaterialTheme.typography.titleMedium,
        color = tokens.textPrimary,
        fontWeight = FontWeight.Bold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )

    if (size != WidgetSize.COMPACT) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = strategy,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.textSecondary,
            maxLines = if (size == WidgetSize.HERO) 4 else 3,
            overflow = TextOverflow.Ellipsis
        )
    }

    if (topSignal != null && size != WidgetSize.COMPACT && size != WidgetSize.HALF) {
        Spacer(Modifier.height(8.dp))
        val sigColor = when (topSignal.severity) {
            SignalSeverity.POSITIVE -> tokens.readinessColor
            SignalSeverity.NEUTRAL -> tokens.accentPrimary
            SignalSeverity.CAUTION -> tokens.stressMedColor
            SignalSeverity.ALERT -> tokens.heartColor
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = sigColor.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, sigColor.copy(alpha = 0.3f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Pattern: ${topSignal.title}",
                    style = MaterialTheme.typography.labelSmall,
                    color = sigColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Chat & Adjust →",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.accentPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun MiniPillMetric(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(tokens.cardElevated)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
        Text(value, style = MaterialTheme.typography.titleSmall, color = color, maxLines = 1)
    }
}
