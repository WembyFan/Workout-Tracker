package com.trainlog.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.trainlog.app.data.Store
import com.trainlog.app.data.plannedTemplate
import com.trainlog.app.ui.App
import com.trainlog.app.ui.LaunchRequest
import java.time.LocalDate
import com.trainlog.app.ui.TrainLogTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(applicationContext)
        // Light status-bar icons on the always-dark app, whatever the phone's theme.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            TrainLogTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    App()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        TodayWidget.refresh(this) // the date may have changed since the widget last drew
    }

    /** Widget tap: resume the workout, or start today's planned one, else open the Gym tab. */
    private fun handleIntent(intent: Intent?) {
        if (intent?.action != TodayWidget.ACTION_START_TODAY) return
        val d = Store.data.value
        val today = LocalDate.now()
        val plan = plannedTemplate(d, today)
        LaunchRequest.pending = when {
            d.active != null -> LaunchRequest.OPEN_WORKOUT
            plan != null && d.sessions.none { it.date == today } -> {
                Store.startWorkout(plan)
                LaunchRequest.OPEN_WORKOUT
            }
            else -> LaunchRequest.OPEN_GYM
        }
    }
}
