package com.vitaldeck.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vitaldeck.app.domain.model.AiChatMessage
import com.vitaldeck.app.domain.model.AiChatRole
import com.vitaldeck.app.domain.model.AiCoachBrief
import com.vitaldeck.app.domain.model.AiCoachMemory
import com.vitaldeck.app.domain.model.AiEngineState
import com.vitaldeck.app.domain.model.AiEngineStatus
import com.vitaldeck.app.domain.model.CoachingTone
import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.DerivedInsights
import com.vitaldeck.app.domain.model.HealthPatternReport
import com.vitaldeck.app.domain.model.PatternSignal
import com.vitaldeck.app.domain.model.SignalSeverity
import com.vitaldeck.app.ui.components.FormatUtils
import com.vitaldeck.app.ui.components.MetricProgressBar
import com.vitaldeck.app.ui.theme.LocalVitalDeckTokens

enum class AiCoachTab {
    BRIEF,
    CHAT
}

private enum class DeepDiveDomain(val label: String) {
    SLEEP("Sleep"),
    RECOVERY("Recovery"),
    TRAINING("Training")
}

@Composable
fun AiCoachScreen(
    snapshot: DailyHealthSnapshot,
    insights: DerivedInsights,
    patternReport: HealthPatternReport,
    brief: AiCoachBrief?,
    engineStatus: AiEngineStatus,
    memory: AiCoachMemory,
    chatMessages: List<AiChatMessage>,
    isChatStreaming: Boolean,
    initialTab: AiCoachTab = AiCoachTab.BRIEF,
    onBack: () -> Unit,
    onRefreshBrief: () -> Unit,
    onDownloadModel: () -> Unit,
    onRecheckModel: () -> Unit,
    onSelectTone: (CoachingTone) -> Unit,
    onApplyQuickAdjustment: (String) -> Unit,
    onRemoveTodayFeedback: (String) -> Unit,
    onAddPreference: (String) -> Unit,
    onRemovePreference: (String) -> Unit,
    onSendMessage: (String) -> Unit,
    onClearChat: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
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
    ) {
        // Mobile-First Top App Bar (44dp+ touch targets, compact status subtitle)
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
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "AI Coach",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    EngineStatusSubtitle(engineStatus = engineStatus)
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // One-tap Coaching Style pill (cycles Balanced -> Performance -> Recovery-First)
                Surface(
                    onClick = {
                        val entries = CoachingTone.entries
                        val next = entries[(entries.indexOf(memory.coachingTone) + 1) % entries.size]
                        onSelectTone(next)
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = tokens.cardElevated
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Coaching style",
                            tint = tokens.accentPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = memory.coachingTone.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                if (activeTab == AiCoachTab.CHAT && chatMessages.isNotEmpty()) {
                    IconButton(onClick = onClearChat, modifier = Modifier.size(42.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Clear chat",
                            tint = tokens.textSecondary
                        )
                    }
                }
                IconButton(onClick = onRefreshBrief, modifier = Modifier.size(42.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Regenerate brief",
                        tint = tokens.accentPrimary
                    )
                }
            }
        }

        // AICore Model Provisioning / Status Banner when needed
        if (engineStatus.state == AiEngineState.DOWNLOADABLE ||
            engineStatus.state == AiEngineState.DOWNLOADING
        ) {
            AiCoreStatusBanner(
                engineStatus = engineStatus,
                onDownload = onDownloadModel,
                onRecheck = onRecheckModel,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // Thumb-Friendly Segmented Switcher: Daily Brief | Ask Coach
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            shape = RoundedCornerShape(16.dp),
            color = tokens.cardElevated,
            border = cardBorder
        ) {
            Row(
                modifier = Modifier.padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AiSegmentButton(
                    label = "Daily Brief",
                    icon = Icons.Rounded.Insights,
                    selected = activeTab == AiCoachTab.BRIEF,
                    onClick = { activeTab = AiCoachTab.BRIEF },
                    modifier = Modifier.weight(1f)
                )
                AiSegmentButton(
                    label = if (chatMessages.isNotEmpty()) "Ask Coach (${chatMessages.size / 2})" else "Ask Coach",
                    icon = Icons.Rounded.Forum,
                    selected = activeTab == AiCoachTab.CHAT,
                    onClick = { activeTab = AiCoachTab.CHAT },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        when (activeTab) {
            AiCoachTab.BRIEF -> AiBriefAndPatternsContent(
                snapshot = snapshot,
                insights = insights,
                patternReport = patternReport,
                brief = brief,
                memory = memory,
                onApplyQuickAdjustment = onApplyQuickAdjustment,
                onRemoveTodayFeedback = onRemoveTodayFeedback,
                onJumpToChat = { activeTab = AiCoachTab.CHAT },
                onAskDaySoFar = {
                    activeTab = AiCoachTab.CHAT
                    onSendMessage("How is my day going so far and what should I adjust for the rest of today?")
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )

            AiCoachTab.CHAT -> AiCoachChatContent(
                patternReport = patternReport,
                memory = memory,
                messages = chatMessages,
                isStreaming = isChatStreaming,
                onSendMessage = onSendMessage,
                onAddPreference = onAddPreference,
                onRemovePreference = onRemovePreference,
                onRemoveTodayFeedback = onRemoveTodayFeedback,
                onUpdateBriefFromFeedback = {
                    onRefreshBrief()
                    activeTab = AiCoachTab.BRIEF
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        }
    }
}

@Composable
private fun EngineStatusSubtitle(engineStatus: AiEngineStatus) {
    val tokens = LocalVitalDeckTokens.current
    val isAiCoreActive = engineStatus.state == AiEngineState.READY_AICORE_FAST ||
        engineStatus.state == AiEngineState.READY_AICORE_DEFAULT
    val dotColor = when {
        isAiCoreActive -> tokens.readinessColor
        engineStatus.state == AiEngineState.DOWNLOADABLE || engineStatus.state == AiEngineState.DOWNLOADING ->
            tokens.stressMedColor
        else -> tokens.accentPrimary
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = engineStatus.state.badgeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AiCoreStatusBanner(
    engineStatus: AiEngineStatus,
    onDownload: () -> Unit,
    onRecheck: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = tokens.cardElevated
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = when (engineStatus.state) {
                            AiEngineState.DOWNLOADABLE -> "Gemini Nano 4 Fast Available"
                            AiEngineState.DOWNLOADING -> "Downloading Gemini Nano 4 Fast"
                            else -> "On-Device Pattern Engine"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = engineStatus.statusDetail.ifBlank {
                            "On-device AICore inference keeps all health telemetry private."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(8.dp))

                when (engineStatus.state) {
                    AiEngineState.DOWNLOADABLE -> {
                        Button(
                            onClick = onDownload,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accentPrimary)
                        ) {
                            Icon(Icons.Rounded.Download, null, Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Download", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    AiEngineState.UNAVAILABLE_FALLBACK -> {
                        OutlinedButton(
                            onClick = onRecheck,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Check AICore", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    else -> Unit
                }
            }

            if (engineStatus.state == AiEngineState.DOWNLOADING) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = tokens.accentPrimary,
                    trackColor = tokens.cardBackground
                )
            }
        }
    }
}

@Composable
private fun AiSegmentButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) tokens.accentPrimary else Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else tokens.textSecondary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiBriefAndPatternsContent(
    snapshot: DailyHealthSnapshot,
    insights: DerivedInsights,
    patternReport: HealthPatternReport,
    brief: AiCoachBrief?,
    memory: AiCoachMemory,
    onApplyQuickAdjustment: (String) -> Unit,
    onRemoveTodayFeedback: (String) -> Unit,
    onJumpToChat: () -> Unit,
    onAskDaySoFar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    var selectedDomain by remember { mutableStateOf(DeepDiveDomain.SLEEP) }
    var expandedSignalId by remember(patternReport.signals.firstOrNull()?.id) {
        mutableStateOf(patternReport.signals.firstOrNull()?.id)
    }

    val cardBorder = if (tokens.cardBorderWidth > 0.dp) {
        BorderStroke(tokens.cardBorderWidth, tokens.cardBorder)
    } else {
        null
    }

    val quickAdjustments = listOf(
        "Legs feel sore today",
        "Only 30 min to train",
        "Restless sleep",
        "Feeling run down",
        "Want to push harder"
    )

    val todayTakeaways = FormatUtils.splitDigestibleTakeaways(
        raw = brief?.todayStrategy
            ?: "Sync: Connect Health Connect or Demo Mode | Plan: Unlocks daily training & recovery actions",
        maxItems = 3
    )

    val daySoFarTakeaways = FormatUtils.splitDigestibleTakeaways(
        raw = brief?.daySoFarInsight?.takeIf { it.isNotBlank() }
            ?: "Pace: Sync today's metrics for live energy & stress pacing | Next: Check back after wearing your device",
        maxItems = 2
    )

    LazyColumn(
        modifier = modifier.navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. HERO CARD: Today's Game Plan (Readiness Badge + Headline + 3 Scannable Action Rows)
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(tokens.cardCornerRadius),
                color = tokens.cardBackground,
                border = cardBorder
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // At-a-glance Readiness Score Badge
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = tokens.readinessColor.copy(alpha = 0.15f),
                            modifier = Modifier.size(56.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "${insights.readinessScore}",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = tokens.readinessColor
                                )
                                Text(
                                    text = "READY",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 8.5.sp,
                                        letterSpacing = 0.6.sp
                                    ),
                                    color = tokens.readinessColor,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = tokens.accentPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "TODAY'S GAME PLAN",
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                    color = tokens.accentPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                if (brief?.isGenerating == true) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(11.dp),
                                        strokeWidth = 1.8.dp,
                                        color = tokens.accentPrimary
                                    )
                                }
                            }
                            Text(
                                text = brief?.headline ?: patternReport.dayArchetype,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                                color = tokens.textPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Scannable Action Takeaways (no dense paragraph!)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.cardElevated)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        todayTakeaways.forEach { item ->
                            DigestibleBulletRow(
                                takeaway = item,
                                accent = tokens.accentPrimary
                            )
                        }
                    }

                    // Compact 3-Stat Physiological Evidence Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricMicroChip(
                            label = "HRV vs Base",
                            value = "${if (patternReport.hrvDeltaPercent >= 0) "+" else ""}${FormatUtils.formatOneDecimal(patternReport.hrvDeltaPercent)}%",
                            valueColor = if (patternReport.hrvDeltaPercent >= -2.0) tokens.readinessColor else tokens.stressMedColor,
                            modifier = Modifier.weight(1f)
                        )
                        MetricMicroChip(
                            label = "Deep / REM",
                            value = "${patternReport.deepPercent}%/${patternReport.remPercent}%",
                            valueColor = tokens.sleepColor,
                            modifier = Modifier.weight(1f)
                        )
                        MetricMicroChip(
                            label = "Load Ratio",
                            value = patternReport.acwr?.let { "${FormatUtils.formatOneDecimal(it)}x" } ?: "${insights.cardioLoadToday}",
                            valueColor = tokens.cardioLoadColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2. LIVE INTRADAY CHECK-IN CARD: Right Now ("How's Today Going?")
        item {
            val statusColor = when {
                patternReport.daySoFarStatus.contains("High Drain") ||
                    patternReport.daySoFarStatus.contains("Load Cap") -> tokens.stressMedColor
                patternReport.daySoFarStatus.contains("Ahead") ||
                    patternReport.daySoFarStatus.contains("Steady") -> tokens.readinessColor
                else -> tokens.accentPrimary
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(tokens.cardCornerRadius),
                color = tokens.cardBackground,
                border = cardBorder
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "DAY SO FAR",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                color = statusColor,
                                fontWeight = FontWeight.Bold
                            )
                            if (patternReport.currentTimeLabel.isNotBlank()) {
                                Text(
                                    text = "• ${patternReport.currentTimeLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textMuted
                                )
                            }
                        }

                        Surface(
                            onClick = onAskDaySoFar,
                            shape = RoundedCornerShape(999.dp),
                            color = statusColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Check in →",
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = patternReport.daySoFarStatus.ifBlank { "Tracking Today's Pace" },
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (patternReport.dayProgressPercent > 0) {
                            Text(
                                text = "${patternReport.dayProgressPercent}% of day",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textMuted
                            )
                        }
                    }

                    if (patternReport.dayProgressPercent > 0) {
                        MetricProgressBar(
                            progress = (patternReport.dayProgressPercent / 100f).coerceIn(0.05f, 1f),
                            color = statusColor,
                            height = 5.dp
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        daySoFarTakeaways.forEach { item ->
                            DigestibleBulletRow(
                                takeaway = item,
                                accent = statusColor
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricMicroChip(
                            label = "Steps Pace",
                            value = patternReport.daySoFarStepPaceLabel.ifBlank {
                                FormatUtils.formatIntWithCommas(snapshot.steps)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        MetricMicroChip(
                            label = "Battery",
                            value = "${insights.bodyBatteryCurrent} (-${insights.bodyBatteryDrain})",
                            modifier = Modifier.weight(1f)
                        )
                        MetricMicroChip(
                            label = "Stress • HR",
                            value = "${snapshot.stressAverage} • ${snapshot.currentHeartRateBpm}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 3. 1-TAP QUICK ADJUST PILLS (Thumb-friendly 38dp touch height)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "How Are You Feeling Today?",
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Tap to adapt plan",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickAdjustments.forEach { preset ->
                        val active = memory.todayFeedback.any { it.equals(preset, ignoreCase = true) }
                        Surface(
                            onClick = {
                                if (active) onRemoveTodayFeedback(preset) else onApplyQuickAdjustment(preset)
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) tokens.accentPrimary else tokens.cardBackground,
                            border = if (active) null else cardBorder
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (active) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = preset,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else tokens.textSecondary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                if (memory.todayFeedback.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        memory.todayFeedback.forEach { note ->
                            RemovableMemoryChip(
                                text = "Today: $note",
                                accent = tokens.accentPrimary,
                                onRemove = { onRemoveTodayFeedback(note) }
                            )
                        }
                    }
                }
            }
        }

        // 4. UNIFIED INTERACTIVE DOMAIN BREAKDOWN (Sleep | Recovery | Training in ONE compact card!)
        if (brief != null) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(),
                    shape = RoundedCornerShape(tokens.cardCornerRadius),
                    color = tokens.cardBackground,
                    border = cardBorder
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "System Breakdown",
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.Bold
                        )

                        // 3-Pill Domain Selector
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(tokens.cardElevated)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            DeepDiveDomain.entries.forEach { domain ->
                                val selected = selectedDomain == domain
                                val domainIcon = when (domain) {
                                    DeepDiveDomain.SLEEP -> Icons.Rounded.Bedtime
                                    DeepDiveDomain.RECOVERY -> Icons.Rounded.MonitorHeart
                                    DeepDiveDomain.TRAINING -> Icons.AutoMirrored.Rounded.DirectionsRun
                                }
                                val domainColor = when (domain) {
                                    DeepDiveDomain.SLEEP -> tokens.sleepColor
                                    DeepDiveDomain.RECOVERY -> tokens.readinessColor
                                    DeepDiveDomain.TRAINING -> tokens.cardioLoadColor
                                }
                                Surface(
                                    onClick = { selectedDomain = domain },
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (selected) tokens.cardBackground else Color.Transparent,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = domainIcon,
                                            contentDescription = null,
                                            tint = if (selected) domainColor else tokens.textMuted,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = domain.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) tokens.textPrimary else tokens.textSecondary,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        val (activeAccent, metricSummary, rawDomainText) = when (selectedDomain) {
                            DeepDiveDomain.SLEEP -> Triple(
                                tokens.sleepColor,
                                "${FormatUtils.formatDurationMinutes(snapshot.sleepSummary.totalMinutes)} • ${patternReport.deepPercent}% Deep • ${patternReport.remPercent}% REM • ${snapshot.sleepSummary.efficiencyPercent}% eff.",
                                brief.sleepInsight
                            )
                            DeepDiveDomain.RECOVERY -> Triple(
                                tokens.readinessColor,
                                "HRV ${FormatUtils.formatOneDecimal(snapshot.hrvMs)} ms • RHR ${snapshot.restingHeartRateBpm} bpm • Battery ${insights.bodyBatteryCurrent}/100",
                                brief.recoveryInsight
                            )
                            DeepDiveDomain.TRAINING -> Triple(
                                tokens.cardioLoadColor,
                                "Cardio Load ${insights.cardioLoadToday} (${insights.cardioLoadStatus}) • Target ${insights.cardioLoadTargetMin}–${insights.cardioLoadTargetMax}",
                                brief.workoutInsight
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = activeAccent.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = metricSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = activeAccent,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }

                        val domainBullets = FormatUtils.splitDigestibleTakeaways(rawDomainText, maxItems = 3)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            domainBullets.forEach { item ->
                                DigestibleBulletRow(
                                    takeaway = item,
                                    accent = activeAccent
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. PROGRESSIVE-DISCLOSURE DETECTED PATTERNS (Top signal open, others tap-to-expand)
        if (patternReport.signals.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Detected Signals (${patternReport.signals.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap to expand",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )
                }
            }
            itemsIndexed(patternReport.signals, key = { _, sig -> sig.id }) { _, signal ->
                val isExpanded = expandedSignalId == signal.id
                PatternSignalAccordionCard(
                    signal = signal,
                    expanded = isExpanded,
                    cardBorder = cardBorder,
                    onToggle = {
                        expandedSignalId = if (isExpanded) null else signal.id
                    }
                )
            }
        }

        // Bottom CTA to open interactive Coach Chat
        item {
            Surface(
                onClick = onJumpToChat,
                shape = RoundedCornerShape(16.dp),
                color = tokens.cardElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forum,
                            contentDescription = null,
                            tint = tokens.accentPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Have a constraint or question?",
                                style = MaterialTheme.typography.titleSmall,
                                color = tokens.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Chat privately on-device with ${brief?.engineUsed ?: "AI Coach"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                    Text(
                        text = "Ask →",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.accentPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        item {
            Text(
                text = "100% private on-device inference via Android AICore & VitalDeck Pattern Engine. Informational only, not medical advice.",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textMuted,
                modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
            )
        }
    }
}

@Composable
private fun DigestibleBulletRow(
    takeaway: FormatUtils.DigestibleTakeaway,
    accent: Color
) {
    val tokens = LocalVitalDeckTokens.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(accent)
        )
        if (takeaway.tag != null) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = tokens.textPrimary, fontWeight = FontWeight.Bold)) {
                        append("${takeaway.tag}: ")
                    }
                    withStyle(SpanStyle(color = tokens.textSecondary)) {
                        append(takeaway.body)
                    }
                },
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 19.sp),
                modifier = Modifier.weight(1f)
            )
        } else {
            Text(
                text = takeaway.body,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 19.sp),
                color = tokens.textSecondary,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MetricMicroChip(
    label: String,
    value: String,
    valueColor: Color? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(tokens.cardElevated)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tokens.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = valueColor ?: tokens.textPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PatternSignalAccordionCard(
    signal: PatternSignal,
    expanded: Boolean,
    cardBorder: BorderStroke?,
    onToggle: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    val accent = when (signal.severity) {
        SignalSeverity.POSITIVE -> tokens.readinessColor
        SignalSeverity.NEUTRAL -> tokens.accentPrimary
        SignalSeverity.CAUTION -> tokens.stressMedColor
        SignalSeverity.ALERT -> tokens.heartColor
    }

    Surface(
        onClick = onToggle,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(tokens.cardCornerRadius),
        color = tokens.cardBackground,
        border = cardBorder
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = signal.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = signal.metricEvidence,
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = tokens.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            if (expanded) {
                HorizontalDivider(thickness = 0.6.dp, color = tokens.cardBorder.copy(alpha = 0.5f))
                val points = FormatUtils.splitDigestibleTakeaways(signal.insight, maxItems = 2)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    points.forEach { pt ->
                        DigestibleBulletRow(takeaway = pt, accent = accent)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiCoachChatContent(
    patternReport: HealthPatternReport,
    memory: AiCoachMemory,
    messages: List<AiChatMessage>,
    isStreaming: Boolean,
    onSendMessage: (String) -> Unit,
    onAddPreference: (String) -> Unit,
    onRemovePreference: (String) -> Unit,
    onRemoveTodayFeedback: (String) -> Unit,
    onUpdateBriefFromFeedback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    var inputText by remember { mutableStateOf("") }
    var isMemoryExpanded by remember { mutableStateOf(false) }
    var showAddPreferenceRow by remember { mutableStateOf(false) }
    var preferenceDraft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val cardBorder = if (tokens.cardBorderWidth > 0.dp) {
        BorderStroke(tokens.cardBorderWidth, tokens.cardBorder)
    } else {
        null
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val quickFollowUps = listOf(
        "How's my day going?",
        "Adjust today's workout",
        "Explain my HRV & sleep",
        "Only 30m to train"
    )

    val totalContextCount = memory.preferences.size + memory.todayFeedback.size
    val memorySummaryLabel = when {
        totalContextCount == 0 -> "Add goals or today's notes"
        else -> buildList {
            if (memory.preferences.isNotEmpty()) add("${memory.preferences.size} goal${if (memory.preferences.size > 1) "s" else ""}")
            if (memory.todayFeedback.isNotEmpty()) add("${memory.todayFeedback.size} note${if (memory.todayFeedback.size > 1) "s" else ""}")
        }.joinToString(" • ")
    }

    Column(
        modifier = modifier
            .imePadding()
            .navigationBarsPadding()
    ) {
        // Sleek Collapsible 1-Line Mobile Memory Bar (frees 80%+ of screen for chat!)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .animateContentSize(),
            shape = RoundedCornerShape(14.dp),
            color = tokens.cardElevated,
            border = cardBorder
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isMemoryExpanded = !isMemoryExpanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Psychology,
                            contentDescription = null,
                            tint = tokens.accentPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = memorySummaryLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (memory.todayFeedback.isNotEmpty()) {
                            Surface(
                                onClick = onUpdateBriefFromFeedback,
                                shape = RoundedCornerShape(999.dp),
                                color = tokens.accentPrimary.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "Update Brief",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accentPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Icon(
                            imageVector = if (isMemoryExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle memory",
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                if (isMemoryExpanded) {
                    if (totalContextCount > 0) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            memory.preferences.forEach { pref ->
                                RemovableMemoryChip(
                                    text = "Goal: $pref",
                                    accent = tokens.readinessColor,
                                    onRemove = { onRemovePreference(pref) }
                                )
                            }
                            memory.todayFeedback.forEach { fb ->
                                RemovableMemoryChip(
                                    text = "Today: $fb",
                                    accent = tokens.accentPrimary,
                                    onRemove = { onRemoveTodayFeedback(fb) }
                                )
                            }
                        }
                    }

                    if (showAddPreferenceRow) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = preferenceDraft,
                                onValueChange = { preferenceDraft = it },
                                placeholder = {
                                    Text(
                                        "e.g. 10K race in Oct, morning workouts",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                textStyle = MaterialTheme.typography.bodySmall.copy(color = tokens.textPrimary),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = tokens.accentPrimary,
                                    unfocusedBorderColor = tokens.cardBorder
                                )
                            )
                            Button(
                                onClick = {
                                    if (preferenceDraft.isNotBlank()) {
                                        onAddPreference(preferenceDraft)
                                        preferenceDraft = ""
                                        showAddPreferenceRow = false
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.accentPrimary)
                            ) {
                                Text("Save", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    } else {
                        Surface(
                            onClick = { showAddPreferenceRow = true },
                            shape = RoundedCornerShape(999.dp),
                            color = tokens.cardBackground
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Add, null, Modifier.size(13.dp), tint = tokens.accentPrimary)
                                Text(
                                    text = "Add Persistent Goal",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accentPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Chat Message List
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(tokens.cardCornerRadius),
                        color = tokens.cardBackground,
                        border = cardBorder
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = tokens.accentPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Ask or Adjust Your Coach",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "Today's biometrics are loaded (${patternReport.dayArchetype}). Tell me how you feel, how much time you have, or ask about any metric.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )
                        }
                    }
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    ChatMessageBubble(message = msg, cardBorder = cardBorder)
                }
            }
        }

        // Quick 1-Tap Follow-Up Prompt Strip right above keyboard composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            quickFollowUps.forEach { prompt ->
                Surface(
                    onClick = { if (!isStreaming) onSendMessage(prompt) },
                    shape = RoundedCornerShape(999.dp),
                    color = tokens.cardElevated,
                    border = cardBorder
                ) {
                    Text(
                        text = prompt,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.accentPrimary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = tokens.cardBorder.copy(alpha = 0.5f), thickness = 0.6.dp)

        // Ergonomic Mobile Input Composer (48dp Send button)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(tokens.cardBackground)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        text = "Ask or adjust today's plan...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textMuted
                    )
                },
                maxLines = 3,
                shape = RoundedCornerShape(24.dp),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.accentPrimary,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = tokens.cardElevated,
                    unfocusedContainerColor = tokens.cardElevated
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (inputText.isNotBlank() && !isStreaming) {
                            onSendMessage(inputText)
                            inputText = ""
                        }
                    }
                )
            )

            Surface(
                onClick = {
                    if (inputText.isNotBlank() && !isStreaming) {
                        onSendMessage(inputText)
                        inputText = ""
                    }
                },
                shape = CircleShape,
                color = if (inputText.isNotBlank() && !isStreaming) {
                    tokens.accentPrimary
                } else {
                    tokens.cardElevated
                },
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isStreaming) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = tokens.accentPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send",
                            tint = if (inputText.isNotBlank()) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                tokens.textMuted
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: AiChatMessage,
    cardBorder: BorderStroke?
) {
    val tokens = LocalVitalDeckTokens.current
    val isUser = message.role == AiChatRole.USER

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 330.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 18.dp
            ),
            color = if (isUser) tokens.accentPrimary else tokens.cardBackground,
            border = if (isUser) null else cardBorder
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!isUser) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = tokens.accentPrimary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (message.isStreaming) "AI Coach • Thinking..." else "AI Coach",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.accentPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (isUser || message.text.isBlank()) {
                    Text(
                        text = message.text.ifBlank { "Analyzing your biometrics on-device..." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isUser) MaterialTheme.colorScheme.onPrimary else tokens.textSecondary
                    )
                } else {
                    FormattedAssistantMessage(text = message.text)
                }
            }
        }
    }
}

@Composable
private fun FormattedAssistantMessage(text: String) {
    val tokens = LocalVitalDeckTokens.current
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.forEach { line ->
            val isBullet = line.startsWith("•") || line.startsWith("- ") || line.startsWith("* ")
            if (isBullet) {
                val clean = line.trimStart('•', '-', '*').trim()
                val parsed = FormatUtils.splitDigestibleTakeaways(clean, maxItems = 1).firstOrNull()
                if (parsed != null) {
                    DigestibleBulletRow(takeaway = parsed, accent = tokens.accentPrimary)
                }
            } else {
                val cleanLine = line.replace("**", "")
                val isSectionHeader = cleanLine.endsWith(":") && cleanLine.length <= 42
                Text(
                    text = cleanLine,
                    style = if (isSectionHeader) {
                        MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    } else {
                        MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp)
                    },
                    color = tokens.textPrimary
                )
            }
        }
    }
}

@Composable
private fun RemovableMemoryChip(
    text: String,
    accent: Color,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove",
                tint = accent,
                modifier = Modifier
                    .size(14.dp)
                    .clickable(onClick = onRemove)
            )
        }
    }
}
