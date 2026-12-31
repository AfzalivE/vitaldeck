package com.vitaldeck.app.data

import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.HealthPlatform
import com.vitaldeck.app.domain.model.SleepStageSegment
import com.vitaldeck.app.domain.model.SleepStageType
import com.vitaldeck.app.domain.model.SleepSummary
import com.vitaldeck.app.domain.model.TrendPoint
import com.vitaldeck.app.domain.model.WorkoutSession
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime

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
                sourceApp = "Gadgetbridge",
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
                    trainingLoad = 78,
                    sourceApp = "Gadgetbridge"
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
                    trainingLoad = 52,
                    sourceApp = "Hevy"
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
                    trainingLoad = 96,
                    sourceApp = "Strava"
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
            ),
            metricSources = mapOf(
                com.vitaldeck.app.domain.model.WidgetType.STEPS_CARD to "Gadgetbridge",
                com.vitaldeck.app.domain.model.WidgetType.HEART_RATE to "Gadgetbridge",
                com.vitaldeck.app.domain.model.WidgetType.SLEEP_STAGES to "Gadgetbridge",
                com.vitaldeck.app.domain.model.WidgetType.HRV_STATUS to "Gadgetbridge",
                com.vitaldeck.app.domain.model.WidgetType.SPO2_RESPIRATION to "Gadgetbridge",
                com.vitaldeck.app.domain.model.WidgetType.BODY_COMPOSITION to "Withings",
                com.vitaldeck.app.domain.model.WidgetType.RECENT_WORKOUTS to "Gadgetbridge • Strava"
            )
        )
    }

    /**
     * Deterministic multi-year history generator used ONLY when Demo Mode is explicitly enabled.
     */
    fun createDemoHistory(
        metric: com.vitaldeck.app.domain.model.WidgetType,
        range: com.vitaldeck.app.domain.model.HistoryRange,
        periodOffset: Int
    ): com.vitaldeck.app.domain.model.MetricHistoryData {
        val meta = MetricHistoryHelper.metaFor(metric)
        val today = kotlinx.datetime.Clock.System.now()
            .let { instant ->
                // Approximate UTC calendar date cleanly across all KMP targets
                kotlinx.datetime.Instant.fromEpochMilliseconds(instant.toEpochMilliseconds())
            }
        val tz = kotlinx.datetime.TimeZone.currentSystemDefault()
        val localToday = today.let {
            kotlinx.datetime.Instant.fromEpochMilliseconds(it.toEpochMilliseconds())
        }
        val date = with(kotlinx.datetime.TimeZone.currentSystemDefault()) {
            // kotlinx-datetime extension
            kotlinx.datetime.Clock.System.now().toLocalDateTime(this).date
        }
        val monthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

        fun demoValue(seed: Int): Double {
            val wave = kotlin.math.sin((seed * 1.17) + metric.ordinal * 0.8)
            val wave2 = kotlin.math.cos(seed * 0.53)
            val factor = 1.0 + wave * 0.18 + wave2 * 0.08
            return when (metric) {
                com.vitaldeck.app.domain.model.WidgetType.STEPS_CARD -> (9200.0 * factor).coerceAtLeast(1800.0)
                com.vitaldeck.app.domain.model.WidgetType.ACTIVITY_RINGS -> (580.0 * factor).coerceAtLeast(180.0)
                com.vitaldeck.app.domain.model.WidgetType.HEART_RATE -> (66.0 + wave * 14.0 + wave2 * 6.0).coerceIn(48.0, 158.0)
                com.vitaldeck.app.domain.model.WidgetType.HRV_STATUS -> (63.0 + wave * 11.0).coerceIn(32.0, 96.0)
                com.vitaldeck.app.domain.model.WidgetType.SLEEP_STAGES -> (7.5 + wave * 1.1).coerceIn(4.8, 9.6)
                com.vitaldeck.app.domain.model.WidgetType.READINESS_GAUGE -> (79.0 + wave * 15.0).coerceIn(38.0, 98.0)
                com.vitaldeck.app.domain.model.WidgetType.BODY_BATTERY -> (72.0 + wave * 18.0).coerceIn(24.0, 99.0)
                com.vitaldeck.app.domain.model.WidgetType.CARDIO_LOAD -> (92.0 * factor).coerceIn(28.0, 185.0)
                com.vitaldeck.app.domain.model.WidgetType.STRESS_LEVEL -> (31.0 + wave * 16.0).coerceIn(12.0, 74.0)
                com.vitaldeck.app.domain.model.WidgetType.SPO2_RESPIRATION -> (97.8 + wave * 1.1).coerceIn(95.0, 99.8)
                com.vitaldeck.app.domain.model.WidgetType.RECENT_WORKOUTS -> (42.0 * factor).coerceAtLeast(15.0)
                com.vitaldeck.app.domain.model.WidgetType.BODY_COMPOSITION -> (74.2 + wave * 1.2).coerceIn(70.0, 78.0)
                com.vitaldeck.app.domain.model.WidgetType.GADGETBRIDGE_SYNC -> (4.0 + (seed % 4)).toDouble()
                com.vitaldeck.app.domain.model.WidgetType.AI_COACH_BRIEF -> (82.0 + wave * 12.0).coerceIn(45.0, 97.0)
            }
        }

        val demoSource = when (metric) {
            com.vitaldeck.app.domain.model.WidgetType.BODY_COMPOSITION -> "Withings"
            com.vitaldeck.app.domain.model.WidgetType.RECENT_WORKOUTS -> "Strava"
            else -> "Gadgetbridge"
        }

        val (title, entries) = when (range) {
            com.vitaldeck.app.domain.model.HistoryRange.DAY -> {
                val targetDate = date.plus(periodOffset, kotlinx.datetime.DateTimeUnit.DAY)
                val label = "${monthNames[targetDate.monthNumber - 1]} ${targetDate.dayOfMonth}, ${targetDate.year}"
                val hours = listOf("12a", "3a", "6a", "9a", "12p", "3p", "6p", "9p")
                val scale = if (meta.isCumulative) 0.14 else 1.0
                label to hours.mapIndexed { i, h ->
                    val v = demoValue(targetDate.toEpochDays() * 13 + i) * scale
                    com.vitaldeck.app.domain.model.HistoryEntry(
                        label = h,
                        detailLabel = "$label • $h",
                        value = v,
                        formattedValue = meta.formatValue(v),
                        subtitle = "Demo sample",
                        sourceApp = demoSource
                    )
                }
            }

            com.vitaldeck.app.domain.model.HistoryRange.WEEK -> {
                val endDate = date.plus(periodOffset * 7, kotlinx.datetime.DateTimeUnit.DAY)
                val startDate = endDate.plus(-6, kotlinx.datetime.DateTimeUnit.DAY)
                val titleStr = "${monthNames[startDate.monthNumber - 1]} ${startDate.dayOfMonth} – ${monthNames[endDate.monthNumber - 1]} ${endDate.dayOfMonth}, ${endDate.year}"
                titleStr to (0..6).map { idx ->
                    val d = startDate.plus(idx, kotlinx.datetime.DateTimeUnit.DAY)
                    val v = demoValue(d.toEpochDays())
                    com.vitaldeck.app.domain.model.HistoryEntry(
                        label = dayNames[d.dayOfWeek.ordinal],
                        detailLabel = "${dayNames[d.dayOfWeek.ordinal]}, ${monthNames[d.monthNumber - 1]} ${d.dayOfMonth}",
                        value = v,
                        formattedValue = meta.formatValue(v),
                        subtitle = "Daily summary",
                        sourceApp = demoSource
                    )
                }
            }

            com.vitaldeck.app.domain.model.HistoryRange.MONTH -> {
                val targetMonth = date.plus(periodOffset, kotlinx.datetime.DateTimeUnit.MONTH)
                val titleStr = "${monthNames[targetMonth.monthNumber - 1]} ${targetMonth.year}"
                val days = 28
                titleStr to (1..days).map { day ->
                    val v = demoValue(targetMonth.year * 400 + targetMonth.monthNumber * 31 + day)
                    com.vitaldeck.app.domain.model.HistoryEntry(
                        label = if (day == 1 || day % 5 == 0 || day == days) "$day" else "",
                        detailLabel = "${monthNames[targetMonth.monthNumber - 1]} $day, ${targetMonth.year}",
                        value = v,
                        formattedValue = meta.formatValue(v),
                        subtitle = "Daily summary",
                        sourceApp = demoSource
                    )
                }
            }

            com.vitaldeck.app.domain.model.HistoryRange.SIX_MONTHS -> {
                val endMonth = date.plus(periodOffset * 6, kotlinx.datetime.DateTimeUnit.MONTH)
                val startMonth = endMonth.plus(-5, kotlinx.datetime.DateTimeUnit.MONTH)
                val titleStr = "${monthNames[startMonth.monthNumber - 1]} ${startMonth.year} – ${monthNames[endMonth.monthNumber - 1]} ${endMonth.year}"
                val mult = if (meta.isCumulative) 30.0 else 1.0
                titleStr to (0..5).map { idx ->
                    val m = startMonth.plus(idx, kotlinx.datetime.DateTimeUnit.MONTH)
                    val v = demoValue(m.year * 20 + m.monthNumber) * mult
                    com.vitaldeck.app.domain.model.HistoryEntry(
                        label = monthNames[m.monthNumber - 1],
                        detailLabel = "${monthNames[m.monthNumber - 1]} ${m.year}",
                        value = v,
                        formattedValue = meta.formatValue(v),
                        subtitle = if (meta.isCumulative) "Monthly total" else "Monthly average",
                        sourceApp = demoSource
                    )
                }
            }

            com.vitaldeck.app.domain.model.HistoryRange.YEAR -> {
                val targetYear = date.year + periodOffset
                val titleStr = "$targetYear"
                val mult = if (meta.isCumulative) 30.0 else 1.0
                titleStr to (1..12).map { m ->
                    val v = demoValue(targetYear * 31 + m) * mult
                    com.vitaldeck.app.domain.model.HistoryEntry(
                        label = monthNames[m - 1].take(1),
                        detailLabel = "${monthNames[m - 1]} $targetYear",
                        value = v,
                        formattedValue = meta.formatValue(v),
                        subtitle = if (meta.isCumulative) "Monthly total" else "Monthly average",
                        sourceApp = demoSource
                    )
                }
            }

            com.vitaldeck.app.domain.model.HistoryRange.ALL -> {
                val startYear = date.year - 4
                val titleStr = "All Time ($startYear – ${date.year})"
                val mult = if (meta.isCumulative) 365.0 else 1.0
                titleStr to (startYear..date.year).map { yr ->
                    val v = demoValue(yr * 17) * mult
                    com.vitaldeck.app.domain.model.HistoryEntry(
                        label = "'${(yr % 100).toString().padStart(2, '0')}",
                        detailLabel = "$yr",
                        value = v,
                        formattedValue = meta.formatValue(v),
                        subtitle = if (meta.isCumulative) "Yearly total" else "Yearly average",
                        sourceApp = demoSource
                    )
                }
            }
        }

        // Suppress unused warnings from local helper vals if any
        @Suppress("UNUSED_EXPRESSION")
        tz
        @Suppress("UNUSED_EXPRESSION")
        localToday

        return MetricHistoryHelper.build(
            metric = metric,
            range = range,
            periodOffset = periodOffset,
            periodTitle = title,
            buckets = entries
        )
    }
}
