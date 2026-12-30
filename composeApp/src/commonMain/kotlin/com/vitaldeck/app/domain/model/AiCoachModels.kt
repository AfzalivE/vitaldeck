package com.vitaldeck.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class AiEngineState(val badgeLabel: String) {
    CHECKING("Checking AICore"),
    READY_AICORE_FAST("Gemini Nano 4 Fast"),
    READY_AICORE_DEFAULT("Gemini Nano (AICore)"),
    DOWNLOADABLE("Download Nano 4 Fast"),
    DOWNLOADING("Downloading Model"),
    UNAVAILABLE_FALLBACK("On-Device Pattern Engine")
}

@Serializable
data class AiEngineStatus(
    val state: AiEngineState = AiEngineState.CHECKING,
    val activeModelLabel: String = "Checking AICore...",
    val downloadBytes: Long = 0L,
    val statusDetail: String = ""
)

@Serializable
enum class PatternCategory(val label: String) {
    SLEEP("Sleep Architecture"),
    RECOVERY("Autonomic Recovery"),
    WORKOUT("Training & Load"),
    DAILY_STRATEGY("Today's Protocol")
}

@Serializable
enum class SignalSeverity {
    POSITIVE,
    NEUTRAL,
    CAUTION,
    ALERT
}

@Serializable
data class PatternSignal(
    val id: String,
    val category: PatternCategory,
    val title: String,
    val metricEvidence: String,
    val insight: String,
    val severity: SignalSeverity
)

@Serializable
data class HealthPatternReport(
    val generatedAtMillis: Long,
    val dayArchetype: String,
    val acwr: Double?,
    val sleepDebtMinutes: Int,
    val deepPercent: Int,
    val remPercent: Int,
    val hrvDeltaPercent: Double,
    val signals: List<PatternSignal>,
    val promptContextDigest: String,
    val currentTimeLabel: String = "",
    val dayProgressPercent: Int = 0,
    val daySoFarStatus: String = "",
    val daySoFarStepPaceLabel: String = ""
)

@Serializable
data class AiCoachBrief(
    val headline: String,
    val todayStrategy: String,
    val sleepInsight: String,
    val recoveryInsight: String,
    val workoutInsight: String,
    val daySoFarInsight: String = "",
    val streamingMarkdown: String = "",
    val engineUsed: String,
    val generatedAtMillis: Long,
    val isGenerating: Boolean = false
)

@Serializable
enum class AiChatRole {
    USER,
    ASSISTANT
}

@Serializable
data class AiChatMessage(
    val id: String,
    val role: AiChatRole,
    val text: String,
    val timestampMillis: Long,
    val isStreaming: Boolean = false
)

@Serializable
enum class CoachingTone(val displayName: String, val directive: String) {
    BALANCED("Balanced", "Balance performance ambition with sustainable recovery."),
    PERFORMANCE("Performance", "Prioritize athletic adaptation, threshold progression, and tactical load timing."),
    GENTLE("Recovery-First", "Prioritize nervous system calm, sleep consistency, and low-friction habits.")
}

@Serializable
data class AiCoachMemory(
    val preferences: List<String> = emptyList(),
    val todayFeedback: List<String> = emptyList(),
    val coachingTone: CoachingTone = CoachingTone.BALANCED
)
