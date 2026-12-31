package com.vitaldeck.app

import com.vitaldeck.app.data.MetricHistoryHelper
import com.vitaldeck.app.data.SampleHealthDataProvider
import com.vitaldeck.app.domain.HealthInsightsEngine
import com.vitaldeck.app.domain.HealthPatternAnalyzer
import com.vitaldeck.app.domain.model.AiCoachMemory
import com.vitaldeck.app.domain.model.HealthPlatform
import com.vitaldeck.app.domain.model.HistoryEntry
import com.vitaldeck.app.domain.model.HistoryRange
import com.vitaldeck.app.domain.model.TrendPoint
import com.vitaldeck.app.domain.model.WidgetType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HealthPatternAnalyzerTest {

    @Test
    fun detectsHiddenAutonomicStrainDespiteAdequateSleepDuration() {
        val base = SampleHealthDataProvider.createDemoSnapshot(HealthPlatform.ANDROID_HEALTH_CONNECT)
        val strained = base.copy(
            sleepSummary = base.sleepSummary.copy(totalMinutes = 460, deepMinutes = 110, remMinutes = 60),
            hrvMs = 46.0,
            hrvBaselineMs = 64.0
        )
        val insights = HealthInsightsEngine.compute(strained)
        val report = HealthPatternAnalyzer.analyze(strained, insights, AiCoachMemory())

        assertTrue(report.signals.any { it.id == "sig_autonomic_decoupling" })
        assertTrue(report.signals.any { it.id == "sig_rem_truncation" })
        assertTrue(report.promptContextDigest.contains("Hidden Autonomic Strain"))
    }

    @Test
    fun detectsAcuteWorkloadSurgeFromAcwrAndEveningStressSpillover() {
        val base = SampleHealthDataProvider.createDemoSnapshot(HealthPlatform.ANDROID_HEALTH_CONNECT)
        val overloaded = base.copy(
            weeklyCardioLoad = listOf(
                TrendPoint("Thu", 40.0),
                TrendPoint("Fri", 45.0),
                TrendPoint("Sat", 42.0),
                TrendPoint("Sun", 50.0),
                TrendPoint("Mon", 130.0),
                TrendPoint("Tue", 145.0),
                TrendPoint("Wed", 150.0)
            ),
            stressHourly = listOf(
                TrendPoint("9a", 24.0),
                TrendPoint("12p", 26.0),
                TrendPoint("3p", 28.0),
                TrendPoint("6p", 48.0),
                TrendPoint("9p", 56.0)
            )
        )
        val insights = HealthInsightsEngine.compute(overloaded)
        val report = HealthPatternAnalyzer.analyze(overloaded, insights, AiCoachMemory())

        assertTrue((report.acwr ?: 0.0) >= 1.3)
        assertTrue(report.signals.any { it.id == "sig_acwr_spike" })
        assertTrue(report.signals.any { it.id == "sig_evening_spillover" })
    }

    @Test
    fun extractsActionableFeedbackAdjustmentsFromUserChat() {
        val soreness = HealthPatternAnalyzer.extractAdjustmentNote("My legs feel really sore after yesterday's hills")
        assertNotNull(soreness)
        val timeLimit = HealthPatternAnalyzer.extractAdjustmentNote("I only have 30 minutes to train today")
        assertNotNull(timeLimit)
        val casualQuestion = HealthPatternAnalyzer.extractAdjustmentNote("What is HRV?")
        assertNull(casualQuestion)
    }

    @Test
    fun metricHistoryHelperUsesAuthoritativeDayTotalOverBucketSum() {
        val buckets = listOf(
            HistoryEntry("9a", "Dec 30 • 9a", 2122.0, "2,122", "", "Gadgetbridge"),
            HistoryEntry("12p", "Dec 30 • 12p", 6617.0, "6,617", "", "Gadgetbridge"),
            HistoryEntry("3p", "Dec 30 • 3p", 4982.0, "4,982", "", "Gadgetbridge")
        )
        // Suppose Health Connect's deduplicated whole-day aggregate is 13,520 (slightly different from naive bucket sum 13,721)
        val history = MetricHistoryHelper.build(
            metric = WidgetType.STEPS_CARD,
            range = HistoryRange.DAY,
            periodOffset = 0,
            periodTitle = "Dec 30, 2026",
            buckets = buckets,
            authoritativeTotal = 13520.0,
            authoritativeSources = "Gadgetbridge"
        )
        assertEquals("13,520", history.primarySummaryValue)
        assertEquals(13520.0, history.primaryNumericValue)
        assertEquals(listOf("Gadgetbridge"), history.sourceApps)
    }

    @Test
    fun generatesDaySoFarIntradayAnalysisAndChatCheckIn() {
        val snap = SampleHealthDataProvider.createDemoSnapshot(HealthPlatform.ANDROID_HEALTH_CONNECT)
        val insights = HealthInsightsEngine.compute(snap)
        val report = HealthPatternAnalyzer.analyze(snap, insights, AiCoachMemory())

        assertTrue(report.currentTimeLabel.isNotBlank())
        assertTrue(report.daySoFarStatus.isNotBlank())
        assertTrue(report.daySoFarStepPaceLabel.isNotBlank())
        assertTrue(report.promptContextDigest.contains("Intraday Check-In So Far"))

        val brief = HealthPatternAnalyzer.buildFallbackBrief(snap, insights, report, AiCoachMemory(), "Gemini Nano 4 Fast")
        assertTrue(brief.daySoFarInsight.isNotBlank())

        val chatReply = HealthPatternAnalyzer.buildFallbackChatReply(
            userMessage = "How is my day going so far?",
            snapshot = snap,
            insights = insights,
            report = report,
            memory = AiCoachMemory()
        )
        assertTrue(chatReply.contains("Check-in at"))
    }

    @Test
    fun splitsDigestibleTakeawaysCleanlyWithoutBreakingDecimals() {
        val piped = "Train: 35m Zone 2 before 4 PM | Guardrail: Cap HR <138 bpm (ACWR 1.3x) | Adapted: Sore legs"
        val parsedPiped = com.vitaldeck.app.ui.components.FormatUtils.splitDigestibleTakeaways(piped, maxItems = 3)
        assertEquals(3, parsedPiped.size)
        assertEquals("Train", parsedPiped[0].tag)
        assertTrue(parsedPiped[1].body.contains("1.3x"))

        val prose = "HRV rose +12.1% above baseline. Keep effort inside Zone 2 today."
        val parsedProse = com.vitaldeck.app.ui.components.FormatUtils.splitDigestibleTakeaways(prose, maxItems = 3)
        assertEquals(2, parsedProse.size)
        assertTrue(parsedProse[0].body.contains("+12.1%"))
    }

    @Test
    fun archiveQueryEngineServesMultiYearRangesAndComputesLongTermBaselines() {
        val buckets = linkedMapOf<String, com.vitaldeck.app.domain.model.ArchivedDayMetrics>()
        val today = kotlinx.datetime.LocalDate(2026, 12, 31)
        // Populate 90 days of realistic 2026 telemetry + 2024 historical year
        for (i in 0 until 90) {
            val d = kotlinx.datetime.LocalDate.fromEpochDays(today.toEpochDays() - i)
            val isRecent30 = i < 30
            val isRecent7 = i < 7
            buckets[d.toString()] = com.vitaldeck.app.domain.model.ArchivedDayMetrics(
                dateIso = d.toString(),
                steps = if (isRecent7) 14000L else 8000L,
                activeCaloriesKcal = 520.0,
                hrAvgBpm = 68.0,
                hrMinBpm = 48,
                hrMaxBpm = 142,
                restingHrBpm = 52,
                hrvAvgMs = if (isRecent30) 76.0 else 58.0, // +15%+ 30d vs 90d improvement
                hrvSamples = 4,
                sleepAsleepMinutes = 450,
                sleepDeepMinutes = 95,
                sleepRemMinutes = 100,
                sleepEfficiencyPct = 92,
                sleepBedtime = "11:00 PM",
                sleepWake = "6:45 AM",
                workoutMinutes = if (isRecent7) 65 else 25,
                workoutCount = 1,
                workoutTitles = "Run",
                sourceApps = mapOf("steps" to "Gadgetbridge", "sleep" to "Gadgetbridge")
            )
        }
        buckets["2024-06-15"] = com.vitaldeck.app.domain.model.ArchivedDayMetrics(
            dateIso = "2024-06-15",
            steps = 9500L,
            sleepAsleepMinutes = 420,
            sourceApps = mapOf("steps" to "Google Fit")
        )

        val archive = com.vitaldeck.app.domain.model.HealthHistoryArchive(
            lastFullImportEpochMillis = 1700000000000L,
            earliestDateIso = "2024-06-15",
            latestDateIso = "2026-12-31",
            dailyBuckets = buckets
        )

        val week = com.vitaldeck.app.domain.HistoryArchiveQueryEngine.queryHistory(
            archive = archive,
            metric = WidgetType.STEPS_CARD,
            range = HistoryRange.WEEK,
            periodOffset = 0,
            todayIso = "2026-12-31"
        )
        assertNotNull(week)
        assertEquals(7, week.entries.size)
        assertEquals(98000.0, week.primaryNumericValue)

        val allTime = com.vitaldeck.app.domain.HistoryArchiveQueryEngine.queryHistory(
            archive = archive,
            metric = WidgetType.STEPS_CARD,
            range = HistoryRange.ALL,
            periodOffset = 0,
            todayIso = "2026-12-31"
        )
        assertNotNull(allTime)
        assertTrue(allTime.periodTitle.contains("2024"))
        assertTrue(allTime.periodTitle.contains("2026"))

        val summary = com.vitaldeck.app.domain.HistoryArchiveQueryEngine.computeLongTermSummary(
            archive = archive,
            todayIso = "2026-12-31"
        )
        assertNotNull(summary)
        assertEquals(91, summary.totalDaysTracked)
        assertNotNull(summary.trueAcwr)
        assertTrue((summary.trueAcwr ?: 0.0) > 1.2)

        // Verify HealthPatternAnalyzer picks up true 28d ACWR + Signal G (30d vs 90d HRV expansion)
        val snap = SampleHealthDataProvider.createDemoSnapshot(HealthPlatform.ANDROID_HEALTH_CONNECT)
        val insights = HealthInsightsEngine.compute(snap)
        val report = HealthPatternAnalyzer.analyze(snap, insights, AiCoachMemory(), longTermSummary = summary)
        assertTrue(report.signals.any { it.id == "sig_long_term_hrv_trend" })
        assertTrue(report.promptContextDigest.contains("Long-Term Archive"))
    }
}
