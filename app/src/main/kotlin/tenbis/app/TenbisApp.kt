package tenbis.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.withIndex
import kotlinx.coroutines.launch
import tenbis.app.data.AppStore
import tenbis.app.data.DeviceStateStore
import tenbis.app.notify.Notifications
import tenbis.app.widget.WidgetUpdater
import tenbis.app.work.Scheduler
import javax.inject.Inject

@HiltAndroidApp
class TenbisApp :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var store: AppStore

    @Inject lateinit var scope: CoroutineScope

    @Inject lateinit var device: DeviceStateStore

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        keepScheduleInStep()
        keepWidgetInStep()
    }

    /** Re-schedules whenever a reminder time changes. */
    private fun keepScheduleInStep() {
        scope.launch {
            store.settings
                .map { Triple(it.reminderMinutes, it.lastCallMinutes, it.reminderEnabled) }
                .distinctUntilChanged()
                .withIndex()
                // First value = app start: keep what is queued. Later values = a time changed: move the jobs.
                .collect { (i, _) -> Scheduler.schedule(this@TenbisApp, store.settings.first(), replace = i > 0) }
        }
    }

    /** Redraws the widget when the vouchers or the 10bis connection change. */
    private fun keepWidgetInStep() {
        scope.launch { store.vouchers.collect { WidgetUpdater.refresh(this@TenbisApp) } }
        scope.launch {
            device.state.map { it.sessionExpired to it.tenbisEmail }.distinctUntilChanged().collect {
                WidgetUpdater.refresh(
                    this@TenbisApp,
                )
            }
        }
    }
}
