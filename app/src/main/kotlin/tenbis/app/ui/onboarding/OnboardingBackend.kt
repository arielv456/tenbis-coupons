package tenbis.app.ui.onboarding

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import tenbis.app.data.AppStore
import tenbis.app.data.vouchersNow
import tenbis.app.runSuspendCatching
import tenbis.app.sync.SyncProgress
import tenbis.app.sync.TenbisSession
import tenbis.core.Voucher
import tenbis.core.VoucherSource
import tenbis.core.VoucherStatus
import tenbis.core.grouped
import tenbis.core.markUsed
import tenbis.core.status
import tenbis.core.toIsraelDate
import javax.inject.Inject

/**
 * What onboarding reads and writes after the login. The work runs in the app scope: the first
 * sync and the marks must finish even if I leave the screen.
 */
internal class OnboardingBackend
    @Inject
    constructor(
        private val session: TenbisSession,
        private val store: AppStore,
        private val appScope: CoroutineScope,
    ) {
        val progress: StateFlow<SyncProgress?> get() = session.progress

        val reminderMinutes: Flow<Int> get() = store.settings.map { it.reminderMinutes }

        /** Runs the first sync; [onEnd] gets null when it worked, or why it did not. */
        fun startFirstSync(onEnd: suspend (FirstSync.Failed?) -> Unit): Job =
            appScope.launch {
                val outcome = runSuspendCatching { session.sync(monthsBack = FIRST_SYNC_MONTHS) }.getOrNull()
                onEnd(if (outcome?.ok == true) null else FirstSync.Failed(outcome?.error))
            }

        /** "נמצאו X שוברים, ₪Y פעילים", and which of the active ones are worth a quick question. */
        suspend fun summary(): FirstSync.Done {
            val now = System.currentTimeMillis()
            val vouchers = runSuspendCatching { store.vouchersNow() }.getOrDefault(emptyList())
            val usable = vouchers.filter { it.status(now).isUsable }
            // 10bis reports a use one to two weeks late, so any voucher it still lists as unused may
            // already be gone, whenever it was bought. The question covers all of them.
            val doubtful = vouchers.filter { it.source == VoucherSource.TENBIS && it.status(now) == VoucherStatus.ACTIVE }
            return FirstSync.Done(
                voucherCount = vouchers.size,
                activeCount = usable.size,
                activeTotal = usable.sumOf { it.amount },
                checks = checkGroups(doubtful),
            )
        }

        private fun checkGroups(doubtful: List<Voucher>): List<CheckGroup> =
            doubtful.grouped().map { group ->
                val days = group.vouchers.mapNotNull { it.purchasedAt?.toIsraelDate() }
                CheckGroup(
                    key = group.key,
                    vendor = group.vendor,
                    chainName = group.chain.name,
                    amount = group.amount,
                    orderIds = group.vouchers.map { it.orderId },
                    boughtFrom = days.minOrNull(),
                    boughtTo = days.maxOrNull(),
                )
            }

        /** Marks the vouchers I answered "כבר השתמשתי" for; undoable later from the voucher or the history. */
        fun markUsed(orderIds: List<String>) {
            val now = System.currentTimeMillis()
            appScope.launch { orderIds.forEach { id -> runSuspendCatching { store.update(id) { it.markUsed(now) } } } }
        }

        fun saveReminderTime(minutes: Int) {
            appScope.launch { runSuspendCatching { store.updateSettings { it.copy(reminderMinutes = minutes) } } }
        }
    }
