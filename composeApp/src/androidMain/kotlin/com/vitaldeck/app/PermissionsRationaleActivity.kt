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
                            text = "VitalDeck reads your Health Connect metrics (steps, heart rate, HRV, " +
                                "sleep stages, blood oxygen, respiratory rate, workouts, body metrics, and hydration) " +
                                "solely to render your personalized dashboard and compute on-device readiness, " +
                                "Body Battery, and Cardio Load insights.",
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
