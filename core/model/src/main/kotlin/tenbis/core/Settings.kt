package tenbis.core

import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
data class Settings(
    val reminderEnabled: Boolean = true,
    /** Minutes after midnight, Israel time. */
    val reminderMinutes: Int = 12 * 60,
    val lastCallEnabled: Boolean = true,
    val lastCallMinutes: Int = 20 * 60,
    /** ISO day numbers (Monday = 1 … Sunday = 7) on which there is a daily budget. */
    val budgetDays: Set<Int> = setOf(7, 1, 2, 3, 4),
    val expiryReminders: Boolean = true,
    val quietStartMinutes: Int = 22 * 60,
    val quietEndMinutes: Int = 7 * 60,
    val preferredVendor: Vendor = Vendor.SHUFERSAL,
    /** Value of the voucher the reminder offers, in ₪. */
    val purchaseAmount: Int = 15,
    /** "Not today": the ISO date on which reminders stay silent. */
    val snoozedDay: String? = null,
)

/** Today's 10bis budget: what is left, out of the daily limit (0 when 10bis did not say). */
data class DailyBudget(val balance: Double, val limit: Double)

object ReminderRules {
    fun isBudgetDay(day: LocalDate, settings: Settings): Boolean = day.dayOfWeek.value in settings.budgetDays

    fun inQuietHours(minuteOfDay: Int, settings: Settings): Boolean {
        val start = settings.quietStartMinutes
        val end = settings.quietEndMinutes
        return if (start <= end) minuteOfDay in start until end else minuteOfDay >= start || minuteOfDay < end
    }

    /**
     * Should the "you have budget left today" reminder be shown?
     *
     * The budget is worth a reminder when it still covers a voucher — or, when the whole daily
     * budget is smaller than a voucher (₪14 budget, ₪15 voucher: the last shekel comes from the
     * credit card), when the full daily budget is still unspent.
     */
    fun shouldOfferPurchase(budget: DailyBudget, boughtToday: Boolean, today: LocalDate, minuteOfDay: Int, settings: Settings): Boolean {
        if (!settings.reminderEnabled || boughtToday) return false
        if (!isBudgetDay(today, settings)) return false
        if (settings.snoozedDay == today.toString()) return false
        if (inQuietHours(minuteOfDay, settings)) return false
        val needed = if (budget.limit > 0) minOf(settings.purchaseAmount.toDouble(), budget.limit) else settings.purchaseAmount.toDouble()
        return budget.balance > 0 && budget.balance >= needed
    }

    /** How much of a voucher the 10bis budget covers; the rest is charged to the credit card. */
    fun split(purchaseAmount: Int, dailyBalance: Double): Pair<Double, Double> {
        val fromBudget = minOf(purchaseAmount.toDouble(), dailyBalance.coerceAtLeast(0.0))
        return fromBudget to (purchaseAmount - fromBudget)
    }

    /**
     * Usable vouchers inside one of the two expiry windows: a week (2–7 days left) or the last day
     * (0–1). A window, not an exact day, so a day the reminder did not run is made up the next day;
     * [ExpiryWindow.key] tells the caller which ones it already announced.
     */
    fun expiringNow(vouchers: List<Voucher>, nowMillis: Long): List<Voucher> =
        vouchers.filter { it.status(nowMillis).isUsable && expiryWindow(it, nowMillis) != null }

    fun expiryWindow(voucher: Voucher, nowMillis: Long): ExpiryWindow? =
        when (voucher.daysLeft(nowMillis)) {
            null -> null
            in 0L..1L -> ExpiryWindow.LAST_DAY
            in 2L..7L -> ExpiryWindow.WEEK
            else -> null
        }

    enum class ExpiryWindow(val key: String) { WEEK("exp-week"), LAST_DAY("exp-day") }

    /** "Expiring soon" on the home screen. */
    fun expiringSoon(vouchers: List<Voucher>, nowMillis: Long, withinDays: Long = 14): List<Voucher> =
        vouchers
            .filter { it.status(nowMillis).isUsable && it.daysLeft(nowMillis).let { d -> d != null && d <= withinDays } }
            .sortedWith(ExpiryFirst)
}
