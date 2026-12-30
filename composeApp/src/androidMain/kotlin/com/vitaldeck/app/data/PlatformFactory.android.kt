package com.vitaldeck.app.data

import android.content.Context
import com.vitaldeck.app.domain.model.AiCoachBrief
import com.vitaldeck.app.domain.model.AiCoachMemory
import com.vitaldeck.app.domain.model.DailyHealthSnapshot
import com.vitaldeck.app.domain.model.DashboardConfig
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object AndroidPlatformBridge {
    private var appContext: Context? = null
    private var permissionRequester: (suspend (Set<String>) -> Set<String>)? = null
    private var cachedServices: PlatformServices? = null

    fun initialize(
        context: Context,
        requestHealthPermissions: suspend (Set<String>) -> Set<String>
    ) {
        appContext = context.applicationContext
        permissionRequester = requestHealthPermissions
    }

    fun getServices(): PlatformServices {
        cachedServices?.let { return it }
        val ctx = requireNotNull(appContext) {
            "AndroidPlatformBridge.initialize() must be called in MainActivity.onCreate() before App()"
        }
        val requester = permissionRequester ?: { emptySet() }
        val created = PlatformServices(
            healthDataSource = AndroidHealthConnectDataSource(ctx, requester),
            gadgetbridgeController = AndroidGadgetbridgeController(ctx),
            aiCoachEngine = AndroidAiCoreCoachEngine(),
            configStore = AndroidDashboardConfigStore(ctx),
            platformName = "Android"
        )
        cachedServices = created
        return created
    }
}

private class AndroidDashboardConfigStore(context: Context) : DashboardConfigStore {
    private val prefs = context.getSharedPreferences("vitaldeck_dashboard_config", Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun loadConfig(): DashboardConfig? {
        val raw = prefs.getString(KEY_CONFIG, null) ?: return null
        return runCatching { json.decodeFromString<DashboardConfig>(raw) }.getOrNull()
    }

    override fun saveConfig(config: DashboardConfig) {
        prefs.edit().putString(KEY_CONFIG, json.encodeToString(config)).apply()
    }

    override fun clearConfig() {
        prefs.edit()
            .remove(KEY_CONFIG)
            .remove(KEY_CACHED_SNAPSHOT)
            .remove(KEY_AI_MEMORY)
            .remove(KEY_AI_BRIEF)
            .apply()
    }

    override fun loadCachedSnapshot(): DailyHealthSnapshot? {
        val raw = prefs.getString(KEY_CACHED_SNAPSHOT, null) ?: return null
        return runCatching { json.decodeFromString<DailyHealthSnapshot>(raw) }.getOrNull()
    }

    override fun saveCachedSnapshot(snapshot: DailyHealthSnapshot) {
        prefs.edit().putString(KEY_CACHED_SNAPSHOT, json.encodeToString(snapshot)).apply()
    }

    override fun loadAiMemory(): AiCoachMemory {
        val raw = prefs.getString(KEY_AI_MEMORY, null) ?: return AiCoachMemory()
        return runCatching { json.decodeFromString<AiCoachMemory>(raw) }.getOrDefault(AiCoachMemory())
    }

    override fun saveAiMemory(memory: AiCoachMemory) {
        prefs.edit().putString(KEY_AI_MEMORY, json.encodeToString(memory)).apply()
    }

    override fun loadCachedAiBrief(): AiCoachBrief? {
        val raw = prefs.getString(KEY_AI_BRIEF, null) ?: return null
        return runCatching { json.decodeFromString<AiCoachBrief>(raw) }.getOrNull()
    }

    override fun saveCachedAiBrief(brief: AiCoachBrief) {
        prefs.edit().putString(KEY_AI_BRIEF, json.encodeToString(brief)).apply()
    }

    companion object {
        private const val KEY_CONFIG = "dashboard_config_v1"
        private const val KEY_CACHED_SNAPSHOT = "cached_live_snapshot_v1"
        private const val KEY_AI_MEMORY = "ai_coach_memory_v1"
        private const val KEY_AI_BRIEF = "ai_coach_brief_v1"
    }
}

actual fun createPlatformServices(): PlatformServices = AndroidPlatformBridge.getServices()
