package com.vitaldeck.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Displays VitalDeck's privacy rationale when opened from Android Health Connect settings.
 */
class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = "VitalDeck Privacy Policy",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "VitalDeck reads your Health Connect metrics and full historical records " +
                                "(steps, heart rate, HRV, sleep stages, blood oxygen, respiratory rate, workouts, " +
                                "body metrics, and hydration — including history beyond 30 days and periodic background sync) " +
                                "solely to keep your local multi-year archive, dashboard, and on-device AI Coach up to date.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Your health data never leaves your device. VitalDeck does not upload, " +
                                "sell, or share telemetry with third-party servers.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(onClick = { finish() }) {
                            Text("Close")
                        }
                    }
                }
            }
        }
    }
}
