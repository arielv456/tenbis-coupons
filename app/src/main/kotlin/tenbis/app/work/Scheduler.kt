package tenbis.app.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import tenbis.core.IsraelZone
import tenbis.core.ReminderRules
import tenbis.core.Settings
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Schedules the three daily jobs at exact times of day.
 *
 * Each job is one-time work queued for its next time; when it finishes it queues the next day's run.
 * (Periodic work drifted: re-queuing it with UPDATE keeps the first queue time but takes the new
 * delay, so every app start moved the reminder earlier — the 12:00 reminder came at ~10:30.)
 */
object Scheduler {
    private const val SYNC = "nightly-sync-v2"
    private const val REMINDER = "daily-reminder-v2"
    private const val LAST_CALL = "daily-last-call-v2"

    /** The periodic jobs of earlier versions. */
    private val OLD_PERIODIC = listOf("nightly-sync", "daily-reminder", "daily-last-call")
    private const val NIGHT_SYNC_MINUTES = 3 * 60 + 15

    /**
     * On app start pass [replace] = false: a job already queued keeps its time (and a running one is
     * not cancelled). When a reminder time changes pass true, so the job moves to the new time.
     */
    fun schedule(context: Context, settings: Settings, replace: Boolean) {
        val work = WorkManager.getInstance(context)
        OLD_PERIODIC.forEach { work.cancelUniqueWork(it) }
        val policy = if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        enqueueSync(context, ExistingWorkPolicy.KEEP)
        enqueueDaily(context, lastCall = false, settings, policy)
        enqueueDaily(context, lastCall = true, settings, policy)
    }

    fun enqueueSync(context: Context, policy: ExistingWorkPolicy) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            SYNC,
            policy,
            OneTimeWorkRequestBuilder<SyncWorker>()
                .setInitialDelay(delayUntil(NIGHT_SYNC_MINUTES))
                .setConstraints(online)
                .build(),
        )
    }

    fun enqueueDaily(context: Context, lastCall: Boolean, settings: Settings, policy: ExistingWorkPolicy) {
        val minutes = if (lastCall) settings.lastCallMinutes else settings.reminderMinutes
        WorkManager.getInstance(context).enqueueUniqueWork(
            if (lastCall) LAST_CALL else REMINDER,
            policy,
            OneTimeWorkRequestBuilder<DailyWorker>()
                .setInitialDelay(delayUntil(minutes))
                .setConstraints(online)
                .setInputData(workDataOf(DailyWorker.KEY_LAST_CALL to lastCall))
                .build(),
        )
    }

    /**
     * Runs a job's body so that the next day still gets queued after an error. A stop (the network
     * dropped, Android stopped the work) is passed on: WorkManager retries this run, so nothing is queued.
     */
    suspend fun runKeepingSchedule(body: suspend () -> ListenableWorker.Result): ListenableWorker.Result =
        try {
            body()
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: Exception) {
            // Any other error fails only this run; the caller still queues the next one.
            ListenableWorker.Result.failure()
        }

    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Time from now until the next [minuteOfDay] in Israel. */
    fun delayUntil(minuteOfDay: Int, now: ZonedDateTime = ZonedDateTime.now(IsraelZone)): Duration {
        var target = now.toLocalDate().atTime(LocalTime.of(minuteOfDay / 60 % 24, minuteOfDay % 60)).atZone(IsraelZone)
        if (!target.isAfter(now)) target = target.plusDays(1)
        return Duration.between(now, target)
    }

    /**
     * True when the reminder should already have run today and did not: Android probably killed it
     * (spec, "אנדרואיד הרג את התזכורת"). The home screen then links to the battery setting.
     */
    fun reminderMissedToday(reminderRanDay: String?, settings: Settings, now: ZonedDateTime = ZonedDateTime.now(IsraelZone)): Boolean {
        if (!settings.reminderEnabled || !ReminderRules.isBudgetDay(now.toLocalDate(), settings)) return false
        val minute = now.hour * 60 + now.minute
        return minute > settings.reminderMinutes + 60 && reminderRanDay != now.toLocalDate().toString()
    }
}
