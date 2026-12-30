package com.vitaldeck.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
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
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.HealthPermissionState
import com.vitaldeck.app.domain.model.HealthPlatform
import com.vitaldeck.app.domain.model.HistoryEntry
import com.vitaldeck.app.domain.model.HistoryRange
import com.vitaldeck.app.domain.model.MetricHistoryData
import com.vitaldeck.app.domain.model.SleepStageSegment
import com.vitaldeck.app.domain.model.SleepStageType
import com.vitaldeck.app.domain.model.SleepSummary
import com.vitaldeck.app.domain.model.TrendPoint
import com.vitaldeck.app.domain.model.WidgetType
import com.vitaldeck.app.domain.model.WorkoutSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
import kotlin.math.roundToInt

/**
 * High-performance native Android Health Connect integration (SDK 1.1.0).
 * Uses parallel coroutine async queries and single-IPC AggregateGroupByPeriodRequest
 * to keep cold-start reads and multi-year history scrubbing fast.
 */
class AndroidHealthConnectDataSource(
    private val context: Context,
    private val permissionRequester: suspend (Set<String>) -> Set<String>
) : HealthDataSource {

    override val platform: HealthPlatform = HealthPlatform.ANDROID_HEALTH_CONNECT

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
    }

    private fun getClientOrNull(): HealthConnectClient? {
        return when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectClient.getOrCreate(context)
            else -> null
        }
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
        val granted = runCatching { permissionRequester(REQUIRED_PERMISSIONS) }.getOrDefault(emptySet())
        return when {
            granted.containsAll(REQUIRED_PERMISSIONS) -> HealthPermissionState.GRANTED
            granted.any { it in REQUIRED_PERMISSIONS } -> HealthPermissionState.PARTIAL
            else -> getPermissionState()
        }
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
        val now = Instant.now()
        val sleepWindowStart = startOfDay.minus(Duration.ofHours(10))
        val sevenDaysAgo = today.minusDays(6).atStartOfDay(zone).toInstant()
        val thirtyDaysAgo = now.minus(Duration.ofDays(30))

        val todayRange = TimeRangeFilter.between(startOfDay, now)
        val weekRange = TimeRangeFilter.between(sevenDaysAgo, now)
        val sleepRange = TimeRangeFilter.between(sleepWindowStart, now)
        val monthRange = TimeRangeFilter.between(thirtyDaysAgo, now)

        // Fire all Health Connect queries concurrently instead of sequentially!
        coroutineScope {
            val todayAggDef = async {
                runCatching {
                    client.aggregate(
                        AggregateRequest(
                            metrics = setOf(
                                StepsRecord.COUNT_TOTAL,
                                ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL,
                                TotalCaloriesBurnedRecord.ENERGY_TOTAL,
                                DistanceRecord.DISTANCE_TOTAL,
                                HydrationRecord.VOLUME_TOTAL
                            ),
                            timeRangeFilter = todayRange
                        )
                    )
                }.getOrNull()
            }

            val weeklyStepsDef = async { fetchDailyStepsGrouped(client, today.minusDays(6), today.plusDays(1)) }
            val hrDef = async { safeReadRecords(client, HeartRateRecord::class.java, todayRange) }
            val rhrDef = async { safeReadRecords(client, RestingHeartRateRecord::class.java, weekRange) }
            val hrvDef = async { safeReadRecords(client, HeartRateVariabilityRmssdRecord::class.java, weekRange) }
            val sleepDef = async { safeReadRecords(client, SleepSessionRecord::class.java, sleepRange) }
            val spo2Def = async { safeReadRecords(client, OxygenSaturationRecord::class.java, sleepRange) }
            val respDef = async { safeReadRecords(client, RespiratoryRateRecord::class.java, sleepRange) }
            val vo2Def = async { safeReadRecords(client, Vo2MaxRecord::class.java, monthRange) }
            val weightDef = async { safeReadRecords(client, WeightRecord::class.java, monthRange) }
            val bodyFatDef = async { safeReadRecords(client, BodyFatRecord::class.java, monthRange) }
            val exercisesDef = async { safeReadRecords(client, ExerciseSessionRecord::class.java, weekRange) }

            val todayAgg = todayAggDef.await()
            val steps = todayAgg?.get(StepsRecord.COUNT_TOTAL)?.toInt() ?: 0
            val activeCals = todayAgg?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
                ?.inKilocalories?.roundToInt() ?: 0
            val totalCals = todayAgg?.get(TotalCaloriesBurnedRecord.ENERGY_TOTAL)
                ?.inKilocalories?.roundToInt()?.takeIf { it > 0 } ?: (if (activeCals > 0) 1550 + activeCals else 0)
            val distanceKm = todayAgg?.get(DistanceRecord.DISTANCE_TOTAL)?.inKilometers ?: 0.0
            val hydrationLiters = todayAgg?.get(HydrationRecord.VOLUME_TOTAL)?.inLiters ?: 0.0

            val hrRecords = hrDef.await()
            val allHrSamples = hrRecords.flatMap { it.samples }.sortedBy { it.time }
            val currentHr = allHrSamples.lastOrNull()?.beatsPerMinute?.toInt() ?: 0
            val minHr = allHrSamples.minOfOrNull { it.beatsPerMinute.toInt() } ?: 0
            val maxHr = allHrSamples.maxOfOrNull { it.beatsPerMinute.toInt() } ?: 0
            val hrTrend = buildHourlyHeartRateTrend(allHrSamples, zone)

            val rhrRecords = rhrDef.await()
            val restingHr = rhrRecords.lastOrNull()?.beatsPerMinute?.toInt() ?: minHr

            val hrvRecords = hrvDef.await()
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

            val sleepSummary = parseSleepSummary(sleepDef.await().lastOrNull(), zone)
            val spo2 = spo2Def.await().lastOrNull()?.percentage?.value ?: 0.0
            val respRate = respDef.await().lastOrNull()?.rate ?: 0.0
            val vo2Max = vo2Def.await().lastOrNull()?.vo2MillilitersPerMinuteKilogram ?: 0.0
            val weightKg = weightDef.await().lastOrNull()?.weight?.inKilograms
            val bodyFat = bodyFatDef.await().lastOrNull()?.percentage?.value

            val exercises = exercisesDef.await().sortedByDescending { it.startTime }
            val timeFmt = DateTimeFormatter.ofPattern("MMM d • h:mm a", Locale.getDefault())
            val workoutList = exercises.take(5).mapIndexed { index, session ->
                val mins = Duration.between(session.startTime, session.endTime).toMinutes().toInt().coerceAtLeast(1)
                WorkoutSession(
                    id = session.metadata.id.ifBlank { "hc_$index" },
                    title = session.title?.takeIf { it.isNotBlank() } ?: mapExerciseType(session.exerciseType),
                    sportType = mapExerciseType(session.exerciseType),
                    startLabel = session.startTime.atZone(zone).format(timeFmt),
                    durationMinutes = mins,
                    caloriesKcal = (mins * 8.2).roundToInt(),
                    distanceKm = null,
                    avgHeartRateBpm = null,
                    trainingLoad = (mins * 1.4).roundToInt()
                )
            }

            val todayActiveMinutes = exercises
                .filter { !it.startTime.isBefore(startOfDay) }
                .sumOf { Duration.between(it.startTime, it.endTime).toMinutes().toInt() }
                .coerceAtLeast(steps / 180)

            val weeklyStepsMap = weeklyStepsDef.await()
            val weeklySteps = (6 downTo 0).map { offset ->
                val day = today.minusDays(offset.toLong())
                val label = day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                val count = if (offset == 0 && steps > 0) steps.toDouble() else (weeklyStepsMap[day]?.toDouble() ?: 0.0)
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

            DailyHealthSnapshot(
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
                weeklyCardioLoad = weeklyCardio
            )
        }
    }

    /**
     * Fetches daily step totals across a date range in a single Health Connect IPC call.
     */
    private suspend fun fetchDailyStepsGrouped(
        client: HealthConnectClient,
        startDate: LocalDate,
        endDateExclusive: LocalDate
    ): Map<LocalDate, Long> = runCatching {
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
            bucket.startTime.toLocalDate() to (bucket.result[StepsRecord.COUNT_TOTAL] ?: 0L)
        }
    }.getOrDefault(emptyMap())

    private suspend fun fetchMonthlyStepsGrouped(
        client: HealthConnectClient,
        startYm: YearMonth,
        endYmExclusive: YearMonth
    ): Map<YearMonth, Long> = runCatching {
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
            YearMonth.from(bucket.startTime.toLocalDate()) to (bucket.result[StepsRecord.COUNT_TOTAL] ?: 0L)
        }
    }.getOrDefault(emptyMap())

    private suspend fun fetchDailyCaloriesGrouped(
        client: HealthConnectClient,
        startDate: LocalDate,
        endDateExclusive: LocalDate
    ): Map<LocalDate, Double> = runCatching {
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
            bucket.startTime.toLocalDate() to (
                bucket.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0
                )
        }
    }.getOrDefault(emptyMap())

    private suspend fun fetchMonthlyCaloriesGrouped(
        client: HealthConnectClient,
        startYm: YearMonth,
        endYmExclusive: YearMonth
    ): Map<YearMonth, Double> = runCatching {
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
            YearMonth.from(bucket.startTime.toLocalDate()) to (
                bucket.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0
                )
        }
    }.getOrDefault(emptyMap())

    private suspend fun safeAggregateLong(
        client: HealthConnectClient,
        metric: androidx.health.connect.client.aggregate.AggregateMetric<Long>,
        filter: TimeRangeFilter
    ): Long? = runCatching {
        client.aggregate(AggregateRequest(setOf(metric), filter))[metric]
    }.getOrNull()

    private suspend fun safeAggregateEnergyKcal(
        client: HealthConnectClient,
        metric: androidx.health.connect.client.aggregate.AggregateMetric<androidx.health.connect.client.units.Energy>,
        filter: TimeRangeFilter
    ): Int = runCatching {
        client.aggregate(AggregateRequest(setOf(metric), filter))[metric]?.inKilocalories?.roundToInt() ?: 0
    }.getOrDefault(0)

    private suspend fun <T : androidx.health.connect.client.records.Record> safeReadRecords(
        client: HealthConnectClient,
        recordClass: Class<T>,
        filter: TimeRangeFilter
    ): List<T> = runCatching {
        client.readRecords(ReadRecordsRequest(recordClass.kotlin, filter)).records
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

    private fun parseSleepSummary(session: SleepSessionRecord?, zone: ZoneId): SleepSummary {
        if (session == null) {
            return SleepSummary(0, 0, 0, 0, 0, "--", "--", 0, emptyList())
        }
        val fmt = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
        val totalSpan = Duration.between(session.startTime, session.endTime).toMinutes().toInt().coerceAtLeast(0)
        var deep = 0
        var rem = 0
        var light = 0
        var awake = 0
        val segments = mutableListOf<SleepStageSegment>()

        session.stages.forEach { st ->
            val mins = Duration.between(st.startTime, st.endTime).toMinutes().toInt().coerceAtLeast(1)
            val mapped = when (st.stage) {
                SleepSessionRecord.STAGE_TYPE_DEEP -> {
                    deep += mins
                    SleepStageType.DEEP
                }
                SleepSessionRecord.STAGE_TYPE_REM -> {
                    rem += mins
                    SleepStageType.REM
                }
                SleepSessionRecord.STAGE_TYPE_AWAKE,
                SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
                SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> {
                    awake += mins
                    SleepStageType.AWAKE
                }
                else -> {
                    light += mins
                    SleepStageType.LIGHT
                }
            }
            segments.add(SleepStageSegment(mapped, mins))
        }

        val asleepMinutes = if (segments.isEmpty()) totalSpan else (deep + rem + light)
        val efficiency = if (totalSpan > 0) {
            ((asleepMinutes.toDouble() / totalSpan.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
        } else {
            0
        }

        return SleepSummary(
            totalMinutes = asleepMinutes,
            deepMinutes = deep,
            remMinutes = rem,
            lightMinutes = light,
            awakeMinutes = awake,
            bedtimeLabel = session.startTime.atZone(zone).format(fmt),
            wakeLabel = session.endTime.atZone(zone).format(fmt),
            efficiencyPercent = efficiency,
            stages = segments
        )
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

    override suspend fun readMetricHistory(
        metric: WidgetType,
        range: HistoryRange,
        periodOffset: Int
    ): MetricHistoryData? = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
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
            val yearMonth: YearMonth? = null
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
                    Bucket(lbl, "${targetDay.format(dayFmt)} • $lbl", s, e)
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

        val entries: List<HistoryEntry> = when (metric) {
            WidgetType.STEPS_CARD -> when (range) {
                HistoryRange.WEEK, HistoryRange.MONTH -> {
                    val map = fetchDailyStepsGrouped(
                        client,
                        buckets.first().localDate!!,
                        buckets.last().localDate!!.plusDays(1)
                    )
                    buckets.map { b ->
                        val v = map[b.localDate]?.toDouble() ?: 0.0
                        HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", if (v > 0) "Health Connect" else "")
                    }
                }
                HistoryRange.SIX_MONTHS, HistoryRange.YEAR -> {
                    val map = fetchMonthlyStepsGrouped(
                        client,
                        buckets.first().yearMonth!!,
                        buckets.last().yearMonth!!.plusMonths(1)
                    )
                    buckets.map { b ->
                        val v = map[b.yearMonth]?.toDouble() ?: 0.0
                        HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", if (v > 0) "Health Connect" else "")
                    }
                }
                HistoryRange.DAY -> coroutineScope {
                    buckets.map { b ->
                        async {
                            val v = safeAggregateLong(client, StepsRecord.COUNT_TOTAL, TimeRangeFilter.between(b.start, b.end))
                                ?.toDouble() ?: 0.0
                            HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", if (v > 0) "Health Connect" else "")
                        }
                    }.awaitAll()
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
                        val v = map[b.localDate] ?: 0.0
                        HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", if (v > 0) "Active energy" else "")
                    }
                }
                HistoryRange.SIX_MONTHS, HistoryRange.YEAR -> {
                    val map = fetchMonthlyCaloriesGrouped(
                        client,
                        buckets.first().yearMonth!!,
                        buckets.last().yearMonth!!.plusMonths(1)
                    )
                    buckets.map { b ->
                        val v = map[b.yearMonth] ?: 0.0
                        HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", if (v > 0) "Active energy" else "")
                    }
                }
                HistoryRange.DAY -> coroutineScope {
                    buckets.map { b ->
                        async {
                            val v = safeAggregateEnergyKcal(client, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL, TimeRangeFilter.between(b.start, b.end))
                                .toDouble()
                            HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", if (v > 0) "Active energy" else "")
                        }
                    }.awaitAll()
                }
            }

            WidgetType.HEART_RATE -> {
                val samples = safeReadRecords(client, HeartRateRecord::class.java, overallFilter)
                    .flatMap { it.samples }
                buckets.map { b ->
                    val inBucket = samples.filter { !it.time.isBefore(b.start) && it.time.isBefore(b.end) }
                    val v = if (inBucket.isNotEmpty()) inBucket.map { it.beatsPerMinute.toDouble() }.average() else 0.0
                    val sub = if (inBucket.isNotEmpty()) {
                        "Min ${inBucket.minOf { it.beatsPerMinute }} • Max ${inBucket.maxOf { it.beatsPerMinute }} bpm"
                    } else ""
                    HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", sub)
                }
            }

            WidgetType.HRV_STATUS -> {
                val records = safeReadRecords(client, HeartRateVariabilityRmssdRecord::class.java, overallFilter)
                buckets.map { b ->
                    val inBucket = records.filter { !it.time.isBefore(b.start) && it.time.isBefore(b.end) }
                    val v = if (inBucket.isNotEmpty()) inBucket.map { it.heartRateVariabilityMillis }.average() else 0.0
                    HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", if (v > 0) "${inBucket.size} readings" else "")
                }
            }

            WidgetType.SLEEP_STAGES -> {
                val records = safeReadRecords(
                    client,
                    SleepSessionRecord::class.java,
                    TimeRangeFilter.between(overallStart.minus(Duration.ofHours(10)), overallEnd)
                )
                buckets.map { b ->
                    val inBucket = records.filter { !it.endTime.isBefore(b.start) && it.endTime.isBefore(b.end) }
                    val avgHours = if (inBucket.isNotEmpty()) {
                        inBucket.map { Duration.between(it.startTime, it.endTime).toMinutes() / 60.0 }.average()
                    } else 0.0
                    val sub = if (inBucket.isNotEmpty()) "${inBucket.size} session(s)" else ""
                    HistoryEntry(b.label, b.detail, avgHours, if (avgHours > 0) meta.formatValue(avgHours) else "--", sub)
                }
            }

            WidgetType.SPO2_RESPIRATION -> {
                val records = safeReadRecords(client, OxygenSaturationRecord::class.java, overallFilter)
                buckets.map { b ->
                    val inBucket = records.filter { !it.time.isBefore(b.start) && it.time.isBefore(b.end) }
                    val v = if (inBucket.isNotEmpty()) inBucket.map { it.percentage.value }.average() else 0.0
                    HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", if (v > 0) "Blood oxygen" else "")
                }
            }

            WidgetType.BODY_COMPOSITION -> {
                val records = safeReadRecords(client, WeightRecord::class.java, overallFilter)
                buckets.map { b ->
                    val inBucket = records.filter { !it.time.isBefore(b.start) && it.time.isBefore(b.end) }
                    val v = inBucket.lastOrNull()?.weight?.inKilograms ?: 0.0
                    HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", if (v > 0) "Body weight" else "")
                }
            }

            WidgetType.RECENT_WORKOUTS -> {
                val records = safeReadRecords(client, ExerciseSessionRecord::class.java, overallFilter)
                buckets.map { b ->
                    val inBucket = records.filter { !it.startTime.isBefore(b.start) && it.startTime.isBefore(b.end) }
                    val mins = inBucket.sumOf { Duration.between(it.startTime, it.endTime).toMinutes().toInt() }.toDouble()
                    val sub = if (inBucket.isNotEmpty()) {
                        inBucket.joinToString(", ") { it.title?.takeIf(String::isNotBlank) ?: mapExerciseType(it.exerciseType) }
                    } else ""
                    HistoryEntry(b.label, b.detail, mins, if (mins > 0) meta.formatValue(mins) else "--", sub)
                }
            }

            WidgetType.CARDIO_LOAD -> coroutineScope {
                val workoutsDef = async { safeReadRecords(client, ExerciseSessionRecord::class.java, overallFilter) }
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
                val workouts = workoutsDef.await()
                val dailySteps = dailyStepsDef.await()
                val monthlySteps = monthlyStepsDef.await()

                buckets.map { b ->
                    val inBucket = workouts.filter { !it.startTime.isBefore(b.start) && it.startTime.isBefore(b.end) }
                    val workoutMins = inBucket.sumOf { Duration.between(it.startTime, it.endTime).toMinutes().toInt() }
                    val steps = when {
                        b.localDate != null -> dailySteps[b.localDate] ?: 0L
                        b.yearMonth != null -> monthlySteps[b.yearMonth] ?: 0L
                        else -> 0L
                    }
                    val load = if (workoutMins > 0 || steps > 0) {
                        (workoutMins * 1.4 + steps / 180.0).coerceIn(5.0, 260.0)
                    } else 0.0
                    HistoryEntry(b.label, b.detail, load, if (load > 0) meta.formatValue(load) else "--", if (load > 0) "Cardio load" else "")
                }
            }

            else -> coroutineScope {
                val hrvDef = async { safeReadRecords(client, HeartRateVariabilityRmssdRecord::class.java, overallFilter) }
                val sleepDef = async {
                    safeReadRecords(
                        client,
                        SleepSessionRecord::class.java,
                        TimeRangeFilter.between(overallStart.minus(Duration.ofHours(10)), overallEnd)
                    )
                }
                val hrvRecords = hrvDef.await()
                val sleepRecords = sleepDef.await()

                buckets.map { b ->
                    val hrvList = hrvRecords.filter { !it.time.isBefore(b.start) && it.time.isBefore(b.end) }
                    val sleepList = sleepRecords.filter { !it.endTime.isBefore(b.start) && it.endTime.isBefore(b.end) }
                    val v = if (hrvList.isNotEmpty() || sleepList.isNotEmpty()) {
                        val avgHrv = if (hrvList.isNotEmpty()) hrvList.map { it.heartRateVariabilityMillis }.average() else 55.0
                        val avgSleepH = if (sleepList.isNotEmpty()) {
                            sleepList.map { Duration.between(it.startTime, it.endTime).toMinutes() / 60.0 }.average()
                        } else 7.0
                        when (metric) {
                            WidgetType.STRESS_LEVEL -> (65.0 - avgHrv * 0.45).coerceIn(12.0, 88.0)
                            WidgetType.BODY_BATTERY -> (35.0 + avgSleepH * 6.5 + avgHrv * 0.15).coerceIn(15.0, 100.0)
                            else -> (30.0 + avgSleepH * 5.2 + avgHrv * 0.35).coerceIn(20.0, 100.0)
                        }
                    } else 0.0
                    HistoryEntry(b.label, b.detail, v, if (v > 0) meta.formatValue(v) else "--", if (v > 0) "Derived from Health Connect" else "")
                }
            }
        }

        MetricHistoryHelper.build(
            metric = metric,
            range = range,
            periodOffset = periodOffset,
            periodTitle = title,
            buckets = entries
        )
    }
}
