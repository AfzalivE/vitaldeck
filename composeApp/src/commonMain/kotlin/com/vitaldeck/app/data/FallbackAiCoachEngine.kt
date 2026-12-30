package com.vitaldeck.app.data

import com.vitaldeck.app.domain.HealthPatternAnalyzer
import com.vitaldeck.app.domain.model.AiChatMessage
import com.vitaldeck.app.domain.model.AiCoachMemory
import com.vitaldeck.app.domain.model.AiEngineState
import com.vitaldeck.app.domain.model.AiEngineStatus
import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.DerivedInsights
import com.vitaldeck.app.domain.model.HealthPatternReport
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow

/**
 * Pure KMP fallback coach engine used on non-AICore platforms (iOS / Desktop) or
 * unsupported Android hardware. Uses HealthPatternAnalyzer's multi-metric signal engine
 * so the AI Coach remains genuinely useful even without AICore weights.
 */
class FallbackAiCoachEngine(
    private val detailNote: String = "AICore Gemini Nano 4 Fast runs on supported Android devices. Using local cross-metric pattern analysis."
) : AiCoachEngine {

    private val _status = MutableStateFlow(
        AiEngineStatus(
            state = AiEngineState.UNAVAILABLE_FALLBACK,
            activeModelLabel = "On-Device Pattern Engine",
            statusDetail = detailNote
        )
    )
    override val status: StateFlow<AiEngineStatus> = _status.asStateFlow()

    override suspend fun checkAvailability() = Unit
    override suspend fun downloadModel() = Unit
    override suspend fun warmup() = Unit

    override fun streamDailyBrief(
        report: HealthPatternReport,
        memory: AiCoachMemory,
        snapshot: DailyHealthSnapshot,
        insights: DerivedInsights
    ): Flow<String> = flow {
        val brief = HealthPatternAnalyzer.buildFallbackBrief(
            snapshot = snapshot,
            insights = insights,
            report = report,
            memory = memory,
            engineLabel = _status.value.activeModelLabel
        )
        val formatted = buildString {
            appendLine("HEADLINE: ${brief.headline}")
            appendLine("SO_FAR: ${brief.daySoFarInsight}")
            appendLine("TODAY: ${brief.todayStrategy}")
            appendLine("SLEEP: ${brief.sleepInsight}")
            appendLine("RECOVERY: ${brief.recoveryInsight}")
            appendLine("WORKOUT: ${brief.workoutInsight}")
        }
        emit(formatted)
    }

    override fun streamChatReply(
        userMessage: String,
        history: List<AiChatMessage>,
        report: HealthPatternReport,
        memory: AiCoachMemory,
        snapshot: DailyHealthSnapshot,
        insights: DerivedInsights
    ): Flow<String> = flow {
        delay(120)
        emit(
            HealthPatternAnalyzer.buildFallbackChatReply(
                userMessage = userMessage,
                snapshot = snapshot,
                insights = insights,
                report = report,
                memory = memory
            )
        )
    }
}
