package com.vitaldeck.app.domain

import com.vitaldeck.app.domain.model.AiCoachBrief
import com.vitaldeck.app.domain.model.AiCoachMemory
import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.DerivedInsights
import com.vitaldeck.app.domain.model.HealthPatternReport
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
 * evening sympathetic spillover, cardio-respiratory drift) both to surface structured
 * signal cards AND to ground Gemini Nano 4 Fast in compact high-signal evidence.
 */
object HealthPatternAnalyzer {

    private const val TARGET_SLEEP_MINUTES = 465 // 7h 45m baseline target

    fun analyze(
        snapshot: DailyHealthSnapshot,
        insights: DerivedInsights,
        memory: AiCoachMemory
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

        // 2. HRV vs personal baseline
        val hrvDeltaPct = if (snapshot.hrvMs > 0.0 && snapshot.hrvBaselineMs > 0.0) {
            ((snapshot.hrvMs - snapshot.hrvBaselineMs) / snapshot.hrvBaselineMs) * 100.0
        } else {
            0.0
        }

        // 3. Acute-to-Chronic Workload Ratio (last 3 days vs 7-day average)
        val loads = snapshot.weeklyCardioLoad.map { it.value }.filter { it > 0.0 }
        val acwr = if (loads.size >= 4) {
            val acute = loads.takeLast(3).average()
            val chronic = loads.average().coerceAtLeast(1.0)
            acute / chronic
        } else {
            null
        }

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

        val constraintNote = memory.todayFeedback.lastOrNull()?.let {
            " Adjusted for your note (\"$it\")."
        } ?: ""

        val sleepSig = report.signals.firstOrNull { it.category == PatternCategory.SLEEP }
        val recSig = report.signals.firstOrNull { it.category == PatternCategory.RECOVERY }
        val workSig = report.signals.firstOrNull { it.category == PatternCategory.WORKOUT }

        val hrElevation = (snapshot.currentHeartRateBpm - snapshot.restingHeartRateBpm).coerceAtLeast(0)
        val daySoFarText = when (report.daySoFarStatus) {
            "High Drain • Pace Yourself" ->
                "By ${report.currentTimeLabel}, energy drain (-${insights.bodyBatteryDrain} pts, Body Battery ${insights.bodyBatteryCurrent}/100) and daytime stress (${snapshot.stressAverage}/100) are running steeper than ideal. Insert a 10–15m parasympathetic reset (slow exhale breathing + water) before your next demand block so evening recovery isn't compromised."
            "Ahead of Pace • Strong Reserves" ->
                "Strong execution so far at ${report.currentTimeLabel}: ${FormatUtils.formatIntWithCommas(snapshot.steps)} steps (${report.daySoFarStepPaceLabel}) while preserving ${insights.bodyBatteryCurrent}/100 Body Battery and calm stress (${snapshot.stressAverage}/100). Keep HR below heavy sympathetic drift this evening to bank tonight's Deep sleep."
            "Movement Window Open" ->
                "At ${report.currentTimeLabel} (${report.dayProgressPercent}% through the day), autonomic reserves are largely unspent (Battery ${insights.bodyBatteryCurrent}/100, steps ${FormatUtils.formatIntWithCommas(snapshot.steps)} — ${report.daySoFarStepPaceLabel}). A 20–35m brisk walk or aerobic session before evening will raise sleep pressure without overloading stress."
            "Load Cap Reached • Recover" ->
                "You've already crossed your daily cardio load ceiling (${insights.cardioLoadToday} vs ${insights.cardioLoadTargetMax} target) by ${report.currentTimeLabel}. Shift the rest of the day to hydration, protein refuel, and light Zone 1 movement so HRV rebounds overnight."
            "Evening Wind-Down" ->
                "Wrapping up at ${report.currentTimeLabel} with ${FormatUtils.formatIntWithCommas(snapshot.steps)} steps, ${insights.bodyBatteryCurrent}/100 Battery remaining, and HR ${snapshot.currentHeartRateBpm} bpm (+${hrElevation} over RHR). Dim lights and finish heavy meals now to unlock early-night Slow-Wave sleep."
            else ->
                "Tracking cleanly at ${report.currentTimeLabel}: ${FormatUtils.formatIntWithCommas(snapshot.steps)} steps (${report.daySoFarStepPaceLabel}), Body Battery ${insights.bodyBatteryCurrent}/100 (-${insights.bodyBatteryDrain} drain), and stress ${snapshot.stressAverage}/100 (HR ${snapshot.currentHeartRateBpm} bpm). Stay steady and front-load any remaining intense work earlier rather than late tonight."
        }

        val todayPlan = when (report.dayArchetype) {
            "Prime Performance Window" ->
                "Capitalize on parasympathetic readiness (${insights.readinessScore}) before 4 PM: schedule your hardest intervals or compound lifts mid-morning while HRV (+${FormatUtils.formatOneDecimal(report.hrvDeltaPercent)}%) supports neuromuscular recruitment, then taper stimulation 3h before bed.$constraintNote"
            "Deload & Aerobic Flush Day" ->
                "Acute load is running hot (ACWR ${report.acwr?.let { FormatUtils.formatOneDecimal(it) } ?: "high"}). Keep heart rate strictly in Zone 1–2 (<135 bpm) for 30–40m to flush residual strain without digging a deeper 48h recovery hole.$constraintNote"
            "Immune & Recovery Shield Day" ->
                "Cardio-respiratory markers suggest early physiological strain. Skip intensity today, target +500ml extra fluids, take a 20m daylight walk, and bring bedtime forward by 45 minutes.$constraintNote"
            "Parasympathetic Rebuild Day" ->
                "Readiness (${insights.readinessScore}) and Body Battery (${insights.bodyBatteryCurrent}) favor nervous-system restoration. Stick to mobility, nasal-breathing walks, and front-load caffeine before noon so Deep sleep rebounds tonight.$constraintNote"
            else ->
                "Steady autonomic balance (${insights.readinessScore}). Execute controlled aerobic or tempo work inside your cardio target (${insights.cardioLoadTargetMin}–${insights.cardioLoadTargetMax}), avoiding red-line efforts late in the day.$constraintNote"
        }

        return AiCoachBrief(
            headline = report.dayArchetype,
            todayStrategy = todayPlan,
            sleepInsight = sleepSig?.insight
                ?: "You logged ${FormatUtils.formatDurationMinutes(snapshot.sleepSummary.totalMinutes)} (${report.deepPercent}% Deep, ${report.remPercent}% REM, ${snapshot.sleepSummary.efficiencyPercent}% efficiency). Protecting your final 90-minute REM window tonight will compound tomorrow's cognitive sharpness.",
            recoveryInsight = recSig?.insight
                ?: "HRV is ${FormatUtils.formatOneDecimal(snapshot.hrvMs)} ms (${if (report.hrvDeltaPercent >= 0) "+" else ""}${FormatUtils.formatOneDecimal(report.hrvDeltaPercent)}% vs baseline) with resting HR ${snapshot.restingHeartRateBpm} bpm and stress ${snapshot.stressAverage}/100 — indicating steady autonomic equilibrium.",
            workoutInsight = workSig?.insight
                ?: "Cardio load stands at ${insights.cardioLoadToday} (${insights.cardioLoadStatus}, target ${insights.cardioLoadTargetMin}–${insights.cardioLoadTargetMax}). Pair today's session with protein + hydration within 45 minutes to stabilize evening HRV.",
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
                "Check-in at ${report.currentTimeLabel} (${report.daySoFarStatus}): ${brief.daySoFarInsight}"
            }
            lower.contains("sleep") || lower.contains("rem") || lower.contains("deep") -> {
                val sleepSig = report.signals.firstOrNull { it.category == PatternCategory.SLEEP }
                "Looking at your sleep architecture (${FormatUtils.formatDurationMinutes(snapshot.sleepSummary.totalMinutes)}, Deep ${report.deepPercent}%, REM ${report.remPercent}%, Efficiency ${snapshot.sleepSummary.efficiencyPercent}%): " +
                    (sleepSig?.insight ?: "your sleep ratio is steady, and keeping evening stress below 30 after 7 PM is the highest-leverage lever to protect first-half Deep sleep.")
            }
            lower.contains("workout") || lower.contains("train") || lower.contains("run") || lower.contains("lift") || lower.contains("gym") -> {
                val acwrStr = report.acwr?.let { "ACWR ${FormatUtils.formatOneDecimal(it)}" } ?: "cardio load ${insights.cardioLoadToday}"
                "Based on readiness ${insights.readinessScore}/100, HRV ${FormatUtils.formatOneDecimal(snapshot.hrvMs)} ms, and $acwrStr: " +
                    when {
                        lower.contains("sore") || lower.contains("knee") || lower.contains("back") || lower.contains("injured") ->
                            "swap high-impact loading for 25–35 minutes of low-impact Zone 2 cycling/walking + targeted mobility so you preserve aerobic stimulus without aggravating tissue stress."
                        lower.contains("30") || lower.contains("short") || lower.contains("quick") ->
                            "run a high-efficiency 25–30 min session: 6m progressive warmup, 16m steady Zone 2–3 work (or 3 supersets at RPE 7.5), and 5m parasympathetic nasal-breathing cooldown."
                        insights.readinessScore >= 80 ->
                            "you have green-light autonomic capacity for a quality session (threshold intervals or heavy compound lifts), ideally completed at least 4 hours before bedtime."
                        else ->
                            "keep heart rate capped around aerobic Zone 2 today so HRV rebounds above your ${FormatUtils.formatOneDecimal(snapshot.hrvBaselineMs)} ms baseline by tomorrow morning."
                    }
            }
            lower.contains("recovery") || lower.contains("hrv") || lower.contains("stress") || lower.contains("tired") -> {
                "Your HRV is ${FormatUtils.formatOneDecimal(snapshot.hrvMs)} ms (${if (report.hrvDeltaPercent >= 0) "+" else ""}${FormatUtils.formatOneDecimal(report.hrvDeltaPercent)}% vs baseline) with resting HR ${snapshot.restingHeartRateBpm} bpm and Body Battery ${insights.bodyBatteryCurrent}/100. " +
                    "The fastest way to shift autonomic tone today is a 10–15m midday down-regulation break (slow 4s inhale / 6s exhale) plus stopping heavy calories 3h before sleep."
            }
            else -> {
                "For today (${report.dayArchetype}): readiness is ${insights.readinessScore}/100, sleep was ${FormatUtils.formatDurationMinutes(snapshot.sleepSummary.totalMinutes)} (Deep ${report.deepPercent}%, REM ${report.remPercent}%), and cardio load is ${insights.cardioLoadToday} (${insights.cardioLoadStatus}). " +
                    (report.signals.firstOrNull()?.insight ?: "Keep effort aligned with your recovery curve and front-load demanding tasks earlier in the day.")
            }
        }

        val adaptFooter = if (hasFeedbackIntent) {
            "\n\nI've factored this feedback into today's coaching context (${memory.coachingTone.displayName} mode). Tap \"Update Brief\" anytime to refresh your daily plan with this adjustment."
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
