package com.vitaldeck.app.ui.screens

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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.vitaldeck.app.ui.theme.LocalVitalDeckTokens

enum class AiCoachTab {
    BRIEF,
    CHAT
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvasBackground)
            .statusBarsPadding()
    ) {
        // Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = tokens.textPrimary
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "AI Coach",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EngineStatusPill(engineStatus = engineStatus)
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (activeTab == AiCoachTab.CHAT && chatMessages.isNotEmpty()) {
                    IconButton(onClick = onClearChat, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Clear chat",
                            tint = tokens.textSecondary
                        )
                    }
                }
                IconButton(onClick = onRefreshBrief, modifier = Modifier.size(38.dp)) {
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
            engineStatus.state == AiEngineState.DOWNLOADING ||
            engineStatus.state == AiEngineState.UNAVAILABLE_FALLBACK
        ) {
            AiCoreStatusBanner(
                engineStatus = engineStatus,
                onDownload = onDownloadModel,
                onRecheck = onRecheckModel,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // Segmented Switcher: Brief & Patterns | Coach Chat
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            shape = RoundedCornerShape(14.dp),
            color = tokens.cardElevated,
            border = BorderStroke(1.dp, tokens.cardBorder)
        ) {
            Row(
                modifier = Modifier.padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AiSegmentButton(
                    label = "Brief & Patterns",
                    icon = Icons.Rounded.Insights,
                    selected = activeTab == AiCoachTab.BRIEF,
                    onClick = { activeTab = AiCoachTab.BRIEF },
                    modifier = Modifier.weight(1f)
                )
                AiSegmentButton(
                    label = if (chatMessages.isNotEmpty()) "Coach Chat (${chatMessages.size / 2})" else "Coach Chat",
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
                onSelectTone = onSelectTone,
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
private fun EngineStatusPill(engineStatus: AiEngineStatus) {
    val tokens = LocalVitalDeckTokens.current
    val isAiCoreActive = engineStatus.state == AiEngineState.READY_AICORE_FAST ||
        engineStatus.state == AiEngineState.READY_AICORE_DEFAULT
    val pillColor = when {
        isAiCoreActive -> tokens.accentPrimary
        engineStatus.state == AiEngineState.DOWNLOADABLE || engineStatus.state == AiEngineState.DOWNLOADING ->
            tokens.stressMedColor
        else -> tokens.textSecondary
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = pillColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, pillColor.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = pillColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = engineStatus.state.badgeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = pillColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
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
        color = tokens.cardElevated,
        border = BorderStroke(1.dp, tokens.accentPrimary.copy(alpha = 0.35f))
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
                            else -> "Local Cross-Metric Pattern Engine"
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
        shape = RoundedCornerShape(10.dp),
        color = if (selected) tokens.accentPrimary else Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(vertical = 9.dp, horizontal = 10.dp),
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
    onSelectTone: (CoachingTone) -> Unit,
    onApplyQuickAdjustment: (String) -> Unit,
    onRemoveTodayFeedback: (String) -> Unit,
    onJumpToChat: () -> Unit,
    onAskDaySoFar: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    val quickAdjustments = listOf(
        "Legs feel sore today",
        "Only 30 min to train",
        "Late meal / restless sleep",
        "Feeling run down",
        "Want to push harder"
    )

    LazyColumn(
        modifier = modifier.navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Coaching Tone Selector
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = tokens.textMuted,
                    modifier = Modifier.size(16.dp)
                )
                CoachingTone.entries.forEach { tone ->
                    val selected = memory.coachingTone == tone
                    Surface(
                        onClick = { onSelectTone(tone) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) tokens.accentPrimary.copy(alpha = 0.18f) else tokens.cardBackground,
                        border = BorderStroke(
                            1.dp,
                            if (selected) tokens.accentPrimary else tokens.cardBorder
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 7.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tone.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) tokens.accentPrimary else tokens.textSecondary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Hero Card: How to Take Today
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(tokens.cardCornerRadius),
                color = tokens.cardBackground,
                border = BorderStroke(1.2.dp, tokens.accentPrimary.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    tokens.accentPrimary.copy(alpha = 0.12f),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = tokens.accentPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "HOW TO TAKE TODAY",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.accentPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (brief?.isGenerating == true) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(13.dp),
                                    strokeWidth = 2.dp,
                                    color = tokens.accentPrimary
                                )
                                Text(
                                    text = "Synthesizing...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accentPrimary
                                )
                            }
                        }
                    }

                    Text(
                        text = brief?.headline ?: patternReport.dayArchetype,
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = brief?.todayStrategy
                            ?: "Sync health metrics or enable Demo Mode to generate a physiological day strategy.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textPrimary
                    )

                    // Compact cross-metric telemetry strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MetricMicroChip(
                            label = "HRV vs Base",
                            value = "${if (patternReport.hrvDeltaPercent >= 0) "+" else ""}${FormatUtils.formatOneDecimal(patternReport.hrvDeltaPercent)}%",
                            modifier = Modifier.weight(1f)
                        )
                        MetricMicroChip(
                            label = "Deep / REM",
                            value = "${patternReport.deepPercent}% / ${patternReport.remPercent}%",
                            modifier = Modifier.weight(1f)
                        )
                        MetricMicroChip(
                            label = "ACWR",
                            value = patternReport.acwr?.let { FormatUtils.formatOneDecimal(it) } ?: "—",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Engine: ${brief?.engineUsed ?: "On-Device"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted
                        )
                        TextButton(
                            onClick = onJumpToChat,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Adjust via Chat →",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.accentPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Live Intraday Check-In Card: How's the Day Going So Far?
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
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.42f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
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
                                text = "HOW'S THE DAY GOING SO FAR?",
                                style = MaterialTheme.typography.labelMedium,
                                color = statusColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (patternReport.currentTimeLabel.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = statusColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = patternReport.currentTimeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    if (patternReport.daySoFarStatus.isNotBlank()) {
                        Text(
                            text = patternReport.daySoFarStatus,
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = brief?.daySoFarInsight?.takeIf { it.isNotBlank() }
                            ?: "Sync today's telemetry to evaluate your live energy burn rate, daytime stress trajectory, and step pacing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.textSecondary
                    )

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
                            label = "Battery / Drain",
                            value = "${insights.bodyBatteryCurrent} (-${insights.bodyBatteryDrain})",
                            modifier = Modifier.weight(1f)
                        )
                        MetricMicroChip(
                            label = "Stress / HR",
                            value = "${snapshot.stressAverage} • ${snapshot.currentHeartRateBpm}",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onAskDaySoFar,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Check in via Chat →",
                                style = MaterialTheme.typography.labelMedium,
                                color = statusColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Quick Adjustment Feedback Row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Quick Adjust Today's Plan",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textSecondary,
                    fontWeight = FontWeight.SemiBold
                )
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
                            color = if (active) tokens.accentPrimary.copy(alpha = 0.2f) else tokens.cardBackground,
                            border = BorderStroke(
                                1.dp,
                                if (active) tokens.accentPrimary else tokens.cardBorder
                            )
                        ) {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) tokens.accentPrimary else tokens.textSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                if (memory.todayFeedback.isNotEmpty() || memory.preferences.isNotEmpty()) {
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

        // Non-Obvious Cross-Metric Signals
        if (patternReport.signals.isNotEmpty()) {
            item {
                Text(
                    text = "DETECTED CROSS-METRIC PATTERNS (${patternReport.signals.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
            items(patternReport.signals, key = { it.id }) { signal ->
                PatternSignalCard(signal = signal)
            }
        }

        // Deep Domain Insights
        if (brief != null) {
            item {
                Text(
                    text = "DEEP SYSTEM ANALYSIS",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.textSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
            item {
                DeepDomainInsightCard(
                    title = "Sleep Architecture",
                    body = brief.sleepInsight,
                    icon = Icons.Rounded.Bedtime,
                    accent = tokens.sleepColor
                )
            }
            item {
                DeepDomainInsightCard(
                    title = "Autonomic Recovery",
                    body = brief.recoveryInsight,
                    icon = Icons.Rounded.MonitorHeart,
                    accent = tokens.readinessColor
                )
            }
            item {
                DeepDomainInsightCard(
                    title = "Training & Load Strategy",
                    body = brief.workoutInsight,
                    icon = Icons.AutoMirrored.Rounded.DirectionsRun,
                    accent = tokens.cardioLoadColor
                )
            }
        }

        item {
            Text(
                text = "Runs privately on-device via Android AICore & VitalDeck Pattern Engine. Insights are informational and not medical advice.",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.textMuted,
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )
        }
    }
}

@Composable
private fun MetricMicroChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val tokens = LocalVitalDeckTokens.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = tokens.cardElevated,
        border = BorderStroke(1.dp, tokens.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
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
                color = tokens.textPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PatternSignalCard(signal: PatternSignal) {
    val tokens = LocalVitalDeckTokens.current
    val accent = when (signal.severity) {
        SignalSeverity.POSITIVE -> tokens.readinessColor
        SignalSeverity.NEUTRAL -> tokens.accentPrimary
        SignalSeverity.CAUTION -> tokens.stressMedColor
        SignalSeverity.ALERT -> tokens.heartColor
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.cardCornerRadius),
        color = tokens.cardBackground,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f))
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Text(
                        text = signal.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.textPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = signal.category.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = tokens.cardElevated
            ) {
                Text(
                    text = signal.metricEvidence,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.textSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Text(
                text = signal.insight,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.textPrimary
            )
        }
    }
}

@Composable
private fun DeepDomainInsightCard(
    title: String,
    body: String,
    icon: ImageVector,
    accent: Color
) {
    val tokens = LocalVitalDeckTokens.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.cardCornerRadius),
        color = tokens.cardBackground,
        border = BorderStroke(1.dp, tokens.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accent.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.textPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.textSecondary
            )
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
    var showAddPreferenceRow by remember { mutableStateOf(false) }
    var preferenceDraft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val suggestedPrompts = listOf(
        "How is my day going so far?",
        "Why did my HRV & sleep pattern happen?",
        "My legs are sore — adjust today's workout",
        "I only have 30 minutes to train today"
    )

    Column(
        modifier = modifier
            .imePadding()
            .navigationBarsPadding()
    ) {
        // Active Memory / Coaching Constraints Bar
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            shape = RoundedCornerShape(14.dp),
            color = tokens.cardElevated,
            border = BorderStroke(1.dp, tokens.cardBorder)
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Psychology,
                            contentDescription = null,
                            tint = tokens.accentPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Coach Memory",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                        Surface(
                            onClick = { showAddPreferenceRow = !showAddPreferenceRow },
                            shape = RoundedCornerShape(999.dp),
                            color = tokens.cardBackground,
                            border = BorderStroke(1.dp, tokens.cardBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(Icons.Rounded.Add, null, Modifier.size(12.dp), tint = tokens.textSecondary)
                                Text(
                                    text = "Goal",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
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
                                    "e.g. Marathon in Oct, prefer morning lifts",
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
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accentPrimary)
                        ) {
                            Text("Save", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }

                if (memory.preferences.isEmpty() && memory.todayFeedback.isEmpty()) {
                    Text(
                        text = "Share soreness, schedule constraints, or training goals in chat — the AI automatically adapts your advice.",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.textMuted
                    )
                } else {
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
                        border = BorderStroke(1.dp, tokens.cardBorder)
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
                                text = "I have today's live biometrics loaded (${patternReport.dayArchetype}, ${patternReport.signals.size} cross-metric signals). Ask why a pattern happened, tell me how your body feels, or change how aggressive my coaching is.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.textSecondary
                            )

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                suggestedPrompts.forEach { prompt ->
                                    Surface(
                                        onClick = { onSendMessage(prompt) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = tokens.cardElevated,
                                        border = BorderStroke(1.dp, tokens.cardBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = prompt,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.accentPrimary,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    ChatMessageBubble(message = msg)
                }
            }
        }

        HorizontalDivider(color = tokens.cardBorder, thickness = 1.dp)

        // Input Composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(tokens.cardBackground)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier.weight(1f),
                placeholder = {
                    Text(
                        text = "Give feedback or ask your coach...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.textMuted
                    )
                },
                maxLines = 3,
                shape = RoundedCornerShape(22.dp),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.textPrimary),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = tokens.accentPrimary,
                    unfocusedBorderColor = tokens.cardBorder,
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
                modifier = Modifier.size(46.dp)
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
private fun ChatMessageBubble(message: AiChatMessage) {
    val tokens = LocalVitalDeckTokens.current
    val isUser = message.role == AiChatRole.USER

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 310.dp),
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (isUser) 16.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 16.dp
            ),
            color = if (isUser) tokens.accentPrimary else tokens.cardBackground,
            border = if (isUser) null else BorderStroke(1.dp, tokens.cardBorder)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!isUser) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Text(
                    text = message.text.ifBlank { "Analyzing your biometrics on-device..." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) MaterialTheme.colorScheme.onPrimary else tokens.textPrimary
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
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Medium,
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
