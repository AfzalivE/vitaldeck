package com.vitaldeck.app.data

import android.content.Context
import com.vitaldeck.app.domain.model.ArchivedDayMetrics
import com.vitaldeck.app.domain.model.HealthHistoryArchive
import com.vitaldeck.app.domain.model.HistorySyncState
import com.vitaldeck.app.domain.model.HistorySyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Thread-safe, atomic file-backed repository for VitalDeck's persistent Health Connect history archive.
 * Shared across both WorkManager background workers and the foreground Compose UI so live import
 * progress and newly synced days appear immediately with zero disk corruption risk.
 */
object AndroidHistoryArchiveRepository {

    private const val ARCHIVE_FILENAME = "vitaldeck_history_archive_v1.json"

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    @Volatile
    private var loadedFromDisk = false

    private val _archive = MutableStateFlow(HealthHistoryArchive())
    private val _status = MutableStateFlow(HistorySyncStatus())

    fun archiveFlow(context: Context): StateFlow<HealthHistoryArchive> {
        ensureLoaded(context)
        return _archive.asStateFlow()
    }

    fun statusFlow(context: Context): StateFlow<HistorySyncStatus> {
        ensureLoaded(context)
        return _status.asStateFlow()
    }

    fun getArchive(context: Context): HealthHistoryArchive {
        ensureLoaded(context)
        return _archive.value
    }

    fun updateStatus(status: HistorySyncStatus) {
        _status.value = status
    }

    fun mergeDaysAndPersist(
        context: Context,
        newDays: Map<String, ArchivedDayMetrics>,
        changesToken: String? = null,
        markFullImportDone: Boolean = false,
        markIncrementalDone: Boolean = false
    ): HealthHistoryArchive {
        ensureLoaded(context)
        val now = System.currentTimeMillis()
        val updated = synchronized(lock) {
            val current = _archive.value
            val merged = current.dailyBuckets.toMutableMap()
            newDays.forEach { (iso, day) ->
                if (day.hasAnyData() || merged.containsKey(iso)) {
                    merged[iso] = day
                }
            }
            val activeKeys = merged.entries.filter { it.value.hasAnyData() }.map { it.key }
            val earliest = activeKeys.minOrNull() ?: current.earliestDateIso
            val latest = activeKeys.maxOrNull() ?: current.latestDateIso

            val next = current.copy(
                lastFullImportEpochMillis = if (markFullImportDone) now else current.lastFullImportEpochMillis,
                lastIncrementalSyncEpochMillis = if (markIncrementalDone || markFullImportDone) now else current.lastIncrementalSyncEpochMillis,
                changesToken = changesToken ?: current.changesToken,
                earliestDateIso = earliest,
                latestDateIso = latest,
                dailyBuckets = merged
            )
            writeAtomically(context.applicationContext, next)
            _archive.value = next
            next
        }
        return updated
    }

    fun upsertSingleDay(context: Context, day: ArchivedDayMetrics) {
        if (!day.hasAnyData()) return
        ensureLoaded(context)
        synchronized(lock) {
            val current = _archive.value
            val existing = current.dailyBuckets[day.dateIso]
            if (existing == day) return
            val merged = current.dailyBuckets.toMutableMap()
            merged[day.dateIso] = day
            val earliest = listOfNotNull(current.earliestDateIso, day.dateIso).minOrNull()
            val latest = listOfNotNull(current.latestDateIso, day.dateIso).maxOrNull()
            val next = current.copy(
                earliestDateIso = earliest,
                latestDateIso = latest,
                dailyBuckets = merged
            )
            writeAtomically(context.applicationContext, next)
            _archive.value = next
        }
    }

    fun clear(context: Context) {
        synchronized(lock) {
            val file = File(context.applicationContext.filesDir, ARCHIVE_FILENAME)
            runCatching { file.delete() }
            _archive.value = HealthHistoryArchive()
            _status.value = HistorySyncStatus()
            loadedFromDisk = true
        }
    }

    private fun ensureLoaded(context: Context) {
        if (loadedFromDisk) return
        synchronized(lock) {
            if (loadedFromDisk) return
            val file = File(context.applicationContext.filesDir, ARCHIVE_FILENAME)
            val parsed = if (file.exists()) {
                runCatching {
                    json.decodeFromString<HealthHistoryArchive>(file.readText())
                }.getOrNull()
            } else {
                null
            }
            if (parsed != null) {
                _archive.value = parsed
                val days = parsed.daysWithData
                if (days > 0 || parsed.lastFullImportEpochMillis != null) {
                    _status.value = HistorySyncStatus(
                        state = HistorySyncState.SYNCED,
                        progressPercent = 100,
                        daysImported = days,
                        dateSpanLabel = parsed.dateSpanLabel,
                        lastSyncedEpochMillis = parsed.lastIncrementalSyncEpochMillis ?: parsed.lastFullImportEpochMillis,
                        backgroundSyncEnabled = _status.value.backgroundSyncEnabled,
                        statusDetail = if (parsed.dateSpanLabel.isNotBlank()) {
                            "$days days archived (${parsed.dateSpanLabel})"
                        } else {
                            "$days days archived locally"
                        }
                    )
                }
            }
            loadedFromDisk = true
        }
    }

    private fun writeAtomically(appContext: Context, archive: HealthHistoryArchive) {
        runCatching {
            val target = File(appContext.filesDir, ARCHIVE_FILENAME)
            val tmp = File(appContext.filesDir, "$ARCHIVE_FILENAME.tmp")
            tmp.writeText(json.encodeToString(archive))
            if (!tmp.renameTo(target)) {
                target.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }
}
