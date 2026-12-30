package com.vitaldeck.app.data

import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.HealthPlatform
import com.vitaldeck.app.domain.model.SleepStageSegment
import com.vitaldeck.app.domain.model.SleepStageType
import com.vitaldeck.app.domain.model.SleepSummary
import com.vitaldeck.app.domain.model.TrendPoint
import com.vitaldeck.app.domain.model.WorkoutSession
import kotlinx.datetime.Clock

/**
 * Provides realistic, cohesive telemetry so users can customize dashboards and preview
 * every widget immediately before connecting Health Connect / HealthKit or a wearable.
 */
object SampleHealthDataProvider {

    fun createDemoSnapshot(
        platform: HealthPlatform = HealthPlatform.DEMO_SIMULATOR,
        variationSeed: Int = 0
    ): DailyHealthSnapshot {
        val now = Clock.System.now().toEpochMilliseconds()
        val stepBump = (variationSeed % 5) * 340
        val hrBump = (variationSeed % 3) - 1

        return DailyHealthSnapshot(
            dateLabel = "Today",
            lastUpdatedEpochMillis = now,
            sourcePlatform = platform,
            isDemoData = true,
            steps = 8_940 + stepBump,
            stepGoal = 10_000,
            activeCaloriesKcal = 542 + (stepBump / 15),
            activeCaloriesGoal = 650,
            totalCaloriesKcal = 2_185 + (stepBump / 15),
            activeMinutes = 48,
            activeMinutesGoal = 45,
            distanceKm = 7.12 + (stepBump * 0.00078),
            restingHeartRateBpm = 53 + hrBump,
            currentHeartRateBpm = 64 + hrBump * 2,
            minHeartRateBpm = 47,
            maxHeartRateBpm = 166,
            heartRateSamples = listOf(
                TrendPoint("12a", 52.0),
                TrendPoint("2a", 49.0),
                TrendPoint("4a", 48.0),
                TrendPoint("6a", 54.0),
                TrendPoint("8a", 138.0),
                TrendPoint("10a", 72.0),
                TrendPoint("12p", 78.0),
                TrendPoint("2p", 68.0),
                TrendPoint("4p", 84.0),
                TrendPoint("6p", 65.0),
                TrendPoint("8p", 62.0)
            ),
            hrvMs = 68.4,
            hrvBaselineMs = 61.0,
            hrvWeeklyTrend = listOf(
                TrendPoint("Mon", 58.0),
                TrendPoint("Tue", 62.0),
                TrendPoint("Wed", 60.0),
                TrendPoint("Thu", 64.0),
                TrendPoint("Fri", 66.0),
                TrendPoint("Sat", 65.0),
                TrendPoint("Sun", 68.4)
            ),
            sleepSummary = SleepSummary(
                totalMinutes = 468, // 7h 48m
                deepMinutes = 98,
                remMinutes = 114,
                lightMinutes = 256,
                awakeMinutes = 19,
                bedtimeLabel = "11:04 PM",
                wakeLabel = "6:52 AM",
                efficiencyPercent = 94,
                stages = listOf(
                    SleepStageSegment(SleepStageType.LIGHT, 32),
                    SleepStageSegment(SleepStageType.DEEP, 54),
                    SleepStageSegment(SleepStageType.LIGHT, 48),
                    SleepStageSegment(SleepStageType.REM, 36),
                    SleepStageSegment(SleepStageType.AWAKE, 6),
                    SleepStageSegment(SleepStageType.LIGHT, 55),
                    SleepStageSegment(SleepStageType.DEEP, 44),
                    SleepStageSegment(SleepStageType.LIGHT, 46),
                    SleepStageSegment(SleepStageType.REM, 42),
                    SleepStageSegment(SleepStageType.AWAKE, 8),
                    SleepStageSegment(SleepStageType.LIGHT, 55),
                    SleepStageSegment(SleepStageType.REM, 36),
                    SleepStageSegment(SleepStageType.LIGHT, 20),
                    SleepStageSegment(SleepStageType.AWAKE, 5)
                )
            ),
            spo2Percent = 98.2,
            respiratoryRateBrpm = 14.4,
            vo2Max = 51.8,
            stressAverage = 29,
            stressHourly = listOf(
                TrendPoint("6a", 18.0),
                TrendPoint("8a", 46.0),
                TrendPoint("10a", 34.0),
                TrendPoint("12p", 41.0),
                TrendPoint("2p", 38.0),
                TrendPoint("4p", 27.0),
                TrendPoint("6p", 22.0),
                TrendPoint("8p", 16.0)
            ),
            weightKg = 74.2,
            bodyFatPercent = 16.4,
            hydrationLiters = 1.9,
            hydrationGoalLiters = 2.6,
            recentWorkouts = listOf(
                WorkoutSession(
                    id = "w1",
                    title = "Morning Tempo Run",
                    sportType = "Running",
                    startLabel = "Today • 7:30 AM",
                    durationMinutes = 38,
                    caloriesKcal = 412,
                    distanceKm = 6.4,
                    avgHeartRateBpm = 152,
                    trainingLoad = 78
                ),
                WorkoutSession(
                    id = "w2",
                    title = "Upper Body Strength",
                    sportType = "Strength",
                    startLabel = "Yesterday • 6:15 PM",
                    durationMinutes = 45,
                    caloriesKcal = 286,
                    distanceKm = null,
                    avgHeartRateBpm = 118,
                    trainingLoad = 52
                ),
                WorkoutSession(
                    id = "w3",
                    title = "Zone 2 Gravel Ride",
                    sportType = "Cycling",
                    startLabel = "2 days ago • 8:00 AM",
                    durationMinutes = 74,
                    caloriesKcal = 640,
                    distanceKm = 28.5,
                    avgHeartRateBpm = 139,
                    trainingLoad = 96
                )
            ),
            weeklySteps = listOf(
                TrendPoint("Mon", 7820.0),
                TrendPoint("Tue", 10420.0),
                TrendPoint("Wed", 9150.0),
                TrendPoint("Thu", 6890.0),
                TrendPoint("Fri", 11240.0),
                TrendPoint("Sat", 12680.0),
                TrendPoint("Sun", (8940 + stepBump).toDouble())
            ),
            weeklyCardioLoad = listOf(
                TrendPoint("Mon", 62.0),
                TrendPoint("Tue", 94.0),
                TrendPoint("Wed", 78.0),
                TrendPoint("Thu", 45.0),
                TrendPoint("Fri", 108.0),
                TrendPoint("Sat", 122.0),
                TrendPoint("Sun", 133.0)
            )
        )
    }
}
