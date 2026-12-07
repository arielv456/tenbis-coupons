package tenbis.app.ui.components

import tenbis.app.R
import tenbis.app.ui.text.Strings
import tenbis.core.Voucher
import tenbis.core.daysLeft
import tenbis.core.toIsraelDate
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Dates, times and barcodes as every screen writes them. The words are in [Strings] (strings.xml). */
object Hebrew {
    private val dayMonthYear = DateTimeFormatter.ofPattern("d.M.yyyy")
    private val monthYear = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("he"))

    fun date(day: LocalDate): String = "\u2066${day.format(dayMonthYear)}\u2069"

    fun date(millis: Long): String = date(millis.toIsraelDate())

    /** "05.03", kept left-to-right inside Hebrew text. */
    fun dayMonth(day: LocalDate): String = "\u2066" + String.format(Locale.ROOT, "%02d.%02d", day.dayOfMonth, day.monthValue) + "\u2069"

    fun dayMonth(millis: Long): String = dayMonth(millis.toIsraelDate())

    fun monthTitle(day: LocalDate): String = day.format(monthYear)

    /** "20:00" from minutes after midnight. */
    fun clock(minuteOfDay: Int): String =
        "\u2066" + String.format(Locale.ROOT, "%02d:%02d", minuteOfDay / 60 % 24, minuteOfDay % 60) + "\u2069"

    /** Barcode digits in groups of four, as printed under the bars. */
    fun barcodeGroups(barcode: String): String = barcode.chunked(4).joinToString(" ")
}

/** "שובר אחד" / "5 שוברים". */
fun Strings.vouchers(count: Int): String = plural(R.plurals.vouchers, count, count)

/** "פג בעוד 6 ימים" / "פג היום" / "תוקף לא ידוע" / "בתוקף עד 1.11.2028". */
fun Strings.expiry(voucher: Voucher, nowMillis: Long, plural: Boolean = false): String {
    val days = voucher.daysLeft(nowMillis) ?: return get(R.string.expiry_unknown)
    return when {
        days < 0 -> get(R.string.expiry_expired)
        days == 0L -> get(if (plural) R.string.expiry_today_plural else R.string.expiry_today)
        days == 1L -> get(if (plural) R.string.expiry_tomorrow_plural else R.string.expiry_tomorrow)
        days <= 30 -> get(if (plural) R.string.expiry_in_days_plural else R.string.expiry_in_days, days)
        else -> get(R.string.expiry_valid_until, Hebrew.date(checkNotNull(voucher.expiryDate)))
    }
}

/** "לפני 5 דקות" / "לפני שעתיים" / "אתמול" / a date. */
fun Strings.ago(millis: Long, nowMillis: Long): String {
    val minutes = (nowMillis - millis) / 60_000
    return when {
        minutes < 1 -> get(R.string.ago_now)
        minutes == 1L -> get(R.string.ago_minute)
        minutes == 2L -> get(R.string.ago_two_minutes)
        minutes < 60 -> get(R.string.ago_minutes, minutes)
        minutes < 120 -> get(R.string.ago_hour)
        minutes < 180 -> get(R.string.ago_two_hours)
        minutes < 24 * 60 -> get(R.string.ago_hours, minutes / 60)
        minutes < 48 * 60 -> get(R.string.ago_yesterday)
        else -> get(R.string.ago_on_date, Hebrew.date(millis))
    }
}
