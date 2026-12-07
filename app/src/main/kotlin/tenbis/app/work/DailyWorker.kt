package tenbis.app.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import tenbis.app.data.AppStore
import tenbis.app.data.DeviceState
import tenbis.app.data.DeviceStateStore
import tenbis.app.notify.BalanceReminder
import tenbis.app.notify.DigestCounts
import tenbis.app.notify.Notifications
import tenbis.app.sync.TenbisSession
import tenbis.app.widget.WidgetUpdater
import tenbis.core.DailyBudget
import tenbis.core.IsraelZone
import tenbis.core.ReminderRules
import tenbis.core.Settings
import tenbis.core.Voucher
import tenbis.core.boughtOn
import tenbis.core.status
import tenbis.core.toIsraelDate
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * The daily reminder and the last call (spec, "קנייה יומית"). On a budget day, outside quiet hours:
 * check the balance, log it (to learn when the budget resets), and offer one voucher if it is worth it.
 * The reminder run also sends the joined expiry / review digest.
 */
@HiltWorker
class DailyWorker
    @AssistedInject
    constructor(
        @Assisted private val context: Context,
        @Assisted params: WorkerParameters,
        private val session: TenbisSession,
        private val store: AppStore,
        private val device: DeviceStateStore,
    ) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val lastCall = inputData.getBoolean(KEY_LAST_CALL, false)
            val result = Scheduler.runKeepingSchedule { runDaily(lastCall) }
            // Queue tomorrow's run at the set time (read again: it may have changed while this ran).
            Scheduler.enqueueDaily(context, lastCall, store.settings.first(), ExistingWorkPolicy.REPLACE)
            return result
        }

        private suspend fun runDaily(lastCall: Boolean): Result {
            val settings = store.settings.first()
            val now = ZonedDateTime.now(IsraelZone)
            val state = device.now()
            if (!lastCall) device.update { it.copy(reminderRanDay = now.toLocalDate().toString()) }
            if (ReminderRules.inQuietHours(now.minuteOfDay, settings)) return Result.success()
            // Expiry and review do not wait for a budget day: a voucher can expire on Saturday too.
            if (!lastCall) sendDigest(settings)
            if (budgetWorthChecking(lastCall, settings, state, now.toLocalDate())) checkBudget(lastCall, settings, state, now)
            return Result.success()
        }

        private fun budgetWorthChecking(lastCall: Boolean, settings: Settings, state: DeviceState, today: LocalDate): Boolean {
            if (state.tenbisEmail == null || !ReminderRules.isBudgetDay(today, settings)) return false
            if (!settings.reminderEnabled || state.syncBroken) return false
            return !lastCall || lastCallStillUseful(settings, state, today)
        }

        /** The last call follows up a reminder shown today that I did not act on. */
        private fun lastCallStillUseful(settings: Settings, state: DeviceState, today: LocalDate): Boolean =
            settings.lastCallEnabled && state.reminderShownDay == today.toString() && state.reminderTouchedDay != today.toString()

        private suspend fun checkBudget(lastCall: Boolean, settings: Settings, state: DeviceState, now: ZonedDateTime) {
            // The balance comes with the monthly report, which the sync reads and logs.
            val outcome = session.sync(monthsBack = 1)
            alertSessionExpiredOnce(context, device, outcome.error)
            val balance = outcome.dailyBalance ?: return
            val today = now.toLocalDate()
            val budget = DailyBudget(balance, outcome.dailyLimit ?: 0.0)
            if (ReminderRules.shouldOfferPurchase(budget, boughtToday(today), today, now.minuteOfDay, settings)) {
                remind(balance, lastCall, settings, state, today)
            }
            WidgetUpdater.refresh(context)
        }

        private suspend fun remind(balance: Double, lastCall: Boolean, settings: Settings, state: DeviceState, today: LocalDate) {
            Notifications.showBalance(
                context,
                BalanceReminder(balance, settings.purchaseAmount, settings.preferredVendor.hebrewName, lastCall, state.purchaseApiEnabled),
            )
            if (!lastCall) device.update { it.copy(reminderShownDay = today.toString()) }
        }

        /** A voucher bought today — by the app or on the 10bis site — means silence. */
        private suspend fun boughtToday(today: LocalDate): Boolean {
            val boughtOnSite = store.vouchers.first().any { it.purchasedAt?.toIsraelDate() == today }
            return boughtOnSite || store.purchases.first().boughtOn(today.toString())
        }

        private suspend fun sendDigest(settings: Settings) {
            val news = DigestNews(store.vouchers.first(), device.now().announced, settings.expiryReminders, System.currentTimeMillis())
            if (news.isEmpty) return
            Notifications.showDigest(context, news.counts())
            device.update { it.copy(announced = (it.announced + news.keys).toList().takeLast(ANNOUNCED_KEPT).toSet()) }
        }

        companion object {
            const val KEY_LAST_CALL = "lastCall"
            private const val ANNOUNCED_KEPT = 500
        }
    }

private val ZonedDateTime.minuteOfDay: Int get() = hour * 60 + minute

/** What the expiry / review digest has not announced yet. Each voucher is announced once per window. */
internal class DigestNews(vouchers: List<Voucher>, announced: Set<String>, expiryReminders: Boolean, private val now: Long) {
    private val expiring = (if (expiryReminders) ReminderRules.expiringNow(vouchers, now) else emptyList()).filter { key(it) !in announced }
    private val review = vouchers.filter { it.status(now).needsReview && reviewKey(it) !in announced }

    val isEmpty: Boolean get() = expiring.isEmpty() && review.isEmpty()

    /** What to remember as announced. */
    val keys: List<String> get() = expiring.map(::key) + review.map(::reviewKey)

    fun counts(): DigestCounts =
        DigestCounts(
            expiringLastDay = count(ReminderRules.ExpiryWindow.LAST_DAY),
            expiringThisWeek = count(ReminderRules.ExpiryWindow.WEEK),
            toReview = review.size,
        )

    private fun count(window: ReminderRules.ExpiryWindow): Int = expiring.count { ReminderRules.expiryWindow(it, now) == window }

    private fun key(voucher: Voucher) = "${voucher.orderId}:${ReminderRules.expiryWindow(voucher, now)?.key}"

    private fun reviewKey(voucher: Voucher) = "${voucher.orderId}:review"
}
