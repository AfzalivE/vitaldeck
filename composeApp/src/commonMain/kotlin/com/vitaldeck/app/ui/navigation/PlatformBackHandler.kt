package com.vitaldeck.app.ui.navigation

import androidx.compose.runtime.Composable

/**
 * Platform-aware system Back gesture / hardware Back button handler.
 * Wired to `androidx.activity.compose.BackHandler` on Android.
 */
@Composable
expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)
