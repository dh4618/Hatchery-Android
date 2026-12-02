package io.github.dh4618.hatchery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import io.github.dh4618.hatchery.model.AppModel
import io.github.dh4618.hatchery.ui.HatcheryRoot

class MainActivity : ComponentActivity() {
    private lateinit var model: AppModel

    /** Midnight, or the clock or time zone changing: today may be another day. */
    private val dayChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = model.refreshToday()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = (application as HatcheryApplication).model(intent)
        setContent {
            // The bars' icons follow the theme, light or dark, not the phone's setting.
            val dark = model.palette.isDark
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            // Each minute: the time-of-day theme turns over on the hour, not when the app is
            // next opened.
            LaunchedEffect(Unit) {
                while (true) {
                    delay(60_000)
                    model.refreshToday()
                }
            }
            HatcheryRoot(model)
        }
        model.settle()
    }

    override fun onStart() {
        super.onStart()
        model.refreshToday()
        model.refreshSettings()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(this, dayChanged, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStop() {
        unregisterReceiver(dayChanged)
        super.onStop()
    }
}
