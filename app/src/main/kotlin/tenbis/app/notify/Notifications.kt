package tenbis.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import tenbis.app.MainActivity
import tenbis.app.R
import tenbis.app.data.AppStore
import tenbis.app.purchase.OpenTenbisActivity
import tenbis.core.IsraelZone
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject

/** Where a notification, the widget or a launcher shortcut lands in the app. */
object OpenTarget {
    const val EXTRA = "open"
    const val CHECKOUT = "checkout"
    const val PURCHASE = "purchase"
    const val REVIEW = "review"
    const val RECONNECT = "reconnect"
    const val SETTINGS = "settings"
    const val HOME = "home"
}

/** The balance reminder's content. [inAppBuying] off: לקנייה opens 10bis instead of the confirm sheet. */
data class BalanceReminder(
    val balance: Double,
    val voucherAmount: Int,
    val vendorName: String,
    val lastCall: Boolean,
    val inAppBuying: Boolean,
)

/** New expiry and review news for the digest. */
data class DigestCounts(val expiringLastDay: Int, val expiringThisWeek: Int, val toReview: Int) {
    val expiring: Int get() = expiringLastDay + expiringThisWeek
}

/**
 * All notifications of the app (spec, "התראות"). At most two optional ones a day: the balance
 * reminder and the last call. Expiry and review news are joined into one digest.
 */
object Notifications {
    private const val CHANNEL_PURCHASE = "purchase"
    private const val CHANNEL_VOUCHERS = "vouchers"
    private const val CHANNEL_CONNECTION = "connection"

    private const val ID_BALANCE = 1
    private const val ID_DIGEST = 2
    private const val ID_SESSION = 3
    private const val ID_SYNC_BROKEN = 4
    private const val ID_PURCHASE_RESULT = 5

    const val ACTION_NOT_TODAY = "tenbis.app.NOT_TODAY"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_PURCHASE, context.getString(R.string.channel_purchase), NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CHANNEL_VOUCHERS, context.getString(R.string.channel_vouchers), NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(
                    CHANNEL_CONNECTION,
                    context.getString(R.string.channel_connection),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            ),
        )
    }

    fun canNotify(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /**
     * "נשארו ₪X היום" with לקנייה / לא היום. The last call has only לקנייה.
     * With in-app buying off, לקנייה opens 10bis (its app if installed, else the site) instead of the confirm sheet.
     */
    fun showBalance(context: Context, reminder: BalanceReminder) {
        val title = if (reminder.lastCall) R.string.notify_balance_last_call else R.string.notify_balance
        val builder =
            base(context, CHANNEL_PURCHASE, OpenTarget.PURCHASE)
                .setContentTitle(context.getString(title, money(reminder.balance)))
                .setContentText(context.getString(R.string.notify_balance_offer, reminder.vendorName, reminder.voucherAmount))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .addAction(0, context.getString(R.string.notify_buy), buyIntent(context, reminder.inAppBuying))
        if (!reminder.lastCall) builder.addAction(0, context.getString(R.string.notify_not_today), notTodayIntent(context))
        notify(context, ID_BALANCE, builder)
    }

    private fun buyIntent(context: Context, inAppBuying: Boolean): PendingIntent {
        if (inAppBuying) return open(context, OpenTarget.PURCHASE, 10)
        val intent = Intent(context, OpenTenbisActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, 12, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun notTodayIntent(context: Context): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).setAction(ACTION_NOT_TODAY)
        return PendingIntent.getBroadcast(context, 11, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun cancelBalance(context: Context) = NotificationManagerCompat.from(context).cancel(ID_BALANCE)

    /** @param unknown the network broke mid-purchase and it is not clear whether it went through */
    fun showPurchaseResult(context: Context, success: Boolean, message: String, unknown: Boolean = false) {
        val title =
            when {
                success -> R.string.notify_bought
                unknown -> R.string.notify_purchase_unclear
                else -> R.string.notify_purchase_failed
            }
        val builder =
            base(context, CHANNEL_PURCHASE, if (success || unknown) OpenTarget.HOME else OpenTarget.PURCHASE)
                .setContentTitle(context.getString(title))
                .setContentText(message)
        notify(context, ID_PURCHASE_RESULT, builder)
    }

    /** One notification for "about to expire" and "something to review". */
    fun showDigest(context: Context, digest: DigestCounts) {
        val lines = digestLines(context, digest)
        if (lines.isEmpty()) return
        val expiring = digest.expiring > 0
        val fallback = context.getString(if (expiring) R.string.digest_use_soon else R.string.digest_disagree)
        val builder =
            base(context, CHANNEL_VOUCHERS, if (expiring) OpenTarget.CHECKOUT else OpenTarget.REVIEW)
                .setContentTitle(lines.first())
                .setContentText(lines.drop(1).joinToString(", ").ifEmpty { fallback })
                .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
        if (expiring) builder.addAction(0, context.getString(R.string.widget_label), open(context, OpenTarget.CHECKOUT, 20))
        if (digest.toReview > 0) builder.addAction(0, context.getString(R.string.notify_open), open(context, OpenTarget.REVIEW, 21))
        notify(context, ID_DIGEST, builder)
    }

    private fun digestLines(context: Context, digest: DigestCounts): List<String> {
        fun line(plural: Int, count: Int) = context.resources.getQuantityString(plural, count, count).takeIf { count > 0 }
        return listOfNotNull(
            line(R.plurals.digest_last_day, digest.expiringLastDay),
            line(R.plurals.digest_this_week, digest.expiringThisWeek),
            line(R.plurals.digest_review, digest.toReview),
        )
    }

    fun showSessionExpired(context: Context) {
        val builder =
            base(context, CHANNEL_CONNECTION, OpenTarget.RECONNECT)
                .setContentTitle(context.getString(R.string.notify_session_title))
                .setContentText(context.getString(R.string.notify_session_text))
                .addAction(0, context.getString(R.string.notify_connect), open(context, OpenTarget.RECONNECT, 30))
        notify(context, ID_SESSION, builder)
    }

    fun showSyncBroken(context: Context) {
        val builder =
            base(context, CHANNEL_CONNECTION, OpenTarget.SETTINGS)
                .setContentTitle(context.getString(R.string.notify_sync_broken_title))
                .setContentText(context.getString(R.string.notify_sync_broken_text))
                .addAction(0, context.getString(R.string.notify_open), open(context, OpenTarget.SETTINGS, 40))
        notify(context, ID_SYNC_BROKEN, builder)
    }

    fun openIntent(context: Context, target: String): Intent =
        Intent(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(OpenTarget.EXTRA, target)

    private fun open(context: Context, target: String, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            openIntent(context, target),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun base(context: Context, channel: String, target: String): NotificationCompat.Builder =
        NotificationCompat
            .Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_voucher)
            .setAutoCancel(true)
            .setContentIntent(open(context, target, target.hashCode()))

    private fun notify(context: Context, id: Int, builder: NotificationCompat.Builder) {
        if (!canNotify(context)) return
        runCatching { NotificationManagerCompat.from(context).notify(id, builder.build()) }
    }

    private fun money(value: Double): String =
        if (value % 1.0 ==
            0.0
        ) {
            value.toInt().toString()
        } else {
            String.format(Locale.ROOT, "%.2f", value)
        }
}

/** context.getString(R.string.notify_not_today): silence until tomorrow, with one tap and without opening the app. */
@AndroidEntryPoint
class NotificationActionReceiver : BroadcastReceiver() {
    @Inject lateinit var store: AppStore

    @Inject lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Notifications.ACTION_NOT_TODAY) return
        Notifications.cancelBalance(context)
        val pending = goAsync()
        scope.launch {
            try {
                val today = LocalDate.now(IsraelZone).toString()
                store.updateSettings { it.copy(snoozedDay = today) }
            } finally {
                pending.finish()
            }
        }
    }
}
