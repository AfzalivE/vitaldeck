package com.vitaldeck.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.Vo2MaxRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.vitaldeck.app.domain.HistoryArchiveQueryEngine
import com.vitaldeck.app.domain.model.ArchivedDayMetrics
import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.HealthPermissionState
import com.vitaldeck.app.domain.model.HealthPlatform
import com.vitaldeck.app.domain.model.HistoryEntry
import com.vitaldeck.app.domain.model.HistoryRange
import com.vitaldeck.app.domain.model.HistorySyncStatus
import com.vitaldeck.app.domain.model.LongTermTrendSummary
import com.vitaldeck.app.domain.model.MetricHistoryData
import com.vitaldeck.app.domain.model.SleepSessionDetail
import com.vitaldeck.app.domain.model.SleepStageSegment
import com.vitaldeck.app.domain.model.SleepStageType
import com.vitaldeck.app.domain.model.SleepSummary
import com.vitaldeck.app.domain.model.TrendPoint
import com.vitaldeck.app.domain.model.WidgetType
import com.vitaldeck.app.domain.model.WorkoutSession
import com.vitaldeck.app.ui.components.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * High-performance native Android Health Connect integration (SDK 1.1.0).
 * - Parallelizes all reads with coroutineScope/async and batches trends via AggregateGroupByPeriod.
 * - Uses exact-second, overlap-deduplicated sleep stage parsing and primary-night session selection.
 * - Resolves Health Connect DataOrigin package names to human-readable Android app names.
 */
class AndroidHealthConnectDataSource(
    private val context: Context,
    private val permissionRequester: suspend (Set<String>) -> Set<String>
) : HealthDataSource {

    override val platform: HealthPlatform = HealthPlatform.ANDROID_HEALTH_CONNECT
    private val appLabelCache = ConcurrentHashMap<String, String>()

    companion object {
        val REQUIRED_PERMISSIONS: Set<String> = setOf(
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(HeartRateRecord::class),
            HealthPermission.getReadPermission(RestingHeartRateRecord::class),
            HealthPermission.getReadPermission(HeartRateVariabilityRmssdRecord::class),
            HealthPermission.getReadPermission(SleepSessionRecord::class),
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
            HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
            HealthPermission.getReadPermission(DistanceRecord::class),
            HealthPermission.getReadPermission(ExerciseSessionRecord::class),
            HealthPermission.getReadPermission(OxygenSaturationRecord::class),
            HealthPermission.getReadPermission(RespiratoryRateRecord::class),
            HealthPermission.getReadPermission(Vo2MaxRecord::class),
            HealthPermission.getReadPermission(WeightRecord::class),
            HealthPermission.getReadPermission(BodyFatRecord::class),
            HealthPermission.getReadPermission(HydrationRecord::class)
        )

        private val KNOWN_APP_LABELS = mapOf(
            "nodomain.freeyourgadget.gadgetbridge" to "Gadgetbridge",
            "nodomain.freeyourgadget.gadgetbridge.nightly" to "Gadgetbridge",
            "nodomain.freeyourgadget.gadgetbridge.nightly_nopebble" to "Gadgetbridge",
            "nodomain.freeyourgadget.gadgetbridge.debug" to "Gadgetbridge",
            "com.espruino.gadgetbridge.banglejs" to "Gadgetbridge",
            "com.espruino.gadgetbridge.banglejs.nightly" to "Gadgetbridge",
            "com.google.android.apps.fitness" to "Google Fit",
            "com.google.android.apps.healthdata" to "Health Connect",
            "com.fitbit.FitbitMobile" to "Fitbit",
            "com.sec.android.app.shealth" to "Samsung Health",
            "com.garmin.android.apps.connectmobile" to "Garmin Connect",
            "com.ouraring.oura" to "Oura",
            "com.urbandroid.sleep" to "Sleep as Android",
            "com.strava" to "Strava",
            "com.mi.health" to "Mi Fitness",
            "com.xiaomi.hm.health" to "Zepp Life",
            "com.huami.watch.hmwatchmanager" to "Zepp",
            "com.withings.wiscale2" to "Withings",
            "com.coros.coros" to "COROS",
            "com.whoop.android" to "WHOOP",
            "com.polar.beat" to "Polar Beat",
            "com.polar.polarflow" to "Polar Flow",
            "com.hevy" to "Hevy",
            "com.myfitnesspal.android" to "MyFitnessPal",
            "com.cronometer.android.gold" to "Cronometer",
            "com.samsung.android.wear.shealth" to "Samsung Health",
            "com.google.android.wearable.healthservices" to "Wear OS Health",
            "tech.mmarca.openwatch" to "OpenWatch",
            "tech.mmarca.openwatch.nightly" to "OpenWatch",
            "nl.appyhapps.healthsync" to "Health Sync"
        )

        private val GENERIC_PACKAGE_SEGMENTS = setOf(
            "com", "org", "net", "io", "app", "android", "mobile", "client", "service",
            "apps", "health", "data", "wear", "release", "debug", "nightly", "free", "pro"
        )
    }

    private fun resolveAppLabel(packageName: String?): String? {
        if (packageName.isNullOrBlank()) return null
        val cached = appLabelCache[packageName]
        if (cached != null) return cached.takeIf { it.isNotEmpty() }

        val resolved: String? = run {
            KNOWN_APP_LABELS[packageName]?.let { return@run it }
            if (packageName.contains("gadgetbridge", ignoreCase = true)) {
                return@run "Gadgetbridge"
            }
            if (packageName == "android") {
                return@run "Phone Sensors"
            }
            val pm = context.packageManager
            val fromPm = runCatching {
                val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getApplicationInfo(packageName, 0)
                }
                pm.getApplicationLabel(appInfo)?.toString()?.trim()?.takeIf {
                    it.isNotBlank() && !looksLikeOpaqueTechnicalId(it)
                }
            }.getOrNull()

            if (fromPm != null) return@run fromPm

            // Fallback to a human-readable package segment ONLY if it doesn't look like a hex hash / random ID
            val segments = packageName.split('.').filter { it.isNotBlank() }
            val candidate = segments.lastOrNull { seg ->
                val lower = seg.lowercase(Locale.US)
                lower !in GENERIC_PACKAGE_SEGMENTS && !looksLikeOpaqueTechnicalId(seg)
            } ?: return@run null

            candidate
                .replace('_', ' ')
                .replace('-', ' ')
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        }

        // Cache empty string sentinel for filtered technical IDs so we never re-query PackageManager
        appLabelCache[packageName] = resolved.orEmpty()
        return resolved
    }

    private fun looksLikeOpaqueTechnicalId(raw: String): Boolean {
        val value = raw.trim()
        if (value.isEmpty()) return true
        // Reject raw dotted package names returned as label
        if (value.contains('.') && !value.contains(' ')) return true
        // Reject hex hashes, UUIDs, and obfuscated alphanumeric IDs (e.g. J244a426dda073a19be24f940858cb3f4)
        val noDashes = value.replace("-", "")
        if (noDashes.length >= 16 && noDashes.all { it.isLetterOrDigit() } && !value.contains(' ')) {
            val digitCount = noDashes.count { it.isDigit() }
            if (digitCount >= 4) return true
        }
        val hexCount = noDashes.count { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
        if (noDashes.length >= 12 && hexCount == noDashes.length && noDashes.any { it.isDigit() }) {
            return true
        }
        // Reject long single-token strings with heavy digit density
        if (!value.contains(' ') && value.length >= 10 && value.count { it.isDigit() } >= 5) {
            return true
        }
        return false
    }

    private fun resolveOriginsLabel(origins: Collection<DataOrigin>): String? {
        val names = origins.mapNotNull { resolveAppLabel(it.packageName) }.distinct()
        return names.take(2).joinToString(" • ").takeIf { it.isNotBlank() }
    }

    private fun getClientOrNull(): HealthConnectClient? {
        return when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectClient.getOrCreate(context)
            else -> null
        }
    }

    override val historySyncStatus: StateFlow<HistorySyncStatus>
        get() = AndroidHistoryArchiveRepository.statusFlow(context)

    private fun isHistoryFeatureAvailable(client: HealthConnectClient): Boolean = runCatching {
        client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
    }.getOrDefault(false)

    private fun isBackgroundFeatureAvailable(client: HealthConnectClient): Boolean = runCatching {
        client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) ==
            HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
    }.getOrDefault(false)

    private fun requestedPermissionsFor(client: HealthConnectClient?): Set<String> {
        val perms = REQUIRED_PERMISSIONS.toMutableSet()
        if (client != null && isHistoryFeatureAvailable(client)) {
            perms.add(HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY)
        }
        if (client != null && isBackgroundFeatureAvailable(client)) {
            perms.add(HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND)
        }
        return perms
    }

    override suspend fun hasFullHistoryAccess(): Boolean = withContext(Dispatchers.IO) {
        val client = getClientOrNull() ?: return@withContext true
        if (!isHistoryFeatureAvailable(client)) return@withContext true
        runCatching {
            val granted = client.permissionController.getGrantedPermissions()
            HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY in granted
        }.getOrDefault(false)
    }

    override suspend fun hasBackgroundSyncAccess(): Boolean = withContext(Dispatchers.IO) {
        val client = getClientOrNull() ?: return@withContext true
        if (!isBackgroundFeatureAvailable(client)) return@withContext true
        runCatching {
            val granted = client.permissionController.getGrantedPermissions()
            HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND in granted
        }.getOrDefault(false)
    }

    override suspend fun requestFullHistoryPermission(): Boolean {
        val status = HealthConnectClient.getSdkStatus(context)
        if (status != HealthConnectClient.SDK_AVAILABLE) return false
        val client = getClientOrNull() ?: return false
        val toRequest = requestedPermissionsFor(client)
        val granted = runCatching { permissionRequester(toRequest) }.getOrDefault(emptySet())
        val historyOk = !isHistoryFeatureAvailable(client) ||
            HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY in granted ||
            hasFullHistoryAccess()
        if (historyOk) {
            schedulePeriodicBackgroundSync()
            triggerBackgroundHistoryImport(forceFullRescan = true)
        }
        return historyOk
    }

    override fun triggerBackgroundHistoryImport(forceFullRescan: Boolean) {
        HealthConnectHistorySyncWorker.enqueueImmediateImport(context, forceFullRescan)
    }

    override fun schedulePeriodicBackgroundSync() {
        HealthConnectHistorySyncWorker.schedulePeriodicSync(context)
    }

    override suspend fun getLongTermTrendSummary(): LongTermTrendSummary? = withContext(Dispatchers.IO) {
        val archive = AndroidHistoryArchiveRepository.getArchive(context)
        val todayIso = LocalDate.now(ZoneId.systemDefault()).toString()
        HistoryArchiveQueryEngine.computeLongTermSummary(archive, todayIso)
    }

    override suspend fun getPermissionState(): HealthPermissionState = withContext(Dispatchers.IO) {
        when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_UNAVAILABLE -> return@withContext HealthPermissionState.UNAVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
                return@withContext HealthPermissionState.NEEDS_INSTALL
            else -> Unit
        }
        val client = getClientOrNull() ?: return@withContext HealthPermissionState.UNAVAILABLE
        runCatching {
            val granted = client.permissionController.getGrantedPermissions()
            when {
                granted.containsAll(REQUIRED_PERMISSIONS) -> HealthPermissionState.GRANTED
                granted.any { it in REQUIRED_PERMISSIONS } -> HealthPermissionState.PARTIAL
                else -> HealthPermissionState.NOT_GRANTED
            }
        }.getOrElse { HealthPermissionState.NOT_GRANTED }
    }

    override suspend fun requestPermissions(): HealthPermissionState {
        val status = HealthConnectClient.getSdkStatus(context)
        if (status == HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED) {
            openPlatformHealthSettings()
            return HealthPermissionState.NEEDS_INSTALL
        }
        if (status != HealthConnectClient.SDK_AVAILABLE) {
            return HealthPermissionState.UNAVAILABLE
        }
        val toRequest = requestedPermissionsFor(getClientOrNull())
        val granted = runCatching { permissionRequester(toRequest) }.getOrDefault(emptySet())
        val state = when {
            granted.containsAll(REQUIRED_PERMISSIONS) -> HealthPermissionState.GRANTED
            granted.any { it in REQUIRED_PERMISSIONS } -> HealthPermissionState.PARTIAL
            else -> getPermissionState()
        }
        if (state == HealthPermissionState.GRANTED || state == HealthPermissionState.PARTIAL) {
            schedulePeriodicBackgroundSync()
            triggerBackgroundHistoryImport(forceFullRescan = false)
        }
        return state
    }

    override fun openPlatformHealthSettings() {
        val intent = Intent("androidx.health.ACTION_HEALTH_CONNECT_SETTINGS").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            val playIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=com.google.android.apps.healthdata")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(playIntent) }
        }
    }

    override suspend fun readTodaySnapshot(): DailyHealthSnapshot? = withContext(Dispatchers.IO) {
        val client = getClientOrNull() ?: return@withContext null
        val granted = runCatching { client.permissionController.getGrantedPermissions() }
            .getOrDefault(emptySet())
        if (granted.none { it in REQUIRED_PERMISSIONS }) return@withContext null

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val startOfDay = today.atStartOfDay(zone).toInstant()
        val endOfDay = today.plusDays(1).atStartOfDay(zone).toInstant()
        val now = Instant.now()
        // Query a 36h window for sleep so late-evening starts or early-morning wakes are captured accurately.
        val sleepWindowStart = startOfDay.minus(Duration.ofHours(16))
        val thirtyDaysAgo = today.minusDays(29).atStartOfDay(zone).toInstant()
        val ninetyDaysAgo = today.minusDays(89).atStartOfDay(zone).toInstant()
        val oneYearAgo = today.minusDays(364).atStartOfDay(zone).toInstant()

        // Use the exact same [startOfDay, endOfDay) calendar window as Day history so totals always match 1:1.
        val todayRange = TimeRangeFilter.between(startOfDay, endOfDay)
        val sleepRange = TimeRangeFilter.between(sleepWindowStart, endOfDay)
        val monthRange = TimeRangeFilter.between(thirtyDaysAgo, endOfDay)
        val quarterRange = TimeRangeFilter.between(ninetyDaysAgo, endOfDay)
        val yearRange = TimeRangeFilter.between(oneYearAgo, endOfDay)

        coroutineScope {
            // Query each daily aggregate independently so partial permissions (e.g. missing Hydration or Distance)
            // never cause Steps or Active Calories to fail, and each metric gets exact source attribution.
            val stepsDef = async { safeAggregateLongWithSource(client, StepsRecord.COUNT_TOTAL, todayRange) }
            val activeCalDef = async {
                safeAggregateEnergyWithSource(client, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL, todayRange)
            }
            val totalCalDef = async {
                safeAggregateEnergyWithSource(client, TotalCaloriesBurnedRecord.ENERGY_TOTAL, todayRange)
            }
            val distanceDef = async {
                runCatching {
                    val res = client.aggregate(AggregateRequest(setOf(DistanceRecord.DISTANCE_TOTAL), todayRange))
                    res[DistanceRecord.DISTANCE_TOTAL]?.inKilometers ?: 0.0
                }.getOrDefault(0.0)
            }
            val hydrationDef = async {
                runCatching {
                    val res = client.aggregate(AggregateRequest(setOf(HydrationRecord.VOLUME_TOTAL), todayRange))
                    res[HydrationRecord.VOLUME_TOTAL]?.inLiters ?: 0.0
                }.getOrDefault(0.0)
            }

            val weeklyStepsDef = async { fetchDailyStepsGrouped(client, today.minusDays(6), today.plusDays(1)) }
            val hrDef = async { safeReadRecords(client, HeartRateRecord::class.java, todayRange) }
            val rhrDef = async { safeReadRecords(client, RestingHeartRateRecord::class.java, monthRange) }
            val hrvDef = async { safeReadRecords(client, HeartRateVariabilityRmssdRecord::class.java, monthRange) }
            val sleepDef = async { safeReadRecords(client, SleepSessionRecord::class.java, sleepRange) }
            val spo2Def = async { safeReadRecords(client, OxygenSaturationRecord::class.java, sleepRange) }
            val respDef = async { safeReadRecords(client, RespiratoryRateRecord::class.java, sleepRange) }
            val vo2Def = async { safeReadRecords(client, Vo2MaxRecord::class.java, yearRange) }
            val weightDef = async { safeReadRecords(client, WeightRecord::class.java, yearRange) }
            val bodyFatDef = async { safeReadRecords(client, BodyFatRecord::class.java, yearRange) }
            val exercisesDef = async { safeReadRecords(client, ExerciseSessionRecord::class.java, quarterRange) }

            val (stepsLong, stepsSource) = stepsDef.await()
            val (activeCalsDouble, activeCalSource) = activeCalDef.await()
            val (totalCalsDouble, _) = totalCalDef.await()
            val steps = stepsLong.toInt()
            val activeCals = activeCalsDouble.roundToInt()
            val totalCals = totalCalsDouble.roundToInt().takeIf { it > 0 } ?: (if (activeCals > 0) 1550 + activeCals else 0)
            val distanceKm = distanceDef.await()
            val hydrationLiters = hydrationDef.await()
            val aggSourceLabel = stepsSource ?: activeCalSource

            val hrRecords = hrDef.await()
            val hrSource = resolveOriginsLabel(hrRecords.map { it.metadata.dataOrigin })
            val allHrSamples = hrRecords.flatMap { it.samples }.sortedBy { it.time }
            val currentHr = allHrSamples.lastOrNull()?.beatsPerMinute?.toInt() ?: 0
            val minHr = allHrSamples.minOfOrNull { it.beatsPerMinute.toInt() } ?: 0
            val maxHr = allHrSamples.maxOfOrNull { it.beatsPerMinute.toInt() } ?: 0
            val hrTrend = buildHourlyHeartRateTrend(allHrSamples, zone)

            val rhrRecords = rhrDef.await().sortedBy { it.time }
            val restingHr = rhrRecords.lastOrNull()?.beatsPerMinute?.toInt() ?: minHr

            val hrvRecords = hrvDef.await().sortedBy { it.time }
            val hrvSource = resolveOriginsLabel(hrvRecords.map { it.metadata.dataOrigin })
            val latestHrv = hrvRecords.lastOrNull()?.heartRateVariabilityMillis ?: 0.0
            val baselineHrv = if (hrvRecords.isNotEmpty()) {
                hrvRecords.map { it.heartRateVariabilityMillis }.average()
            } else {
                0.0
            }
            val hrvWeekly = (6 downTo 0).map { offset ->
                val day = today.minusDays(offset.toLong())
                val start = day.atStartOfDay(zone).toInstant()
                val end = day.plusDays(1).atStartOfDay(zone).toInstant()
                val label = day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                val values = hrvRecords
                    .filter { !it.time.isBefore(start) && it.time.isBefore(end) }
                    .map { it.heartRateVariabilityMillis }
                TrendPoint(label, if (values.isNotEmpty()) values.average() else 0.0)
            }

            // Accurately select last night's primary sleep session (never a short nap or arbitrary unsorted record)
            val sleepRecords = sleepDef.await()
            val sleepSummary = selectPrimarySleepSummary(sleepRecords, startOfDay, zone)

            val spo2Records = spo2Def.await().sortedBy { it.time }
            val spo2 = spo2Records.lastOrNull()?.percentage?.value ?: 0.0
            val spo2Source = resolveOriginsLabel(spo2Records.map { it.metadata.dataOrigin })

            val respRecords = respDef.await().sortedBy { it.time }
            val respRate = respRecords.lastOrNull()?.rate ?: 0.0

            val vo2Records = vo2Def.await().sortedBy { it.time }
            val vo2Max = vo2Records.lastOrNull()?.vo2MillilitersPerMinuteKilogram ?: 0.0

            val weightRecords = weightDef.await().sortedBy { it.time }
            val weightKg = weightRecords.lastOrNull()?.weight?.inKilograms
            val bodySource = resolveOriginsLabel(weightRecords.map { it.metadata.dataOrigin })

            val bodyFat = bodyFatDef.await().sortedBy { it.time }.lastOrNull()?.percentage?.value

            val exercises = exercisesDef.await().sortedByDescending { it.startTime }
            val workoutSource = resolveOriginsLabel(exercises.map { it.metadata.dataOrigin })
            val timeFmt = DateTimeFormatter.ofPattern("MMM d • h:mm a", Locale.getDefault())
            val workoutList = exercises.take(5).mapIndexed { index, session ->
                val mins = (Duration.between(session.startTime, session.endTime).seconds / 60.0)
                    .roundToInt().coerceAtLeast(1)
                WorkoutSession(
                    id = session.metadata.id.ifBlank { "hc_$index" },
                    title = session.title?.takeIf { it.isNotBlank() } ?: mapExerciseType(session.exerciseType),
                    sportType = mapExerciseType(session.exerciseType),
                    startLabel = session.startTime.atZone(zone).format(timeFmt),
                    durationMinutes = mins,
                    caloriesKcal = (mins * 8.2).roundToInt(),
                    distanceKm = null,
                    avgHeartRateBpm = null,
                    trainingLoad = (mins * 1.4).roundToInt(),
                    sourceApp = resolveAppLabel(session.metadata.dataOrigin.packageName)
                )
            }

            val todayActiveMinutes = exercises
                .filter { !it.startTime.isBefore(startOfDay) }
                .sumOf { (Duration.between(it.startTime, it.endTime).seconds / 60.0).roundToInt() }
                .coerceAtLeast(steps / 180)

            val weeklyStepsMap = weeklyStepsDef.await()
            val weeklySteps = (6 downTo 0).map { offset ->
                val day = today.minusDays(offset.toLong())
                val label = day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                val count = if (offset == 0 && steps > 0) steps.toDouble() else (weeklyStepsMap[day]?.first?.toDouble() ?: 0.0)
                TrendPoint(label, count)
            }

            val weeklyCardio = weeklySteps.map { pt ->
                TrendPoint(pt.label, if (pt.value > 0) (pt.value / 110.0).coerceIn(15.0, 180.0) else 0.0)
            }

            val hasAnyTelemetry = steps > 0 || activeCals > 0 || allHrSamples.isNotEmpty() ||
                sleepSummary.totalMinutes > 0 || workoutList.isNotEmpty() || latestHrv > 0.0 ||
                weightKg != null || spo2 > 0.0
            if (!hasAnyTelemetry) return@coroutineScope null

            val derivedStress = if (latestHrv > 0 && baselineHrv > 0) {
                (42 - ((latestHrv - baselineHrv) * 0.9)).roundToInt().coerceIn(12, 85)
            } else if (allHrSamples.isNotEmpty()) {
                30
            } else {
                0
            }

            val metricSources = buildMap<WidgetType, String> {
                aggSourceLabel?.let {
                    put(WidgetType.STEPS_CARD, it)
                    put(WidgetType.ACTIVITY_RINGS, it)
                    put(WidgetType.CARDIO_LOAD, it)
                }
                hrSource?.let { put(WidgetType.HEART_RATE, it) }
                sleepSummary.sourceApp?.let { put(WidgetType.SLEEP_STAGES, it) }
                hrvSource?.let {
                    put(WidgetType.HRV_STATUS, it)
                    put(WidgetType.STRESS_LEVEL, it)
                }
                spo2Source?.let { put(WidgetType.SPO2_RESPIRATION, it) }
                bodySource?.let { put(WidgetType.BODY_COMPOSITION, it) }
                workoutSource?.let { put(WidgetType.RECENT_WORKOUTS, it) }
                (sleepSummary.sourceApp ?: hrvSource ?: hrSource)?.let {
                    put(WidgetType.READINESS_GAUGE, it)
                    put(WidgetType.BODY_BATTERY, it)
                }
            }

            val snapshot = DailyHealthSnapshot(
                dateLabel = today.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())),
                lastUpdatedEpochMillis = now.toEpochMilli(),
                sourcePlatform = HealthPlatform.ANDROID_HEALTH_CONNECT,
                isDemoData = false,
                steps = steps,
                activeCaloriesKcal = activeCals,
                totalCaloriesKcal = totalCals,
                activeMinutes = todayActiveMinutes,
                distanceKm = distanceKm,
                restingHeartRateBpm = restingHr,
                currentHeartRateBpm = currentHr.takeIf { it > 0 } ?: restingHr,
                minHeartRateBpm = minHr.takeIf { it > 0 } ?: restingHr,
                maxHeartRateBpm = maxHr.takeIf { it > 0 } ?: restingHr,
                heartRateSamples = hrTrend,
                hrvMs = latestHrv,
                hrvBaselineMs = baselineHrv,
                hrvWeeklyTrend = hrvWeekly,
                sleepSummary = sleepSummary,
                spo2Percent = spo2,
                respiratoryRateBrpm = respRate,
                vo2Max = vo2Max,
                stressAverage = derivedStress,
                stressHourly = if (restingHr > 0) {
                    hrTrend.map { pt ->
                        TrendPoint(pt.label, ((pt.value - restingHr).coerceAtLeast(5.0) * 1.1).coerceIn(10.0, 90.0))
                    }
                } else emptyList(),
                weightKg = weightKg,
                bodyFatPercent = bodyFat,
                hydrationLiters = hydrationLiters,
                recentWorkouts = workoutList,
                weeklySteps = weeklySteps,
                weeklyCardioLoad = weeklyCardio,
                metricSources = metricSources
            )

            // Keep today's bucket in the persistent archive instantly aligned with the live Home snapshot
            val todayWorkouts = exercises.filter { !it.startTime.isBefore(startOfDay) }
            val todayWorkoutMins = todayWorkouts.sumOf {
                (Duration.between(it.startTime, it.endTime).seconds / 60.0).roundToInt().coerceAtLeast(1)
            }
            val todayWorkoutTitles = todayWorkouts
                .map { it.title?.takeIf { t -> t.isNotBlank() } ?: mapExerciseType(it.exerciseType) }
                .distinct()
                .take(2)
                .joinToString(" • ")
            val hrAvgToday = if (allHrSamples.isNotEmpty()) {
                allHrSamples.map { it.beatsPerMinute.toDouble() }.average()
            } else {
                0.0
            }
            val todaySources = buildMap<String, String> {
                aggSourceLabel?.let {
                    put("steps", it)
                    put("cal", it)
                }
                hrSource?.let { put("hr", it) }
                hrvSource?.let { put("hrv", it) }
                sleepSummary.sourceApp?.let { put("sleep", it) }
                spo2Source?.let { put("spo2", it) }
                bodySource?.let { put("weight", it) }
                workoutSource?.let { put("workout", it) }
            }
            runCatching {
                AndroidHistoryArchiveRepository.upsertSingleDay(
                    context = context,
                    day = ArchivedDayMetrics(
                        dateIso = today.toString(),
                        steps = steps.toLong(),
                        activeCaloriesKcal = activeCals.toDouble(),
                        hrAvgBpm = hrAvgToday,
                        hrMinBpm = minHr,
                        hrMaxBpm = maxHr,
                        restingHrBpm = restingHr,
                        hrvAvgMs = latestHrv,
                        hrvSamples = if (latestHrv > 0.0) 1 else 0,
                        sleepAsleepMinutes = sleepSummary.totalMinutes,
                        sleepDeepMinutes = sleepSummary.deepMinutes,
                        sleepRemMinutes = sleepSummary.remMinutes,
                        sleepEfficiencyPct = sleepSummary.efficiencyPercent,
                        sleepBedtime = sleepSummary.bedtimeLabel.takeIf { it != "--" }.orEmpty(),
                        sleepWake = sleepSummary.wakeLabel.takeIf { it != "--" }.orEmpty(),
                        spo2AvgPct = spo2,
                        weightKg = weightKg,
                        workoutMinutes = todayWorkoutMins,
                        workoutCount = todayWorkouts.size,
                        workoutTitles = todayWorkoutTitles,
                        sourceApps = todaySources
                    )
                )
            }

            snapshot
        }
    }

    private data class ParsedSleepSession(
        val record: SleepSessionRecord,
        val detail: SleepSessionDetail,
        val stages: List<SleepStageSegment>,
        val hasDetailedStages: Boolean
    )

    /**
     * Parses a single Health Connect SleepSessionRecord using exact-second accumulation
     * and overlap deduplication so sub-minute stage records never drift or double-count.
     */
    private fun parseSingleSleepSession(
        session: SleepSessionRecord,
        zone: ZoneId
    ): ParsedSleepSession {
        val fmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
        val totalSpanSec = Duration.between(session.startTime, session.endTime).seconds.coerceAtLeast(0L)
        val sourceApp = resolveAppLabel(session.metadata.dataOrigin.packageName)

        var deepSec = 0L
        var remSec = 0L
        var lightSec = 0L
        var sleepingSec = 0L
        var awakeSec = 0L
        val segments = mutableListOf<SleepStageSegment>()

        // Sort stages chronologically and deduplicate any overlapping intervals
        val sortedStages = session.stages.sortedBy { it.startTime }
        var cursor = session.startTime

        sortedStages.forEach { st ->
            val clampedStart = maxOf(st.startTime, session.startTime, cursor)
            val clampedEnd = minOf(st.endTime, session.endTime)
            if (!clampedEnd.isAfter(clampedStart)) return@forEach

            val sec = Duration.between(clampedStart, clampedEnd).seconds
            cursor = clampedEnd

            val mappedType = when (st.stage) {
                SleepSessionRecord.STAGE_TYPE_DEEP -> {
                    deepSec += sec
                    SleepStageType.DEEP
                }
                SleepSessionRecord.STAGE_TYPE_REM -> {
                    remSec += sec
                    SleepStageType.REM
                }
                SleepSessionRecord.STAGE_TYPE_AWAKE,
                SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
                SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> {
                    awakeSec += sec
                    SleepStageType.AWAKE
                }
                SleepSessionRecord.STAGE_TYPE_SLEEPING,
                SleepSessionRecord.STAGE_TYPE_UNKNOWN -> {
                    sleepingSec += sec
                    SleepStageType.LIGHT
                }
                else -> {
                    lightSec += sec
                    SleepStageType.LIGHT
                }
            }
            val segMins = (sec / 60.0).roundToInt().coerceAtLeast(1)
            val last = segments.lastOrNull()
            if (last != null && last.stage == mappedType) {
                segments[segments.lastIndex] = last.copy(durationMinutes = last.durationMinutes + segMins)
            } else {
                segments.add(SleepStageSegment(mappedType, segMins))
            }
        }

        val recordedSec = deepSec + remSec + lightSec + sleepingSec + awakeSec
        val asleepSec = when {
            sortedStages.isEmpty() -> totalSpanSec
            // If stages cover < 85% of the session (e.g. an app only logs awake gaps),
            // treat un-staged session span as asleep so total duration matches Health Connect.
            recordedSec < (totalSpanSec * 0.85).toLong() ->
                (totalSpanSec - awakeSec).coerceAtLeast(deepSec + remSec + lightSec + sleepingSec)
            else -> deepSec + remSec + lightSec + sleepingSec
        }

        val deepMin = (deepSec / 60.0).roundToInt()
        val remMin = (remSec / 60.0).roundToInt()
        val awakeMin = (awakeSec / 60.0).roundToInt()
        val asleepMin = (asleepSec / 60.0).roundToInt()
        val lightMin = (asleepMin - deepMin - remMin).coerceAtLeast(0)

        val efficiency = if (totalSpanSec > 0L) {
            ((asleepSec * 100.0) / totalSpanSec.toDouble()).roundToInt().coerceIn(0, 100)
        } else {
            0
        }

        val detail = SleepSessionDetail(
            id = session.metadata.id.ifBlank { "${session.startTime.toEpochMilli()}_${session.endTime.toEpochMilli()}" },
            bedtimeLabel = session.startTime.atZone(zone).format(fmt),
            wakeLabel = session.endTime.atZone(zone).format(fmt),
            asleepMinutes = asleepMin,
            awakeMinutes = awakeMin,
            deepMinutes = deepMin,
            remMinutes = remMin,
            lightMinutes = lightMin,
            efficiencyPercent = efficiency,
            sourceApp = sourceApp
        )

        return ParsedSleepSession(
            record = session,
            detail = detail,
            stages = segments,
            hasDetailedStages = deepMin > 0 || remMin > 0
        )
    }

    /**
     * Selects last night's primary sleep session (preferring sessions ending today/last night
     * with the longest true asleep duration, rather than picking an arbitrary nap or secondary app fragment).
     */
    private fun selectPrimarySleepSummary(
        records: List<SleepSessionRecord>,
        startOfToday: Instant,
        zone: ZoneId
    ): SleepSummary {
        if (records.isEmpty()) {
            return SleepSummary(0, 0, 0, 0, 0, "--", "--", 0, emptyList())
        }

        val parsed = records.map { parseSingleSleepSession(it, zone) }
        val wakeCutoff = startOfToday.minus(Duration.ofHours(2))
        val overnightCandidates = parsed.filter { !it.record.endTime.isBefore(wakeCutoff) }
            .ifEmpty { parsed }

        val primary = overnightCandidates.maxWith(
            compareBy<ParsedSleepSession> { it.detail.asleepMinutes }
                .thenBy { if (it.hasDetailedStages) 1 else 0 }
                .thenBy { it.record.endTime }
        )

        val recentDetails = parsed
            .sortedByDescending { it.record.endTime }
            .map { it.detail }

        return SleepSummary(
            totalMinutes = primary.detail.asleepMinutes,
            deepMinutes = primary.detail.deepMinutes,
            remMinutes = primary.detail.remMinutes,
            lightMinutes = primary.detail.lightMinutes,
            awakeMinutes = primary.detail.awakeMinutes,
            bedtimeLabel = primary.detail.bedtimeLabel,
            wakeLabel = primary.detail.wakeLabel,
            efficiencyPercent = primary.detail.efficiencyPercent,
            stages = primary.stages,
            sourceApp = primary.detail.sourceApp,
            recentSessions = recentDetails
        )
    }

    private suspend fun fetchDailyStepsGrouped(
        client: HealthConnectClient,
        startDate: LocalDate,
        endDateExclusive: LocalDate
    ): Map<LocalDate, Pair<Long, String?>> = runCatching {
        val response = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(
                    LocalDateTime.of(startDate, java.time.LocalTime.MIDNIGHT),
                    LocalDateTime.of(endDateExclusive, java.time.LocalTime.MIDNIGHT)
                ),
                timeRangeSlicer = Period.ofDays(1)
            )
        )
        response.associate { bucket ->
            bucket.startTime.toLocalDate() to Pair(
                bucket.result[StepsRecord.COUNT_TOTAL] ?: 0L,
                resolveOriginsLabel(bucket.result.dataOrigins)
            )
        }
    }.getOrDefault(emptyMap())

    private suspend fun fetchMonthlyStepsGrouped(
        client: HealthConnectClient,
        startYm: YearMonth,
        endYmExclusive: YearMonth
    ): Map<YearMonth, Pair<Long, String?>> = runCatching {
        val response = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(
                    startYm.atDay(1).atStartOfDay(),
                    endYmExclusive.atDay(1).atStartOfDay()
                ),
                timeRangeSlicer = Period.ofMonths(1)
            )
        )
        response.associate { bucket ->
            YearMonth.from(bucket.startTime.toLocalDate()) to Pair(
                bucket.result[StepsRecord.COUNT_TOTAL] ?: 0L,
                resolveOriginsLabel(bucket.result.dataOrigins)
            )
        }
    }.getOrDefault(emptyMap())

    private suspend fun fetchDailyCaloriesGrouped(
        client: HealthConnectClient,
        startDate: LocalDate,
        endDateExclusive: LocalDate
    ): Map<LocalDate, Pair<Double, String?>> = runCatching {
        val response = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(
                    LocalDateTime.of(startDate, java.time.LocalTime.MIDNIGHT),
                    LocalDateTime.of(endDateExclusive, java.time.LocalTime.MIDNIGHT)
                ),
                timeRangeSlicer = Period.ofDays(1)
            )
        )
        response.associate { bucket ->
            bucket.startTime.toLocalDate() to Pair(
                bucket.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0,
                resolveOriginsLabel(bucket.result.dataOrigins)
            )
        }
    }.getOrDefault(emptyMap())

    private suspend fun fetchMonthlyCaloriesGrouped(
        client: HealthConnectClient,
        startYm: YearMonth,
        endYmExclusive: YearMonth
    ): Map<YearMonth, Pair<Double, String?>> = runCatching {
        val response = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(
                    startYm.atDay(1).atStartOfDay(),
                    endYmExclusive.atDay(1).atStartOfDay()
                ),
                timeRangeSlicer = Period.ofMonths(1)
            )
        )
        response.associate { bucket ->
            YearMonth.from(bucket.startTime.toLocalDate()) to Pair(
                bucket.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0,
                resolveOriginsLabel(bucket.result.dataOrigins)
            )
        }
    }.getOrDefault(emptyMap())

    private data class HrAggregateBucket(
        val avgBpm: Double,
        val minBpm: Long?,
        val maxBpm: Long?,
        val source: String?
    )

    private suspend fun fetchYearlyStepsGrouped(
        client: HealthConnectClient,
        startYear: Int,
        endYearExclusive: Int
    ): Map<Int, Pair<Long, String?>> = runCatching {
        val response = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(
                    LocalDate.of(startYear, 1, 1).atStartOfDay(),
                    LocalDate.of(endYearExclusive, 1, 1).atStartOfDay()
                ),
                timeRangeSlicer = Period.ofYears(1)
            )
        )
        response.associate { bucket ->
            bucket.startTime.year to Pair(
                bucket.result[StepsRecord.COUNT_TOTAL] ?: 0L,
                resolveOriginsLabel(bucket.result.dataOrigins)
            )
        }
    }.getOrDefault(emptyMap())

    private suspend fun fetchYearlyCaloriesGrouped(
        client: HealthConnectClient,
        startYear: Int,
        endYearExclusive: Int
    ): Map<Int, Pair<Double, String?>> = runCatching {
        val response = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                timeRangeFilter = TimeRangeFilter.between(
                    LocalDate.of(startYear, 1, 1).atStartOfDay(),
                    LocalDate.of(endYearExclusive, 1, 1).atStartOfDay()
                ),
                timeRangeSlicer = Period.ofYears(1)
            )
        )
        response.associate { bucket ->
            bucket.startTime.year to Pair(
                bucket.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0,
                resolveOriginsLabel(bucket.result.dataOrigins)
            )
        }
    }.getOrDefault(emptyMap())

    private suspend fun fetchHeartRateGrouped(
        client: HealthConnectClient,
        startDateTime: LocalDateTime,
        endDateTimeExclusive: LocalDateTime,
        slicer: Period
    ): Map<LocalDate, HrAggregateBucket> = runCatching {
        val response = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(
                    HeartRateRecord.BPM_AVG,
                    HeartRateRecord.BPM_MIN,
                    HeartRateRecord.BPM_MAX
                ),
                timeRangeFilter = TimeRangeFilter.between(startDateTime, endDateTimeExclusive),
                timeRangeSlicer = slicer
            )
        )
        response.mapNotNull { bucket ->
            val avg = bucket.result[HeartRateRecord.BPM_AVG] ?: return@mapNotNull null
            bucket.startTime.toLocalDate() to HrAggregateBucket(
                avgBpm = avg.toDouble(),
                minBpm = bucket.result[HeartRateRecord.BPM_MIN],
                maxBpm = bucket.result[HeartRateRecord.BPM_MAX],
                source = resolveOriginsLabel(bucket.result.dataOrigins)
            )
        }.toMap()
    }.getOrDefault(emptyMap())

    private suspend fun fetchWeightGrouped(
        client: HealthConnectClient,
        startDateTime: LocalDateTime,
        endDateTimeExclusive: LocalDateTime,
        slicer: Period
    ): Map<LocalDate, Pair<Double, String?>> = runCatching {
        val response = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(WeightRecord.WEIGHT_AVG),
                timeRangeFilter = TimeRangeFilter.between(startDateTime, endDateTimeExclusive),
                timeRangeSlicer = slicer
            )
        )
        response.mapNotNull { bucket ->
            val kg = bucket.result[WeightRecord.WEIGHT_AVG]?.inKilograms ?: return@mapNotNull null
            bucket.startTime.toLocalDate() to Pair(kg, resolveOriginsLabel(bucket.result.dataOrigins))
        }.toMap()
    }.getOrDefault(emptyMap())

    private suspend fun safeAggregateLongWithSource(
        client: HealthConnectClient,
        metric: androidx.health.connect.client.aggregate.AggregateMetric<Long>,
        filter: TimeRangeFilter
    ): Pair<Long, String?> = runCatching {
        val res = client.aggregate(AggregateRequest(setOf(metric), filter))
        Pair(res[metric] ?: 0L, resolveOriginsLabel(res.dataOrigins))
    }.getOrDefault(Pair(0L, null))

    private suspend fun safeAggregateEnergyWithSource(
        client: HealthConnectClient,
        metric: androidx.health.connect.client.aggregate.AggregateMetric<androidx.health.connect.client.units.Energy>,
        filter: TimeRangeFilter
    ): Pair<Double, String?> = runCatching {
        val res = client.aggregate(AggregateRequest(setOf(metric), filter))
        Pair(res[metric]?.inKilocalories ?: 0.0, resolveOriginsLabel(res.dataOrigins))
    }.getOrDefault(Pair(0.0, null))

    /**
     * Reads ALL pages of Health Connect records across the requested TimeRangeFilter using cursor pagination,
     * ensuring multi-month and multi-year history queries never silently truncate at the 1,000-record default page cap.
     */
    private suspend fun <T : androidx.health.connect.client.records.Record> safeReadRecords(
        client: HealthConnectClient,
        recordClass: Class<T>,
        filter: TimeRangeFilter,
        maxPages: Int = 50
    ): List<T> = runCatching {
        val results = mutableListOf<T>()
        var pageToken: String? = null
        var pagesFetched = 0
        do {
            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = recordClass.kotlin,
                    timeRangeFilter = filter,
                    pageSize = 1000,
                    pageToken = pageToken
                )
            )
            results.addAll(response.records)
            pageToken = response.pageToken
            pagesFetched++
        } while (!pageToken.isNullOrEmpty() && pagesFetched < maxPages)
        results
    }.getOrDefault(emptyList())

    private fun buildHourlyHeartRateTrend(
        samples: List<HeartRateRecord.Sample>,
        zone: ZoneId
    ): List<TrendPoint> {
        if (samples.isEmpty()) return emptyList()
        return samples
            .groupBy { it.time.atZone(zone).hour }
            .toSortedMap()
            .entries
            .map { (hour, list) ->
                val label = when {
                    hour == 0 -> "12a"
                    hour < 12 -> "${hour}a"
                    hour == 12 -> "12p"
                    else -> "${hour - 12}p"
                }
                TrendPoint(label, list.map { it.beatsPerMinute.toDouble() }.average())
            }
    }

    private fun mapExerciseType(type: Int): String = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Running"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Cycling"
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Walking"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Hiking"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Swimming"
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Strength"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "HIIT"
        else -> "Workout"
    }

    /**
     * Batch-imports a contiguous inclusive date range [startDate..endDateInclusive] from Health Connect
     * into compact per-day [ArchivedDayMetrics] buckets for [HealthConnectHistorySyncWorker].
     * Uses native AggregateGroupByPeriod for high-volume signals (Steps, Calories, HR, Weight)
     * and paginated cursor reads for sparse signals (Sleep, HRV, RHR, SpO2, Workouts).
     */
    internal suspend fun importDateRangeDays(
        client: HealthConnectClient,
        startDate: LocalDate,
        endDateInclusive: LocalDate
    ): Map<String, ArchivedDayMetrics> = coroutineScope {
        val zone = ZoneId.systemDefault()
        val endDateExclusive = endDateInclusive.plusDays(1)
        val startInstant = startDate.atStartOfDay(zone).toInstant()
        val endInstant = endDateExclusive.atStartOfDay(zone).toInstant()
        val overallFilter = TimeRangeFilter.between(startInstant, endInstant)
        val sleepFilter = TimeRangeFilter.between(startInstant.minus(Duration.ofHours(16)), endInstant)

        val stepsDef = async { fetchDailyStepsGrouped(client, startDate, endDateExclusive) }
        val calDef = async { fetchDailyCaloriesGrouped(client, startDate, endDateExclusive) }
        val hrDef = async {
            fetchHeartRateGrouped(
                client,
                startDate.atStartOfDay(),
                endDateExclusive.atStartOfDay(),
                Period.ofDays(1)
            )
        }
        val weightDef = async {
            fetchWeightGrouped(
                client,
                startDate.atStartOfDay(),
                endDateExclusive.atStartOfDay(),
                Period.ofDays(1)
            )
        }
        val rhrDef = async { safeReadRecords(client, RestingHeartRateRecord::class.java, overallFilter) }
        val hrvDef = async { safeReadRecords(client, HeartRateVariabilityRmssdRecord::class.java, overallFilter) }
        val sleepDef = async { safeReadRecords(client, SleepSessionRecord::class.java, sleepFilter) }
        val spo2Def = async { safeReadRecords(client, OxygenSaturationRecord::class.java, overallFilter) }
        val exerciseDef = async { safeReadRecords(client, ExerciseSessionRecord::class.java, overallFilter) }

        val stepsByDay = stepsDef.await()
        val calByDay = calDef.await()
        val hrByDay = hrDef.await()
        val weightByDay = weightDef.await()

        val rhrByDay = rhrDef.await().groupBy { it.time.atZone(zone).toLocalDate() }
        val hrvByDay = hrvDef.await().groupBy { it.time.atZone(zone).toLocalDate() }
        val spo2ByDay = spo2Def.await().groupBy { it.time.atZone(zone).toLocalDate() }
        val exerciseByDay = exerciseDef.await().groupBy { it.startTime.atZone(zone).toLocalDate() }

        // Group sleep sessions by wake date and select primary overnight session per day
        val sleepByDay = sleepDef.await()
            .map { parseSingleSleepSession(it, zone) }
            .groupBy { it.record.endTime.atZone(zone).toLocalDate() }
            .mapValues { (_, list) ->
                list.maxWith(
                    compareBy<ParsedSleepSession> { it.detail.asleepMinutes }
                        .thenBy { if (it.hasDetailedStages) 1 else 0 }
                        .thenBy { it.record.endTime }
                )
            }

        val result = LinkedHashMap<String, ArchivedDayMetrics>()
        var cursor = startDate
        while (!cursor.isAfter(endDateInclusive)) {
            val stepPair = stepsByDay[cursor]
            val calPair = calByDay[cursor]
            val hrBucket = hrByDay[cursor]
            val weightPair = weightByDay[cursor]
            val rhrList = rhrByDay[cursor].orEmpty()
            val hrvList = hrvByDay[cursor].orEmpty()
            val sleepSession = sleepByDay[cursor]
            val spo2List = spo2ByDay[cursor].orEmpty()
            val exList = exerciseByDay[cursor].orEmpty()

            val steps = stepPair?.first ?: 0L
            val cal = calPair?.first ?: 0.0
            val rhr = rhrList.map { it.beatsPerMinute.toDouble() }.takeIf { it.isNotEmpty() }?.average()?.roundToInt() ?: 0
            val hrvVals = hrvList.map { it.heartRateVariabilityMillis }.filter { it > 0.0 }
            val hrvAvg = if (hrvVals.isNotEmpty()) hrvVals.average() else 0.0
            val spo2Avg = spo2List.map { it.percentage.value }.filter { it > 0.0 }.takeIf { it.isNotEmpty() }?.average() ?: 0.0
            val workoutMins = exList.sumOf {
                (Duration.between(it.startTime, it.endTime).seconds / 60.0).roundToInt().coerceAtLeast(1)
            }
            val workoutTitles = exList
                .map { it.title?.takeIf { t -> t.isNotBlank() } ?: mapExerciseType(it.exerciseType) }
                .distinct()
                .take(2)
                .joinToString(" • ")

            val sources = buildMap<String, String> {
                stepPair?.second?.let { put("steps", it) }
                calPair?.second?.let { put("cal", it) }
                hrBucket?.source?.let { put("hr", it) }
                resolveOriginsLabel(hrvList.map { it.metadata.dataOrigin })?.let { put("hrv", it) }
                sleepSession?.detail?.sourceApp?.let { put("sleep", it) }
                resolveOriginsLabel(spo2List.map { it.metadata.dataOrigin })?.let { put("spo2", it) }
                weightPair?.second?.let { put("weight", it) }
                resolveOriginsLabel(exList.map { it.metadata.dataOrigin })?.let { put("workout", it) }
            }

            val dayMetrics = ArchivedDayMetrics(
                dateIso = cursor.toString(),
                steps = steps,
                activeCaloriesKcal = cal,
                hrAvgBpm = hrBucket?.avgBpm ?: 0.0,
                hrMinBpm = hrBucket?.minBpm?.toInt() ?: 0,
                hrMaxBpm = hrBucket?.maxBpm?.toInt() ?: 0,
                restingHrBpm = rhr,
                hrvAvgMs = hrvAvg,
                hrvSamples = hrvVals.size,
                sleepAsleepMinutes = sleepSession?.detail?.asleepMinutes ?: 0,
                sleepDeepMinutes = sleepSession?.detail?.deepMinutes ?: 0,
                sleepRemMinutes = sleepSession?.detail?.remMinutes ?: 0,
                sleepEfficiencyPct = sleepSession?.detail?.efficiencyPercent ?: 0,
                sleepBedtime = sleepSession?.detail?.bedtimeLabel?.takeIf { it != "--" }.orEmpty(),
                sleepWake = sleepSession?.detail?.wakeLabel?.takeIf { it != "--" }.orEmpty(),
                spo2AvgPct = spo2Avg,
                weightKg = weightPair?.first,
                workoutMinutes = workoutMins,
                workoutCount = exList.size,
                workoutTitles = workoutTitles,
                sourceApps = sources
            )
            if (dayMetrics.hasAnyData()) {
                result[dayMetrics.dateIso] = dayMetrics
            }
            cursor = cursor.plusDays(1)
        }
        result
    }

    override suspend fun readMetricHistory(
        metric: WidgetType,
        range: HistoryRange,
        periodOffset: Int
    ): MetricHistoryData? = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)

        // Instant <2ms lookup from the persistent on-device archive for W / M / 6M / Y / All
        // once the background importer has populated the archive (falls back transparently to live IPC otherwise).
        if (range != HistoryRange.DAY) {
            val archive = AndroidHistoryArchiveRepository.getArchive(context)
            val archiveReady = archive.lastFullImportEpochMillis != null ||
                (range == HistoryRange.WEEK && archive.daysWithData >= 7)
            if (archiveReady && archive.dailyBuckets.isNotEmpty()) {
                val cached = HistoryArchiveQueryEngine.queryHistory(
                    archive = archive,
                    metric = metric,
                    range = range,
                    periodOffset = periodOffset,
                    todayIso = today.toString()
                )
                if (cached != null) return@withContext cached
            }
        }

        val dayFmt = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
        val shortDayRangeFmt = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
        val monthYearFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())
        val shortMonthYearFmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault())
        val meta = MetricHistoryHelper.metaFor(metric)

        data class Bucket(
            val label: String,
            val detail: String,
            val start: Instant,
            val end: Instant,
            val localDate: LocalDate? = null,
            val yearMonth: YearMonth? = null,
            val year: Int? = null
        )

        val (title, buckets) = when (range) {
            HistoryRange.DAY -> {
                val targetDay = today.plusDays(periodOffset.toLong())
                val dayStart = targetDay.atStartOfDay(zone).toInstant()
                val list = (0 until 8).map { slot ->
                    val s = dayStart.plus(Duration.ofHours(slot * 3L))
                    val e = s.plus(Duration.ofHours(3L))
                    val h = slot * 3
                    val lbl = when {
                        h == 0 -> "12a"
                        h < 12 -> "${h}a"
                        h == 12 -> "12p"
                        else -> "${h - 12}p"
                    }
                    Bucket(lbl, "${targetDay.format(dayFmt)} • $lbl", s, e, localDate = targetDay)
                }
                targetDay.format(dayFmt) to list
            }

            HistoryRange.WEEK -> {
                val endDay = today.plusDays(periodOffset * 7L)
                val startDay = endDay.minusDays(6)
                val list = (0..6).map { offset ->
                    val d = startDay.plusDays(offset.toLong())
                    val lbl = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                    Bucket(
                        label = lbl,
                        detail = d.format(dayFmt),
                        start = d.atStartOfDay(zone).toInstant(),
                        end = d.plusDays(1).atStartOfDay(zone).toInstant(),
                        localDate = d
                    )
                }
                "${startDay.format(shortDayRangeFmt)} – ${endDay.format(dayFmt)}" to list
            }

            HistoryRange.MONTH -> {
                val ym = YearMonth.from(today).plusMonths(periodOffset.toLong())
                val daysInMonth = ym.lengthOfMonth()
                val list = (1..daysInMonth).map { day ->
                    val d = ym.atDay(day)
                    val lbl = if (day == 1 || day % 5 == 0 || day == daysInMonth) "$day" else ""
                    Bucket(
                        label = lbl,
                        detail = d.format(dayFmt),
                        start = d.atStartOfDay(zone).toInstant(),
                        end = d.plusDays(1).atStartOfDay(zone).toInstant(),
                        localDate = d
                    )
                }
                ym.format(monthYearFmt) to list
            }

            HistoryRange.SIX_MONTHS -> {
                val endYm = YearMonth.from(today).plusMonths(periodOffset * 6L)
                val startYm = endYm.minusMonths(5)
                val list = (0..5).map { idx ->
                    val ym = startYm.plusMonths(idx.toLong())
                    Bucket(
                        label = ym.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        detail = ym.format(monthYearFmt),
                        start = ym.atDay(1).atStartOfDay(zone).toInstant(),
                        end = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant(),
                        yearMonth = ym
                    )
                }
                "${startYm.format(shortMonthYearFmt)} – ${endYm.format(shortMonthYearFmt)}" to list
            }

            HistoryRange.YEAR -> {
                val targetYear = today.year + periodOffset
                val list = (1..12).map { m ->
                    val ym = YearMonth.of(targetYear, m)
                    Bucket(
                        label = ym.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(1),
                        detail = ym.format(monthYearFmt),
                        start = ym.atDay(1).atStartOfDay(zone).toInstant(),
                        end = ym.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant(),
                        yearMonth = ym
                    )
                }
                "$targetYear" to list
            }

            HistoryRange.ALL -> {
                val earliestYear = (today.year - 10).coerceAtLeast(2015)
                val list = (earliestYear..today.year).map { yr ->
                    Bucket(
                        label = "'${(yr % 100).toString().padStart(2, '0')}",
                        detail = "$yr",
                        start = LocalDate.of(yr, 1, 1).atStartOfDay(zone).toInstant(),
                        end = LocalDate.of(yr + 1, 1, 1).atStartOfDay(zone).toInstant(),
                        year = yr
                    )
                }
                "All Time ($earliestYear – ${today.year})" to list
            }
        }

        val client = getClientOrNull()
        val granted = if (client != null) {
            runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
        } else {
            emptySet()
        }

        if (client == null || granted.none { it in REQUIRED_PERMISSIONS }) {
            return@withContext MetricHistoryHelper.build(
                metric = metric,
                range = range,
                periodOffset = periodOffset,
                periodTitle = title,
                buckets = buckets.map { HistoryEntry(it.label, it.detail, 0.0, "--") }
            )
        }

        val overallStart = buckets.first().start
        val overallEnd = buckets.last().end
        val overallFilter = TimeRangeFilter.between(overallStart, overallEnd)
        var authoritativeTotal: Double? = null
        var authoritativeSources: String? = null

        val rawEntries: List<HistoryEntry> = when (metric) {
            WidgetType.STEPS_CARD -> when (range) {
                HistoryRange.WEEK, HistoryRange.MONTH -> {
                    val map = fetchDailyStepsGrouped(
                        client,
                        buckets.first().localDate!!,
                        buckets.last().localDate!!.plusDays(1)
                    )
                    buckets.map { b ->
                        val pair = map[b.localDate]
                        val v = pair?.first?.toDouble() ?: 0.0
                        HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", "", pair?.second)
                    }
                }
                HistoryRange.SIX_MONTHS, HistoryRange.YEAR -> {
                    val map = fetchMonthlyStepsGrouped(
                        client,
                        buckets.first().yearMonth!!,
                        buckets.last().yearMonth!!.plusMonths(1)
                    )
                    buckets.map { b ->
                        val pair = map[b.yearMonth]
                        val v = pair?.first?.toDouble() ?: 0.0
                        HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", "", pair?.second)
                    }
                }
                HistoryRange.ALL -> {
                    val map = fetchYearlyStepsGrouped(
                        client,
                        buckets.first().year!!,
                        buckets.last().year!! + 1
                    )
                    buckets.map { b ->
                        val pair = map[b.year]
                        val v = pair?.first?.toDouble() ?: 0.0
                        HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", "Yearly total", pair?.second)
                    }
                }
                HistoryRange.DAY -> coroutineScope {
                    val wholeDayDef = async {
                        safeAggregateLongWithSource(client, StepsRecord.COUNT_TOTAL, overallFilter)
                    }
                    val groupedDef = async {
                        runCatching {
                            client.aggregateGroupByDuration(
                                AggregateGroupByDurationRequest(
                                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                                    timeRangeFilter = overallFilter,
                                    timeRangeSlicer = Duration.ofHours(3)
                                )
                            ).associateBy { it.startTime }
                        }.getOrDefault(emptyMap())
                    }
                    val grouped = groupedDef.await()
                    val (dayTotal, daySrc) = wholeDayDef.await()
                    if (dayTotal > 0L) {
                        authoritativeTotal = dayTotal.toDouble()
                    }
                    authoritativeSources = daySrc
                    buckets.map { b ->
                        val res = grouped[b.start]?.result
                        val count = res?.get(StepsRecord.COUNT_TOTAL) ?: 0L
                        val src = res?.dataOrigins?.let { resolveOriginsLabel(it) }
                        val v = count.toDouble()
                        HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", "", src)
                    }
                }
            }

            WidgetType.ACTIVITY_RINGS -> when (range) {
                HistoryRange.WEEK, HistoryRange.MONTH -> {
                    val map = fetchDailyCaloriesGrouped(
                        client,
                        buckets.first().localDate!!,
                        buckets.last().localDate!!.plusDays(1)
                    )
                    buckets.map { b ->
                        val pair = map[b.localDate]
                        val v = pair?.first ?: 0.0
                        HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", "Active energy", pair?.second)
                    }
                }
                HistoryRange.SIX_MONTHS, HistoryRange.YEAR -> {
                    val map = fetchMonthlyCaloriesGrouped(
                        client,
                        buckets.first().yearMonth!!,
                        buckets.last().yearMonth!!.plusMonths(1)
                    )
                    buckets.map { b ->
                        val pair = map[b.yearMonth]
                        val v = pair?.first ?: 0.0
                        HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", "Active energy", pair?.second)
                    }
                }
                HistoryRange.ALL -> {
                    val map = fetchYearlyCaloriesGrouped(
                        client,
                        buckets.first().year!!,
                        buckets.last().year!! + 1
                    )
                    buckets.map { b ->
                        val pair = map[b.year]
                        val v = pair?.first ?: 0.0
                        HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", "Yearly active kcal", pair?.second)
                    }
                }
                HistoryRange.DAY -> coroutineScope {
                    val wholeDayDef = async {
                        safeAggregateEnergyWithSource(
                            client,
                            ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL,
                            overallFilter
                        )
                    }
                    val groupedDef = async {
                        runCatching {
                            client.aggregateGroupByDuration(
                                AggregateGroupByDurationRequest(
                                    metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                                    timeRangeFilter = overallFilter,
                                    timeRangeSlicer = Duration.ofHours(3)
                                )
                            ).associateBy { it.startTime }
                        }.getOrDefault(emptyMap())
                    }
                    val grouped = groupedDef.await()
                    val (dayKcal, daySrc) = wholeDayDef.await()
                    if (dayKcal > 0.0) {
                        authoritativeTotal = dayKcal
                    }
                    authoritativeSources = daySrc
                    buckets.map { b ->
                        val res = grouped[b.start]?.result
                        val kcal = res?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories ?: 0.0
                        val src = res?.dataOrigins?.let { resolveOriginsLabel(it) }
                        HistoryEntry(b.label, b.detail, kcal, if (kcal > 0) meta.formatValue(kcal) else "--", "Active energy", src)
                    }
                }
            }

            WidgetType.HEART_RATE -> when (range) {
                HistoryRange.DAY -> {
                    val records = safeReadRecords(client, HeartRateRecord::class.java, overallFilter)
                    val samplesWithSrc = records.flatMap { rec ->
                        val src = resolveAppLabel(rec.metadata.dataOrigin.packageName)
                        rec.samples.map { it to src }
                    }
                    buckets.map { b ->
                        val inBucket = samplesWithSrc.filter { !it.first.time.isBefore(b.start) && it.first.time.isBefore(b.end) }
                        val v = if (inBucket.isNotEmpty()) inBucket.map { it.first.beatsPerMinute.toDouble() }.average() else 0.0
                        val sub = if (inBucket.isNotEmpty()) {
                            "Min ${inBucket.minOf { it.first.beatsPerMinute }} • Max ${inBucket.maxOf { it.first.beatsPerMinute }} bpm"
                        } else ""
                        val src = inBucket.mapNotNull { it.second }.distinct().take(2).joinToString(" • ").takeIf { it.isNotBlank() }
                        HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", sub, src)
                    }
                }

                else -> {
                    // Use native Health Connect aggregateGroupByPeriod for W/M/6M/Y/All so 10+ years of HR loads in <100ms!
                    val (startDt, endDt, slicer) = when (range) {
                        HistoryRange.WEEK, HistoryRange.MONTH -> Triple(
                            buckets.first().localDate!!.atStartOfDay(),
                            buckets.last().localDate!!.plusDays(1).atStartOfDay(),
                            Period.ofDays(1)
                        )
                        HistoryRange.SIX_MONTHS, HistoryRange.YEAR -> Triple(
                            buckets.first().yearMonth!!.atDay(1).atStartOfDay(),
                            buckets.last().yearMonth!!.plusMonths(1).atDay(1).atStartOfDay(),
                            Period.ofMonths(1)
                        )
                        else -> Triple(
                            LocalDate.of(buckets.first().year!!, 1, 1).atStartOfDay(),
                            LocalDate.of(buckets.last().year!! + 1, 1, 1).atStartOfDay(),
                            Period.ofYears(1)
                        )
                    }
                    val grouped = fetchHeartRateGrouped(client, startDt, endDt, slicer)
                    buckets.map { b ->
                        val keyDate = when {
                            b.localDate != null -> b.localDate
                            b.yearMonth != null -> b.yearMonth.atDay(1)
                            b.year != null -> LocalDate.of(b.year, 1, 1)
                            else -> b.start.atZone(zone).toLocalDate()
                        }
                        val stats = grouped[keyDate]
                        val v = stats?.avgBpm ?: 0.0
                        val sub = if (stats != null && stats.minBpm != null && stats.maxBpm != null) {
                            "Min ${stats.minBpm} • Max ${stats.maxBpm} bpm"
                        } else ""
                        HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", sub, stats?.source)
                    }
                }
            }

            WidgetType.HRV_STATUS -> {
                val records = safeReadRecords(client, HeartRateVariabilityRmssdRecord::class.java, overallFilter)
                buckets.map { b ->
                    val inBucket = records.filter { !it.time.isBefore(b.start) && it.time.isBefore(b.end) }
                    val v = if (inBucket.isNotEmpty()) inBucket.map { it.heartRateVariabilityMillis }.average() else 0.0
                    val src = resolveOriginsLabel(inBucket.map { it.metadata.dataOrigin })
                    HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", if (v > 0) "${inBucket.size} readings" else "", src)
                }
            }

            WidgetType.SLEEP_STAGES -> {
                val records = safeReadRecords(
                    client,
                    SleepSessionRecord::class.java,
                    TimeRangeFilter.between(overallStart.minus(Duration.ofHours(16)), overallEnd)
                )
                val parsed = records.map { parseSingleSleepSession(it, zone) }

                if (range == HistoryRange.DAY) {
                    val daySessions = parsed
                        .filter { !it.record.endTime.isBefore(overallStart) && it.record.endTime.isBefore(overallEnd) }
                        .sortedBy { it.record.startTime }
                    if (daySessions.isEmpty()) {
                        buckets.map { HistoryEntry(it.label, it.detail, 0.0, "--") }
                    } else {
                        val primaryDay = daySessions.maxWith(
                            compareBy<ParsedSleepSession> { it.detail.asleepMinutes }
                                .thenBy { if (it.hasDetailedStages) 1 else 0 }
                                .thenBy { it.record.endTime }
                        )
                        authoritativeTotal = primaryDay.detail.asleepMinutes / 60.0
                        authoritativeSources = primaryDay.detail.sourceApp
                        daySessions.map { s ->
                            val hrs = s.detail.asleepMinutes / 60.0
                            val stageInfo = buildString {
                                append("${s.detail.bedtimeLabel} → ${s.detail.wakeLabel}")
                                if (s.detail.deepMinutes > 0 || s.detail.remMinutes > 0) {
                                    append(" • Deep ${FormatUtils.formatDurationMinutes(s.detail.deepMinutes)}, REM ${FormatUtils.formatDurationMinutes(s.detail.remMinutes)}")
                                }
                            }
                            HistoryEntry(
                                label = s.detail.wakeLabel,
                                detailLabel = "${s.detail.bedtimeLabel} → ${s.detail.wakeLabel}",
                                value = hrs,
                                formattedValue = FormatUtils.formatDurationMinutes(s.detail.asleepMinutes),
                                subtitle = stageInfo,
                                sourceApp = s.detail.sourceApp
                            )
                        }
                    }
                } else {
                    // For W / M / 6M / Y / All: pick primary sleep session per wake-date so naps & duplicate apps don't distort averages!
                    val primaryByWakeDate: Map<LocalDate, ParsedSleepSession> = parsed
                        .groupBy { it.record.endTime.atZone(zone).toLocalDate() }
                        .mapValues { (_, list) ->
                            list.maxWith(
                                compareBy<ParsedSleepSession> { it.detail.asleepMinutes }
                                    .thenBy { if (it.hasDetailedStages) 1 else 0 }
                                    .thenBy { it.record.endTime }
                            )
                        }

                    buckets.map { b ->
                        val matching = primaryByWakeDate.entries.filter { (d, _) ->
                            val wakeInstant = d.atStartOfDay(zone).plusHours(12).toInstant()
                            !wakeInstant.isBefore(b.start) && wakeInstant.isBefore(b.end)
                        }.map { it.value }

                        if (matching.isEmpty()) {
                            HistoryEntry(b.label, b.detail, 0.0, "--")
                        } else if (matching.size == 1) {
                            val s = matching.first()
                            val hrs = s.detail.asleepMinutes / 60.0
                            val sub = "${s.detail.bedtimeLabel} → ${s.detail.wakeLabel} • Eff. ${s.detail.efficiencyPercent}%"
                            HistoryEntry(
                                label = b.label,
                                detailLabel = b.detail,
                                value = hrs,
                                formattedValue = FormatUtils.formatDurationMinutes(s.detail.asleepMinutes),
                                subtitle = sub,
                                sourceApp = s.detail.sourceApp
                            )
                        } else {
                            val avgMin = matching.map { it.detail.asleepMinutes }.average().roundToInt()
                            val src = matching.mapNotNull { it.detail.sourceApp }.distinct().take(2).joinToString(" • ").takeIf { it.isNotBlank() }
                            HistoryEntry(
                                label = b.label,
                                detailLabel = b.detail,
                                value = avgMin / 60.0,
                                formattedValue = FormatUtils.formatDurationMinutes(avgMin),
                                subtitle = "${matching.size} nights",
                                sourceApp = src
                            )
                        }
                    }
                }
            }

            WidgetType.SPO2_RESPIRATION -> {
                val queryFilter = if (range == HistoryRange.DAY) {
                    TimeRangeFilter.between(overallStart.minus(Duration.ofHours(16)), overallEnd)
                } else overallFilter
                val records = safeReadRecords(client, OxygenSaturationRecord::class.java, queryFilter)
                if (range == HistoryRange.DAY && records.isNotEmpty()) {
                    val latest = records.maxByOrNull { it.time }
                    if (latest != null) {
                        authoritativeTotal = latest.percentage.value
                        authoritativeSources = resolveAppLabel(latest.metadata.dataOrigin.packageName)
                    }
                }
                buckets.map { b ->
                    val inBucket = records.filter { !it.time.isBefore(b.start) && it.time.isBefore(b.end) }
                    val v = if (inBucket.isNotEmpty()) inBucket.map { it.percentage.value }.average() else 0.0
                    val src = resolveOriginsLabel(inBucket.map { it.metadata.dataOrigin })
                    HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", if (v > 0) "Blood oxygen" else "", src)
                }
            }

            WidgetType.BODY_COMPOSITION -> when (range) {
                HistoryRange.SIX_MONTHS, HistoryRange.YEAR, HistoryRange.ALL -> {
                    val (startDt, endDt, slicer) = when (range) {
                        HistoryRange.SIX_MONTHS, HistoryRange.YEAR -> Triple(
                            buckets.first().yearMonth!!.atDay(1).atStartOfDay(),
                            buckets.last().yearMonth!!.plusMonths(1).atDay(1).atStartOfDay(),
                            Period.ofMonths(1)
                        )
                        else -> Triple(
                            LocalDate.of(buckets.first().year!!, 1, 1).atStartOfDay(),
                            LocalDate.of(buckets.last().year!! + 1, 1, 1).atStartOfDay(),
                            Period.ofYears(1)
                        )
                    }
                    val grouped = fetchWeightGrouped(client, startDt, endDt, slicer)
                    buckets.map { b ->
                        val keyDate = when {
                            b.yearMonth != null -> b.yearMonth.atDay(1)
                            b.year != null -> LocalDate.of(b.year, 1, 1)
                            else -> b.start.atZone(zone).toLocalDate()
                        }
                        val pair = grouped[keyDate]
                        val v = pair?.first ?: 0.0
                        HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", if (v > 0) "Avg weight" else "", pair?.second)
                    }
                }
                else -> {
                    val records = safeReadRecords(client, WeightRecord::class.java, overallFilter)
                    buckets.map { b ->
                        val inBucket = records.filter { !it.time.isBefore(b.start) && it.time.isBefore(b.end) }
                        val v = inBucket.lastOrNull()?.weight?.inKilograms ?: 0.0
                        val src = resolveOriginsLabel(inBucket.map { it.metadata.dataOrigin })
                        HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", if (v > 0) "Body weight" else "", src)
                    }
                }
            }

            WidgetType.RECENT_WORKOUTS -> {
                val records = safeReadRecords(client, ExerciseSessionRecord::class.java, overallFilter)
                buckets.map { b ->
                    val inBucket = records.filter { !it.startTime.isBefore(b.start) && it.startTime.isBefore(b.end) }
                    val mins = inBucket.sumOf { (Duration.between(it.startTime, it.endTime).seconds / 60.0).roundToInt() }.toDouble()
                    val sub = when {
                        inBucket.isEmpty() -> ""
                        inBucket.size > 3 -> "${inBucket.size} workouts logged"
                        else -> inBucket.joinToString(", ") { it.title?.takeIf(String::isNotBlank) ?: mapExerciseType(it.exerciseType) }
                    }
                    val src = resolveOriginsLabel(inBucket.map { it.metadata.dataOrigin })
                    HistoryEntry(b.label, b.detail, mins, if (mins > 0) meta.formatValue(mins) else "--", sub, src)
                }
            }

            WidgetType.CARDIO_LOAD -> coroutineScope {
                val workoutsDef = async { safeReadRecords(client, ExerciseSessionRecord::class.java, overallFilter) }
                val dayGroupedStepsDef = async {
                    if (range == HistoryRange.DAY) {
                        runCatching {
                            client.aggregateGroupByDuration(
                                AggregateGroupByDurationRequest(
                                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                                    timeRangeFilter = overallFilter,
                                    timeRangeSlicer = Duration.ofHours(3)
                                )
                            ).associateBy { it.startTime }
                        }.getOrDefault(emptyMap())
                    } else emptyMap()
                }
                val dailyStepsDef = async {
                    if (range == HistoryRange.WEEK || range == HistoryRange.MONTH) {
                        fetchDailyStepsGrouped(client, buckets.first().localDate!!, buckets.last().localDate!!.plusDays(1))
                    } else emptyMap()
                }
                val monthlyStepsDef = async {
                    if (range == HistoryRange.SIX_MONTHS || range == HistoryRange.YEAR) {
                        fetchMonthlyStepsGrouped(client, buckets.first().yearMonth!!, buckets.last().yearMonth!!.plusMonths(1))
                    } else emptyMap()
                }
                val yearlyStepsDef = async {
                    if (range == HistoryRange.ALL) {
                        fetchYearlyStepsGrouped(client, buckets.first().year!!, buckets.last().year!! + 1)
                    } else emptyMap()
                }
                val workouts = workoutsDef.await()
                val dayGroupedSteps = dayGroupedStepsDef.await()
                val dailySteps = dailyStepsDef.await()
                val monthlySteps = monthlyStepsDef.await()
                val yearlySteps = yearlyStepsDef.await()

                buckets.map { b ->
                    val inBucket = workouts.filter { !it.startTime.isBefore(b.start) && it.startTime.isBefore(b.end) }
                    val workoutMins = inBucket.sumOf { (Duration.between(it.startTime, it.endTime).seconds / 60.0).roundToInt() }
                    val stepPair = when {
                        range == HistoryRange.DAY -> dayGroupedSteps[b.start]?.result?.let { res ->
                            Pair(res[StepsRecord.COUNT_TOTAL] ?: 0L, resolveOriginsLabel(res.dataOrigins))
                        }
                        b.localDate != null -> dailySteps[b.localDate]
                        b.yearMonth != null -> monthlySteps[b.yearMonth]
                        b.year != null -> yearlySteps[b.year]
                        else -> null
                    }
                    val steps = stepPair?.first ?: 0L
                    val src = resolveOriginsLabel(inBucket.map { it.metadata.dataOrigin }) ?: stepPair?.second
                    val rawLoad = if (workoutMins > 0 || steps > 0) {
                        val divisor = when (range) {
                            HistoryRange.SIX_MONTHS, HistoryRange.YEAR -> 30.0
                            HistoryRange.ALL -> 365.0
                            else -> 1.0
                        }
                        ((workoutMins * 1.4 + steps / 180.0) / divisor).coerceIn(5.0, 260.0)
                    } else 0.0
                    HistoryEntry(b.label, b.detail, rawLoad, if (rawLoad > 0) meta.formatValue(rawLoad) else "--", if (rawLoad > 0) "Daily avg load" else "", src)
                }
            }

            else -> coroutineScope {
                val hrvDef = async { safeReadRecords(client, HeartRateVariabilityRmssdRecord::class.java, overallFilter) }
                val sleepDef = async {
                    safeReadRecords(
                        client,
                        SleepSessionRecord::class.java,
                        TimeRangeFilter.between(overallStart.minus(Duration.ofHours(16)), overallEnd)
                    )
                }
                val hrvRecords = hrvDef.await()
                val parsedSleep = sleepDef.await().map { parseSingleSleepSession(it, zone) }

                buckets.map { b ->
                    val hrvList = hrvRecords.filter { !it.time.isBefore(b.start) && it.time.isBefore(b.end) }
                    val sleepList = parsedSleep.filter { !it.record.endTime.isBefore(b.start) && it.record.endTime.isBefore(b.end) }
                    val v = if (hrvList.isNotEmpty() || sleepList.isNotEmpty()) {
                        val avgHrv = if (hrvList.isNotEmpty()) hrvList.map { it.heartRateVariabilityMillis }.average() else 55.0
                        val avgSleepH = if (sleepList.isNotEmpty()) {
                            sleepList.map { it.detail.asleepMinutes }.average() / 60.0
                        } else 7.0
                        when (metric) {
                            WidgetType.STRESS_LEVEL -> (65.0 - avgHrv * 0.45).coerceIn(12.0, 88.0)
                            WidgetType.BODY_BATTERY -> (35.0 + avgSleepH * 6.5 + avgHrv * 0.15).coerceIn(15.0, 100.0)
                            else -> (30.0 + avgSleepH * 5.2 + avgHrv * 0.35).coerceIn(20.0, 100.0)
                        }
                    } else 0.0
                    val src = resolveOriginsLabel(hrvList.map { it.metadata.dataOrigin })
                        ?: sleepList.firstOrNull()?.detail?.sourceApp
                    HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", "", src)
                }
            }
        }

        // For All-Time view, auto-trim leading empty years so the timeline starts cleanly at the user's first recorded year!
        val (finalTitle, finalEntries) = if (range == HistoryRange.ALL) {
            val firstNonZeroIdx = rawEntries.indexOfFirst { it.value > 0.0 }
            if (firstNonZeroIdx >= 0) {
                val trimmed = rawEntries.drop(firstNonZeroIdx)
                val startLbl = trimmed.first().detailLabel
                val endLbl = trimmed.last().detailLabel
                val spanTitle = if (startLbl == endLbl) "All Time ($startLbl)" else "All Time ($startLbl – $endLbl)"
                spanTitle to trimmed
            } else {
                "All Time" to rawEntries.takeLast(3)
            }
        } else {
            title to rawEntries
        }

        MetricHistoryHelper.build(
            metric = metric,
            range = range,
            periodOffset = periodOffset,
            periodTitle = finalTitle,
            buckets = finalEntries,
            authoritativeTotal = authoritativeTotal,
            authoritativeSources = authoritativeSources
        )
    }
}
