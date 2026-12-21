package io.github.leonardroepcke.fallow

import android.app.Application
import io.github.leonardroepcke.fallow.android.Blocker
import io.github.leonardroepcke.fallow.android.GuardControls
import io.github.leonardroepcke.fallow.android.Monitor
import io.github.leonardroepcke.fallow.android.MonitorService
import io.github.leonardroepcke.fallow.android.Notices
import io.github.leonardroepcke.fallow.android.RealHub
import io.github.leonardroepcke.fallow.core.Permission
import io.github.leonardroepcke.fallow.core.Screen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow

class FallowApplication : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val hub: RealHub by lazy { RealHub(this, scope) }
    val notices: Notices by lazy { Notices(this) }
    val blocker: Blocker by lazy { Blocker(this) }
    val monitor: Monitor by lazy { Monitor(this) }
    val guard = MutableStateFlow<GuardControls?>(null)
    val guardScreen = MutableStateFlow<Screen?>(null)

    override fun onCreate() {
        super.onCreate()
        notices.createChannels()
        hub.onRefresh = {
            startMonitor()
            monitor.wake()
        }
        startMonitor()
    }

    private fun startMonitor() {
        val canWatch = listOf(Permission.USAGE_ACCESS, Permission.ACCESSIBILITY).any(hub.access::isGranted)
        if (canWatch) MonitorService.start(this)
    }
}
