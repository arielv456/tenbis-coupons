package tenbis.client

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** The date formats 10bis uses. All are local Israel time, with no zone in the text. */
object TenbisDates {
    private val dayMonthYear = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val dayMonthYearTime = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")

    /** "2028-11-01T13:00:00" */
    fun isoDateTime(text: String?): LocalDateTime? = parse(text) { LocalDateTime.parse(it) }

    /** "01/11/2028" */
    fun dayMonthYear(text: String?): LocalDate? = parse(text) { LocalDate.parse(it, dayMonthYear) }

    /** "28/09/2026 18:42:10". 10bis sends "01/01/0001 00:00:00" for "never"; that becomes null. */
    fun dayMonthYearTime(text: String?): LocalDateTime? = parse(text) { LocalDateTime.parse(it, dayMonthYearTime) }?.takeIf { it.year > 1 }

    private fun <T> parse(text: String?, parser: (String) -> T): T? {
        if (text.isNullOrBlank()) return null
        return try {
            parser(text.trim())
        } catch (_: DateTimeParseException) {
            null
        }
    }
}
