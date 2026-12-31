package com.vitaldeck.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class HealthPlatform(val displayName: String) {
    ANDROID_HEALTH_CONNECT("Health Connect"),
    IOS_HEALTHKIT("Apple HealthKit"),
    DEMO_SIMULATOR("Demo Telemetry")
}

@Serializable
enum class HealthPermissionState {
    GRANTED,
    PARTIAL,
    NOT_GRANTED,
    UNAVAILABLE,
    NEEDS_INSTALL
}

@Serializable
data class TrendPoint(
    val label: String,
    val value: Double
)

@Serializable
enum class SleepStageType(val label: String) {
    AWAKE("Awake"),
    REM("REM"),
    LIGHT("Light"),
    DEEP("Deep")
}

@Serializable
data class SleepStageSegment(
    val stage: SleepStageType,
    val durationMinutes: Int
)

@Serializable
data class SleepSessionDetail(
    val id: String,
    val bedtimeLabel: String,
    val wakeLabel: String,
    val asleepMinutes: Int,
    val awakeMinutes: Int,
    val deepMinutes: Int,
    val remMinutes: Int,
    val lightMinutes: Int,
    val efficiencyPercent: Int,
    val sourceApp: String? = null
)

@Serializable
data class SleepSummary(
    val totalMinutes: Int,
    val deepMinutes: Int,
    val remMinutes: Int,
    val lightMinutes: Int,
    val awakeMinutes: Int,
    val bedtimeLabel: String,
    val wakeLabel: String,
    val efficiencyPercent: Int,
    val stages: List<SleepStageSegment>,
    val sourceApp: String? = null,
    val recentSessions: List<SleepSessionDetail> = emptyList()
)

@Serializable
data class WorkoutSession(
    val id: String,
    val title: String,
    val sportType: String,
    val startLabel: String,
    val durationMinutes: Int,
    val caloriesKcal: Int,
    val distanceKm: Double?,
    val avgHeartRateBpm: Int?,
    val trainingLoad: Int,
    val sourceApp: String? = null
)

@Serializable
data class DailyHealthSnapshot(
    val dateLabel: String,
    val lastUpdatedEpochMillis: Long,
    val sourcePlatform: HealthPlatform,
    val isDemoData: Boolean,
    val steps: Int,
    val stepGoal: Int = 10_000,
    val activeCaloriesKcal: Int,
    val activeCaloriesGoal: Int = 600,
    val totalCaloriesKcal: Int,
    val activeMinutes: Int,
    val activeMinutesGoal: Int = 45,
    val distanceKm: Double,
    val restingHeartRateBpm: Int,
    val currentHeartRateBpm: Int,
    val minHeartRateBpm: Int,
    val maxHeartRateBpm: Int,
    val heartRateSamples: List<TrendPoint>,
    val hrvMs: Double,
    val hrvBaselineMs: Double,
    val hrvWeeklyTrend: List<TrendPoint>,
    val sleepSummary: SleepSummary,
    val spo2Percent: Double,
    val respiratoryRateBrpm: Double,
    val vo2Max: Double,
    val stressAverage: Int,
    val stressHourly: List<TrendPoint>,
    val weightKg: Double?,
    val bodyFatPercent: Double?,
    val hydrationLiters: Double,
    val hydrationGoalLiters: Double = 2.5,
    val recentWorkouts: List<WorkoutSession>,
    val weeklySteps: List<TrendPoint>,
    val weeklyCardioLoad: List<TrendPoint>,
    val metricSources: Map<WidgetType, String> = emptyMap()
)

@Serializable
data class DerivedInsights(
    val readinessScore: Int,
    val readinessLabel: String,
    val readinessSummary: String,
    val bodyBatteryCurrent: Int,
    val bodyBatteryPeak: Int,
    val bodyBatteryDrain: Int,
    val sleepScore: Int,
    val cardioLoadToday: Int,
    val cardioLoadTargetMin: Int,
    val cardioLoadTargetMax: Int,
    val cardioLoadStatus: String,
    val moveRingProgress: Float,
    val exerciseRingProgress: Float,
    val stepsRingProgress: Float
)

@Serializable
enum class HistoryRange(val shortLabel: String, val fullLabel: String) {
    DAY("D", "Day"),
    WEEK("W", "Week"),
    MONTH("M", "Month"),
    SIX_MONTHS("6M", "6 Months"),
    YEAR("Y", "Year"),
    ALL("All", "All Time")
}

@Serializable
data class HistoryEntry(
    val label: String,
    val detailLabel: String,
    val value: Double,
    val formattedValue: String,
    val subtitle: String = "",
    val sourceApp: String? = null
)

@Serializable
data class MetricHistoryData(
    val metric: WidgetType,
    val range: HistoryRange,
    val periodOffset: Int,
    val periodTitle: String,
    val unit: String,
    val primarySummaryLabel: String,
    val primarySummaryValue: String,
    val avgLabel: String,
    val minLabel: String,
    val maxLabel: String,
    val isCumulative: Boolean,
    val hasData: Boolean,
    val points: List<TrendPoint>,
    val entries: List<HistoryEntry>,
    val sourceApps: List<String> = emptyList(),
    val primaryNumericValue: Double? = null
)

fun emptyHealthSnapshot(
    platform: HealthPlatform,
    dateLabel: String = "Today",
    nowMillis: Long = 0L
): DailyHealthSnapshot = DailyHealthSnapshot(
    dateLabel = dateLabel,
    lastUpdatedEpochMillis = nowMillis,
    sourcePlatform = platform,
    isDemoData = false,
    steps = 0,
    activeCaloriesKcal = 0,
    totalCaloriesKcal = 0,
    activeMinutes = 0,
    distanceKm = 0.0,
    restingHeartRateBpm = 0,
    currentHeartRateBpm = 0,
    minHeartRateBpm = 0,
    maxHeartRateBpm = 0,
    heartRateSamples = emptyList(),
    hrvMs = 0.0,
    hrvBaselineMs = 0.0,
    hrvWeeklyTrend = emptyList(),
    sleepSummary = SleepSummary(0, 0, 0, 0, 0, "--", "--", 0, emptyList()),
    spo2Percent = 0.0,
    respiratoryRateBrpm = 0.0,
    vo2Max = 0.0,
    stressAverage = 0,
    stressHourly = emptyList(),
    weightKg = null,
    bodyFatPercent = null,
    hydrationLiters = 0.0,
    recentWorkouts = emptyList(),
    weeklySteps = emptyList(),
    weeklyCardioLoad = emptyList()
)

fun DailyHealthSnapshot.hasAnyTelemetry(): Boolean =
    steps > 0 ||
        activeCaloriesKcal > 0 ||
        currentHeartRateBpm > 0 ||
        restingHeartRateBpm > 0 ||
        heartRateSamples.isNotEmpty() ||
        hrvMs > 0.0 ||
        sleepSummary.totalMinutes > 0 ||
        spo2Percent > 0.0 ||
        recentWorkouts.isNotEmpty() ||
        weightKg != null ||
        hydrationLiters > 0.0

