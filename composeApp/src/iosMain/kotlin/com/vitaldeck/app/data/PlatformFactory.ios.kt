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
        defaults.removeObjectForKey(KEY_CACHED_SNAPSHOT)
    }

    override fun loadCachedSnapshot(): com.vitaldeck.app.domain.model.DailyHealthSnapshot? {
        val raw = defaults.stringForKey(KEY_CACHED_SNAPSHOT) ?: return null
        return runCatching {
            json.decodeFromString<com.vitaldeck.app.domain.model.DailyHealthSnapshot>(raw)
        }.getOrNull()
    }

    override fun saveCachedSnapshot(snapshot: com.vitaldeck.app.domain.model.DailyHealthSnapshot) {
        defaults.setObject(json.encodeToString(snapshot), forKey = KEY_CACHED_SNAPSHOT)
    }

    override fun loadAiMemory(): com.vitaldeck.app.domain.model.AiCoachMemory {
        val raw = defaults.stringForKey(KEY_AI_MEMORY) ?: return com.vitaldeck.app.domain.model.AiCoachMemory()
        return runCatching {
            json.decodeFromString<com.vitaldeck.app.domain.model.AiCoachMemory>(raw)
        }.getOrDefault(com.vitaldeck.app.domain.model.AiCoachMemory())
    }

    override fun saveAiMemory(memory: com.vitaldeck.app.domain.model.AiCoachMemory) {
        defaults.setObject(json.encodeToString(memory), forKey = KEY_AI_MEMORY)
    }

    override fun loadCachedAiBrief(): com.vitaldeck.app.domain.model.AiCoachBrief? {
        val raw = defaults.stringForKey(KEY_AI_BRIEF) ?: return null
        return runCatching {
            json.decodeFromString<com.vitaldeck.app.domain.model.AiCoachBrief>(raw)
        }.getOrNull()
    }

    override fun saveCachedAiBrief(brief: com.vitaldeck.app.domain.model.AiCoachBrief) {
        defaults.setObject(json.encodeToString(brief), forKey = KEY_AI_BRIEF)
    }

    companion object {
        private const val KEY_CONFIG = "vitaldeck_dashboard_config_v1"
        private const val KEY_CACHED_SNAPSHOT = "vitaldeck_cached_snapshot_v1"
        private const val KEY_AI_MEMORY = "vitaldeck_ai_memory_v1"
        private const val KEY_AI_BRIEF = "vitaldeck_ai_brief_v1"
    }
}

actual fun createPlatformServices(): PlatformServices = PlatformServices(
    healthDataSource = IosHealthKitDataSource(),
    gadgetbridgeController = IosGadgetbridgeController(),
    aiCoachEngine = FallbackAiCoachEngine("On iOS, VitalDeck runs its local cross-metric pattern analyzer."),
    configStore = IosDashboardConfigStore(),
    platformName = "iOS"
)
