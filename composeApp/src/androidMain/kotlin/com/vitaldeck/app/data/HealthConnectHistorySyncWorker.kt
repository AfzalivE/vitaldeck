package com.vitaldeck.app.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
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
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.vitaldeck.app.MainActivity
import com.vitaldeck.app.domain.model.HistorySyncState
import com.vitaldeck.app.domain.model.HistorySyncStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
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
                    hasBgPerm = hasBgPerm,
                    isPeriodic = isPeriodic
                )
            } else {
                runIncrementalDeltaSync(
                    client = client,
                    dataSource = dataSource,
                    today = today,
                    zone = zone,
                    hasBgPerm = hasBgPerm,
                    isPeriodic = isPeriodic
                )
            }
            Result.success()
        } catch (ce: CancellationException) {
            throw ce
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
        } finally {
            // Hard safeguard: never leave the UI stuck in IMPORTING or SYNCING_DELTA if cancelled or stopped!
            val currentStatus = AndroidHistoryArchiveRepository.statusFlow(applicationContext).value
            if (currentStatus.isBusy) {
                val arch = AndroidHistoryArchiveRepository.getArchive(applicationContext)
                val totalDays = arch.daysWithData
                val span = arch.dateSpanLabel
                AndroidHistoryArchiveRepository.updateStatus(
                    HistorySyncStatus(
                        state = if (totalDays > 0) HistorySyncState.SYNCED else HistorySyncState.IDLE,
                        progressPercent = if (totalDays > 0) 100 else 0,
                        daysImported = totalDays,
                        dateSpanLabel = span,
                        lastSyncedEpochMillis = arch.lastIncrementalSyncEpochMillis ?: arch.lastFullImportEpochMillis,
                        backgroundSyncEnabled = hasBgPerm,
                        statusDetail = when {
                            totalDays > 0 && span.isNotBlank() -> "$totalDays days archived ($span)"
                            totalDays > 0 -> "$totalDays days archived locally"
                            else -> ""
                        }
                    )
                )
            }
        }
    }

    private suspend fun runChunkedBackfill(
        client: HealthConnectClient,
        dataSource: AndroidHealthConnectDataSource,
        today: LocalDate,
        hasHistoryPerm: Boolean,
        hasBgPerm: Boolean,
        isPeriodic: Boolean
    ) {
        if (!isPeriodic) {
            promoteOrUpdateForeground(
                title = "Importing Health History",
                detail = "Scanning Health Connect archive...",
                progressPct = 5,
                indeterminate = true,
                promote = true
            )
        }

        // Capture a ChangesToken BEFORE scanning so no record arriving mid-import is ever missed!
        val initialToken = withTimeoutOrNull(10_000L) { obtainChangesToken(client, grantedOnly = true) }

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
            if (isStopped) break
            val (chunkStart, chunkEnd) = range
            val pct = (((index).toFloat() / chunks.size.coerceAtLeast(1)) * 100f).toInt().coerceIn(5, 95)
            val yearRangeLabel = if (chunkStart.year == chunkEnd.year) {
                "${chunkStart.year}"
            } else {
                "${chunkStart.year} – ${chunkEnd.year}"
            }
            val daysSuffix = if (latestArchive.daysWithData > 0) " • ${latestArchive.daysWithData}d archived" else ""
            val detailText = "Importing $yearRangeLabel$daysSuffix"

            AndroidHistoryArchiveRepository.updateStatus(
                HistorySyncStatus(
                    state = HistorySyncState.IMPORTING,
                    progressPercent = pct,
                    daysImported = latestArchive.daysWithData,
                    dateSpanLabel = latestArchive.dateSpanLabel,
                    lastSyncedEpochMillis = latestArchive.lastIncrementalSyncEpochMillis,
                    backgroundSyncEnabled = hasBgPerm,
                    statusDetail = detailText
                )
            )
            if (!isPeriodic) {
                promoteOrUpdateForeground(
                    title = "Importing Health History ($pct%)",
                    detail = detailText,
                    progressPct = pct,
                    indeterminate = false,
                    promote = false
                )
            }

            val chunkMap = withTimeoutOrNull(45_000L) {
                dataSource.importDateRangeDays(client, chunkStart, chunkEnd)
            }.orEmpty()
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
        val doneDetail = when {
            totalDays > 0 && span.isNotBlank() -> "$totalDays days archived ($span)"
            totalDays > 0 -> "$totalDays days archived locally"
            else -> "Archive ready — waiting for Health Connect records"
        }
        AndroidHistoryArchiveRepository.updateStatus(
            HistorySyncStatus(
                state = HistorySyncState.SYNCED,
                progressPercent = 100,
                daysImported = totalDays,
                dateSpanLabel = span,
                lastSyncedEpochMillis = finalArchive.lastIncrementalSyncEpochMillis,
                backgroundSyncEnabled = hasBgPerm,
                statusDetail = doneDetail
            )
        )
        if (!isPeriodic && totalDays > 0) {
            postCompletionNotification(doneDetail)
        }
    }

    private suspend fun runIncrementalDeltaSync(
        client: HealthConnectClient,
        dataSource: AndroidHealthConnectDataSource,
        today: LocalDate,
        zone: ZoneId,
        hasBgPerm: Boolean,
        isPeriodic: Boolean
    ) {
        val currentArchive = AndroidHistoryArchiveRepository.getArchive(applicationContext)
        AndroidHistoryArchiveRepository.updateStatus(
            HistorySyncStatus(
                state = HistorySyncState.SYNCING_DELTA,
                progressPercent = 15,
                daysImported = currentArchive.daysWithData,
                dateSpanLabel = currentArchive.dateSpanLabel,
                lastSyncedEpochMillis = currentArchive.lastIncrementalSyncEpochMillis,
                backgroundSyncEnabled = hasBgPerm,
                statusDetail = "Checking recent Health Connect changes..."
            )
        )

        val savedToken = currentArchive.changesToken
        val datesToRefresh = mutableSetOf<LocalDate>()
        var nextToken: String? = savedToken
        var tokenExpired = savedToken.isNullOrBlank()

        if (!savedToken.isNullOrBlank()) {
            var tokenCursor: String = savedToken
            var pages = 0
            while (pages < 10 && !isStopped) {
                val response = withTimeoutOrNull(12_000L) {
                    runCatching { client.getChanges(tokenCursor) }.getOrNull()
                }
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
            if (pages >= 10) {
                // If huge backlog of change events accumulated, fast-forward token and refresh recent 14 days
                tokenExpired = true
            }
        }

        // Always keep today & yesterday fresh; if token expired, refresh the last 14 days cleanly.
        datesToRefresh.add(today)
        datesToRefresh.add(today.minusDays(1))
        if (tokenExpired) {
            for (d in 0L..13L) {
                datesToRefresh.add(today.minusDays(d))
            }
            nextToken = withTimeoutOrNull(10_000L) { obtainChangesToken(client, grantedOnly = true) }
        }

        // Keep incremental sync snappy: focus on changed dates within the last 60 days (Full Re-Import handles deep history)
        val deltaFloor = today.minusDays(60)
        val sortedDates = datesToRefresh.filter { !it.isAfter(today) && !it.isBefore(deltaFloor) }.sorted()
        val updatedDays = mutableMapOf<String, com.vitaldeck.app.domain.model.ArchivedDayMetrics>()
        if (sortedDates.isNotEmpty() && !isStopped) {
            var spanStart = sortedDates.first()
            var spanEnd = spanStart
            val spans = mutableListOf<Pair<LocalDate, LocalDate>>()
            for (d in sortedDates.drop(1)) {
                if (!d.isAfter(spanEnd.plusDays(3)) &&
                    java.time.temporal.ChronoUnit.DAYS.between(spanStart, d) <= 30
                ) {
                    spanEnd = d
                } else {
                    spans.add(spanStart to spanEnd)
                    spanStart = d
                    spanEnd = d
                }
            }
            spans.add(spanStart to spanEnd)

            spans.forEachIndexed { idx, (s, e) ->
                if (isStopped) return@forEachIndexed
                val pct = 35 + (((idx + 1).toFloat() / spans.size.coerceAtLeast(1)) * 55f).toInt().coerceIn(5, 60)
                AndroidHistoryArchiveRepository.updateStatus(
                    HistorySyncStatus(
                        state = HistorySyncState.SYNCING_DELTA,
                        progressPercent = pct,
                        daysImported = currentArchive.daysWithData,
                        dateSpanLabel = currentArchive.dateSpanLabel,
                        lastSyncedEpochMillis = currentArchive.lastIncrementalSyncEpochMillis,
                        backgroundSyncEnabled = hasBgPerm,
                        statusDetail = "Updating ${sortedDates.size} recent days..."
                    )
                )
                val imported = withTimeoutOrNull(25_000L) {
                    dataSource.importDateRangeDays(client, s, e)
                }.orEmpty()
                updatedDays.putAll(imported)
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

    override suspend fun getForegroundInfo(): ForegroundInfo = createForegroundInfo(
        title = "Importing Health History",
        detail = "Preparing Health Connect archive...",
        progressPct = 0,
        indeterminate = true
    )

    private suspend fun promoteOrUpdateForeground(
        title: String,
        detail: String,
        progressPct: Int,
        indeterminate: Boolean,
        promote: Boolean
    ) {
        val fgInfo = createForegroundInfo(title, detail, progressPct, indeterminate)
        if (promote) {
            // Bounded timeout ensures foreground promotion can NEVER deadlock the worker on Android 14/15
            withTimeoutOrNull(2_500L) {
                runCatching { setForeground(fgInfo) }
            }
        } else if (canPostNotifications()) {
            // Subsequent progress ticks update the active notification directly without suspending on WorkManager IPC
            runCatching {
                NotificationManagerCompat.from(applicationContext)
                    .notify(NOTIFICATION_ID_PROGRESS, fgInfo.notification)
            }
        }
    }

    private fun createForegroundInfo(
        title: String,
        detail: String,
        progressPct: Int,
        indeterminate: Boolean
    ): ForegroundInfo {
        ensureNotificationChannel()
        val notification = buildSyncNotification(title, detail, progressPct, indeterminate)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID_PROGRESS,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID_PROGRESS, notification)
        }
    }

    private fun buildSyncNotification(
        title: String,
        detail: String,
        progressPct: Int,
        indeterminate: Boolean
    ): Notification {
        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            101,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(title)
            .setContentText(detail)
            .setProgress(100, progressPct.coerceIn(0, 100), indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun postCompletionNotification(summaryText: String) {
        if (!canPostNotifications()) return
        ensureNotificationChannel()
        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            102,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle("Health History Archived")
            .setContentText(summaryText)
            .setAutoCancel(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()
        runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify(NOTIFICATION_ID_DONE, notification)
        }
    }

    private fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            applicationContext,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Health History Sync",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows progress while importing your Health Connect history archive in the background."
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val WORK_IMMEDIATE_IMPORT = "vitaldeck_hc_history_import"
        private const val WORK_PERIODIC_SYNC = "vitaldeck_hc_history_periodic_sync"
        private const val KEY_FORCE_FULL = "hc_force_full_backfill"
        private const val KEY_IS_PERIODIC = "hc_is_periodic"
        private const val CHANNEL_ID = "vitaldeck_history_sync"
        private const val NOTIFICATION_ID_PROGRESS = 4201
        private const val NOTIFICATION_ID_DONE = 4202

        fun enqueueImmediateImport(context: Context, forceFullRescan: Boolean = false) {
            val request = OneTimeWorkRequestBuilder<HealthConnectHistorySyncWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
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
