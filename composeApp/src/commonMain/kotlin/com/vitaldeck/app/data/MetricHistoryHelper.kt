package com.vitaldeck.app.data

import com.vitaldeck.app.domain.model.HistoryEntry
import com.vitaldeck.app.domain.model.HistoryRange
import com.vitaldeck.app.domain.model.MetricHistoryData
import com.vitaldeck.app.domain.model.TrendPoint
import com.vitaldeck.app.domain.model.WidgetType
import com.vitaldeck.app.ui.components.FormatUtils
import kotlin.math.roundToInt

/**
 * Shared metadata & aggregation helpers for building MetricHistoryData across
 * Health Connect, HealthKit, and Demo Mode.
 */
object MetricHistoryHelper {

    data class MetricMeta(
        val unit: String,
        val isCumulative: Boolean,
        val formatValue: (Double) -> String
    )

    fun metaFor(metric: WidgetType): MetricMeta = when (metric) {
        WidgetType.STEPS_CARD -> MetricMeta("steps", true) { FormatUtils.formatIntWithCommas(it.roundToInt()) }
        WidgetType.ACTIVITY_RINGS -> MetricMeta("kcal", true) { "${FormatUtils.formatIntWithCommas(it.roundToInt())} kcal" }
        WidgetType.HEART_RATE -> MetricMeta("bpm", false) { "${it.roundToInt()} bpm" }
        WidgetType.HRV_STATUS -> MetricMeta("ms", false) { "${FormatUtils.formatOneDecimal(it)} ms" }
        WidgetType.SLEEP_STAGES -> MetricMeta("hrs", false) { FormatUtils.formatDurationMinutes((it * 60.0).roundToInt()) }
        WidgetType.READINESS_GAUGE -> MetricMeta("pts", false) { "${it.roundToInt()} / 100" }
        WidgetType.BODY_BATTERY -> MetricMeta("pts", false) { "${it.roundToInt()} / 100" }
        WidgetType.CARDIO_LOAD -> MetricMeta("load", true) { "${it.roundToInt()}" }
        WidgetType.STRESS_LEVEL -> MetricMeta("score", false) { "${it.roundToInt()}" }
        WidgetType.SPO2_RESPIRATION -> MetricMeta("%", false) { "${FormatUtils.formatOneDecimal(it)}%" }
        WidgetType.RECENT_WORKOUTS -> MetricMeta("min", true) { "${it.roundToInt()} min" }
        WidgetType.BODY_COMPOSITION -> MetricMeta("kg", false) { "${FormatUtils.formatOneDecimal(it)} kg" }
        WidgetType.GADGETBRIDGE_SYNC -> MetricMeta("syncs", true) { "${it.roundToInt()}" }
        WidgetType.AI_COACH_BRIEF -> MetricMeta("pts", false) { "${it.roundToInt()} / 100" }
    }

    fun build(
        metric: WidgetType,
        range: HistoryRange,
        periodOffset: Int,
        periodTitle: String,
        buckets: List<HistoryEntry>,
        authoritativeTotal: Double? = null,
        authoritativeSources: String? = null,
        primaryLabelOverride: String? = null
    ): MetricHistoryData {
        val meta = metaFor(metric)
        val nonZero = buckets.filter { it.value > 0.0 }
        val hasAuthoritative = authoritativeTotal != null && authoritativeTotal > 0.0
        val hasData = nonZero.isNotEmpty() || hasAuthoritative
        val points = buckets.map { TrendPoint(it.label, it.value) }

        if (!hasData) {
            return MetricHistoryData(
                metric = metric,
                range = range,
                periodOffset = periodOffset,
                periodTitle = periodTitle,
                unit = meta.unit,
                primarySummaryLabel = primaryLabelOverride ?: if (meta.isCumulative) "Total" else "Average",
                primarySummaryValue = "--",
                avgLabel = "--",
                minLabel = "--",
                maxLabel = "--",
                isCumulative = meta.isCumulative,
                hasData = false,
                points = points,
                entries = emptyList(),
                sourceApps = emptyList(),
                primaryNumericValue = null
            )
        }

        val bucketSum = nonZero.sumOf { it.value }
        val total = if (meta.isCumulative && hasAuthoritative) authoritativeTotal!! else bucketSum
        val avg = if (nonZero.isNotEmpty()) bucketSum / nonZero.size else (authoritativeTotal ?: total)
        val min = if (nonZero.isNotEmpty()) nonZero.minOf { it.value } else (authoritativeTotal ?: total)
        val max = if (nonZero.isNotEmpty()) nonZero.maxOf { it.value } else (authoritativeTotal ?: total)

        val primaryNumeric = when {
            hasAuthoritative -> authoritativeTotal!!
            meta.isCumulative -> total
            else -> avg
        }
        val primaryLabel = primaryLabelOverride ?: if (meta.isCumulative) "Total" else "Average"
        val primaryVal = meta.formatValue(primaryNumeric)
        val rawSources = buildList {
            authoritativeSources?.takeIf(String::isNotBlank)?.let { add(it) }
            nonZero.mapNotNull { it.sourceApp?.takeIf(String::isNotBlank) }.forEach { add(it) }
        }
        val distinctSources = rawSources
            .flatMap { it.split("•").map(String::trim) }
            .filter(String::isNotBlank)
            .distinct()

        return MetricHistoryData(
            metric = metric,
            range = range,
            periodOffset = periodOffset,
            periodTitle = periodTitle,
            unit = meta.unit,
            primarySummaryLabel = primaryLabel,
            primarySummaryValue = primaryVal,
            avgLabel = meta.formatValue(avg),
            minLabel = meta.formatValue(min),
            maxLabel = meta.formatValue(max),
            isCumulative = meta.isCumulative,
            hasData = true,
            points = points,
            entries = nonZero.reversed(),
            sourceApps = distinctSources,
            primaryNumericValue = primaryNumeric
        )
    }
}
