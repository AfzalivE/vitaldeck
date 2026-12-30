package com.vitaldeck.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class GadgetbridgeFlavor(
    val displayName: String,
    val packageName: String
) {
    MAINLINE("Mainline (F-Droid)", "nodomain.freeyourgadget.gadgetbridge"),
    NIGHTLY("Nightly", "nodomain.freeyourgadget.gadgetbridge.nightly"),
    BANGLE_JS("Bangle.js", "com.espruino.gadgetbridge.banglejs"),
    NIGHTLY_BANGLE_JS("Nightly Bangle.js", "com.espruino.gadgetbridge.banglejs.nightly"),
    NIGHTLY_NO_PEBBLE("Nightly (No Pebble)", "nodomain.freeyourgadget.gadgetbridge.nightly_nopebble")
}

/**
 * Bit flags matching Gadgetbridge's RecordedDataTypes constants for
 * `nodomain.freeyourgadget.gadgetbridge.command.ACTIVITY_SYNC` (`dataTypesHex` extra).
 */
@Serializable
enum class GadgetbridgeDataType(
    val flag: Int,
    val displayName: String,
    val defaultSelected: Boolean
) {
    ACTIVITY(0x00000001, "Activity & Steps", true),
    WORKOUTS(0x00000002, "Workouts", true),
    GPS_TRACKS(0x00000004, "GPS Tracks", false),
    TEMPERATURE(0x00000008, "Temperature", false),
    SPO2(0x00000020, "SpO2", true),
    STRESS(0x00000040, "Stress", true),
    HEART_RATE(0x00000080, "Heart Rate", true),
    PAI(0x00000100, "PAI", false),
    SLEEP_RESPIRATORY_RATE(0x00000200, "Sleep Resp. Rate", true);

    companion object {
        val defaultSet: Set<GadgetbridgeDataType> =
            entries.filter { it.defaultSelected }.toSet()

        fun toHexBitmask(selected: Set<GadgetbridgeDataType>): String {
            val mask = selected.fold(0) { acc, item -> acc or item.flag }
            val effectiveMask = if (mask == 0) ACTIVITY.flag else mask
            val hex = effectiveMask.toString(16).uppercase().padStart(8, '0')
            return "0x$hex"
        }
    }
}

@Serializable
data class GadgetbridgeDevice(
    val id: String,
    val name: String,
    val macAddress: String,
    val deviceTypeLabel: String = "Wearable",
    val isConnected: Boolean = false,
    val lastSyncedEpochMillis: Long? = null
)

@Serializable
data class AutoSyncConfig(
    val enabled: Boolean = false,
    val intervalMinutes: Int = 60,
    val refreshHealthAfterSync: Boolean = true
)

@Serializable
data class SyncLogEntry(
    val timestampEpochMillis: Long,
    val action: String,
    val detail: String,
    val isSuccess: Boolean
)

@Serializable
data class GadgetbridgeStatus(
    val isSupportedPlatform: Boolean,
    val installedFlavors: List<GadgetbridgeFlavor>,
    val selectedFlavor: GadgetbridgeFlavor = GadgetbridgeFlavor.MAINLINE,
    val isSyncing: Boolean = false,
    val lastSyncEpochMillis: Long? = null,
    val lastSyncMessage: String = "Ready to trigger device sync",
    val devices: List<GadgetbridgeDevice> = emptyList(),
    val selectedDataTypes: Set<GadgetbridgeDataType> = GadgetbridgeDataType.defaultSet,
    val autoSync: AutoSyncConfig = AutoSyncConfig(),
    val logs: List<SyncLogEntry> = emptyList()
)

object GadgetbridgeIntentContract {
    const val ACTION_ACTIVITY_SYNC = "nodomain.freeyourgadget.gadgetbridge.command.ACTIVITY_SYNC"
    const val ACTION_ACTIVITY_SYNC_FINISH = "nodomain.freeyourgadget.gadgetbridge.action.ACTIVITY_SYNC_FINISH"

    const val ACTION_BLUETOOTH_CONNECT = "nodomain.freeyourgadget.gadgetbridge.BLUETOOTH_CONNECT"
    const val ACTION_BLUETOOTH_DISCONNECT = "nodomain.freeyourgadget.gadgetbridge.BLUETOOTH_DISCONNECT"
    const val ACTION_BLUETOOTH_CONNECTED = "nodomain.freeyourgadget.gadgetbridge.BLUETOOTH_CONNECTED"

    const val ACTION_TRIGGER_DB_EXPORT = "nodomain.freeyourgadget.gadgetbridge.command.TRIGGER_DATABASE_EXPORT"
    const val ACTION_DB_EXPORT_SUCCESS = "nodomain.freeyourgadget.gadgetbridge.action.DATABASE_EXPORT_SUCCESS"
    const val ACTION_DB_EXPORT_FAIL = "nodomain.freeyourgadget.gadgetbridge.action.DATABASE_EXPORT_FAIL"

    const val ACTION_TRIGGER_ZIP_EXPORT = "nodomain.freeyourgadget.gadgetbridge.command.TRIGGER_ZIP_EXPORT"
    const val ACTION_ZIP_EXPORT_SUCCESS = "nodomain.freeyourgadget.gadgetbridge.action.ZIP_EXPORT_SUCCESS"
    const val ACTION_ZIP_EXPORT_FAIL = "nodomain.freeyourgadget.gadgetbridge.action.ZIP_EXPORT_FAIL"

    const val EXTRA_DEVICE = "device"
    const val EXTRA_DEVICE_ADDRESS = "EXTRA_DEVICE_ADDRESS"
    const val EXTRA_DATA_TYPES_HEX = "dataTypesHex"
}
