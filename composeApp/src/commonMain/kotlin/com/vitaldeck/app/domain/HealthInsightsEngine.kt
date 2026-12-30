package com.vitaldeck.app.domain

import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.DerivedInsights
import com.vitaldeck.app.domain.model.hasAnyTelemetry
import kotlin.math.roundToInt

/**
 * Pure Kotlin Multiplatform scoring engine that synthesizes Garmin-style Readiness & Body Battery,
 * Apple Health ring progress, and Google Health Cardio Load targets from raw telemetry.
 */
object HealthInsightsEngine {

    fun compute(snapshot: DailyHealthSnapshot): DerivedInsights {
        if (!snapshot.hasAnyTelemetry()) {
            return DerivedInsights(
                readinessScore = 0,
                readinessLabel = "No Data",
                readinessSummary = "Connect ${snapshot.sourcePlatform.displayName} or sync your wearable to compute readiness.",
                bodyBatteryCurrent = 0,
                bodyBatteryPeak = 0,
                bodyBatteryDrain = 0,
                sleepScore = 0,
                cardioLoadToday = 0,
                cardioLoadTargetMin = 0,
                cardioLoadTargetMax = 0,
                cardioLoadStatus = "No Data",
                moveRingProgress = 0f,
                exerciseRingProgress = 0f,
                stepsRingProgress = 0f
            )
        }

        val sleepScore = computeSleepScore(snapshot)
        val readinessScore = computeReadinessScore(snapshot, sleepScore)
        val readinessLabel = when {
            readinessScore >= 82 -> "Prime"
            readinessScore >= 65 -> "Balanced"
            readinessScore >= 45 -> "Moderate"
            else -> "Recover"
        }
        val readinessSummary = when {
            readinessScore >= 82 -> "HRV is above baseline and sleep quality supports high-intensity training."
            readinessScore >= 65 -> "Recovery markers are steady. Great day for aerobic or threshold work."
            readinessScore >= 45 -> "Moderate recovery. Keep intensity controlled and prioritize hydration."
            else -> "Elevated strain or short sleep detected. Focus on restorative movement."
        }

        val bodyBatteryPeak = (55 + (sleepScore * 0.43)).roundToInt().coerceIn(35, 100)
        val activityDrain = ((snapshot.activeCaloriesKcal / 38.0) + (snapshot.stressAverage * 0.32)).roundToInt()
        val bodyBatteryCurrent = (bodyBatteryPeak - activityDrain).coerceIn(5, bodyBatteryPeak)
        val bodyBatteryDrain = (bodyBatteryPeak - bodyBatteryCurrent).coerceAtLeast(0)

        val workoutLoad = snapshot.recentWorkouts.firstOrNull()?.trainingLoad ?: 0
        val cardioLoadToday = (workoutLoad + (snapshot.activeMinutes * 1.15).roundToInt())
            .coerceIn(0, 260)
        val weeklyAvgLoad = if (snapshot.weeklyCardioLoad.isNotEmpty()) {
            snapshot.weeklyCardioLoad.map { it.value }.average().roundToInt()
        } else {
            75
        }
        val targetMin = (weeklyAvgLoad * 0.85).roundToInt().coerceAtLeast(35)
        val targetMax = (weeklyAvgLoad * 1.25).roundToInt().coerceAtLeast(targetMin + 25)
        val cardioLoadStatus = when {
            cardioLoadToday < targetMin -> "Under Target"
            cardioLoadToday <= targetMax -> "In Target Zone"
            else -> "Overreaching"
        }

        val moveProgress = safeRatio(snapshot.activeCaloriesKcal, snapshot.activeCaloriesGoal)
        val exerciseProgress = safeRatio(snapshot.activeMinutes, snapshot.activeMinutesGoal)
        val stepsProgress = safeRatio(snapshot.steps, snapshot.stepGoal)

        return DerivedInsights(
            readinessScore = readinessScore,
            readinessLabel = readinessLabel,
            readinessSummary = readinessSummary,
            bodyBatteryCurrent = bodyBatteryCurrent,
            bodyBatteryPeak = bodyBatteryPeak,
            bodyBatteryDrain = bodyBatteryDrain,
            sleepScore = sleepScore,
            cardioLoadToday = cardioLoadToday,
            cardioLoadTargetMin = targetMin,
            cardioLoadTargetMax = targetMax,
            cardioLoadStatus = cardioLoadStatus,
            moveRingProgress = moveProgress,
            exerciseRingProgress = exerciseProgress,
            stepsRingProgress = stepsProgress
        )
    }

    fun computeSleepScore(snapshot: DailyHealthSnapshot): Int {
        val sleep = snapshot.sleepSummary
        if (sleep.totalMinutes <= 0) return 0

        // Duration component (45 pts): optimal around 7.5h-8.5h (450-510 min)
        val durationRatio = (sleep.totalMinutes / 480.0).coerceIn(0.0, 1.1)
        val durationPts = (durationRatio.coerceAtMost(1.0) * 45.0)

        // Architecture component (30 pts): Deep + REM ideally >= 40% of total sleep
        val restorativeRatio = (sleep.deepMinutes + sleep.remMinutes).toDouble() / sleep.totalMinutes.toDouble()
        val architecturePts = ((restorativeRatio / 0.42).coerceIn(0.0, 1.0) * 30.0)

        // Efficiency component (25 pts)
        val efficiencyPts = ((sleep.efficiencyPercent / 95.0).coerceIn(0.0, 1.0) * 25.0)

        return (durationPts + architecturePts + efficiencyPts).roundToInt().coerceIn(0, 100)
    }

    private fun computeReadinessScore(snapshot: DailyHealthSnapshot, sleepScore: Int): Int {
        // HRV vs personal baseline (35% weight)
        val hrvRatio = if (snapshot.hrvBaselineMs > 0) {
            snapshot.hrvMs / snapshot.hrvBaselineMs
        } else {
            1.0
        }
        val hrvScore = (50.0 + (hrvRatio - 0.8) * 125.0).coerceIn(20.0, 100.0)

        // Resting HR (20% weight): lower resting HR generally indicates stronger recovery
        val rhrScore = (100.0 - ((snapshot.restingHeartRateBpm - 48).coerceAtLeast(0) * 1.6))
            .coerceIn(25.0, 100.0)

        // Low stress bonus (15% weight)
        val stressScore = (100.0 - snapshot.stressAverage).coerceIn(10.0, 100.0)

        // Weighted blend: Sleep 30%, HRV 35%, RHR 20%, Stress 15%
        val combined = sleepScore * 0.30 + hrvScore * 0.35 + rhrScore * 0.20 + stressScore * 0.15
        return combined.roundToInt().coerceIn(1, 100)
    }

    private fun safeRatio(actual: Int, goal: Int): Float {
        if (goal <= 0) return 0f
        return (actual.toFloat() / goal.toFloat()).coerceIn(0f, 1.5f)
    }
}
