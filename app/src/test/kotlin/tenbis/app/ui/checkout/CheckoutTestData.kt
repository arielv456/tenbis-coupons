package tenbis.app.ui.checkout

import kotlinx.coroutines.flow.first
import tenbis.app.data.LocalStore
import tenbis.core.IsraelZone
import tenbis.core.Vendor
import tenbis.core.Voucher
import tenbis.core.VoucherStatus
import tenbis.core.status
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/** What the checkout tests are built from. */
internal object CheckoutTestData {
    val now: Long = LocalDateTime.parse("2026-11-11T12:00").atZone(IsraelZone).toInstant().toEpochMilli()
    const val MINUTE = 60_000L

    fun voucher(id: String, amount: Int = 15, expires: String? = "2028-11-01", vendor: Vendor = Vendor.SHUFERSAL) =
        Voucher(orderId = id, barcode = "9999000011112222" + id.padStart(4, '0'), vendor = vendor, amount = amount, expiresOn = expires)

    /** "1" expires first, "2" a day later, and so on. */
    fun fifteens(count: Int, vendor: Vendor = Vendor.SHUFERSAL, prefix: String = ""): List<Voucher> =
        (1..count).map { voucher("$prefix$it", 15, LocalDate.parse("2027-01-01").plusDays(it.toLong()).toString(), vendor) }

    fun store() =
        LocalStore(
            File.createTempFile("checkout", ".json").apply {
                delete()
                deleteOnExit()
            },
        )

    suspend fun LocalStore.statuses(): Map<String, VoucherStatus> = vouchers.first().associate { it.orderId to it.status(now) }

    fun AmountPlan.row(value: Int): ValueRow = rows.first { it.value == value }
}
