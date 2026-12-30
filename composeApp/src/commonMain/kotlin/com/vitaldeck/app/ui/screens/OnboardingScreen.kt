package com.vitaldeck.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vitaldeck.app.domain.model.HealthPermissionState
import com.vitaldeck.app.domain.model.HealthPlatform
import com.vitaldeck.app.domain.model.VisualPreset
import com.vitaldeck.app.ui.theme.LocalVitalDeckTokens

@Composable
fun OnboardingScreen(
    platform: HealthPlatform,
    permissionState: HealthPermissionState,
    selectedPreset: VisualPreset,
    isGadgetbridgeSupported: Boolean,
    statusMessage: String?,
    onSelectPreset: (VisualPreset) -> Unit,
    onConnectHealth: () -> Unit,
    onOpenHealthSettings: () -> Unit,
    onOpenGadgetbridgeSetup: () -> Unit,
    onStartDemoMode: () -> Unit,
    onSkipToEmptyDashboard: () -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    val healthName = when (platform) {
        HealthPlatform.ANDROID_HEALTH_CONNECT -> "Health Connect"
        HealthPlatform.IOS_HEALTHKIT -> "Apple HealthKit"
        HealthPlatform.DEMO_SIMULATOR -> "Health Data"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvasBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Spacer(Modifier.height(6.dp))

        // Hero Brand Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.accentPrimary.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.HealthAndSafety,
                    contentDescription = null,
                    tint = tokens.accentPrimary,
                    modifier = Modifier.size(32.dp)
                )
            }
            Column {
                Text(
                    text = "Welcome to VitalDeck",
                    style = MaterialTheme.typography.headlineMedium,
                    color = tokens.textPrimary
                )
                Text(
                    text = "Your private, customizable health command center",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textSecondary
                )
            }
        }

        val cardBorder = if (tokens.cardBorderWidth > 0.dp) {
            BorderStroke(tokens.cardBorderWidth, tokens.cardBorder)
        } else {
            null
        }

        // Feature Highlights
        Surface(
            shape = RoundedCornerShape(tokens.cardCornerRadius),
            color = tokens.cardBackground,
            border = cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OnboardingFeatureRow(
                    icon = Icons.Rounded.HealthAndSafety,
                    tint = tokens.readinessColor,
                    title = "Connect $healthName",
                    body = "Pulls your real steps, heart rate, HRV, sleep stages, SpO2, workouts, and historical trends directly from your phone."
                )
                OnboardingFeatureRow(
                    icon = Icons.Rounded.DashboardCustomize,
                    tint = tokens.accentPrimary,
                    title = "3 Distinct Layouts & Custom Tabs",
                    body = "Switch between Garmin athletic grids, Apple Health summary stacks, and Google Material 3 tonal feeds."
                )
                if (isGadgetbridgeSupported) {
                    OnboardingFeatureRow(
                        icon = Icons.Rounded.Watch,
                        tint = tokens.bodyBatteryColor,
                        title = "Wearable Companion Sync",
                        body = "Works with OpenWatch, Fitbit, Health Sync, Gadgetbridge, and other Health Connect companion apps."
                    )
                }
                OnboardingFeatureRow(
                    icon = Icons.Rounded.Lock,
                    tint = tokens.sleepColor,
                    title = "On-Device AI Coach & Private",
                    body = "Gemini Nano 4 Fast & VitalDeck Pattern Engine synthesize sleep, HRV, and load locally on your phone."
                )
            }
        }

        // Quick Style & Layout Preset Selector with Visual Wireframe Previews
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Choose Your Starting Layout",
                style = MaterialTheme.typography.titleSmall,
                color = tokens.textSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VisualPreset.entries.forEach { preset ->
                    val active = preset == selectedPreset
                    val (label, layoutTag) = when (preset) {
                        VisualPreset.GARMIN_PERFORMANCE -> "Garmin" to "2-Col Grid"
                        VisualPreset.APPLE_HEALTH_CLEAN -> "Apple" to "Summary"
                        VisualPreset.GOOGLE_HEALTH_FOCUS -> "Google" to "M3 Focus"
                    }
                    Surface(
                        onClick = { onSelectPreset(preset) },
                        shape = RoundedCornerShape(16.dp),
                        color = if (active) tokens.accentPrimary.copy(alpha = 0.16f) else tokens.cardBackground,
                        border = if (active) {
                            BorderStroke(1.5.dp, tokens.accentPrimary)
                        } else {
                            cardBorder
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 11.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            // Mini layout wireframe preview
                            PresetMiniWireframe(
                                preset = preset,
                                tint = if (active) tokens.accentPrimary else tokens.textMuted
                            )
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (active) tokens.accentPrimary else tokens.textPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = layoutTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textMuted
                                )
                            }
                        }
                    }
                }
            }
        }

        if (statusMessage != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = tokens.cardioLoadColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, tokens.cardioLoadColor.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = statusMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.textPrimary,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Primary CTA: Connect Health Connect / HealthKit
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val primaryLabel = when (permissionState) {
                HealthPermissionState.NEEDS_INSTALL -> "Install / Update $healthName"
                HealthPermissionState.UNAVAILABLE -> "Open $healthName Settings"
                else -> "Connect $healthName"
            }

            Button(
                onClick = {
                    if (permissionState == HealthPermissionState.NEEDS_INSTALL ||
                        permissionState == HealthPermissionState.UNAVAILABLE
                    ) {
                        onOpenHealthSettings()
                    } else {
                        onConnectHealth()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = tokens.accentPrimary)
            ) {
                Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(primaryLabel, style = MaterialTheme.typography.titleMedium)
            }

            if (isGadgetbridgeSupported) {
                OutlinedButton(
                    onClick = onOpenGadgetbridgeSetup,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, tokens.cardBorder)
                ) {
                    Icon(Icons.Rounded.Watch, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Configure Wearable Sync")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onStartDemoMode) {
                    Icon(Icons.Rounded.Science, contentDescription = null, modifier = Modifier.size(16.dp), tint = tokens.textSecondary)
                    Spacer(Modifier.width(6.dp))
                    Text("Try Demo Mode", color = tokens.textSecondary)
                }
                TextButton(onClick = onSkipToEmptyDashboard) {
                    Text("Skip for Now", color = tokens.textMuted)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun OnboardingFeatureRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    body: String
) {
    val tokens = LocalVitalDeckTokens.current
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
            Text(body, style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
        }
    }
}

@Composable
private fun PresetMiniWireframe(
    preset: VisualPreset,
    tint: Color
) {
    val blockColor = tint.copy(alpha = 0.28f)
    val strongColor = tint.copy(alpha = 0.55f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        when (preset) {
            VisualPreset.GARMIN_PERFORMANCE -> {
                // Hero card + 2-column athletic grid
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(strongColor)
                )
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(4.dp))
                            .background(blockColor)
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(4.dp))
                            .background(blockColor)
                    )
                }
            }

            VisualPreset.APPLE_HEALTH_CLEAN -> {
                // Large header bar + single-column full-width Pinned/Highlights cards
                Box(
                    modifier = Modifier
                        .width(28.dp)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(strongColor)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(blockColor)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(5.dp))
                        .background(blockColor)
                )
            }

            VisualPreset.GOOGLE_HEALTH_FOCUS -> {
                // 3-stat tonal pill strip + rounded M3 Focus hero card
                Row(
                    modifier = Modifier.fillMaxWidth().height(11.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .clip(RoundedCornerShape(999.dp))
                                .background(blockColor)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(strongColor)
                )
            }
        }
    }
}
