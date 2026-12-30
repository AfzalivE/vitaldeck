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
data class SleepSummary(
    val totalMinutes: Int,
    val deepMinutes: Int,
    val remMinutes: Int,
    val lightMinutes: Int,
    val awakeMinutes: Int,
    val bedtimeLabel: String,
    val wakeLabel: String,
    val efficiencyPercent: Int,
    val stages: List<SleepStageSegment>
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
    val trainingLoad: Int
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
    val weeklyCardioLoad: List<TrendPoint>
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
