package org.sysarp.project

import androidx.compose.ui.window.ComposeUIViewController
import org.koin.mp.KoinPlatformTools
import org.koin.core.context.startKoin
import org.sysarp.project.di.appModule

fun MainViewController() = ComposeUIViewController {
    App()
}.also { startKoinIfNeeded() }

private fun startKoinIfNeeded() {
    if (KoinPlatformTools.defaultContext().getOrNull() == null) {
        startKoin { modules(appModule) }
    }
}
