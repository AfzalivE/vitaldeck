package com.vitaldeck.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.health.connect.client.PermissionController
import com.vitaldeck.app.data.AndroidPlatformBridge
import kotlinx.coroutines.CompletableDeferred

class MainActivity : ComponentActivity() {

    private var pendingPermissionDeferred: CompletableDeferred<Set<String>>? = null

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Best-effort: foreground dataSync worker still runs even if declined */ }

    private val healthPermissionLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted: Set<String> ->
        pendingPermissionDeferred?.complete(granted)
        pendingPermissionDeferred = null
        if (granted.isNotEmpty()) {
            requestNotificationPermissionOnceIfNeeded()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        AndroidPlatformBridge.initialize(
            context = this,
            requestHealthPermissions = { permissions ->
                val deferred = CompletableDeferred<Set<String>>()
                pendingPermissionDeferred = deferred
                runOnUiThread {
                    healthPermissionLauncher.launch(permissions)
                }
                deferred.await()
            }
        )

        setContent {
            VitalDeckApp()
        }
    }

    override fun onResume() {
        super.onResume()
        AppForegroundNotifier.notifyResumed()
        requestNotificationPermissionOnceIfNeeded()
    }

    private fun requestNotificationPermissionOnceIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val alreadyGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (alreadyGranted) return

        val prefs = getSharedPreferences("vitaldeck_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("asked_post_notifications_v1", false)) return
        prefs.edit().putBoolean("asked_post_notifications_v1", true).apply()
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
