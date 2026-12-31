package com.vitaldeck.app.data

import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.HealthPermissionState
import com.vitaldeck.app.domain.model.HealthPlatform
import com.vitaldeck.app.domain.model.SleepStageSegment
import com.vitaldeck.app.domain.model.SleepStageType
import com.vitaldeck.app.domain.model.SleepSummary
import com.vitaldeck.app.domain.model.TrendPoint
import com.vitaldeck.app.domain.model.WorkoutSession
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.datetime.Clock
import platform.Foundation.NSCalendar
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSSortDescriptor
import platform.Foundation.NSURL
import platform.Foundation.dateByAddingTimeInterval
import platform.Foundation.timeIntervalSinceDate
import platform.HealthKit.HKCategorySample
import platform.HealthKit.HKCategoryTypeIdentifierSleepAnalysis
import platform.HealthKit.HKCategoryValueSleepAnalysisAsleepCore
import platform.HealthKit.HKCategoryValueSleepAnalysisAsleepDeep
import platform.HealthKit.HKCategoryValueSleepAnalysisAsleepREM
import platform.HealthKit.HKCategoryValueSleepAnalysisAsleepUnspecified
import platform.HealthKit.HKCategoryValueSleepAnalysisAwake
import platform.HealthKit.HKHealthStore
import platform.HealthKit.HKObjectType
import platform.HealthKit.HKQuantitySample
import platform.HealthKit.HKQuantityType
import platform.HealthKit.HKQuantityTypeIdentifierActiveEnergyBurned
import platform.HealthKit.HKQuantityTypeIdentifierBasalEnergyBurned
import platform.HealthKit.HKQuantityTypeIdentifierBodyFatPercentage
import platform.HealthKit.HKQuantityTypeIdentifierBodyMass
import platform.HealthKit.HKQuantityTypeIdentifierDietaryWater
import platform.HealthKit.HKQuantityTypeIdentifierDistanceWalkingRunning
import platform.HealthKit.HKQuantityTypeIdentifierHeartRate
import platform.HealthKit.HKQuantityTypeIdentifierHeartRateVariabilitySDNN
import platform.HealthKit.HKQuantityTypeIdentifierOxygenSaturation
import platform.HealthKit.HKQuantityTypeIdentifierRespiratoryRate
import platform.HealthKit.HKQuantityTypeIdentifierRestingHeartRate
import platform.HealthKit.HKQuantityTypeIdentifierStepCount
import platform.HealthKit.HKQuantityTypeIdentifierVO2Max
import platform.HealthKit.HKQuery
import platform.HealthKit.HKQueryOptionStrictStartDate
import platform.HealthKit.HKSampleQuery
import platform.HealthKit.HKSampleSortIdentifierEndDate
import platform.HealthKit.HKStatisticsOptionCumulativeSum
import platform.HealthKit.HKStatisticsQuery
import platform.HealthKit.HKUnit
import platform.HealthKit.HKWorkout
import platform.HealthKit.HKWorkoutActivityTypeCycling
import platform.HealthKit.HKWorkoutActivityTypeHiking
import platform.HealthKit.HKWorkoutActivityTypeRunning
import platform.HealthKit.HKWorkoutActivityTypeSwimming
import platform.HealthKit.HKWorkoutActivityTypeTraditionalStrengthTraining
import platform.HealthKit.HKWorkoutActivityTypeWalking
import platform.HealthKit.HKWorkoutActivityTypeYoga
import platform.HealthKit.HKWorkoutType
import platform.HealthKit.countUnit
import platform.HealthKit.gramUnitWithMetricPrefix
import platform.HealthKit.kilocalorieUnit
import platform.HealthKit.literUnit
import platform.HealthKit.meterUnit
import platform.HealthKit.minuteUnit
import platform.HealthKit.percentUnit
import platform.HealthKit.secondUnitWithMetricPrefix
import platform.HealthKit.HKMetricPrefixKilo
import platform.HealthKit.HKMetricPrefixMilli
import platform.UIKit.UIApplication
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * Native iOS Apple HealthKit integration using Kotlin/Native platform.HealthKit interop.
 * Requests read permissions and queries steps, calories, distance, HR, resting HR, HRV,
 * sleep stages, SpO2, respiration, VO2 max, body mass, hydration, and workouts.
 */
@OptIn(ExperimentalForeignApi::class)
class IosHealthKitDataSource : HealthDataSource {

    override val platform: HealthPlatform = HealthPlatform.IOS_HEALTHKIT
    private val store = HKHealthStore()
    private var lastAuthGranted: Boolean = false

    private fun readTypes(): Set<HKObjectType> {
        val types = mutableSetOf<HKObjectType>()
        listOfNotNull(
            HKQuantityTypeIdentifierStepCount,
            HKQuantityTypeIdentifierActiveEnergyBurned,
            HKQuantityTypeIdentifierBasalEnergyBurned,
            HKQuantityTypeIdentifierDistanceWalkingRunning,
            HKQuantityTypeIdentifierHeartRate,
            HKQuantityTypeIdentifierRestingHeartRate,
            HKQuantityTypeIdentifierHeartRateVariabilitySDNN,
            HKQuantityTypeIdentifierOxygenSaturation,
            HKQuantityTypeIdentifierRespiratoryRate,
            HKQuantityTypeIdentifierVO2Max,
            HKQuantityTypeIdentifierBodyMass,
            HKQuantityTypeIdentifierBodyFatPercentage,
            HKQuantityTypeIdentifierDietaryWater
        ).forEach { id ->
            HKObjectType.quantityTypeForIdentifier(id)?.let { types.add(it) }
        }
        HKCategoryTypeIdentifierSleepAnalysis?.let { id ->
            HKObjectType.categoryTypeForIdentifier(id)?.let { types.add(it) }
        }
        types.add(HKWorkoutType.workoutType())
        return types
    }

    override suspend fun getPermissionState(): HealthPermissionState {
        if (!HKHealthStore.isHealthDataAvailable()) return HealthPermissionState.UNAVAILABLE
        // Apple HealthKit intentionally hides read-permission status for privacy;
        // once requested successfully we treat it as granted and let queries return available data.
        return if (lastAuthGranted) HealthPermissionState.GRANTED else HealthPermissionState.NOT_GRANTED
    }

    override suspend fun requestPermissions(): HealthPermissionState {
        if (!HKHealthStore.isHealthDataAvailable()) return HealthPermissionState.UNAVAILABLE
        val success = suspendCancellableCoroutine<Boolean> { cont ->
            store.requestAuthorizationToShareTypes(
                typesToShare = null,
                readTypes = readTypes()
            ) { granted, _ ->
                if (cont.isActive) cont.resume(granted)
            }
        }
        lastAuthGranted = success
        return if (success) HealthPermissionState.GRANTED else HealthPermissionState.NOT_GRANTED
    }

    override fun openPlatformHealthSettings() {
        val url = NSURL.URLWithString("x-apple-health://") ?: return
        UIApplication.sharedApplication.openURL(url)
    }

    override suspend fun readTodaySnapshot(): DailyHealthSnapshot? {
        if (!HKHealthStore.isHealthDataAvailable()) return null

        val now = NSDate()
        val calendar = NSCalendar.currentCalendar
        val startOfDay = calendar.startOfDayForDate(now)
        val sleepWindowStart = startOfDay.dateByAddingTimeInterval(-10.0 * 3600.0)
        val sevenDaysAgo = startOfDay.dateByAddingTimeInterval(-6.0 * 86400.0)

        val steps = queryCumulativeSum(
            HKQuantityTypeIdentifierStepCount,
            HKUnit.countUnit(),
            startOfDay,
            now
        ).roundToInt()

        val activeCals = queryCumulativeSum(
            HKQuantityTypeIdentifierActiveEnergyBurned,
            HKUnit.kilocalorieUnit(),
            startOfDay,
            now
        ).roundToInt()

        val basalCals = queryCumulativeSum(
            HKQuantityTypeIdentifierBasalEnergyBurned,
            HKUnit.kilocalorieUnit(),
            startOfDay,
            now
        ).roundToInt()

        val distanceMeters = queryCumulativeSum(
            HKQuantityTypeIdentifierDistanceWalkingRunning,
            HKUnit.meterUnit(),
            startOfDay,
            now
        )

        val hydrationLiters = queryCumulativeSum(
            HKQuantityTypeIdentifierDietaryWater,
            HKUnit.literUnit(),
            startOfDay,
            now
        )

        val bpmUnit = HKUnit.countUnit().unitDividedByUnit(HKUnit.minuteUnit())
        val hrSamples = queryQuantitySamples(
            HKQuantityTypeIdentifierHeartRate,
            bpmUnit,
            startOfDay,
            now,
            limit = 200
        )
        val currentHr = hrSamples.lastOrNull()?.second?.roundToInt() ?: 0
        val minHr = hrSamples.minOfOrNull { it.second.roundToInt() } ?: 0
        val maxHr = hrSamples.maxOfOrNull { it.second.roundToInt() } ?: 0

        val rhrSamples = queryQuantitySamples(
            HKQuantityTypeIdentifierRestingHeartRate,
            bpmUnit,
            sevenDaysAgo,
            now,
            limit = 14
        )
        val restingHr = rhrSamples.lastOrNull()?.second?.roundToInt() ?: minHr.takeIf { it > 0 } ?: 58

        val msUnit = HKUnit.secondUnitWithMetricPrefix(HKMetricPrefixMilli)
        val hrvSamples = queryQuantitySamples(
            HKQuantityTypeIdentifierHeartRateVariabilitySDNN,
            msUnit,
            sevenDaysAgo,
            now,
            limit = 50
        )
        val latestHrv = hrvSamples.lastOrNull()?.second ?: 0.0
        val baselineHrv = if (hrvSamples.isNotEmpty()) {
            hrvSamples.map { it.second }.average()
        } else {
            latestHrv
        }

        val spo2 = (queryQuantitySamples(
            HKQuantityTypeIdentifierOxygenSaturation,
            HKUnit.percentUnit(),
            sleepWindowStart,
            now,
            limit = 10
        ).lastOrNull()?.second ?: 0.0) * 100.0

        val respRate = queryQuantitySamples(
            HKQuantityTypeIdentifierRespiratoryRate,
            bpmUnit,
            sleepWindowStart,
            now,
            limit = 10
        ).lastOrNull()?.second ?: 0.0

        val vo2Unit = HKUnit.literUnit()
            .unitDividedByUnit(HKUnit.gramUnitWithMetricPrefix(HKMetricPrefixKilo))
        val vo2Max = queryQuantitySamples(
            HKQuantityTypeIdentifierVO2Max,
            vo2Unit,
            startOfDay.dateByAddingTimeInterval(-30.0 * 86400.0),
            now,
            limit = 5
        ).lastOrNull()?.second?.let { it * 1000.0 } ?: 0.0

        val kgUnit = HKUnit.gramUnitWithMetricPrefix(HKMetricPrefixKilo)
        val weightKg = queryQuantitySamples(
            HKQuantityTypeIdentifierBodyMass,
            kgUnit,
            startOfDay.dateByAddingTimeInterval(-30.0 * 86400.0),
            now,
            limit = 5
        ).lastOrNull()?.second

        val bodyFat = queryQuantitySamples(
            HKQuantityTypeIdentifierBodyFatPercentage,
            HKUnit.percentUnit(),
            startOfDay.dateByAddingTimeInterval(-30.0 * 86400.0),
            now,
            limit = 5
        ).lastOrNull()?.second?.let { it * 100.0 }

        val sleepSummary = querySleepSummary(sleepWindowStart, now)
        val workouts = queryRecentWorkouts(sevenDaysAgo, now)

        val hasAnyData = steps > 0 || hrSamples.isNotEmpty() || sleepSummary.totalMinutes > 0 ||
            workouts.isNotEmpty() || latestHrv > 0.0
        if (!hasAnyData) return null

        val hourFmt = NSDateFormatter().apply { dateFormat = "ha" }
        val hrTrend = hrSamples.takeLast(12).map { (date, value) ->
            TrendPoint(hourFmt.stringFromDate(date).lowercase(), value)
        }

        val dayFmt = NSDateFormatter().apply { dateFormat = "EEE, MMM d" }
        val derivedStress = if (latestHrv > 0 && baselineHrv > 0) {
            (40 - ((latestHrv - baselineHrv) * 0.8)).roundToInt().coerceIn(12, 85)
        } else {
            30
        }

        return DailyHealthSnapshot(
            dateLabel = dayFmt.stringFromDate(now),
            lastUpdatedEpochMillis = Clock.System.now().toEpochMilliseconds(),
            sourcePlatform = HealthPlatform.IOS_HEALTHKIT,
            isDemoData = false,
            steps = steps,
            activeCaloriesKcal = activeCals,
            totalCaloriesKcal = (basalCals + activeCals).takeIf { it > 0 } ?: (1550 + activeCals),
            activeMinutes = (steps / 180).coerceAtLeast(workouts.firstOrNull()?.durationMinutes ?: 0),
            distanceKm = distanceMeters / 1000.0,
            restingHeartRateBpm = restingHr,
            currentHeartRateBpm = currentHr.takeIf { it > 0 } ?: restingHr,
            minHeartRateBpm = minHr.takeIf { it > 0 } ?: restingHr,
            maxHeartRateBpm = maxHr.takeIf { it > 0 } ?: (restingHr + 40),
            heartRateSamples = hrTrend,
            hrvMs = latestHrv,
            hrvBaselineMs = baselineHrv,
            hrvWeeklyTrend = hrvSamples.takeLast(7).mapIndexed { idx, (_, value) ->
                TrendPoint("D${idx + 1}", value)
            },
            sleepSummary = sleepSummary,
            spo2Percent = spo2,
            respiratoryRateBrpm = respRate,
            vo2Max = vo2Max,
            stressAverage = derivedStress,
            stressHourly = hrTrend.map { pt ->
                TrendPoint(pt.label, ((pt.value - restingHr).coerceAtLeast(5.0) * 1.1).coerceIn(10.0, 90.0))
            },
            weightKg = weightKg,
            bodyFatPercent = bodyFat,
            hydrationLiters = hydrationLiters,
            recentWorkouts = workouts,
            weeklySteps = listOf(TrendPoint("Today", steps.toDouble())),
            weeklyCardioLoad = listOf(TrendPoint("Today", (activeCals / 6.0).coerceIn(20.0, 180.0)))
        )
    }

    private suspend fun queryCumulativeSum(
        identifier: String?,
        unit: HKUnit,
        start: NSDate,
        end: NSDate
    ): Double {
        val type = identifier?.let { HKQuantityType.quantityTypeForIdentifier(it) } ?: return 0.0
        val predicate = HKQuery.predicateForSamplesWithStartDate(start, end, HKQueryOptionStrictStartDate)
        return suspendCancellableCoroutine { cont ->
            val query = HKStatisticsQuery(
                quantityType = type,
                quantitySamplePredicate = predicate,
                options = HKStatisticsOptionCumulativeSum
            ) { _, result, _ ->
                val value = result?.sumQuantity()?.doubleValueForUnit(unit) ?: 0.0
                if (cont.isActive) cont.resume(value)
            }
            store.executeQuery(query)
        }
    }

    private suspend fun queryQuantitySamples(
        identifier: String?,
        unit: HKUnit,
        start: NSDate,
        end: NSDate,
        limit: Int
    ): List<Pair<NSDate, Double>> {
        val type = identifier?.let { HKQuantityType.quantityTypeForIdentifier(it) } ?: return emptyList()
        val predicate = HKQuery.predicateForSamplesWithStartDate(start, end, HKQueryOptionStrictStartDate)
        val sort = NSSortDescriptor(key = HKSampleSortIdentifierEndDate, ascending = true)
        return suspendCancellableCoroutine { cont ->
            val query = HKSampleQuery(
                sampleType = type,
                predicate = predicate,
                limit = limit.toULong(),
                sortDescriptors = listOf(sort)
            ) { _, samples, _ ->
                val mapped = (samples ?: emptyList<Any>()).mapNotNull { item ->
                    val q = item as? HKQuantitySample ?: return@mapNotNull null
                    q.endDate to q.quantity.doubleValueForUnit(unit)
                }
                if (cont.isActive) cont.resume(mapped)
            }
            store.executeQuery(query)
        }
    }

    private suspend fun querySleepSummary(start: NSDate, end: NSDate): SleepSummary {
        val sleepType = HKCategoryTypeIdentifierSleepAnalysis?.let {
            HKObjectType.categoryTypeForIdentifier(it)
        } ?: return SleepSummary(0, 0, 0, 0, 0, "--", "--", 0, emptyList())

        val predicate = HKQuery.predicateForSamplesWithStartDate(start, end, HKQueryOptionStrictStartDate)
        val sort = NSSortDescriptor(key = HKSampleSortIdentifierEndDate, ascending = true)
        val samples = suspendCancellableCoroutine<List<HKCategorySample>> { cont ->
            val query = HKSampleQuery(
                sampleType = sleepType,
                predicate = predicate,
                limit = 200u,
                sortDescriptors = listOf(sort)
            ) { _, results, _ ->
                val list = (results ?: emptyList<Any>()).mapNotNull { it as? HKCategorySample }
                if (cont.isActive) cont.resume(list)
            }
            store.executeQuery(query)
        }

        if (samples.isEmpty()) {
            return SleepSummary(0, 0, 0, 0, 0, "--", "--", 0, emptyList())
        }

        var deep = 0
        var rem = 0
        var light = 0
        var awake = 0
        val segments = mutableListOf<SleepStageSegment>()

        samples.forEach { sample ->
            val mins = (sample.endDate.timeIntervalSinceDate(sample.startDate) / 60.0)
                .roundToInt().coerceAtLeast(1)
            val stage = when (sample.value) {
                HKCategoryValueSleepAnalysisAsleepDeep -> {
                    deep += mins
                    SleepStageType.DEEP
                }
                HKCategoryValueSleepAnalysisAsleepREM -> {
                    rem += mins
                    SleepStageType.REM
                }
                HKCategoryValueSleepAnalysisAwake -> {
                    awake += mins
                    SleepStageType.AWAKE
                }
                HKCategoryValueSleepAnalysisAsleepCore,
                HKCategoryValueSleepAnalysisAsleepUnspecified -> {
                    light += mins
                    SleepStageType.LIGHT
                }
                else -> return@forEach
            }
            segments.add(SleepStageSegment(stage, mins))
        }

        val asleep = deep + rem + light
        val total = asleep + awake
        val efficiency = if (total > 0) ((asleep.toDouble() / total) * 100).roundToInt() else 0
        val timeFmt = NSDateFormatter().apply { dateFormat = "h:mm a" }

        val sleepSource = samples.firstOrNull()?.sourceRevision?.source?.name

        return SleepSummary(
            totalMinutes = asleep,
            deepMinutes = deep,
            remMinutes = rem,
            lightMinutes = light,
            awakeMinutes = awake,
            bedtimeLabel = timeFmt.stringFromDate(samples.first().startDate),
            wakeLabel = timeFmt.stringFromDate(samples.last().endDate),
            efficiencyPercent = efficiency.coerceIn(0, 100),
            stages = segments,
            sourceApp = sleepSource
        )
    }

    private suspend fun queryRecentWorkouts(start: NSDate, end: NSDate): List<WorkoutSession> {
        val predicate = HKQuery.predicateForSamplesWithStartDate(start, end, HKQueryOptionStrictStartDate)
        val sort = NSSortDescriptor(key = HKSampleSortIdentifierEndDate, ascending = false)
        val fmt = NSDateFormatter().apply { dateFormat = "MMM d • h:mm a" }

        return suspendCancellableCoroutine { cont ->
            val query = HKSampleQuery(
                sampleType = HKWorkoutType.workoutType(),
                predicate = predicate,
                limit = 5u,
                sortDescriptors = listOf(sort)
            ) { _, results, _ ->
                val list = (results ?: emptyList<Any>()).mapIndexedNotNull { idx, item ->
                    val w = item as? HKWorkout ?: return@mapIndexedNotNull null
                    val mins = (w.duration / 60.0).roundToInt().coerceAtLeast(1)
                    val cals = w.totalEnergyBurned?.doubleValueForUnit(HKUnit.kilocalorieUnit())?.roundToInt()
                        ?: (mins * 8)
                    val distKm = w.totalDistance?.doubleValueForUnit(HKUnit.meterUnit())?.let { it / 1000.0 }
                    val sport = when (w.workoutActivityType) {
                        HKWorkoutActivityTypeRunning -> "Running"
                        HKWorkoutActivityTypeCycling -> "Cycling"
                        HKWorkoutActivityTypeWalking -> "Walking"
                        HKWorkoutActivityTypeHiking -> "Hiking"
                        HKWorkoutActivityTypeSwimming -> "Swimming"
                        HKWorkoutActivityTypeTraditionalStrengthTraining -> "Strength"
                        HKWorkoutActivityTypeYoga -> "Yoga"
                        else -> "Workout"
                    }
                    WorkoutSession(
                        id = "hk_$idx",
                        title = sport,
                        sportType = sport,
                        startLabel = fmt.stringFromDate(w.startDate),
                        durationMinutes = mins,
                        caloriesKcal = cals,
                        distanceKm = distKm,
                        avgHeartRateBpm = null,
                        trainingLoad = (mins * 1.4).roundToInt(),
                        sourceApp = w.sourceRevision.source.name
                    )
                }
                if (cont.isActive) cont.resume(list)
            }
            store.executeQuery(query)
        }
    }

    override suspend fun readMetricHistory(
        metric: com.vitaldeck.app.domain.model.WidgetType,
        range: com.vitaldeck.app.domain.model.HistoryRange,
        periodOffset: Int
    ): com.vitaldeck.app.domain.model.MetricHistoryData? {
        if (!HKHealthStore.isHealthDataAvailable()) return null
        val calendar = NSCalendar.currentCalendar
        val now = NSDate()
        val startOfToday = calendar.startOfDayForDate(now)
        val meta = MetricHistoryHelper.metaFor(metric)
        val dayFmt = NSDateFormatter().apply { dateFormat = "MMM d, yyyy" }
        val shortDayFmt = NSDateFormatter().apply { dateFormat = "EEE" }
        val monthFmt = NSDateFormatter().apply { dateFormat = "MMM yyyy" }
        val shortMonthFmt = NSDateFormatter().apply { dateFormat = "MMM" }

        data class Bucket(val label: String, val detail: String, val start: NSDate, val end: NSDate)

        val (title, buckets) = when (range) {
            com.vitaldeck.app.domain.model.HistoryRange.DAY -> {
                val targetStart = startOfToday.dateByAddingTimeInterval(periodOffset * 86400.0)
                val list = (0 until 8).map { slot ->
                    val s = targetStart.dateByAddingTimeInterval(slot * 3.0 * 3600.0)
                    val e = s.dateByAddingTimeInterval(3.0 * 3600.0)
                    val h = slot * 3
                    val lbl = when {
                        h == 0 -> "12a"
                        h < 12 -> "${h}a"
                        h == 12 -> "12p"
                        else -> "${h - 12}p"
                    }
                    Bucket(lbl, "${dayFmt.stringFromDate(targetStart)} • $lbl", s, e)
                }
                dayFmt.stringFromDate(targetStart) to list
            }

            com.vitaldeck.app.domain.model.HistoryRange.WEEK -> {
                val endDay = startOfToday.dateByAddingTimeInterval(periodOffset * 7.0 * 86400.0)
                val startDay = endDay.dateByAddingTimeInterval(-6.0 * 86400.0)
                val list = (0..6).map { i ->
                    val s = startDay.dateByAddingTimeInterval(i * 86400.0)
                    val e = s.dateByAddingTimeInterval(86400.0)
                    Bucket(shortDayFmt.stringFromDate(s), dayFmt.stringFromDate(s), s, e)
                }
                "${dayFmt.stringFromDate(startDay)} – ${dayFmt.stringFromDate(endDay)}" to list
            }

            com.vitaldeck.app.domain.model.HistoryRange.MONTH -> {
                val endDay = startOfToday.dateByAddingTimeInterval(periodOffset * 30.0 * 86400.0)
                val startDay = endDay.dateByAddingTimeInterval(-29.0 * 86400.0)
                val list = (0..29).map { i ->
                    val s = startDay.dateByAddingTimeInterval(i * 86400.0)
                    val e = s.dateByAddingTimeInterval(86400.0)
                    val lbl = if (i == 0 || (i + 1) % 6 == 0 || i == 29) "${i + 1}" else ""
                    Bucket(lbl, dayFmt.stringFromDate(s), s, e)
                }
                monthFmt.stringFromDate(endDay) to list
            }

            com.vitaldeck.app.domain.model.HistoryRange.SIX_MONTHS -> {
                val endDay = startOfToday.dateByAddingTimeInterval(periodOffset * 180.0 * 86400.0)
                val list = (5 downTo 0).map { offset ->
                    val e = endDay.dateByAddingTimeInterval((1 - offset * 30.0) * 86400.0)
                    val s = e.dateByAddingTimeInterval(-30.0 * 86400.0)
                    Bucket(shortMonthFmt.stringFromDate(s), monthFmt.stringFromDate(s), s, e)
                }
                "${monthFmt.stringFromDate(list.first().start)} – ${monthFmt.stringFromDate(list.last().start)}" to list
            }

            com.vitaldeck.app.domain.model.HistoryRange.YEAR -> {
                val endDay = startOfToday.dateByAddingTimeInterval(periodOffset * 365.0 * 86400.0)
                val list = (11 downTo 0).map { offset ->
                    val e = endDay.dateByAddingTimeInterval((1 - offset * 30.0) * 86400.0)
                    val s = e.dateByAddingTimeInterval(-30.0 * 86400.0)
                    Bucket(shortMonthFmt.stringFromDate(s).take(1), monthFmt.stringFromDate(s), s, e)
                }
                "${monthFmt.stringFromDate(list.first().start)} – ${monthFmt.stringFromDate(list.last().start)}" to list
            }

            com.vitaldeck.app.domain.model.HistoryRange.ALL -> {
                val yearFmt = NSDateFormatter().apply { dateFormat = "yyyy" }
                val shortYearFmt = NSDateFormatter().apply { dateFormat = "''yy" }
                val list = (4 downTo 0).map { offset ->
                    val e = startOfToday.dateByAddingTimeInterval((1 - offset * 365.0) * 86400.0)
                    val s = e.dateByAddingTimeInterval(-365.0 * 86400.0)
                    Bucket(shortYearFmt.stringFromDate(s), yearFmt.stringFromDate(s), s, e)
                }
                "All Time (${yearFmt.stringFromDate(list.first().start)} – ${yearFmt.stringFromDate(list.last().start)})" to list
            }
        }

        val bpmUnit = HKUnit.countUnit().unitDividedByUnit(HKUnit.minuteUnit())
        val msUnit = HKUnit.secondUnitWithMetricPrefix(HKMetricPrefixMilli)
        val kgUnit = HKUnit.gramUnitWithMetricPrefix(HKMetricPrefixKilo)

        val entries = buckets.map { b ->
            val value = when (metric) {
                com.vitaldeck.app.domain.model.WidgetType.STEPS_CARD ->
                    queryCumulativeSum(HKQuantityTypeIdentifierStepCount, HKUnit.countUnit(), b.start, b.end)
                com.vitaldeck.app.domain.model.WidgetType.ACTIVITY_RINGS ->
                    queryCumulativeSum(HKQuantityTypeIdentifierActiveEnergyBurned, HKUnit.kilocalorieUnit(), b.start, b.end)
                com.vitaldeck.app.domain.model.WidgetType.HEART_RATE -> {
                    val s = queryQuantitySamples(HKQuantityTypeIdentifierHeartRate, bpmUnit, b.start, b.end, 100)
                    if (s.isNotEmpty()) s.map { it.second }.average() else 0.0
                }
                com.vitaldeck.app.domain.model.WidgetType.HRV_STATUS -> {
                    val s = queryQuantitySamples(HKQuantityTypeIdentifierHeartRateVariabilitySDNN, msUnit, b.start, b.end, 50)
                    if (s.isNotEmpty()) s.map { it.second }.average() else 0.0
                }
                com.vitaldeck.app.domain.model.WidgetType.SLEEP_STAGES ->
                    querySleepSummary(b.start, b.end).totalMinutes / 60.0
                com.vitaldeck.app.domain.model.WidgetType.SPO2_RESPIRATION -> {
                    val s = queryQuantitySamples(HKQuantityTypeIdentifierOxygenSaturation, HKUnit.percentUnit(), b.start, b.end, 20)
                    if (s.isNotEmpty()) s.map { it.second * 100.0 }.average() else 0.0
                }
                com.vitaldeck.app.domain.model.WidgetType.BODY_COMPOSITION -> {
                    val s = queryQuantitySamples(HKQuantityTypeIdentifierBodyMass, kgUnit, b.start, b.end, 10)
                    s.lastOrNull()?.second ?: 0.0
                }
                com.vitaldeck.app.domain.model.WidgetType.RECENT_WORKOUTS ->
                    queryRecentWorkouts(b.start, b.end).sumOf { it.durationMinutes }.toDouble()
                else -> {
                    val cals = queryCumulativeSum(HKQuantityTypeIdentifierActiveEnergyBurned, HKUnit.kilocalorieUnit(), b.start, b.end)
                    if (cals > 0.0) (cals / 6.0).coerceIn(10.0, 100.0) else 0.0
                }
            }
            com.vitaldeck.app.domain.model.HistoryEntry(
                label = b.label,
                detailLabel = b.detail,
                value = value,
                formattedValue = if (value > 0.0) meta.formatValue(value) else "--",
                subtitle = if (value > 0.0) "Apple HealthKit" else ""
            )
        }

        return MetricHistoryHelper.build(
            metric = metric,
            range = range,
            periodOffset = periodOffset,
            periodTitle = title,
            buckets = entries
        )
    }
}
