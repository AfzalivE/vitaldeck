package com.vitaldeck.app.domain

import com.vitaldeck.app.data.MetricHistoryHelper
import com.vitaldeck.app.domain.model.ArchivedDayMetrics
import com.vitaldeck.app.domain.model.HealthHistoryArchive
import com.vitaldeck.app.domain.model.HistoryEntry
import com.vitaldeck.app.domain.model.HistoryRange
import com.vitaldeck.app.domain.model.LongTermTrendSummary
import com.vitaldeck.app.domain.model.MetricHistoryData
import com.vitaldeck.app.domain.model.WidgetType
import com.vitaldeck.app.ui.components.FormatUtils
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlin.math.roundToInt

/**
 * Pure KMP query engine over the persistent on-device [HealthHistoryArchive].
 * Serves W / M / 6M / Y / All charts in <2ms without hitting Health Connect IPC,
 * and computes real 30-day / 90-day / All-Time physiological baselines for the AI Coach.
 */
object HistoryArchiveQueryEngine {

    private val MONTH_SHORT = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    private val MONTH_FULL = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )
    private val DAY_SHORT = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    fun queryHistory(
        archive: HealthHistoryArchive,
        metric: WidgetType,
        range: HistoryRange,
        periodOffset: Int,
        todayIso: String
    ): MetricHistoryData? {
        if (range == HistoryRange.DAY) return null
        if (archive.dailyBuckets.isEmpty()) return null
        val today = runCatching { LocalDate.parse(todayIso) }.getOrNull() ?: return null
        val meta = MetricHistoryHelper.metaFor(metric)

        val (title, entries) = when (range) {
            HistoryRange.DAY -> return null

            HistoryRange.WEEK -> {
                val endDay = today.plus(periodOffset * 7, DateTimeUnit.DAY)
                val startDay = endDay.minus(6, DateTimeUnit.DAY)
                val list = (0..6).map { idx ->
                    val d = startDay.plus(idx, DateTimeUnit.DAY)
                    val dayData = archive.dailyBuckets[d.toString()]
                    val lbl = DAY_SHORT[d.dayOfWeek.ordinal]
                    val detail = "${MONTH_SHORT[d.monthNumber - 1]} ${d.dayOfMonth}, ${d.year}"
                    buildDayEntry(metric, meta, lbl, detail, dayData)
                }
                val titleStr = "${MONTH_SHORT[startDay.monthNumber - 1]} ${startDay.dayOfMonth} – " +
                    "${MONTH_SHORT[endDay.monthNumber - 1]} ${endDay.dayOfMonth}, ${endDay.year}"
                titleStr to list
            }

            HistoryRange.MONTH -> {
                val firstOfMonth = LocalDate(today.year, today.monthNumber, 1)
                    .plus(periodOffset, DateTimeUnit.MONTH)
                val nextMonthFirst = firstOfMonth.plus(1, DateTimeUnit.MONTH)
                val daysInMonth = (nextMonthFirst.toEpochDays() - firstOfMonth.toEpochDays()).coerceIn(28, 31)
                val list = (1..daysInMonth).map { dayNum ->
                    val d = LocalDate(firstOfMonth.year, firstOfMonth.monthNumber, dayNum)
                    val dayData = archive.dailyBuckets[d.toString()]
                    val lbl = if (dayNum == 1 || dayNum % 5 == 0 || dayNum == daysInMonth) "$dayNum" else ""
                    val detail = "${MONTH_SHORT[d.monthNumber - 1]} $dayNum, ${d.year}"
                    buildDayEntry(metric, meta, lbl, detail, dayData)
                }
                val titleStr = "${MONTH_FULL[firstOfMonth.monthNumber - 1]} ${firstOfMonth.year}"
                titleStr to list
            }

            HistoryRange.SIX_MONTHS -> {
                val endMonth = LocalDate(today.year, today.monthNumber, 1)
                    .plus(periodOffset * 6, DateTimeUnit.MONTH)
                val startMonth = endMonth.minus(5, DateTimeUnit.MONTH)
                val list = (0..5).map { idx ->
                    val m = startMonth.plus(idx, DateTimeUnit.MONTH)
                    val prefix = "${m.year}-${m.monthNumber.toString().padStart(2, '0')}"
                    val monthDays = archive.dailyBuckets.values.filter { it.dateIso.startsWith(prefix) }
                    buildAggregateGroupEntry(
                        metric = metric,
                        meta = meta,
                        label = MONTH_SHORT[m.monthNumber - 1],
                        detail = "${MONTH_FULL[m.monthNumber - 1]} ${m.year}",
                        days = monthDays,
                        periodSubtitle = if (meta.isCumulative) "Monthly total" else "Monthly avg"
                    )
                }
                val titleStr = "${MONTH_SHORT[startMonth.monthNumber - 1]} ${startMonth.year} – " +
                    "${MONTH_SHORT[endMonth.monthNumber - 1]} ${endMonth.year}"
                titleStr to list
            }

            HistoryRange.YEAR -> {
                val targetYear = today.year + periodOffset
                val list = (1..12).map { m ->
                    val prefix = "$targetYear-${m.toString().padStart(2, '0')}"
                    val monthDays = archive.dailyBuckets.values.filter { it.dateIso.startsWith(prefix) }
                    buildAggregateGroupEntry(
                        metric = metric,
                        meta = meta,
                        label = MONTH_SHORT[m - 1].take(1),
                        detail = "${MONTH_FULL[m - 1]} $targetYear",
                        days = monthDays,
                        periodSubtitle = if (meta.isCumulative) "Monthly total" else "Monthly avg"
                    )
                }
                "$targetYear" to list
            }

            HistoryRange.ALL -> {
                val earliestYear = archive.earliestDateIso?.take(4)?.toIntOrNull()
                    ?.coerceIn(2015, today.year)
                    ?: (today.year - 2)
                val rawList = (earliestYear..today.year).map { yr ->
                    val prefix = "$yr-"
                    val yearDays = archive.dailyBuckets.values.filter { it.dateIso.startsWith(prefix) }
                    buildAggregateGroupEntry(
                        metric = metric,
                        meta = meta,
                        label = "'${(yr % 100).toString().padStart(2, '0')}",
                        detail = "$yr",
                        days = yearDays,
                        periodSubtitle = if (meta.isCumulative) "Yearly total" else "Yearly avg"
                    )
                }
                val firstActive = rawList.indexOfFirst { it.value > 0.0 }
                val trimmed = if (firstActive >= 0) rawList.drop(firstActive) else rawList.takeLast(3)
                val startLbl = trimmed.first().detailLabel
                val endLbl = trimmed.last().detailLabel
                val spanTitle = if (startLbl == endLbl) "All Time ($startLbl)" else "All Time ($startLbl – $endLbl)"
                spanTitle to trimmed
            }
        }

        if (entries.none { it.value > 0.0 }) return null

        return MetricHistoryHelper.build(
            metric = metric,
            range = range,
            periodOffset = periodOffset,
            periodTitle = title,
            buckets = entries
        )
    }

    fun computeLongTermSummary(
        archive: HealthHistoryArchive,
        todayIso: String
    ): LongTermTrendSummary? {
        val activeDays = archive.dailyBuckets.values.filter { it.hasAnyData() }
        if (activeDays.size < 7) return null
        val today = runCatching { LocalDate.parse(todayIso) }.getOrNull() ?: return null

        val cutoff7 = today.minus(6, DateTimeUnit.DAY).toString()
        val cutoff28 = today.minus(27, DateTimeUnit.DAY).toString()
        val cutoff30 = today.minus(29, DateTimeUnit.DAY).toString()
        val cutoff90 = today.minus(89, DateTimeUnit.DAY).toString()

        val last7 = activeDays.filter { it.dateIso >= cutoff7 }
        val last28 = activeDays.filter { it.dateIso >= cutoff28 }
        val last30 = activeDays.filter { it.dateIso >= cutoff30 }
        val last90 = activeDays.filter { it.dateIso >= cutoff90 }

        val hrv30 = last30.map { it.hrvAvgMs }.filter { it > 0.0 }.takeIf { it.isNotEmpty() }?.average()
        val hrv90 = last90.map { it.hrvAvgMs }.filter { it > 0.0 }.takeIf { it.isNotEmpty() }?.average()
        val rhr30 = last30.map { it.restingHrBpm.toDouble() }.filter { it > 0.0 }.takeIf { it.isNotEmpty() }?.average()
        val sleep30 = last30.map { it.sleepAsleepMinutes }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val sleepAll = activeDays.map { it.sleepAsleepMinutes }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val steps30 = last30.map { it.steps.toDouble() }.filter { it > 0.0 }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()

        fun dailyLoad(d: ArchivedDayMetrics): Double =
            if (d.workoutMinutes > 0 || d.steps > 0L) {
                (d.workoutMinutes * 1.4 + d.steps / 180.0).coerceIn(5.0, 260.0)
            } else {
                0.0
            }

        val acute7 = last7.map(::dailyLoad).filter { it > 0.0 }.takeIf { it.size >= 3 }?.average()
        val chronic28 = last28.map(::dailyLoad).filter { it > 0.0 }.takeIf { it.size >= 10 }?.average()

        return LongTermTrendSummary(
            totalDaysTracked = activeDays.size,
            spanLabel = archive.dateSpanLabel.ifBlank { "${activeDays.size} days" },
            hrv30dAvgMs = hrv30,
            hrv90dAvgMs = hrv90,
            rhr30dAvgBpm = rhr30,
            sleep30dAvgMinutes = sleep30,
            sleepAllTimeAvgMinutes = sleepAll,
            steps30dAvg = steps30,
            acute7dLoad = acute7,
            chronic28dLoad = chronic28
        )
    }

    private fun buildDayEntry(
        metric: WidgetType,
        meta: MetricHistoryHelper.MetricMeta,
        label: String,
        detail: String,
        d: ArchivedDayMetrics?
    ): HistoryEntry {
        if (d == null) return HistoryEntry(label, detail, 0.0, "--")
        val value = extractDailyValue(metric, d)
        val formatted = if (value > 0.0) {
            if (metric == WidgetType.SLEEP_STAGES) {
                FormatUtils.formatDurationMinutes(d.sleepAsleepMinutes)
            } else {
                meta.formatValue(value)
            }
        } else {
            "--"
        }
        val subtitle = when (metric) {
            WidgetType.HEART_RATE -> if (d.hrMinBpm > 0 && d.hrMaxBpm > 0) "Min ${d.hrMinBpm} • Max ${d.hrMaxBpm} bpm" else ""
            WidgetType.HRV_STATUS -> if (d.hrvSamples > 0) "${d.hrvSamples} readings" else ""
            WidgetType.SLEEP_STAGES -> if (d.sleepBedtime.isNotBlank() && d.sleepWake.isNotBlank()) {
                "${d.sleepBedtime} → ${d.sleepWake} • Eff. ${d.sleepEfficiencyPct}%"
            } else ""
            WidgetType.RECENT_WORKOUTS -> d.workoutTitles
            WidgetType.ACTIVITY_RINGS -> if (value > 0.0) "Active energy" else ""
            WidgetType.SPO2_RESPIRATION -> if (value > 0.0) "Blood oxygen" else ""
            WidgetType.BODY_COMPOSITION -> if (value > 0.0) "Body weight" else ""
            WidgetType.CARDIO_LOAD -> if (value > 0.0) "Cardio load" else ""
            else -> ""
        }
        val source = sourceForMetric(metric, d)
        return HistoryEntry(label, detail, value, formatted, subtitle, source)
    }

    private fun buildAggregateGroupEntry(
        metric: WidgetType,
        meta: MetricHistoryHelper.MetricMeta,
        label: String,
        detail: String,
        days: List<ArchivedDayMetrics>,
        periodSubtitle: String
    ): HistoryEntry {
        val values = days.map { extractDailyValue(metric, it) }.filter { it > 0.0 }
        if (values.isEmpty()) return HistoryEntry(label, detail, 0.0, "--")

        val aggValue = if (meta.isCumulative) values.sum() else values.average()
        val formatted = if (metric == WidgetType.SLEEP_STAGES) {
            FormatUtils.formatDurationMinutes((aggValue * 60.0).roundToInt())
        } else {
            meta.formatValue(aggValue)
        }
        val subtitle = when (metric) {
            WidgetType.SLEEP_STAGES -> "${values.size} nights"
            WidgetType.RECENT_WORKOUTS -> {
                val totalWorkouts = days.sumOf { it.workoutCount }
                if (totalWorkouts > 0) "$totalWorkouts workouts logged" else periodSubtitle
            }
            WidgetType.HEART_RATE -> {
                val minHr = days.map { it.hrMinBpm }.filter { it > 0 }.minOrNull()
                val maxHr = days.map { it.hrMaxBpm }.filter { it > 0 }.maxOrNull()
                if (minHr != null && maxHr != null) "Min $minHr • Max $maxHr bpm" else periodSubtitle
            }
            else -> "$periodSubtitle • ${values.size}d"
        }
        val source = days.mapNotNull { sourceForMetric(metric, it) }
            .distinct()
            .take(2)
            .joinToString(" • ")
            .takeIf { it.isNotBlank() }

        return HistoryEntry(label, detail, aggValue, formatted, subtitle, source)
    }

    private fun extractDailyValue(metric: WidgetType, d: ArchivedDayMetrics): Double = when (metric) {
        WidgetType.STEPS_CARD -> d.steps.toDouble()
        WidgetType.ACTIVITY_RINGS -> d.activeCaloriesKcal
        WidgetType.HEART_RATE -> d.hrAvgBpm
        WidgetType.HRV_STATUS -> d.hrvAvgMs
        WidgetType.SLEEP_STAGES -> if (d.sleepAsleepMinutes > 0) d.sleepAsleepMinutes / 60.0 else 0.0
        WidgetType.SPO2_RESPIRATION -> d.spo2AvgPct
        WidgetType.BODY_COMPOSITION -> d.weightKg ?: 0.0
        WidgetType.RECENT_WORKOUTS -> d.workoutMinutes.toDouble()
        WidgetType.CARDIO_LOAD -> if (d.workoutMinutes > 0 || d.steps > 0L) {
            (d.workoutMinutes * 1.4 + d.steps / 180.0).coerceIn(5.0, 260.0)
        } else 0.0
        WidgetType.STRESS_LEVEL -> if (d.hrvAvgMs > 0.0) {
            (65.0 - d.hrvAvgMs * 0.45).coerceIn(12.0, 88.0)
        } else 0.0
        WidgetType.BODY_BATTERY -> if (d.hrvAvgMs > 0.0 || d.sleepAsleepMinutes > 0) {
            val hrv = if (d.hrvAvgMs > 0.0) d.hrvAvgMs else 55.0
            val sleepH = if (d.sleepAsleepMinutes > 0) d.sleepAsleepMinutes / 60.0 else 7.0
            (35.0 + sleepH * 6.5 + hrv * 0.15).coerceIn(15.0, 100.0)
        } else 0.0
        else -> if (d.hrvAvgMs > 0.0 || d.sleepAsleepMinutes > 0) {
            val hrv = if (d.hrvAvgMs > 0.0) d.hrvAvgMs else 55.0
            val sleepH = if (d.sleepAsleepMinutes > 0) d.sleepAsleepMinutes / 60.0 else 7.0
            (30.0 + sleepH * 5.2 + hrv * 0.35).coerceIn(20.0, 100.0)
        } else 0.0
    }

    private fun sourceForMetric(metric: WidgetType, d: ArchivedDayMetrics): String? {
        val key = when (metric) {
            WidgetType.STEPS_CARD, WidgetType.CARDIO_LOAD -> "steps"
            WidgetType.ACTIVITY_RINGS -> "cal"
            WidgetType.HEART_RATE -> "hr"
            WidgetType.HRV_STATUS, WidgetType.STRESS_LEVEL -> "hrv"
            WidgetType.SLEEP_STAGES -> "sleep"
            WidgetType.SPO2_RESPIRATION -> "spo2"
            WidgetType.BODY_COMPOSITION -> "weight"
            WidgetType.RECENT_WORKOUTS -> "workout"
            else -> "sleep"
        }
        return d.sourceApps[key] ?: d.sourceApps.values.firstOrNull()
    }
}
