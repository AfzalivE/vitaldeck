package com.vitaldeck.app.data

import com.vitaldeck.app.domain.model.DashboardConfig
import com.vitaldeck.app.domain.model.DashboardTab
import com.vitaldeck.app.domain.model.DashboardWidget
import com.vitaldeck.app.domain.model.TabIcon
import com.vitaldeck.app.domain.model.ThemeMode
import com.vitaldeck.app.domain.model.VisualPreset
import com.vitaldeck.app.domain.model.WidgetSize
import com.vitaldeck.app.domain.model.WidgetType

/**
 * Curated multi-tab dashboard layouts inspired by Garmin Connect, Apple Health, and Google Health.
 * Users can switch presets with one tap, then freely customize tabs, widget order, sizes, and visibility.
 */
object PresetLayouts {

    fun defaultConfig(): DashboardConfig = forPreset(VisualPreset.GARMIN_PERFORMANCE)

    fun forPreset(preset: VisualPreset, currentThemeMode: ThemeMode? = null): DashboardConfig {
        return when (preset) {
            VisualPreset.GARMIN_PERFORMANCE -> DashboardConfig(
                visualPreset = VisualPreset.GARMIN_PERFORMANCE,
                themeMode = currentThemeMode ?: ThemeMode.DARK,
                activeTabId = "tab_in_focus",
                compactSpacing = true,
                tabs = listOf(
                    DashboardTab(
                        id = "tab_in_focus",
                        title = "In Focus",
                        icon = TabIcon.DASHBOARD,
                        widgets = listOf(
                            DashboardWidget("w_readiness", WidgetType.READINESS_GAUGE, WidgetSize.HERO),
                            DashboardWidget("w_ai_coach", WidgetType.AI_COACH_BRIEF, WidgetSize.WIDE),
                            DashboardWidget("w_body_battery", WidgetType.BODY_BATTERY, WidgetSize.HALF),
                            DashboardWidget("w_stress", WidgetType.STRESS_LEVEL, WidgetSize.HALF),
                            DashboardWidget("w_hr", WidgetType.HEART_RATE, WidgetSize.WIDE),
                            DashboardWidget("w_steps", WidgetType.STEPS_CARD, WidgetSize.HALF),
                            DashboardWidget("w_hrv", WidgetType.HRV_STATUS, WidgetSize.HALF),
                            DashboardWidget("w_gb", WidgetType.GADGETBRIDGE_SYNC, WidgetSize.WIDE)
                        )
                    ),
                    DashboardTab(
                        id = "tab_training",
                        title = "Training",
                        icon = TabIcon.FITNESS,
                        widgets = listOf(
                            DashboardWidget("w_cardio", WidgetType.CARDIO_LOAD, WidgetSize.WIDE),
                            DashboardWidget("w_rings", WidgetType.ACTIVITY_RINGS, WidgetSize.WIDE),
                            DashboardWidget("w_workouts", WidgetType.RECENT_WORKOUTS, WidgetSize.WIDE),
                            DashboardWidget("w_spo2", WidgetType.SPO2_RESPIRATION, WidgetSize.HALF),
                            DashboardWidget("w_body", WidgetType.BODY_COMPOSITION, WidgetSize.HALF)
                        )
                    ),
                    DashboardTab(
                        id = "tab_recovery",
                        title = "Recovery",
                        icon = TabIcon.SLEEP,
                        widgets = listOf(
                            DashboardWidget("w_sleep", WidgetType.SLEEP_STAGES, WidgetSize.WIDE),
                            DashboardWidget("w_hrv_rec", WidgetType.HRV_STATUS, WidgetSize.HALF),
                            DashboardWidget("w_bb_rec", WidgetType.BODY_BATTERY, WidgetSize.HALF),
                            DashboardWidget("w_spo2_rec", WidgetType.SPO2_RESPIRATION, WidgetSize.WIDE)
                        )
                    )
                )
            )

            VisualPreset.APPLE_HEALTH_CLEAN -> DashboardConfig(
                visualPreset = VisualPreset.APPLE_HEALTH_CLEAN,
                themeMode = currentThemeMode ?: ThemeMode.LIGHT,
                activeTabId = "tab_summary",
                compactSpacing = false,
                tabs = listOf(
                    DashboardTab(
                        id = "tab_summary",
                        title = "Summary",
                        icon = TabIcon.HEART,
                        widgets = listOf(
                            DashboardWidget("w_rings", WidgetType.ACTIVITY_RINGS, WidgetSize.HERO),
                            DashboardWidget("w_ai_coach", WidgetType.AI_COACH_BRIEF, WidgetSize.WIDE),
                            DashboardWidget("w_hr", WidgetType.HEART_RATE, WidgetSize.WIDE),
                            DashboardWidget("w_sleep", WidgetType.SLEEP_STAGES, WidgetSize.WIDE),
                            DashboardWidget("w_steps", WidgetType.STEPS_CARD, WidgetSize.HALF),
                            DashboardWidget("w_spo2", WidgetType.SPO2_RESPIRATION, WidgetSize.HALF),
                            DashboardWidget("w_workouts", WidgetType.RECENT_WORKOUTS, WidgetSize.WIDE)
                        )
                    ),
                    DashboardTab(
                        id = "tab_vitals",
                        title = "Vitals",
                        icon = TabIcon.TRENDS,
                        widgets = listOf(
                            DashboardWidget("w_hrv", WidgetType.HRV_STATUS, WidgetSize.HALF),
                            DashboardWidget("w_body", WidgetType.BODY_COMPOSITION, WidgetSize.HALF),
                            DashboardWidget("w_readiness", WidgetType.READINESS_GAUGE, WidgetSize.WIDE),
                            DashboardWidget("w_stress", WidgetType.STRESS_LEVEL, WidgetSize.WIDE)
                        )
                    ),
                    DashboardTab(
                        id = "tab_devices",
                        title = "Devices",
                        icon = TabIcon.WATCH,
                        widgets = listOf(
                            DashboardWidget("w_gb", WidgetType.GADGETBRIDGE_SYNC, WidgetSize.HERO),
                            DashboardWidget("w_bb", WidgetType.BODY_BATTERY, WidgetSize.HALF),
                            DashboardWidget("w_cardio", WidgetType.CARDIO_LOAD, WidgetSize.HALF)
                        )
                    )
                )
            )

            VisualPreset.GOOGLE_HEALTH_FOCUS -> DashboardConfig(
                visualPreset = VisualPreset.GOOGLE_HEALTH_FOCUS,
                themeMode = currentThemeMode ?: ThemeMode.DARK,
                activeTabId = "tab_today",
                compactSpacing = false,
                tabs = listOf(
                    DashboardTab(
                        id = "tab_today",
                        title = "Today",
                        icon = TabIcon.BOLT,
                        widgets = listOf(
                            DashboardWidget("w_readiness", WidgetType.READINESS_GAUGE, WidgetSize.HERO),
                            DashboardWidget("w_ai_coach", WidgetType.AI_COACH_BRIEF, WidgetSize.WIDE),
                            DashboardWidget("w_cardio", WidgetType.CARDIO_LOAD, WidgetSize.WIDE),
                            DashboardWidget("w_steps", WidgetType.STEPS_CARD, WidgetSize.HALF),
                            DashboardWidget("w_body_battery", WidgetType.BODY_BATTERY, WidgetSize.HALF),
                            DashboardWidget("w_sleep", WidgetType.SLEEP_STAGES, WidgetSize.WIDE),
                            DashboardWidget("w_gb", WidgetType.GADGETBRIDGE_SYNC, WidgetSize.WIDE)
                        )
                    ),
                    DashboardTab(
                        id = "tab_coach",
                        title = "Coach",
                        icon = TabIcon.FITNESS,
                        widgets = listOf(
                            DashboardWidget("w_rings", WidgetType.ACTIVITY_RINGS, WidgetSize.WIDE),
                            DashboardWidget("w_workouts", WidgetType.RECENT_WORKOUTS, WidgetSize.WIDE),
                            DashboardWidget("w_hr", WidgetType.HEART_RATE, WidgetSize.WIDE)
                        )
                    ),
                    DashboardTab(
                        id = "tab_you",
                        title = "Vitals",
                        icon = TabIcon.STAR,
                        widgets = listOf(
                            DashboardWidget("w_hrv", WidgetType.HRV_STATUS, WidgetSize.HALF),
                            DashboardWidget("w_spo2", WidgetType.SPO2_RESPIRATION, WidgetSize.HALF),
                            DashboardWidget("w_stress", WidgetType.STRESS_LEVEL, WidgetSize.HALF),
                            DashboardWidget("w_body", WidgetType.BODY_COMPOSITION, WidgetSize.HALF)
                        )
                    )
                )
            )
        }
    }
}
