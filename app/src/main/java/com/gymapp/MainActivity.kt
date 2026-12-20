package com.gymapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.view.WindowManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gymapp.data.ThemeMode
import kotlinx.coroutines.runBlocking

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Read the theme before the first frame so the app never flashes the wrong colors.
        val initial = runBlocking { container.settings.current() }
        container.startupSettings = initial
        if (savedInstanceState == null) handleQuickAdd(intent)
        showWallpaper(initial.wallpaper)

        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(initial)
            LaunchedEffect(settings.mode) {
                val style = if (settings.mode == ThemeMode.DARK) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            LaunchedEffect(settings.wallpaper) { showWallpaper(settings.wallpaper) }
            App(container) { NotificationPermissionPrompt() }
        }
    }

    /** Lets the phone's wallpaper show through the window (no permission needed), or restores the plain background. */
    private fun showWallpaper(on: Boolean) {
        if (on) {
            window.setFormat(PixelFormat.TRANSLUCENT) // an opaque surface would draw black over the wallpaper
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(0xFF121212.toInt()))
            window.setFormat(PixelFormat.OPAQUE)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleQuickAdd(intent)
    }

    private fun handleQuickAdd(intent: Intent?) {
        val action = intent?.getStringExtra(EXTRA_QUICK_ADD)?.let { runCatching { QuickAdd.valueOf(it) }.getOrNull() } ?: return
        intent.removeExtra(EXTRA_QUICK_ADD)
        container.quickAdd.value = action
    }

    companion object {
        const val EXTRA_QUICK_ADD = "com.gymapp.QUICK_ADD"
    }
}

/** Asks for notification permission (Android 13+) the first time the stopwatch runs. */
@Composable
private fun NotificationPermissionPrompt() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val stopwatch by context.container.stopwatch.state.collectAsStateWithLifecycle()
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(stopwatch != null) {
        if (stopwatch != null && !asked &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            asked = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
