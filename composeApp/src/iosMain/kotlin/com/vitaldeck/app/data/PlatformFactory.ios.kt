package com.vitaldeck.app.data

import com.vitaldeck.app.domain.model.DashboardConfig
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import platform.Foundation.NSUserDefaults

private class IosDashboardConfigStore : DashboardConfigStore {
    private val defaults = NSUserDefaults.standardUserDefaults
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun loadConfig(): DashboardConfig? {
        val raw = defaults.stringForKey(KEY_CONFIG) ?: return null
        return runCatching { json.decodeFromString<DashboardConfig>(raw) }.getOrNull()
    }

    override fun saveConfig(config: DashboardConfig) {
        defaults.setObject(json.encodeToString(config), forKey = KEY_CONFIG)
    }

    override fun clearConfig() {
        defaults.removeObjectForKey(KEY_CONFIG)
    }

    companion object {
        private const val KEY_CONFIG = "vitaldeck_dashboard_config_v1"
    }
}

actual fun createPlatformServices(): PlatformServices = PlatformServices(
    healthDataSource = IosHealthKitDataSource(),
    gadgetbridgeController = IosGadgetbridgeController(),
    configStore = IosDashboardConfigStore(),
    platformName = "iOS"
)
