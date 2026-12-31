package com.vitaldeck.app.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.changes.DeletionChange
import androidx.health.connect.client.changes.UpsertionChange
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.ChangesTokenRequest
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.vitaldeck.app.domain.model.HistorySyncState
import com.vitaldeck.app.domain.model.HistorySyncStatus
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * WorkManager background worker that:
 * 1. Performs an automatic chunked multi-year Health Connect backfill into [AndroidHistoryArchiveRepository]
 *    (walking back 180 days per chunk up to 10 years when READ_HEALTH_DATA_HISTORY is granted,
 *    or 30 days otherwise, stopping early once 2 full consecutive empty years are reached).
 * 2. Runs periodic 6-hour incremental delta syncs via Health Connect's official ChangesToken API
 *    when READ_HEALTH_DATA_IN_BACKGROUND is granted (or when triggered in foreground).
 */
class HealthConnectHistorySyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val forceFull = inputData.getBoolean(KEY_FORCE_FULL, false)
        val isPeriodic = inputData.getBoolean(KEY_IS_PERIODIC, false)

        if (HealthConnectClient.getSdkStatus(applicationContext) != HealthConnectClient.SDK_AVAILABLE) {
            return Result.success()
        }
        val client = runCatching { HealthConnectClient.getOrCreate(applicationContext) }.getOrNull()
            ?: return Result.success()

        val granted = runCatching { client.permissionController.getGrantedPermissions() }
            .getOrDefault(emptySet())
        if (granted.none { it in AndroidHealthConnectDataSource.REQUIRED_PERMISSIONS }) {
            return Result.success()
        }

        val hasHistoryPerm = isFeatureAvailable(client, HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY)
            .let { available -> !available || HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY in granted }
        val hasBgPerm = isFeatureAvailable(client, HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND)
            .let { available -> !available || HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND in granted }

        // If this is a background periodic run and the user hasn't granted background read permission,
        // skip silently instead of throwing SecurityException in the background.
        if (isPeriodic && !hasBgPerm) {
            return Result.success()
        }

        val dataSource = AndroidHealthConnectDataSource(applicationContext) { emptySet() }
        val existingArchive = AndroidHistoryArchiveRepository.getArchive(applicationContext)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        return try {
            val needsFullBackfill = forceFull ||
                existingArchive.lastFullImportEpochMillis == null ||
                (hasHistoryPerm && existingArchive.daysWithData <= 32 && existingArchive.earliestDateIso == null)

            if (needsFullBackfill) {
                runChunkedBackfill(
                    client = client,
                    dataSource = dataSource,
                    today = today,
                    hasHistoryPerm = hasHistoryPerm,
                    hasBgPerm = hasBgPerm
                )
            } else {
                runIncrementalDeltaSync(
                    client = client,
                    dataSource = dataSource,
                    today = today,
                    zone = zone,
                    hasBgPerm = hasBgPerm
                )
            }
            Result.success()
        } catch (se: SecurityException) {
            // Can happen if OS transitions app to background mid-sync without READ_HEALTH_DATA_IN_BACKGROUND
            val arch = AndroidHistoryArchiveRepository.getArchive(applicationContext)
            AndroidHistoryArchiveRepository.updateStatus(
                HistorySyncStatus(
                    state = if (arch.daysWithData > 0) HistorySyncState.SYNCED else HistorySyncState.IDLE,
                    progressPercent = if (arch.daysWithData > 0) 100 else 0,
                    daysImported = arch.daysWithData,
                    dateSpanLabel = arch.dateSpanLabel,
                    lastSyncedEpochMillis = arch.lastIncrementalSyncEpochMillis ?: arch.lastFullImportEpochMillis,
                    backgroundSyncEnabled = hasBgPerm,
                    statusDetail = "Allow background Health Connect read for unattended sync"
                )
            )
            Result.success()
        } catch (t: Throwable) {
            val arch = AndroidHistoryArchiveRepository.getArchive(applicationContext)
            AndroidHistoryArchiveRepository.updateStatus(
                HistorySyncStatus(
                    state = HistorySyncState.ERROR,
                    progressPercent = 0,
                    daysImported = arch.daysWithData,
                    dateSpanLabel = arch.dateSpanLabel,
                    lastSyncedEpochMillis = arch.lastIncrementalSyncEpochMillis ?: arch.lastFullImportEpochMillis,
                    backgroundSyncEnabled = hasBgPerm,
                    statusDetail = t.message?.take(90) ?: "History sync paused — will retry"
                )
            )
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }

    private suspend fun runChunkedBackfill(
        client: HealthConnectClient,
        dataSource: AndroidHealthConnectDataSource,
        today: LocalDate,
        hasHistoryPerm: Boolean,
        hasBgPerm: Boolean
    ) {
        // Capture a ChangesToken BEFORE scanning so no record arriving mid-import is ever missed!
        val initialToken = obtainChangesToken(client, grantedOnly = true)

        val maxLookbackDays = if (hasHistoryPerm) 365L * 10L else 30L
        val earliestLimit = today.minusDays(maxLookbackDays).let { candidate ->
            val floor = LocalDate.of(2015, 1, 1)
            if (candidate.isBefore(floor)) floor else candidate
        }
        val chunkDays = if (hasHistoryPerm) 180L else 30L

        // Build contiguous chunks walking backward from today -> earliestLimit
        val chunks = mutableListOf<Pair<LocalDate, LocalDate>>()
        var cursorEnd = today
        while (!cursorEnd.isBefore(earliestLimit)) {
            val candidateStart = cursorEnd.minusDays(chunkDays - 1L)
            val chunkStart = if (candidateStart.isBefore(earliestLimit)) earliestLimit else candidateStart
            chunks.add(chunkStart to cursorEnd)
            cursorEnd = chunkStart.minusDays(1L)
        }

        var consecutiveEmptyChunks = 0
        var latestArchive = AndroidHistoryArchiveRepository.getArchive(applicationContext)

        for ((index, range) in chunks.withIndex()) {
            val (chunkStart, chunkEnd) = range
            val pct = (((index).toFloat() / chunks.size.coerceAtLeast(1)) * 100f).toInt().coerceIn(5, 95)
            AndroidHistoryArchiveRepository.updateStatus(
                HistorySyncStatus(
                    state = HistorySyncState.IMPORTING,
                    progressPercent = pct,
                    daysImported = latestArchive.daysWithData,
                    dateSpanLabel = latestArchive.dateSpanLabel,
                    lastSyncedEpochMillis = latestArchive.lastIncrementalSyncEpochMillis,
                    backgroundSyncEnabled = hasBgPerm,
                    statusDetail = "Importing ${chunkStart.year} – ${chunkEnd.year} in background..."
                )
            )

            val chunkMap = dataSource.importDateRangeDays(client, chunkStart, chunkEnd)
            val activeInChunk = chunkMap.values.count { it.hasAnyData() }

            if (activeInChunk == 0) {
                consecutiveEmptyChunks++
            } else {
                consecutiveEmptyChunks = 0
                latestArchive = AndroidHistoryArchiveRepository.mergeDaysAndPersist(
                    context = applicationContext,
                    newDays = chunkMap
                )
            }

            // Once we hit 2 full consecutive empty years (4 x 180-day chunks) after seeing data
            // (or after checking 2 years with nothing), stop early so import finishes in seconds!
            if (hasHistoryPerm && consecutiveEmptyChunks >= 4) {
                break
            }
        }

        val finalArchive = AndroidHistoryArchiveRepository.mergeDaysAndPersist(
            context = applicationContext,
            newDays = emptyMap(),
            changesToken = initialToken,
            markFullImportDone = true,
            markIncrementalDone = true
        )

        val totalDays = finalArchive.daysWithData
        val span = finalArchive.dateSpanLabel
        AndroidHistoryArchiveRepository.updateStatus(
            HistorySyncStatus(
                state = HistorySyncState.SYNCED,
                progressPercent = 100,
                daysImported = totalDays,
                dateSpanLabel = span,
                lastSyncedEpochMillis = finalArchive.lastIncrementalSyncEpochMillis,
                backgroundSyncEnabled = hasBgPerm,
                statusDetail = when {
                    totalDays > 0 && span.isNotBlank() -> "$totalDays days archived ($span)"
                    totalDays > 0 -> "$totalDays days archived locally"
                    else -> "Archive ready — waiting for Health Connect records"
                }
            )
        )
    }

    private suspend fun runIncrementalDeltaSync(
        client: HealthConnectClient,
        dataSource: AndroidHealthConnectDataSource,
        today: LocalDate,
        zone: ZoneId,
        hasBgPerm: Boolean
    ) {
        val currentArchive = AndroidHistoryArchiveRepository.getArchive(applicationContext)
        AndroidHistoryArchiveRepository.updateStatus(
            HistorySyncStatus(
                state = HistorySyncState.SYNCING_DELTA,
                progressPercent = 50,
                daysImported = currentArchive.daysWithData,
                dateSpanLabel = currentArchive.dateSpanLabel,
                lastSyncedEpochMillis = currentArchive.lastIncrementalSyncEpochMillis,
                backgroundSyncEnabled = hasBgPerm,
                statusDetail = "Syncing latest Health Connect changes..."
            )
        )

        val savedToken = currentArchive.changesToken
        val datesToRefresh = mutableSetOf<LocalDate>()
        var nextToken: String? = savedToken
        var tokenExpired = savedToken.isNullOrBlank()

        if (!savedToken.isNullOrBlank()) {
            var tokenCursor: String = savedToken
            var pages = 0
            while (pages < 25) {
                val response = runCatching { client.getChanges(tokenCursor) }.getOrNull()
                if (response == null || response.changesTokenExpired) {
                    tokenExpired = true
                    break
                }
                response.changes.forEach { change ->
                    when (change) {
                        is UpsertionChange -> {
                            when (val rec = change.record) {
                                is StepsRecord -> {
                                    datesToRefresh.add(rec.startTime.atZone(zone).toLocalDate())
                                    datesToRefresh.add(rec.endTime.atZone(zone).toLocalDate())
                                }
                                is ActiveCaloriesBurnedRecord -> {
                                    datesToRefresh.add(rec.startTime.atZone(zone).toLocalDate())
                                    datesToRefresh.add(rec.endTime.atZone(zone).toLocalDate())
                                }
                                is HeartRateRecord -> {
                                    datesToRefresh.add(rec.startTime.atZone(zone).toLocalDate())
                                    datesToRefresh.add(rec.endTime.atZone(zone).toLocalDate())
                                }
                                is SleepSessionRecord -> {
                                    datesToRefresh.add(rec.startTime.atZone(zone).toLocalDate())
                                    datesToRefresh.add(rec.endTime.atZone(zone).toLocalDate())
                                }
                                is ExerciseSessionRecord -> {
                                    datesToRefresh.add(rec.startTime.atZone(zone).toLocalDate())
                                    datesToRefresh.add(rec.endTime.atZone(zone).toLocalDate())
                                }
                                is RestingHeartRateRecord -> {
                                    datesToRefresh.add(rec.time.atZone(zone).toLocalDate())
                                }
                                is HeartRateVariabilityRmssdRecord -> {
                                    datesToRefresh.add(rec.time.atZone(zone).toLocalDate())
                                }
                                is OxygenSaturationRecord -> {
                                    datesToRefresh.add(rec.time.atZone(zone).toLocalDate())
                                }
                                is WeightRecord -> {
                                    datesToRefresh.add(rec.time.atZone(zone).toLocalDate())
                                }
                            }
                        }
                        is DeletionChange -> {
                            datesToRefresh.add(today)
                            datesToRefresh.add(today.minusDays(1))
                        }
                    }
                }
                tokenCursor = response.nextChangesToken
                nextToken = tokenCursor
                pages++
                if (!response.hasMore) break
            }
        }

        // Always keep today & yesterday fresh; if token expired, refresh the last 14 days cleanly.
        datesToRefresh.add(today)
        datesToRefresh.add(today.minusDays(1))
        if (tokenExpired) {
            for (d in 0L..13L) {
                datesToRefresh.add(today.minusDays(d))
            }
            nextToken = obtainChangesToken(client, grantedOnly = true)
        }

        // Coalesce affected dates into contiguous spans (at most 30 days per batch) for minimal IPC
        val sortedDates = datesToRefresh.filter { !it.isAfter(today) }.sorted()
        val updatedDays = mutableMapOf<String, com.vitaldeck.app.domain.model.ArchivedDayMetrics>()
        if (sortedDates.isNotEmpty()) {
            var spanStart = sortedDates.first()
            var spanEnd = spanStart
            val spans = mutableListOf<Pair<LocalDate, LocalDate>>()
            for (d in sortedDates.drop(1)) {
                if (!d.isAfter(spanEnd.plusDays(3)) &&
                    java.time.temporal.ChronoUnit.DAYS.between(spanStart, d) <= 45
                ) {
                    spanEnd = d
                } else {
                    spans.add(spanStart to spanEnd)
                    spanStart = d
                    spanEnd = d
                }
            }
            spans.add(spanStart to spanEnd)

            for ((s, e) in spans) {
                updatedDays.putAll(dataSource.importDateRangeDays(client, s, e))
            }
        }

        val finalArchive = AndroidHistoryArchiveRepository.mergeDaysAndPersist(
            context = applicationContext,
            newDays = updatedDays,
            changesToken = nextToken,
            markIncrementalDone = true
        )

        val totalDays = finalArchive.daysWithData
        val span = finalArchive.dateSpanLabel
        AndroidHistoryArchiveRepository.updateStatus(
            HistorySyncStatus(
                state = HistorySyncState.SYNCED,
                progressPercent = 100,
                daysImported = totalDays,
                dateSpanLabel = span,
                lastSyncedEpochMillis = finalArchive.lastIncrementalSyncEpochMillis,
                backgroundSyncEnabled = hasBgPerm,
                statusDetail = if (span.isNotBlank()) {
                    "$totalDays days archived ($span)"
                } else {
                    "$totalDays days archived locally"
                }
            )
        )
    }

    private suspend fun obtainChangesToken(
        client: HealthConnectClient,
        grantedOnly: Boolean
    ): String? = runCatching {
        val granted = if (grantedOnly) {
            client.permissionController.getGrantedPermissions()
        } else {
            emptySet()
        }
        val candidates = listOf(
            StepsRecord::class,
            ActiveCaloriesBurnedRecord::class,
            HeartRateRecord::class,
            RestingHeartRateRecord::class,
            HeartRateVariabilityRmssdRecord::class,
            SleepSessionRecord::class,
            OxygenSaturationRecord::class,
            WeightRecord::class,
            ExerciseSessionRecord::class
        )
        val allowed = if (grantedOnly) {
            candidates.filter { HealthPermission.getReadPermission(it) in granted }.toSet()
        } else {
            candidates.toSet()
        }
        if (allowed.isEmpty()) return@runCatching null
        client.getChangesToken(ChangesTokenRequest(recordTypes = allowed))
    }.getOrNull()

    private fun isFeatureAvailable(client: HealthConnectClient, feature: Int): Boolean = runCatching {
        client.features.getFeatureStatus(feature) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
    }.getOrDefault(false)

    companion object {
        private const val WORK_IMMEDIATE_IMPORT = "vitaldeck_hc_history_import"
        private const val WORK_PERIODIC_SYNC = "vitaldeck_hc_history_periodic_sync"
        private const val KEY_FORCE_FULL = "hc_force_full_backfill"
        private const val KEY_IS_PERIODIC = "hc_is_periodic"

        fun enqueueImmediateImport(context: Context, forceFullRescan: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<HealthConnectHistorySyncWorker>()
                .setInputData(
                    workDataOf(
                        KEY_FORCE_FULL to forceFullRescan,
                        KEY_IS_PERIODIC to false
                    )
                )
                .build()
            val policy = if (forceFullRescan) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(WORK_IMMEDIATE_IMPORT, policy, request)
        }

        fun schedulePeriodicSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<HealthConnectHistorySyncWorker>(
                6L,
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .setInputData(
                    workDataOf(
                        KEY_FORCE_FULL to false,
                        KEY_IS_PERIODIC to true
                    )
                )
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(
                    WORK_PERIODIC_SYNC,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
        }
    }
}
