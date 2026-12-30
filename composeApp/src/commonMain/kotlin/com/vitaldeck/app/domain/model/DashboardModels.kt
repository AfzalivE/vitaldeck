package com.vitaldeck.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class VisualPreset(
    val displayName: String,
    val subtitle: String
) {
    GARMIN_PERFORMANCE(
        displayName = "Garmin Performance",
        subtitle = "In Focus hero, 2-col telemetry grid, sharp borders"
    ),
    APPLE_HEALTH_CLEAN(
        displayName = "Apple Health Clean",
        subtitle = "iOS large title, full-width Pinned & Highlights stack"
    ),
    GOOGLE_HEALTH_FOCUS(
        displayName = "Google Health Focus",
        subtitle = "Quick-glance stat strip, borderless M3 tonal cards"
    )
}

@Serializable
enum class ThemeMode(val displayName: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light")
}

@Serializable
enum class WidgetSize(val displayName: String, val spanColumns: Int) {
    COMPACT("Compact", 1),
    HALF("Half", 1),
    WIDE("Wide", 2),
    HERO("Hero", 2)
}

@Serializable
enum class WidgetCategory(val displayName: String) {
    OVERVIEW("Overview"),
    ACTIVITY("Activity"),
    VITALS("Heart & Vitals"),
    RECOVERY("Sleep & Recovery"),
    DEVICES("Devices & Sync")
}

@Serializable
enum class WidgetType(
    val displayName: String,
    val description: String,
    val category: WidgetCategory,
    val defaultSize: WidgetSize
) {
    READINESS_GAUGE(
        displayName = "Training Readiness",
        description = "Composite readiness score driven by HRV, sleep, and resting HR",
        category = WidgetCategory.OVERVIEW,
        defaultSize = WidgetSize.HERO
    ),
    ACTIVITY_RINGS(
        displayName = "Activity Rings",
        description = "Concentric Move, Exercise, and Step goal rings",
        category = WidgetCategory.ACTIVITY,
        defaultSize = WidgetSize.WIDE
    ),
    BODY_BATTERY(
        displayName = "Body Battery",
        description = "Estimated energy reserve with overnight recharge and daytime drain",
        category = WidgetCategory.RECOVERY,
        defaultSize = WidgetSize.HALF
    ),
    STEPS_CARD(
        displayName = "Steps & Distance",
        description = "Daily step counter with 7-day trend bar chart",
        category = WidgetCategory.ACTIVITY,
        defaultSize = WidgetSize.HALF
    ),
    HEART_RATE(
        displayName = "Heart Rate",
        description = "Current, resting, min/max BPM and intraday curve",
        category = WidgetCategory.VITALS,
        defaultSize = WidgetSize.WIDE
    ),
    SLEEP_STAGES(
        displayName = "Sleep Stages",
        description = "Sleep score, duration, efficiency, and stage breakdown",
        category = WidgetCategory.RECOVERY,
        defaultSize = WidgetSize.WIDE
    ),
    HRV_STATUS(
        displayName = "HRV Status",
        description = "Heart rate variability vs personal baseline",
        category = WidgetCategory.VITALS,
        defaultSize = WidgetSize.HALF
    ),
    CARDIO_LOAD(
        displayName = "Cardio Load",
        description = "Target cardiovascular load zone and 7-day workload",
        category = WidgetCategory.ACTIVITY,
        defaultSize = WidgetSize.WIDE
    ),
    STRESS_LEVEL(
        displayName = "Stress Monitor",
        description = "All-day stress score and hourly stress distribution",
        category = WidgetCategory.RECOVERY,
        defaultSize = WidgetSize.HALF
    ),
    SPO2_RESPIRATION(
        displayName = "SpO2 & Vitals",
        description = "Blood oxygen saturation, respiration rate, and VO2 Max",
        category = WidgetCategory.VITALS,
        defaultSize = WidgetSize.HALF
    ),
    RECENT_WORKOUTS(
        displayName = "Recent Workouts",
        description = "Latest recorded workouts with heart rate and training load",
        category = WidgetCategory.ACTIVITY,
        defaultSize = WidgetSize.WIDE
    ),
    BODY_COMPOSITION(
        displayName = "Body & Hydration",
        description = "Weight, body fat percentage, and daily hydration progress",
        category = WidgetCategory.OVERVIEW,
        defaultSize = WidgetSize.HALF
    ),
    GADGETBRIDGE_SYNC(
        displayName = "Wearable Sync",
        description = "Trigger device sync via your companion app (OpenWatch, Fitbit, Health Sync, Gadgetbridge)",
        category = WidgetCategory.DEVICES,
        defaultSize = WidgetSize.WIDE
    ),
    AI_COACH_BRIEF(
        displayName = "AI Coach Brief",
        description = "Deep cross-metric sleep, recovery & workout patterns powered by Gemini Nano 4 Fast",
        category = WidgetCategory.OVERVIEW,
        defaultSize = WidgetSize.WIDE
    )
}

@Serializable
enum class TabIcon(val label: String) {
    DASHBOARD("Dashboard"),
    HEART("Heart"),
    SLEEP("Sleep"),
    FITNESS("Fitness"),
    WATCH("Watch"),
    TRENDS("Trends"),
    STAR("Favorites"),
    BOLT("Energy"),
    AI_COACH("AI Coach")
}

@Serializable
data class DashboardWidget(
    val id: String,
    val type: WidgetType,
    val size: WidgetSize = type.defaultSize,
    val visible: Boolean = true
)

@Serializable
data class DashboardTab(
    val id: String,
    val title: String,
    val icon: TabIcon = TabIcon.DASHBOARD,
    val widgets: List<DashboardWidget>
)

@Serializable
data class DashboardConfig(
    val visualPreset: VisualPreset = VisualPreset.GARMIN_PERFORMANCE,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val tabs: List<DashboardTab>,
    val activeTabId: String,
    val demoModeEnabled: Boolean = false,
    val hasCompletedOnboarding: Boolean = false,
    val compactSpacing: Boolean = false
)
