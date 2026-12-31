package com.vitaldeck.app.domain.model

import kotlinx.serialization.Serializable

/**
 * Compact per-day physiological summary persisted locally in the on-device history archive.
 * Enables 0ms multi-year charts (W / M / 6M / Y / All) and multi-month AI Coach baselines.
 */
@Serializable
data class ArchivedDayMetrics(
    val dateIso: String,
    val steps: Long = 0L,
    val activeCaloriesKcal: Double = 0.0,
    val hrAvgBpm: Double = 0.0,
    val hrMinBpm: Int = 0,
    val hrMaxBpm: Int = 0,
    val restingHrBpm: Int = 0,
    val hrvAvgMs: Double = 0.0,
    val hrvSamples: Int = 0,
    val sleepAsleepMinutes: Int = 0,
    val sleepDeepMinutes: Int = 0,
    val sleepRemMinutes: Int = 0,
    val sleepEfficiencyPct: Int = 0,
    val sleepBedtime: String = "",
    val sleepWake: String = "",
    val spo2AvgPct: Double = 0.0,
    val weightKg: Double? = null,
    val workoutMinutes: Int = 0,
    val workoutCount: Int = 0,
    val workoutTitles: String = "",
    val sourceApps: Map<String, String> = emptyMap()
) {
    fun hasAnyData(): Boolean =
        steps > 0L ||
            activeCaloriesKcal > 0.0 ||
            hrAvgBpm > 0.0 ||
            restingHrBpm > 0 ||
            hrvAvgMs > 0.0 ||
            sleepAsleepMinutes > 0 ||
            spo2AvgPct > 0.0 ||
            weightKg != null ||
            workoutMinutes > 0
}

@Serializable
data class HealthHistoryArchive(
    val schemaVersion: Int = 1,
    val lastFullImportEpochMillis: Long? = null,
    val lastIncrementalSyncEpochMillis: Long? = null,
    val changesToken: String? = null,
    val earliestDateIso: String? = null,
    val latestDateIso: String? = null,
    val dailyBuckets: Map<String, ArchivedDayMetrics> = emptyMap()
) {
    val daysWithData: Int
        get() = dailyBuckets.values.count { it.hasAnyData() }

    val dateSpanLabel: String
        get() {
            val first = earliestDateIso?.take(4)
            val last = latestDateIso?.take(4)
            return when {
                first == null || last == null -> ""
                first == last -> first
                else -> "$first – $last"
            }
        }
}

@Serializable
enum class HistorySyncState {
    IDLE,
    IMPORTING,
    SYNCING_DELTA,
    SYNCED,
    ERROR
}

@Serializable
data class HistorySyncStatus(
    val state: HistorySyncState = HistorySyncState.IDLE,
    val progressPercent: Int = 0,
    val daysImported: Int = 0,
    val dateSpanLabel: String = "",
    val lastSyncedEpochMillis: Long? = null,
    val backgroundSyncEnabled: Boolean = false,
    val statusDetail: String = ""
) {
    val isBusy: Boolean
        get() = state == HistorySyncState.IMPORTING || state == HistorySyncState.SYNCING_DELTA
}

@Serializable
data class LongTermTrendSummary(
    val totalDaysTracked: Int,
    val spanLabel: String,
    val hrv30dAvgMs: Double?,
    val hrv90dAvgMs: Double?,
    val rhr30dAvgBpm: Double?,
    val sleep30dAvgMinutes: Int?,
    val sleepAllTimeAvgMinutes: Int?,
    val steps30dAvg: Int?,
    val acute7dLoad: Double?,
    val chronic28dLoad: Double?
) {
    val trueAcwr: Double?
        get() = if (acute7dLoad != null && chronic28dLoad != null && chronic28dLoad >= 10.0) {
            acute7dLoad / chronic28dLoad
        } else {
            null
        }
}
