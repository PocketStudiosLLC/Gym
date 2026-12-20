package com.gymapp

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.gymapp.platform.StopwatchNotice
import com.gymapp.timer.StopwatchService

class GymApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // The stopwatch notification is a foreground service that lives in this module.
        StopwatchNotice.sync = { context, state ->
            if (state != null && !state.stopped) {
                val intent = Intent(context, StopwatchService::class.java).setAction(StopwatchService.ACTION_REFRESH)
                runCatching { ContextCompat.startForegroundService(context, intent) }
            } else {
                context.stopService(Intent(context, StopwatchService::class.java))
            }
        }
        container = AppContainer(this)
        container.stopwatch.restore()
    }
}

val Context.container: AppContainer
    get() = (applicationContext as GymApplication).container
