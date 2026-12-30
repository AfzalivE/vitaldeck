package com.vitaldeck.app

import com.vitaldeck.app.data.SampleHealthDataProvider
import com.vitaldeck.app.domain.HealthInsightsEngine
import com.vitaldeck.app.domain.model.SleepSummary
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HealthInsightsEngineTest {

    @Test
    fun demoSnapshotProducesBalancedToPrimeReadiness() {
        val snapshot = SampleHealthDataProvider.createDemoSnapshot()
        val insights = HealthInsightsEngine.compute(snapshot)

        assertTrue(insights.readinessScore in 65..100, "Expected readiness >= 65, got ${insights.readinessScore}")
        assertTrue(insights.sleepScore in 75..100, "Expected sleepScore >= 75, got ${insights.sleepScore}")
        assertTrue(insights.bodyBatteryCurrent in 5..insights.bodyBatteryPeak)
        assertTrue(insights.cardioLoadTargetMax > insights.cardioLoadTargetMin)
        assertTrue(insights.stepsRingProgress > 0.8f)
    }

    @Test
    fun poorSleepAndLowHrvLowerReadinessScore() {
        val base = SampleHealthDataProvider.createDemoSnapshot()
        val fatigued = base.copy(
            hrvMs = 34.0,
            hrvBaselineMs = 64.0,
            restingHeartRateBpm = 72,
            stressAverage = 78,
            sleepSummary = SleepSummary(
                totalMinutes = 240,
                deepMinutes = 25,
                remMinutes = 30,
                lightMinutes = 185,
                awakeMinutes = 40,
                bedtimeLabel = "2:00 AM",
                wakeLabel = "6:40 AM",
                efficiencyPercent = 72,
                stages = emptyList()
            )
        )

        val baseInsights = HealthInsightsEngine.compute(base)
        val fatiguedInsights = HealthInsightsEngine.compute(fatigued)

        assertTrue(
            fatiguedInsights.readinessScore < baseInsights.readinessScore - 25,
            "Expected significantly lower readiness when fatigued: ${fatiguedInsights.readinessScore} vs ${baseInsights.readinessScore}"
        )
        assertTrue(fatiguedInsights.sleepScore < 60)
    }

    @Test
    fun zeroSleepReturnsZeroSleepScore() {
        val snapshot = SampleHealthDataProvider.createDemoSnapshot().copy(
            sleepSummary = SleepSummary(0, 0, 0, 0, 0, "--", "--", 0, emptyList())
        )
        assertEquals(0, HealthInsightsEngine.computeSleepScore(snapshot))
    }
}
