package tenbis.app

import android.content.Intent
import tenbis.app.data.AppStore
import tenbis.app.data.DeviceState
import tenbis.app.data.DeviceStateStore
import tenbis.core.IsraelZone
import tenbis.core.Vendor
import tenbis.core.Voucher
import tenbis.core.VoucherSource
import tenbis.core.markUsed
import java.time.LocalDate
import java.util.Locale

/**
 * Debug builds only: fills the app with made-up vouchers so every screen can be looked at on an
 * emulator without a 10bis account.
 *
 *   adb shell am start -n app.tenbiscoupons/tenbis.app.MainActivity --es demo full
 *   adb shell am start -n app.tenbiscoupons/tenbis.app.MainActivity --es demo empty     (session expired, nothing active)
 *   adb shell am start -n app.tenbiscoupons/tenbis.app.MainActivity --es demo reset     (back to a fresh install)
 */
object DebugHooks {
    suspend fun onLaunch(intent: Intent?, store: AppStore, device: DeviceStateStore) {
        val demo = intent?.getStringExtra("demo") ?: return
        store.clear()
        if (demo == "reset") {
            device.update { DeviceState() }
            return
        }
        val vouchers = DemoVouchers(System.currentTimeMillis(), LocalDate.now(IsraelZone))
        val active = if (demo == "empty") emptyList() else vouchers.active()
        store.upsert(active + vouchers.used())
        device.update { vouchers.deviceState(sessionExpired = demo == "empty") }
    }
}

private class DemoVouchers(private val now: Long, private val today: LocalDate) {
    private val day = 24 * 60 * 60 * 1000L
    private val hour = 60 * 60 * 1000L

    fun used(): List<Voucher> =
        listOf(
            voucher(101, boughtDaysAgo = 30).markUsed(now - 2 * day),
            voucher(102, boughtDaysAgo = 31).markUsed(now - 2 * day),
            usedAtTenbis(voucher(103, boughtDaysAgo = 40), daysAgo = 20, branch = "שופרסל דיל בת ים"),
            usedAtTenbis(voucher(104, boughtDaysAgo = 45), daysAgo = 21, branch = "שופרסל דיל בת ים"),
            usedAtTenbis(voucher(105, boughtDaysAgo = 70), daysAgo = 50, branch = "שופרסל שלי חולון"),
            usedAtTenbis(voucher(106, amount = 50, boughtDaysAgo = 75), daysAgo = 52, branch = null),
            voucher(107, expiresInDays = -12, boughtDaysAgo = 742),
            voucher(108, boughtDaysAgo = 60).markUsed(now - 30 * day),
            seenUsedAtTenbis(voucher(109, boughtDaysAgo = 25)),
        )

    /** Used according to 10bis, never marked by me: 10bis is the truth, so it is used and confirmed. */
    private fun seenUsedAtTenbis(voucher: Voucher): Voucher =
        voucher.copy(tenbisUsed = true, tenbisUsedAt = now - 3 * day, tenbisUsedSeenAt = now - day, tenbisUsedBranch = "שופרסל אקספרס")

    /** Marked used by me, and later confirmed by 10bis. */
    private fun usedAtTenbis(voucher: Voucher, daysAgo: Int, branch: String?): Voucher =
        voucher.markUsed(now - daysAgo * day).copy(tenbisUsed = true, tenbisUsedAt = now - daysAgo * day, tenbisUsedBranch = branch)

    fun active(): List<Voucher> =
        buildList {
            add(voucher(1, expiresInDays = 6, boughtDaysAgo = 724))
            add(voucher(2, expiresInDays = 6, boughtDaysAgo = 724))
            for (n in 3..12) add(voucher(n, expiresInDays = 600L + n, boughtDaysAgo = 40L - n))
            add(voucher(13, expiresInDays = 729, boughtDaysAgo = 0).copy(addedAt = now - hour))
            add(voucher(14, amount = 50, expiresInDays = 420, boughtDaysAgo = 300))
            add(voucher(15, expiresInDays = 500, vendor = Vendor.VICTORY, boughtDaysAgo = 200))
            add(voucher(16, expiresInDays = null, vendor = Vendor.OTHER, boughtDaysAgo = 5).copy(source = VoucherSource.MANUAL))
            addAll(otherChains())
        }

    /** Two chains the app knows only from 10bis order details: never mixed with each other. */
    private fun otherChains(): List<Voucher> =
        listOf(
            voucher(17, expiresInDays = 30, vendor = Vendor.OTHER, boughtDaysAgo = 700).copy(chainId = 90001, chainName = RAMI_LEVY),
            voucher(18, expiresInDays = 650, vendor = Vendor.OTHER, boughtDaysAgo = 80).copy(chainId = 90001, chainName = RAMI_LEVY),
            voucher(19, amount = 30, expiresInDays = 400, vendor = Vendor.OTHER, boughtDaysAgo = 330)
                .copy(chainId = 90002, chainName = "יוחננוף"),
        )

    private fun voucher(
        n: Int,
        amount: Int = 15,
        expiresInDays: Long? = 700,
        vendor: Vendor = Vendor.SHUFERSAL,
        boughtDaysAgo: Long = 10,
    ) = Voucher(
        orderId = (900000000 + n).toString(),
        barcode = String.format(Locale.ROOT, "9999%016d", n.toLong() * 7919L),
        vendor = vendor,
        amount = amount,
        purchasedAt = now - boughtDaysAgo * day,
        expiresOn = expiresInDays?.let { today.plusDays(it).toString() },
        source = VoucherSource.TENBIS,
        addedAt = now - boughtDaysAgo * day,
        lastSeenAt = now,
    )

    fun deviceState(sessionExpired: Boolean) =
        DeviceState(
            onboardingDone = true,
            tenbisEmail = "demo@example.com",
            tenbisFirstName = "דמו",
            firstSyncDone = true,
            lastSyncOkAt = now - 2 * hour,
            sessionExpired = sessionExpired,
            lastDailyBalance = 14.0,
            lastDailyLimit = 14.0,
            lastBalanceAt = now - 2 * hour,
            reminderRanDay = today.toString(),
        )

    private companion object {
        const val RAMI_LEVY = "רמי לוי - כלל ארצי"
    }
}
