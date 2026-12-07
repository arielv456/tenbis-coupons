package tenbis.app.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import tenbis.app.data.DeviceStateStore
import tenbis.app.notify.Notifications
import tenbis.app.sync.TenbisSession
import tenbis.app.widget.WidgetUpdater
import tenbis.core.SyncError

/** Nightly sync (spec, "סנכרון"). Also raises the two connection alerts. */
@HiltWorker
class SyncWorker
    @AssistedInject
    constructor(
        @Assisted private val context: Context,
        @Assisted params: WorkerParameters,
        private val session: TenbisSession,
        private val device: DeviceStateStore,
    ) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val result = Scheduler.runKeepingSchedule { runSync() }
            Scheduler.enqueueSync(context, ExistingWorkPolicy.REPLACE) // tomorrow night
            return result
        }

        private suspend fun runSync(): Result {
            val before = device.now()
            if (before.tenbisEmail == null) return Result.success()
            val outcome = session.sync(monthsBack = 2, nightly = true)
            alertSessionExpiredOnce(context, device, outcome.error)
            val after = device.now()
            if (after.nightFailures == 2 && before.nightFailures < 2 && outcome.error != SyncError.SESSION_EXPIRED) {
                Notifications.showSyncBroken(context)
            }
            WidgetUpdater.refresh(context)
            return Result.success()
        }
    }

/** The "reconnect to 10bis" notification, once per expired session. */
internal suspend fun alertSessionExpiredOnce(context: Context, device: DeviceStateStore, error: SyncError?) {
    if (error != SyncError.SESSION_EXPIRED || device.now().sessionAlertShown) return
    Notifications.showSessionExpired(context)
    device.update { it.copy(sessionAlertShown = true) }
}
