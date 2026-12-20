package com.gymapp

import androidx.compose.ui.window.ComposeUIViewController
import com.gymapp.platform.IosContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import platform.UIKit.UIViewController

private val container: AppContainer by lazy {
    AppContainer(IosContext).apply {
        // Read settings before the first frame so the app opens with the right colors and tabs.
        startupSettings = runBlocking { settings.current() }
        stopwatch.restore()
        appScope.launch { repairPhotoPaths() }
    }
}

/** The app's root screen, called from Swift (MainViewControllerKt.MainViewController()). */
fun MainViewController(): UIViewController = ComposeUIViewController { App(container) }
