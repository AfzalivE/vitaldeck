package com.vitaldeck.app.data

import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.vitaldeck.app.domain.model.GadgetbridgeDataType
import com.vitaldeck.app.domain.model.GadgetbridgeFlavor
import com.vitaldeck.app.domain.model.GadgetbridgeIntentContract
import java.util.concurrent.TimeUnit

/**
 * Periodic background WorkManager job that dispatches Gadgetbridge's ACTIVITY_SYNC
 * broadcast intent so wearable metrics flow into Gadgetbridge (and onward to Health Connect)
 * automatically without opening either app.
 */
class GadgetbridgeSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val packageName = inputData.getString(KEY_PACKAGE_NAME)
            ?: GadgetbridgeFlavor.MAINLINE.packageName
        val dataTypesHex = inputData.getString(KEY_DATA_TYPES_HEX)?.takeIf { it.isNotBlank() }
        val deviceMac = inputData.getString(KEY_DEVICE_MAC)?.takeIf { it.isNotBlank() }

        val intent = Intent(GadgetbridgeIntentContract.ACTION_ACTIVITY_SYNC).apply {
            setPackage(packageName)
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            if (dataTypesHex != null) {
                putExtra(GadgetbridgeIntentContract.EXTRA_DATA_TYPES_HEX, dataTypesHex)
            }
            if (deviceMac != null) {
                putExtra(GadgetbridgeIntentContract.EXTRA_DEVICE, deviceMac)
            }
        }
        applicationContext.sendBroadcast(intent)

        // Record background trigger timestamp for UI display on next launch.
        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putLong(KEY_LAST_BG_SYNC, System.currentTimeMillis())
            .apply()

        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "vitaldeck_gadgetbridge_autosync"
        const val PREFS_NAME = "vitaldeck_gadgetbridge_prefs"
        const val KEY_LAST_BG_SYNC = "last_bg_sync_millis"
        const val KEY_PACKAGE_NAME = "gb_package_name"
        const val KEY_DATA_TYPES_HEX = "gb_data_types_hex"
        const val KEY_DEVICE_MAC = "gb_device_mac"

        fun schedule(
            context: Context,
            intervalMinutes: Int,
            packageName: String,
            dataTypesHex: String,
            deviceMac: String? = null
        ) {
            val safeInterval = intervalMinutes.coerceAtLeast(15).toLong()
            val data = workDataOf(
                KEY_PACKAGE_NAME to packageName,
                KEY_DATA_TYPES_HEX to dataTypesHex,
                KEY_DEVICE_MAC to (deviceMac ?: "")
            )
            val request = PeriodicWorkRequestBuilder<GadgetbridgeSyncWorker>(
                safeInterval,
                TimeUnit.MINUTES
            )
                .setInputData(data)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
