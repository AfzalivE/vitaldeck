package com.vitaldeck.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.health.connect.client.PermissionController
import com.vitaldeck.app.data.AndroidPlatformBridge
import kotlinx.coroutines.CompletableDeferred

class MainActivity : ComponentActivity() {

    private var pendingPermissionDeferred: CompletableDeferred<Set<String>>? = null

    private val healthPermissionLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted: Set<String> ->
        pendingPermissionDeferred?.complete(granted)
        pendingPermissionDeferred = null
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
    }
}
