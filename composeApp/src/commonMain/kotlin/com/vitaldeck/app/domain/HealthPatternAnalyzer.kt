package com.vitaldeck.app.domain

import com.vitaldeck.app.domain.model.AiCoachBrief
import com.vitaldeck.app.domain.model.AiCoachMemory
import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.DerivedInsights
import com.vitaldeck.app.domain.model.HealthPatternReport
import com.vitaldeck.app.domain.model.LongTermTrendSummary
import com.vitaldeck.app.domain.model.PatternCategory
import com.vitaldeck.app.domain.model.PatternSignal
import com.vitaldeck.app.domain.model.SignalSeverity
import com.vitaldeck.app.domain.model.hasAnyTelemetry
import com.vitaldeck.app.ui.components.FormatUtils
import kotlinx.datetime.Clock
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure KMP cross-metric physiological pattern engine.
 * Extracts non-obvious correlations (autonomic decoupling, REM/Deep skew, ACWR spikes,
 * evening sympathetic spillover, cardio-respiratory drift, and 30d vs 90d HRV trajectory)
 * both to surface structured signal cards AND to ground Gemini Nano 4 Fast in compact high-signal evidence.
 */
object HealthPatternAnalyzer {

    private const val TARGET_SLEEP_MINUTES = 465 // 7h 45m baseline target

    fun analyze(
        snapshot: DailyHealthSnapshot,
        insights: DerivedInsights,
        memory: AiCoachMemory,
        longTermSummary: LongTermTrendSummary? = null
    ): HealthPatternReport {
        val now = Clock.System.now().toEpochMilliseconds()

        if (!snapshot.hasAnyTelemetry()) {
            return HealthPatternReport(
                generatedAtMillis = now,
                dayArchetype = "Awaiting Telemetry",
                acwr = null,
                sleepDebtMinutes = 0,
                deepPercent = 0,
                remPercent = 0,
                hrvDeltaPercent = 0.0,
                signals = emptyList(),
                promptContextDigest = "No live telemetry synced yet. Ask the user to connect Health Connect / HealthKit or enable Demo Mode."
            )
        }

        val signals = mutableListOf<PatternSignal>()

        // 1. Sleep architecture ratios & debt
        val sleep = snapshot.sleepSummary
        val asleepMin = sleep.totalMinutes
        val deepPct = if (asleepMin > 0) ((sleep.deepMinutes * 100.0) / asleepMin).roundToInt() else 0
        val remPct = if (asleepMin > 0) ((sleep.remMinutes * 100.0) / asleepMin).roundToInt() else 0
        val sleepDebt = (TARGET_SLEEP_MINUTES - asleepMin).coerceAtLeast(0)

        // 2. HRV vs personal baseline (prefer 30-day archive baseline if snapshot baseline missing)
        val effectiveHrvBaseline = snapshot.hrvBaselineMs.takeIf { it > 0.0 }
            ?: longTermSummary?.hrv30dAvgMs
            ?: 0.0
        val hrvDeltaPct = if (snapshot.hrvMs > 0.0 && effectiveHrvBaseline > 0.0) {
            ((snapshot.hrvMs - effectiveHrvBaseline) / effectiveHrvBaseline) * 100.0
        } else {
            0.0
        }

        // 3. Acute-to-Chronic Workload Ratio (prefer true 7d/28d archive ACWR, fallback to 3d/7d rolling)
        val loads = snapshot.weeklyCardioLoad.map { it.value }.filter { it > 0.0 }
        val weeklyAcwr = if (loads.size >= 4) {
            val acute = loads.takeLast(3).average()
            val chronic = loads.average().coerceAtLeast(1.0)
            acute / chronic
        } else {
            null
        }
        val acwr = longTermSummary?.trueAcwr ?: weeklyAcwr

        // --- Non-obvious Signal A: Autonomic Decoupling (Sleep duration vs HRV/RHR) ---
        if (asleepMin >= 420 && hrvDeltaPct <= -10.0) {
            signals.add(
                PatternSignal(
                    id = "sig_autonomic_decoupling",
                    category = PatternCategory.RECOVERY,
                    title = "Hidden Autonomic Strain",
                    metricEvidence = "Sleep ${FormatUtils.formatDurationMinutes(asleepMin)} • HRV ${FormatUtils.formatOneDecimal(hrvDeltaPct)}% vs baseline",
                    insight = "Sleep duration looked sufficient, yet HRV dropped sharply below baseline — a classic sign of delayed sympathetic load from late meals, alcohol, elevated evening cortisol, or unfinished repair from training 24–48h ago.",
                    severity = SignalSeverity.CAUTION
                )
            )
        } else if (asleepMin in 1..389 && hrvDeltaPct >= 5.0) {
            signals.add(
                PatternSignal(
                    id = "sig_resilient_short_sleep",
                    category = PatternCategory.RECOVERY,
                    title = "High Autonomic Resilience Despite Short Sleep",
                    metricEvidence = "Sleep ${FormatUtils.formatDurationMinutes(asleepMin)} • HRV +${FormatUtils.formatOneDecimal(hrvDeltaPct)}%",
                    insight = "Even with truncated sleep duration, parasympathetic tone stayed elevated. Short-term neuromuscular capacity is intact, but cognitive sharpness will dip mid-afternoon unless buffered with a 20m NSDR or early cutoff tonight.",
                    severity = SignalSeverity.NEUTRAL
                )
            )
        } else if (hrvDeltaPct >= 8.0 && snapshot.restingHeartRateBpm in 35..58) {
            signals.add(
                PatternSignal(
                    id = "sig_parasympathetic_surge",
                    category = PatternCategory.RECOVERY,
                    title = "Parasympathetic Supercompensation",
                    metricEvidence = "HRV ${FormatUtils.formatOneDecimal(snapshot.hrvMs)} ms (+${FormatUtils.formatOneDecimal(hrvDeltaPct)}%) • RHR ${snapshot.restingHeartRateBpm} bpm",
                    insight = "Elevated HRV paired with a low resting heart rate signals completed adaptation from prior sessions. Your autonomic nervous system is primed to absorb high-intensity or skill-dense work today.",
                    severity = SignalSeverity.POSITIVE
                )
            )
        }

        // --- Non-obvious Signal B: Sleep Architecture Skew (Deep vs REM) ---
        if (asleepMin > 0 && (sleep.deepMinutes > 0 || sleep.remMinutes > 0)) {
            when {
                deepPct >= 20 && remPct < 17 -> signals.add(
                    PatternSignal(
                        id = "sig_rem_truncation",
                        category = PatternCategory.SLEEP,
                        title = "REM Cycle Truncation",
                        metricEvidence = "Deep $deepPct% • REM $remPct% • Wake ${sleep.wakeLabel}",
                        insight = "Physical deep-sleep repair was strong early in the night, but REM is compressed — usually caused by an alarm cutting off the final 90-minute cycle. Expect strong physical output yet slightly higher perceived effort on complex decisions.",
                        severity = SignalSeverity.CAUTION
                    )
                )
                deepPct < 14 && remPct >= 20 -> signals.add(
                    PatternSignal(
                        id = "sig_sws_deficit",
                        category = PatternCategory.SLEEP,
                        title = "Slow-Wave (Deep) Deficit",
                        metricEvidence = "Deep $deepPct% (${FormatUtils.formatDurationMinutes(sleep.deepMinutes)}) • Eff. ${sleep.efficiencyPercent}%",
                        insight = "REM recovered well, but deep slow-wave sleep fell below the 15% somatic repair threshold. Favor technique, aerobic base, or mobility over eccentric/heavy-impact loading so tissue repair can catch up tonight.",
                        severity = SignalSeverity.CAUTION
                    )
                )
                deepPct >= 18 && remPct >= 20 && sleep.efficiencyPercent >= 90 -> signals.add(
                    PatternSignal(
                        id = "sig_balanced_architecture",
                        category = PatternCategory.SLEEP,
                        title = "Balanced Restorative Architecture",
                        metricEvidence = "Deep $deepPct% • REM $remPct% • Eff. ${sleep.efficiencyPercent}%",
                        insight = "Both physical (SWS) and cognitive/motor (REM) sleep stages cleared optimal thresholds with minimal fragmentation, maximizing motor learning and glycogen replenishment.",
                        severity = SignalSeverity.POSITIVE
                    )
                )
            }
        }

        // --- Non-obvious Signal C: Acute-to-Chronic Workload Ratio (ACWR) ---
        if (acwr != null) {
            val acwrFmt = FormatUtils.formatOneDecimal(acwr)
            when {
                acwr >= 1.32 -> signals.add(
                    PatternSignal(
                        id = "sig_acwr_spike",
                        category = PatternCategory.WORKOUT,
                        title = "Acute Load Surge (ACWR $acwrFmt)",
                        metricEvidence = "Cardio load ${insights.cardioLoadToday} vs target ${insights.cardioLoadTargetMin}–${insights.cardioLoadTargetMax}",
                        insight = "Your 3-day acute workload jumped well above your 7-day rolling baseline. Even if you feel motivated today, stacking another high-strain session elevates soft-tissue and immune fatigue risk 48h out.",
                        severity = SignalSeverity.ALERT
                    )
                )
                acwr in 0.90..1.25 -> signals.add(
                    PatternSignal(
                        id = "sig_acwr_sweet_spot",
                        category = PatternCategory.WORKOUT,
                        title = "Productive Load Progression (ACWR $acwrFmt)",
                        metricEvidence = "Cardio load ${insights.cardioLoadToday} • ${snapshot.recentWorkouts.size} recent sessions",
                        insight = "Recent workload sits cleanly inside the progressive adaptation corridor (0.9–1.25). You can hold structured intensity while keeping easy days genuinely conversational.",
                        severity = SignalSeverity.POSITIVE
                    )
                )
                acwr < 0.78 -> signals.add(
                    PatternSignal(
                        id = "sig_taper_freshness",
                        category = PatternCategory.WORKOUT,
                        title = "Fresh Taper Window (ACWR $acwrFmt)",
                        metricEvidence = "3-day load dipping below 7-day baseline",
                        insight = "Acute strain has receded relative to baseline, shedding accumulated fatigue. If readiness is above 70, today is an ideal window for a benchmark session or progressive overload.",
                        severity = SignalSeverity.NEUTRAL
                    )
                )
            }
        }

        // --- Non-obvious Signal D: Evening Sympathetic Spillover ---
        val eveningHours = setOf("6p", "7p", "8p", "9p", "10p", "11p")
        val eveningStress = snapshot.stressHourly
            .filter { it.label.lowercase() in eveningHours }
            .map { it.value }
        val daytimeStress = snapshot.stressHourly
            .filter { it.label.startsWith("10a") || it.label.startsWith("12p") || it.label.startsWith("2p") }
            .map { it.value }
        if (eveningStress.isNotEmpty() && eveningStress.average() >= 38.0) {
            signals.add(
                PatternSignal(
                    id = "sig_evening_spillover",
                    category = PatternCategory.SLEEP,
                    title = "Evening Sympathetic Spillover",
                    metricEvidence = "Evening stress avg ${eveningStress.average().roundToInt()} vs daytime ${daytimeStress.takeIf { it.isNotEmpty() }?.average()?.roundToInt() ?: snapshot.stressAverage}",
                    insight = "Physiological stress stays elevated past 6 PM. High evening sympathetic tone directly suppresses first-cycle Deep sleep; shifting intense workouts or heavy meals 3h before bed will yield disproportionate recovery gains.",
                    severity = SignalSeverity.CAUTION
                )
            )
        }

        // --- Non-obvious Signal E: Cardio-Respiratory Drift (Early Illness / Overreaching) ---
        if ((snapshot.respiratoryRateBrpm >= 16.5 && hrvDeltaPct <= -8.0) ||
            (snapshot.spo2Percent in 1.0..94.8)
        ) {
            signals.add(
                PatternSignal(
                    id = "sig_cardio_resp_drift",
                    category = PatternCategory.RECOVERY,
                    title = "Cardio-Respiratory Drift Alert",
                    metricEvidence = "Resp ${FormatUtils.formatOneDecimal(snapshot.respiratoryRateBrpm)}/m • SpO2 ${FormatUtils.formatOneDecimal(snapshot.spo2Percent)}%",
                    insight = "Simultaneous respiratory elevation or SpO2 dip alongside depressed HRV often precedes symptomatic fatigue by 24–48 hours. Swap anaerobic intervals for hydration, light walking, and an early wind-down.",
                    severity = SignalSeverity.ALERT
                )
            )
        }

        // --- Non-obvious Signal F: Workout Polarity / Zone Distribution ---
        val lastWorkout = snapshot.recentWorkouts.firstOrNull()
        if (lastWorkout != null && (lastWorkout.avgHeartRateBpm ?: 0) >= 148 && insights.readinessScore < 68) {
            signals.add(
                PatternSignal(
                    id = "sig_unbuffered_intensity",
                    category = PatternCategory.WORKOUT,
                    title = "Unbuffered High-Intensity Carryover",
                    metricEvidence = "${lastWorkout.title} (${lastWorkout.avgHeartRateBpm} bpm avg) → Readiness ${insights.readinessScore}",
                    insight = "Your last hard effort hasn't fully cleared autonomically yet. Inserting a low-HR aerobic flush (<135 bpm) today accelerates lactate/parasympathetic clearance better than complete sedentariness.",
                    severity = SignalSeverity.CAUTION
                )
            )
        }

        // --- Non-obvious Signal G: Multi-Month Autonomic Trajectory (30d vs 90d Archive HRV) ---
        if (longTermSummary != null) {
            val hrv30 = longTermSummary.hrv30dAvgMs
            val hrv90 = longTermSummary.hrv90dAvgMs
            if (hrv30 != null && hrv90 != null && hrv90 > 0.0) {
                val driftPct = ((hrv30 - hrv90) / hrv90) * 100.0
                if (abs(driftPct) >= 8.0) {
                    val positive = driftPct > 0.0
                    signals.add(
                        PatternSignal(
                            id = "sig_long_term_hrv_trend",
                            category = PatternCategory.RECOVERY,
                            title = if (positive) "Multi-Month Autonomic Expansion" else "Multi-Month Autonomic Drift",
                            metricEvidence = "30d HRV ${FormatUtils.formatOneDecimal(hrv30)} ms vs 90d ${FormatUtils.formatOneDecimal(hrv90)} ms (${if (positive) "+" else ""}${FormatUtils.formatOneDecimal(driftPct)}%)",
                            insight = if (positive) {
                                "Your 30-day HRV baseline has climbed meaningfully above your 90-day norm across ${longTermSummary.totalDaysTracked} archived days — clear aerobic & recovery adaptation."
                            } else {
                                "Your 30-day HRV trend sits noticeably below your 90-day baseline across ${longTermSummary.totalDaysTracked} archived days, suggesting cumulative life or training load that warrants a lighter recovery week."
                            },
                            severity = if (positive) SignalSeverity.POSITIVE else SignalSeverity.CAUTION
                        )
                    )
                }
            }
        }

        val nowInstant = Clock.System.now()
        val localNow = nowInstant.toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
        val currentHour = localNow.hour
        val currentMin = localNow.minute
        val hour12 = when {
            currentHour == 0 -> 12
            currentHour > 12 -> currentHour - 12
            else -> currentHour
        }
        val amPm = if (currentHour < 12) "AM" else "PM"
        val currentTimeLabel = "$hour12:${currentMin.toString().padStart(2, '0')} $amPm"

        // Waking day progress from 6:00 AM (0%) to 10:00 PM (100%)
        val hoursSinceSix = ((currentHour - 6) + (currentMin / 60.0)).coerceIn(0.5, 16.0)
        val dayProgressFrac = (hoursSinceSix / 16.0).coerceIn(0.05, 1.0)
        val dayProgressPct = (dayProgressFrac * 100.0).roundToInt().coerceIn(5, 100)

        val expectedStepsByNow = (snapshot.stepGoal * dayProgressFrac).roundToInt().coerceAtLeast(300)
        val stepPaceDelta = snapshot.steps - expectedStepsByNow
        val stepPaceLabel = when {
            stepPaceDelta >= 1200 -> "+${FormatUtils.formatIntWithCommas(stepPaceDelta)} ahead"
            stepPaceDelta <= -1200 -> "${FormatUtils.formatIntWithCommas(stepPaceDelta)} behind"
            else -> "On pace"
        }

        // Expected remaining Body Battery at this hour vs actual current reserve
        val expectedBatteryFloor = (92 - (dayProgressFrac * 58.0)).roundToInt().coerceIn(25, 88)
        val batteryMargin = insights.bodyBatteryCurrent - expectedBatteryFloor

        val daySoFarStatus = when {
            currentHour >= 20 -> "Evening Wind-Down"
            batteryMargin <= -15 || snapshot.stressAverage >= 55 -> "High Drain • Pace Yourself"
            stepPaceDelta >= 1200 && batteryMargin >= 0 -> "Ahead of Pace • Strong Reserves"
            currentHour >= 13 && snapshot.steps < (snapshot.stepGoal * 0.30) && insights.readinessScore >= 65 ->
                "Movement Window Open"
            insights.cardioLoadToday > insights.cardioLoadTargetMax -> "Load Cap Reached • Recover"
            else -> "Steady & On Track"
        }

        val dayArchetype = when {
            signals.any { it.id == "sig_cardio_resp_drift" } -> "Immune & Recovery Shield Day"
            signals.any { it.id == "sig_acwr_spike" } && insights.readinessScore < 72 -> "Deload & Aerobic Flush Day"
            insights.readinessScore >= 82 && (acwr == null || acwr <= 1.28) -> "Prime Performance Window"
            insights.readinessScore >= 65 -> "Controlled Threshold / Zone 2 Day"
            else -> "Parasympathetic Rebuild Day"
        }

        val digest = buildPromptContextDigest(
            snapshot = snapshot,
            insights = insights,
            memory = memory,
            longTermSummary = longTermSummary,
            dayArchetype = dayArchetype,
            currentTimeLabel = currentTimeLabel,
            dayProgressPct = dayProgressPct,
            expectedStepsByNow = expectedStepsByNow,
            stepPaceLabel = stepPaceLabel,
            daySoFarStatus = daySoFarStatus,
            acwr = acwr,
            deepPct = deepPct,
            remPct = remPct,
            hrvDeltaPct = hrvDeltaPct,
            sleepDebt = sleepDebt,
            signals = signals
        )

        return HealthPatternReport(
            generatedAtMillis = now,
            dayArchetype = dayArchetype,
            acwr = acwr,
            sleepDebtMinutes = sleepDebt,
            deepPercent = deepPct,
            remPercent = remPct,
            hrvDeltaPercent = hrvDeltaPct,
            signals = signals,
            promptContextDigest = digest,
            currentTimeLabel = currentTimeLabel,
            dayProgressPercent = dayProgressPct,
            daySoFarStatus = daySoFarStatus,
            daySoFarStepPaceLabel = stepPaceLabel
        )
    }

    private fun buildPromptContextDigest(
        snapshot: DailyHealthSnapshot,
        insights: DerivedInsights,
        memory: AiCoachMemory,
        longTermSummary: LongTermTrendSummary?,
        dayArchetype: String,
        currentTimeLabel: String,
        dayProgressPct: Int,
        expectedStepsByNow: Int,
        stepPaceLabel: String,
        daySoFarStatus: String,
        acwr: Double?,
        deepPct: Int,
        remPct: Int,
        hrvDeltaPct: Double,
        sleepDebt: Int,
        signals: List<PatternSignal>
    ): String = buildString {
        appendLine("USER TELEMETRY (${snapshot.dateLabel} at $currentTimeLabel, ${dayProgressPct}% through waking day, source: ${snapshot.sourcePlatform.displayName}):")
        appendLine("- Intraday Check-In So Far: $daySoFarStatus | Steps ${snapshot.steps} vs ~$expectedStepsByNow expected by $currentTimeLabel ($stepPaceLabel) | Battery ${insights.bodyBatteryCurrent}/100 (drain -${insights.bodyBatteryDrain}) | Stress ${snapshot.stressAverage}/100 | Current HR ${snapshot.currentHeartRateBpm} bpm vs RHR ${snapshot.restingHeartRateBpm} bpm")
        appendLine("- Readiness: ${insights.readinessScore}/100 (${insights.readinessLabel}) | Body Battery Peak: ${insights.bodyBatteryPeak}")
        appendLine("- Sleep: ${FormatUtils.formatDurationMinutes(snapshot.sleepSummary.totalMinutes)} (${snapshot.sleepSummary.bedtimeLabel} to ${snapshot.sleepSummary.wakeLabel}), Eff ${snapshot.sleepSummary.efficiencyPercent}%, Deep $deepPct%, REM $remPct%, Awake ${snapshot.sleepSummary.awakeMinutes}m, Sleep debt vs 7h45m: ${sleepDebt}m")
        appendLine("- Autonomics: HRV ${FormatUtils.formatOneDecimal(snapshot.hrvMs)}ms vs baseline ${FormatUtils.formatOneDecimal(snapshot.hrvBaselineMs)}ms (${if (hrvDeltaPct >= 0) "+" else ""}${FormatUtils.formatOneDecimal(hrvDeltaPct)}%), RHR ${snapshot.restingHeartRateBpm} bpm, HR range ${snapshot.minHeartRateBpm}-${snapshot.maxHeartRateBpm}")
        appendLine("- Vitals: SpO2 ${FormatUtils.formatOneDecimal(snapshot.spo2Percent)}%, Resp ${FormatUtils.formatOneDecimal(snapshot.respiratoryRateBrpm)}/min, VO2Max ${FormatUtils.formatOneDecimal(snapshot.vo2Max)}")
        appendLine("- Activity & Load: Steps ${snapshot.steps}/${snapshot.stepGoal} (${FormatUtils.formatOneDecimal(snapshot.distanceKm)}km), Active ${snapshot.activeCaloriesKcal} kcal / ${snapshot.activeMinutes}m, Cardio Load ${insights.cardioLoadToday} (target ${insights.cardioLoadTargetMin}-${insights.cardioLoadTargetMax}, ${insights.cardioLoadStatus}), ACWR=${acwr?.let { FormatUtils.formatOneDecimal(it) } ?: "n/a"}")
        if (longTermSummary != null) {
            val parts = buildList {
                longTermSummary.hrv30dAvgMs?.let { add("30d HRV ${FormatUtils.formatOneDecimal(it)}ms") }
                longTermSummary.hrv90dAvgMs?.let { add("90d HRV ${FormatUtils.formatOneDecimal(it)}ms") }
                longTermSummary.rhr30dAvgBpm?.let { add("30d RHR ${it.roundToInt()}bpm") }
                longTermSummary.sleep30dAvgMinutes?.let { add("30d Sleep ${FormatUtils.formatDurationMinutes(it)}") }
                longTermSummary.sleepAllTimeAvgMinutes?.let { add("All-Time Sleep ${FormatUtils.formatDurationMinutes(it)}") }
                longTermSummary.steps30dAvg?.let { add("30d Steps ${FormatUtils.formatIntWithCommas(it)}/d") }
                longTermSummary.trueAcwr?.let { add("True 7d/28d ACWR ${FormatUtils.formatOneDecimal(it)}") }
            }
            if (parts.isNotEmpty()) {
                appendLine("- Long-Term Archive (${longTermSummary.totalDaysTracked}d, ${longTermSummary.spanLabel}): ${parts.joinToString(" | ")}")
            }
        }
        if (snapshot.recentWorkouts.isNotEmpty()) {
            val workoutsText = snapshot.recentWorkouts.take(3).joinToString("; ") { w ->
                "${w.title} (${w.startLabel}, ${w.durationMinutes}m, ${w.caloriesKcal}kcal${w.avgHeartRateBpm?.let { ", avgHR $it" } ?: ""}, load ${w.trainingLoad})"
            }
            appendLine("- Recent Workouts: $workoutsText")
        }
        appendLine("- Synthesized Day Archetype: $dayArchetype")
        if (signals.isNotEmpty()) {
            appendLine("DETECTED NON-OBVIOUS PATTERNS:")
            signals.forEach { s ->
                appendLine("* [${s.category.label}] ${s.title}: ${s.metricEvidence} -> ${s.insight}")
            }
        }
        appendLine("COACHING STYLE: ${memory.coachingTone.displayName} — ${memory.coachingTone.directive}")
        if (memory.preferences.isNotEmpty()) {
            appendLine("USER PERSISTENT PREFERENCES & GOALS: ${memory.preferences.joinToString(" | ")}")
        }
        if (memory.todayFeedback.isNotEmpty()) {
            appendLine("USER TODAY FEEDBACK / CONSTRAINTS (MUST ADAPT PLAN TO THIS): ${memory.todayFeedback.joinToString(" | ")}")
        }
    }

    /**
     * Deterministic deep fallback brief used when AICore Gemini Nano 4 Fast is unavailable
     * (e.g. iOS, Desktop, or unsupported Android hardware). Still grounded in multi-metric signals.
     */
    fun buildFallbackBrief(
        snapshot: DailyHealthSnapshot,
        insights: DerivedInsights,
        report: HealthPatternReport,
        memory: AiCoachMemory,
        engineLabel: String
    ): AiCoachBrief {
        val now = Clock.System.now().toEpochMilliseconds()
        if (!snapshot.hasAnyTelemetry()) {
            return AiCoachBrief(
                headline = "Connect Health Data to Unlock Deep Pattern Analysis",
                todayStrategy = "Connect ${snapshot.sourcePlatform.displayName} or enable Demo Mode in Settings so the coach can correlate your sleep stages, HRV baseline, and workout load.",
                sleepInsight = "Waiting for overnight sleep sessions and stage ratios.",
                recoveryInsight = "Waiting for HRV and resting heart rate baseline readings.",
                workoutInsight = "Waiting for recent workout sessions and cardio load history.",
                daySoFarInsight = "Once today's metrics sync, I'll track your live energy burn rate, stress load, and movement pacing relative to the time of day.",
                engineUsed = engineLabel,
                generatedAtMillis = now
            )
        }

        val constraintBullet = memory.todayFeedback.lastOrNull()?.let {
            " | Adapted: Tailored for \"$it\""
        } ?: ""

        val sleepSig = report.signals.firstOrNull { it.category == PatternCategory.SLEEP }
        val recSig = report.signals.firstOrNull { it.category == PatternCategory.RECOVERY }
        val workSig = report.signals.firstOrNull { it.category == PatternCategory.WORKOUT }

        val hrElevation = (snapshot.currentHeartRateBpm - snapshot.restingHeartRateBpm).coerceAtLeast(0)
        val daySoFarText = when (report.daySoFarStatus) {
            "High Drain • Pace Yourself" ->
                "Pace: Drain (-${insights.bodyBatteryDrain} pts, Battery ${insights.bodyBatteryCurrent}) and stress (${snapshot.stressAverage}) are running steep by ${report.currentTimeLabel} | Next: Take a 10m slow-exhale + hydration reset before your next block"
            "Ahead of Pace • Strong Reserves" ->
                "Pace: ${FormatUtils.formatIntWithCommas(snapshot.steps)} steps (${report.daySoFarStepPaceLabel}) with ${insights.bodyBatteryCurrent}/100 Battery preserved | Next: Keep evening effort calm to lock in tonight's Deep sleep"
            "Movement Window Open" ->
                "Pace: Battery is well stocked (${insights.bodyBatteryCurrent}/100) with ${FormatUtils.formatIntWithCommas(snapshot.steps)} steps at ${report.currentTimeLabel} | Next: Fit in a 25m brisk walk or Zone 2 session before dinner"
            "Load Cap Reached • Recover" ->
                "Status: Cardio load (${insights.cardioLoadToday}) already cleared your ${insights.cardioLoadTargetMax} daily ceiling by ${report.currentTimeLabel} | Next: Shift to hydration, protein refuel, and easy Zone 1 movement"
            "Evening Wind-Down" ->
                "Status: ${FormatUtils.formatIntWithCommas(snapshot.steps)} steps logged with ${insights.bodyBatteryCurrent}/100 Battery and HR ${snapshot.currentHeartRateBpm} bpm (+$hrElevation vs RHR) | Next: Dim lights and finish meals now to protect first-cycle Deep sleep"
            else ->
                "Pace: ${FormatUtils.formatIntWithCommas(snapshot.steps)} steps (${report.daySoFarStepPaceLabel}) with ${insights.bodyBatteryCurrent}/100 Battery and calm ${snapshot.stressAverage} stress | Next: Front-load any remaining effort earlier rather than late tonight"
        }

        val todayPlan = when (report.dayArchetype) {
            "Prime Performance Window" ->
                "Train: Hit intervals or heavy lifts before 4 PM while readiness (${insights.readinessScore}) and HRV (+${FormatUtils.formatOneDecimal(report.hrvDeltaPercent)}%) peak | Guardrail: Taper stimulation 3h before sleep$constraintBullet"
            "Deload & Aerobic Flush Day" ->
                "Train: 30–40m easy Zone 1–2 flush (<135 bpm) to clear acute load (ACWR ${report.acwr?.let { FormatUtils.formatOneDecimal(it) } ?: "high"}) | Guardrail: Skip red-line intervals today$constraintBullet"
            "Immune & Recovery Shield Day" ->
                "Focus: Skip intensity while cardio-respiratory strain clears | Recover: Add +500ml fluids, 20m daylight walk, and sleep 45m earlier$constraintBullet"
            "Parasympathetic Rebuild Day" ->
                "Focus: Nervous-system restoration (Readiness ${insights.readinessScore}, Battery ${insights.bodyBatteryCurrent}) | Action: Mobility + nasal walks, cut caffeine after noon$constraintBullet"
            else ->
                "Train: Controlled Zone 2 or tempo inside your ${insights.cardioLoadTargetMin}–${insights.cardioLoadTargetMax} load target | Guardrail: Avoid red-line spikes late in the evening$constraintBullet"
        }

        val sleepDigest = if (sleepSig != null) {
            "Pattern: ${sleepSig.title} (${sleepSig.metricEvidence}) | Tonight: ${sleepSig.insight}"
        } else {
            "Stages: ${FormatUtils.formatDurationMinutes(snapshot.sleepSummary.totalMinutes)} logged (${report.deepPercent}% Deep, ${report.remPercent}% REM, ${snapshot.sleepSummary.efficiencyPercent}% eff.) | Tonight: Keep wake time consistent to protect your final REM cycle"
        }

        val recoveryDigest = if (recSig != null) {
            "Signal: ${recSig.title} (${recSig.metricEvidence}) | Takeaway: ${recSig.insight}"
        } else {
            "Autonomics: HRV ${FormatUtils.formatOneDecimal(snapshot.hrvMs)} ms (${if (report.hrvDeltaPercent >= 0) "+" else ""}${FormatUtils.formatOneDecimal(report.hrvDeltaPercent)}% vs baseline) • RHR ${snapshot.restingHeartRateBpm} bpm | Action: Keep evening stress under 30 for overnight rebound"
        }

        val workoutDigest = if (workSig != null) {
            "Workload: ${workSig.title} (${workSig.metricEvidence}) | Prescription: ${workSig.insight}"
        } else {
            "Workload: Cardio load ${insights.cardioLoadToday} (${insights.cardioLoadStatus}, target ${insights.cardioLoadTargetMin}–${insights.cardioLoadTargetMax}) | Refuel: Protein + fluids within 45m post-session"
        }

        return AiCoachBrief(
            headline = report.dayArchetype,
            todayStrategy = todayPlan,
            sleepInsight = sleepDigest,
            recoveryInsight = recoveryDigest,
            workoutInsight = workoutDigest,
            daySoFarInsight = daySoFarText,
            engineUsed = engineLabel,
            generatedAtMillis = now
        )
    }

    /**
     * Contextual fallback chat answer when AICore Gemini Nano 4 Fast is unavailable.
     */
    fun buildFallbackChatReply(
        userMessage: String,
        snapshot: DailyHealthSnapshot,
        insights: DerivedInsights,
        report: HealthPatternReport,
        memory: AiCoachMemory
    ): String {
        val lower = userMessage.lowercase()
        val hasFeedbackIntent = listOf("sore", "tired", "sick", "busy", "only have", "prefer", "goal", "race", "marathon", "shift", "flight", "alcohol", "injured", "knee", "back", "easier", "harder", "remember").any { lower.contains(it) }

        val coreAdvice = when {
            lower.contains("so far") || lower.contains("going") || lower.contains("right now") || lower.contains("rest of") -> {
                val brief = buildFallbackBrief(snapshot, insights, report, memory, "On-Device Pattern Engine")
                val bullets = brief.daySoFarInsight.split("|").map { it.trim() }.filter { it.isNotEmpty() }
                buildString {
                    append("Check-in at ${report.currentTimeLabel} — ${report.daySoFarStatus}:")
                    bullets.forEach { append("\n• $it") }
                }
            }
            lower.contains("sleep") || lower.contains("rem") || lower.contains("deep") -> {
                val sleepSig = report.signals.firstOrNull { it.category == PatternCategory.SLEEP }
                buildString {
                    append("Sleep summary: ${FormatUtils.formatDurationMinutes(snapshot.sleepSummary.totalMinutes)} (${snapshot.sleepSummary.efficiencyPercent}% eff.).")
                    append("\n• Stages: ${report.deepPercent}% Deep • ${report.remPercent}% REM")
                    append("\n• Takeaway: ${sleepSig?.title ?: "Balanced stage ratio"}")
                    append("\n• Tonight: Keep stress low after 7 PM to protect first-cycle Deep sleep")
                }
            }
            lower.contains("workout") || lower.contains("train") || lower.contains("run") || lower.contains("lift") || lower.contains("gym") -> {
                val acwrStr = report.acwr?.let { "ACWR ${FormatUtils.formatOneDecimal(it)}" } ?: "Load ${insights.cardioLoadToday}"
                val prescription = when {
                    lower.contains("sore") || lower.contains("knee") || lower.contains("back") || lower.contains("injured") ->
                        "25–35m low-impact Zone 2 spin/walk + 8m mobility (zero eccentric pounding)"
                    lower.contains("30") || lower.contains("short") || lower.contains("quick") ->
                        "6m dynamic warmup → 18m steady Zone 2–3 or 3 compound supersets → 5m nasal cooldown"
                    insights.readinessScore >= 80 ->
                        "Green light for threshold intervals or heavy compounds (finish 4h+ before bed)"
                    else ->
                        "Cap HR in conversational Zone 2 (<138 bpm) so HRV rebounds overnight"
                }
                "Readiness is ${insights.readinessScore}/100 (HRV ${FormatUtils.formatOneDecimal(snapshot.hrvMs)} ms, $acwrStr):\n• Plan: $prescription\n• Target Load: ${insights.cardioLoadTargetMin}–${insights.cardioLoadTargetMax}"
            }
            lower.contains("recovery") || lower.contains("hrv") || lower.contains("stress") || lower.contains("tired") -> {
                "Autonomic check: HRV ${FormatUtils.formatOneDecimal(snapshot.hrvMs)} ms (${if (report.hrvDeltaPercent >= 0) "+" else ""}${FormatUtils.formatOneDecimal(report.hrvDeltaPercent)}% vs base), Battery ${insights.bodyBatteryCurrent}/100.\n• Reset: 10m slow breathing (4s in / 6s out) midday\n• Evening: Finish heavy meals 3h before sleep"
            }
            else -> {
                "Today is a ${report.dayArchetype} (Readiness ${insights.readinessScore}/100):\n• Sleep: ${FormatUtils.formatDurationMinutes(snapshot.sleepSummary.totalMinutes)} (${report.deepPercent}% Deep, ${report.remPercent}% REM)\n• Load: ${insights.cardioLoadToday} (${insights.cardioLoadStatus})\n• Focus: Front-load key effort and wind down early"
            }
        }

        val adaptFooter = if (hasFeedbackIntent) {
            "\n\nSaved to today's context (${memory.coachingTone.displayName}) — tap Update Brief anytime."
        } else ""

        return coreAdvice + adaptFooter
    }

    /**
     * Extracts concise coaching constraints / preferences when the user tells the AI
     * to adjust its behavior or shares context about their body/schedule.
     */
    fun extractAdjustmentNote(userMessage: String): String? {
        val trimmed = userMessage.trim()
        if (trimmed.length < 6) return null
        val lower = trimmed.lowercase()
        val triggers = listOf(
            "sore", "pain", "hurt", "injured", "sick", "tired", "exhausted", "energized",
            "only have", "minutes", "min ", "busy", "flight", "travel", "shift", "alcohol",
            "prefer", "hate", "love", "goal", "marathon", "race", "cut", "bulk", "remember",
            "stop telling", "less intense", "more intense", "push harder", "dial back", "conservative"
        )
        return if (triggers.any { lower.contains(it) }) {
            trimmed.take(90)
        } else {
            null
        }
    }
}
