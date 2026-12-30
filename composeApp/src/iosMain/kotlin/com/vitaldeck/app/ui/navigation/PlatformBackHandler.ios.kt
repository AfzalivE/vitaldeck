package com.vitaldeck.app.ui.navigation

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // iOS uses top-bar back actions and interactive sheet dismissal.
}
