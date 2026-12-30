package com.vitaldeck.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vitaldeck.app.domain.model.ThemeMode
import com.vitaldeck.app.domain.model.VisualPreset

@Immutable
data class VitalDeckTokens(
    val preset: VisualPreset,
    val isDark: Boolean,
    val canvasBackground: Color,
    val cardBackground: Color,
    val cardElevated: Color,
    val cardBorder: Color,
    val cardBorderWidth: Dp,
    val cardCornerRadius: Dp,
    val gridSpacing: Dp,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val heartColor: Color,
    val sleepColor: Color,
    val stepsColor: Color,
    val moveRingColor: Color,
    val exerciseRingColor: Color,
    val stepsRingColor: Color,
    val stressLowColor: Color,
    val stressMedColor: Color,
    val stressHighColor: Color,
    val readinessColor: Color,
    val bodyBatteryColor: Color,
    val spo2Color: Color,
    val cardioLoadColor: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color
)

val LocalVitalDeckTokens = staticCompositionLocalOf<VitalDeckTokens> {
    garminTokens(isDark = true, compact = true)
}

private fun garminTokens(isDark: Boolean, compact: Boolean): VitalDeckTokens {
    val spacing = if (compact) 10.dp else 12.dp
    return if (isDark) {
        VitalDeckTokens(
            preset = VisualPreset.GARMIN_PERFORMANCE,
            isDark = true,
            canvasBackground = Color(0xFF090D12),
            cardBackground = Color(0xFF131A23),
            cardElevated = Color(0xFF1B2532),
            cardBorder = Color(0xFF263446),
            cardBorderWidth = 1.dp,
            cardCornerRadius = 14.dp,
            gridSpacing = spacing,
            accentPrimary = Color(0xFF00D1FF),
            accentSecondary = Color(0xFF10E589),
            heartColor = Color(0xFFFF4D67),
            sleepColor = Color(0xFF7B73FF),
            stepsColor = Color(0xFF00C2FF),
            moveRingColor = Color(0xFFFF3B6B),
            exerciseRingColor = Color(0xFF10E589),
            stepsRingColor = Color(0xFF00D1FF),
            stressLowColor = Color(0xFF29B6F6),
            stressMedColor = Color(0xFFFFA726),
            stressHighColor = Color(0xFFFF5252),
            readinessColor = Color(0xFF10E589),
            bodyBatteryColor = Color(0xFF38BDF8),
            spo2Color = Color(0xFF4DD0E1),
            cardioLoadColor = Color(0xFFFF9F1C),
            textPrimary = Color(0xFFF3F7FC),
            textSecondary = Color(0xFFA8B7C9),
            textMuted = Color(0xFF6B7D92)
        )
    } else {
        VitalDeckTokens(
            preset = VisualPreset.GARMIN_PERFORMANCE,
            isDark = false,
            canvasBackground = Color(0xFFEFF3F8),
            cardBackground = Color(0xFFFFFFFF),
            cardElevated = Color(0xFFF5F8FC),
            cardBorder = Color(0xFFD8E1EC),
            cardBorderWidth = 1.dp,
            cardCornerRadius = 14.dp,
            gridSpacing = spacing,
            accentPrimary = Color(0xFF0077B6),
            accentSecondary = Color(0xFF00A86B),
            heartColor = Color(0xFFE11D48),
            sleepColor = Color(0xFF5B4FE9),
            stepsColor = Color(0xFF0284C7),
            moveRingColor = Color(0xFFE11D48),
            exerciseRingColor = Color(0xFF16A34A),
            stepsRingColor = Color(0xFF0284C7),
            stressLowColor = Color(0xFF0284C7),
            stressMedColor = Color(0xFFEA580C),
            stressHighColor = Color(0xFFDC2626),
            readinessColor = Color(0xFF059669),
            bodyBatteryColor = Color(0xFF0284C7),
            spo2Color = Color(0xFF0891B2),
            cardioLoadColor = Color(0xFFD97706),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF475569),
            textMuted = Color(0xFF7B8BA0)
        )
    }
}

private fun appleTokens(isDark: Boolean, compact: Boolean): VitalDeckTokens {
    val spacing = if (compact) 10.dp else 12.dp
    return if (isDark) {
        VitalDeckTokens(
            preset = VisualPreset.APPLE_HEALTH_CLEAN,
            isDark = true,
            canvasBackground = Color(0xFF000000),
            cardBackground = Color(0xFF1C1C1E),
            cardElevated = Color(0xFF2C2C2E),
            cardBorder = Color(0xFF2F2F33),
            cardBorderWidth = 0.5.dp,
            cardCornerRadius = 18.dp,
            gridSpacing = spacing,
            accentPrimary = Color(0xFFFF375F),
            accentSecondary = Color(0xFF30D158),
            heartColor = Color(0xFFFF375F),
            sleepColor = Color(0xFF64D2FF),
            stepsColor = Color(0xFFFF9F0A),
            moveRingColor = Color(0xFFFA114F),
            exerciseRingColor = Color(0xFF92E82A),
            stepsRingColor = Color(0xFF00D4FF),
            stressLowColor = Color(0xFF64D2FF),
            stressMedColor = Color(0xFFFF9F0A),
            stressHighColor = Color(0xFFFF453A),
            readinessColor = Color(0xFF30D158),
            bodyBatteryColor = Color(0xFF0A84FF),
            spo2Color = Color(0xFF5AC8FA),
            cardioLoadColor = Color(0xFFFF9F0A),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFAEAEB2),
            textMuted = Color(0xFF7C7C82)
        )
    } else {
        VitalDeckTokens(
            preset = VisualPreset.APPLE_HEALTH_CLEAN,
            isDark = false,
            canvasBackground = Color(0xFFF2F2F7),
            cardBackground = Color(0xFFFFFFFF),
            cardElevated = Color(0xFFF2F2F7),
            cardBorder = Color(0xFFE5E5EA),
            cardBorderWidth = 0.dp,
            cardCornerRadius = 18.dp,
            gridSpacing = spacing,
            accentPrimary = Color(0xFFFF2D55),
            accentSecondary = Color(0xFF34C759),
            heartColor = Color(0xFFFF2D55),
            sleepColor = Color(0xFF5856D6),
            stepsColor = Color(0xFFFF6B00),
            moveRingColor = Color(0xFFFA114F),
            exerciseRingColor = Color(0xFF7ED321),
            stepsRingColor = Color(0xFF00B4D8),
            stressLowColor = Color(0xFF007AFF),
            stressMedColor = Color(0xFFFF9500),
            stressHighColor = Color(0xFFFF3B30),
            readinessColor = Color(0xFF34C759),
            bodyBatteryColor = Color(0xFF007AFF),
            spo2Color = Color(0xFF32ADE6),
            cardioLoadColor = Color(0xFFFF9500),
            textPrimary = Color(0xFF1C1C1E),
            textSecondary = Color(0xFF636366),
            textMuted = Color(0xFF8E8E93)
        )
    }
}

private fun googleTokens(isDark: Boolean, compact: Boolean): VitalDeckTokens {
    val spacing = if (compact) 12.dp else 14.dp
    return if (isDark) {
        VitalDeckTokens(
            preset = VisualPreset.GOOGLE_HEALTH_FOCUS,
            isDark = true,
            canvasBackground = Color(0xFF0E1513),
            cardBackground = Color(0xFF192421),
            cardElevated = Color(0xFF23322E),
            cardBorder = Color(0xFF2C3E39),
            cardBorderWidth = 0.dp,
            cardCornerRadius = 28.dp,
            gridSpacing = spacing,
            accentPrimary = Color(0xFF64E5C3),
            accentSecondary = Color(0xFF9ECBFF),
            heartColor = Color(0xFFFF8A80),
            sleepColor = Color(0xFFB39DDB),
            stepsColor = Color(0xFF64E5C3),
            moveRingColor = Color(0xFFFF8A65),
            exerciseRingColor = Color(0xFF64E5C3),
            stepsRingColor = Color(0xFF81D4FA),
            stressLowColor = Color(0xFF80CBC4),
            stressMedColor = Color(0xFFFFCC80),
            stressHighColor = Color(0xFFEF9A9A),
            readinessColor = Color(0xFF64E5C3),
            bodyBatteryColor = Color(0xFF80DEEA),
            spo2Color = Color(0xFF80D8FF),
            cardioLoadColor = Color(0xFFFFB74D),
            textPrimary = Color(0xFFEAF2EF),
            textSecondary = Color(0xFFAEC0BA),
            textMuted = Color(0xFF7B8E88)
        )
    } else {
        VitalDeckTokens(
            preset = VisualPreset.GOOGLE_HEALTH_FOCUS,
            isDark = false,
            canvasBackground = Color(0xFFEEF5F2),
            cardBackground = Color(0xFFFFFFFF),
            cardElevated = Color(0xFFE2EFEA),
            cardBorder = Color(0xFFD2E4DD),
            cardBorderWidth = 0.dp,
            cardCornerRadius = 28.dp,
            gridSpacing = spacing,
            accentPrimary = Color(0xFF006B58),
            accentSecondary = Color(0xFF1A73E8),
            heartColor = Color(0xFFD93025),
            sleepColor = Color(0xFF6750A4),
            stepsColor = Color(0xFF006B58),
            moveRingColor = Color(0xFFE37400),
            exerciseRingColor = Color(0xFF006B58),
            stepsRingColor = Color(0xFF1A73E8),
            stressLowColor = Color(0xFF00897B),
            stressMedColor = Color(0xFFFB8C00),
            stressHighColor = Color(0xFFD93025),
            readinessColor = Color(0xFF006B58),
            bodyBatteryColor = Color(0xFF00838F),
            spo2Color = Color(0xFF0277BD),
            cardioLoadColor = Color(0xFFE37400),
            textPrimary = Color(0xFF161D1B),
            textSecondary = Color(0xFF475753),
            textMuted = Color(0xFF748782)
        )
    }
}

private val VitalDeckTypography = Typography(
    headlineLarge = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    headlineSmall = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.2.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, lineHeight = 16.sp),
    labelMedium = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp)
)

@Composable
fun VitalDeckTheme(
    preset: VisualPreset,
    themeMode: ThemeMode,
    compactSpacing: Boolean,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val tokens = when (preset) {
        VisualPreset.GARMIN_PERFORMANCE -> garminTokens(darkTheme, compactSpacing)
        VisualPreset.APPLE_HEALTH_CLEAN -> appleTokens(darkTheme, compactSpacing)
        VisualPreset.GOOGLE_HEALTH_FOCUS -> googleTokens(darkTheme, compactSpacing)
    }

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = tokens.accentPrimary,
            secondary = tokens.accentSecondary,
            background = tokens.canvasBackground,
            surface = tokens.cardBackground,
            surfaceVariant = tokens.cardElevated,
            onPrimary = Color(0xFF061317),
            onBackground = tokens.textPrimary,
            onSurface = tokens.textPrimary,
            onSurfaceVariant = tokens.textSecondary,
            outline = tokens.cardBorder
        )
    } else {
        lightColorScheme(
            primary = tokens.accentPrimary,
            secondary = tokens.accentSecondary,
            background = tokens.canvasBackground,
            surface = tokens.cardBackground,
            surfaceVariant = tokens.cardElevated,
            onPrimary = Color.White,
            onBackground = tokens.textPrimary,
            onSurface = tokens.textPrimary,
            onSurfaceVariant = tokens.textSecondary,
            outline = tokens.cardBorder
        )
    }

    PlatformSystemBarsEffect(isDark = darkTheme)

    CompositionLocalProvider(LocalVitalDeckTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VitalDeckTypography,
            content = content
        )
    }
}
