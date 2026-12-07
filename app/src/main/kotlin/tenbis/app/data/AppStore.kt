package tenbis.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import tenbis.core.BalanceCheck
import tenbis.core.PurchaseRecord
import tenbis.core.Settings
import tenbis.core.SyncRun
import tenbis.core.Voucher

/**
 * Everything the app stores about vouchers: the vouchers themselves, my marks, settings and logs.
 * Kept on the phone only, by [LocalStore]; tests use fakes. The 10bis session is **not** here;
 * see [SessionStore].
 */
interface AppStore {
    val vouchers: Flow<List<Voucher>>
    val settings: Flow<Settings>

    /** Newest first. */
    val syncRuns: Flow<List<SyncRun>>
    val purchases: Flow<List<PurchaseRecord>>
    val balanceChecks: Flow<List<BalanceCheck>>

    suspend fun upsert(vouchers: List<Voucher>)

    /**
     * What a sync writes. A voucher already stored gets only the 10bis-owned fields
     * ([tenbis.core.TenbisOwnedFields]); my marks are read at write time and kept, so a mark made
     * while the sync ran is never lost. A new voucher is stored whole.
     */
    suspend fun saveSynced(vouchers: List<Voucher>)

    /** Changes one voucher; a no-op if it does not exist. */
    suspend fun update(orderId: String, change: (Voucher) -> Voucher)

    suspend fun updateSettings(change: (Settings) -> Settings)

    suspend fun addSyncRun(run: SyncRun)

    suspend fun addBalanceCheck(check: BalanceCheck)

    suspend fun savePurchase(record: PurchaseRecord)

    /** Removes everything (used by "disconnect and erase"). */
    suspend fun clear()
}

suspend fun AppStore.vouchersNow(): List<Voucher> = vouchers.first()

@Serializable
data class LocalDb(
    val vouchers: List<Voucher> = emptyList(),
    val settings: Settings = Settings(),
    val syncRuns: List<SyncRun> = emptyList(),
    val purchases: List<PurchaseRecord> = emptyList(),
    val balanceChecks: List<BalanceCheck> = emptyList(),
)

internal const val MAX_SYNC_RUNS = 60
internal const val MAX_BALANCE_CHECKS = 2000
