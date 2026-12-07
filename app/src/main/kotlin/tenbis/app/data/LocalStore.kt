package tenbis.app.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import tenbis.core.BalanceCheck
import tenbis.core.PurchaseRecord
import tenbis.core.Settings
import tenbis.core.SyncRun
import tenbis.core.Voucher
import tenbis.core.withTenbisFieldsOf
import java.io.File

/**
 * On-device store: one JSON file, rewritten atomically on every change. It is the only copy of the
 * vouchers and marks (no cloud backup). It is small (a few hundred vouchers at most), so simplicity wins over a database.
 */
class LocalStore(private val file: File, private val io: CoroutineDispatcher = Dispatchers.IO) : AppStore {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    private val mutex = Mutex()
    private val state = MutableStateFlow<LocalDb?>(null)

    private suspend fun load(): LocalDb =
        state.value ?: mutex.withLock {
            state.value ?: withContext(io) {
                runCatching { json.decodeFromString(LocalDb.serializer(), file.readText()) }.getOrDefault(LocalDb())
            }.also { state.value = it }
        }

    private fun <T> flowOf(select: (LocalDb) -> T): Flow<T> =
        kotlinx.coroutines.flow.flow {
            load()
            emitAll(state.filterNotNull().map(select).distinctUntilChanged())
        }

    private suspend fun <T> kotlinx.coroutines.flow.FlowCollector<T>.emitAll(flow: Flow<T>) = flow.collect { emit(it) }

    private suspend fun change(transform: (LocalDb) -> LocalDb) {
        load()
        mutex.withLock {
            val next = transform(state.value ?: LocalDb())
            withContext(io) {
                val temp = File(file.parentFile, file.name + ".tmp")
                temp.writeText(json.encodeToString(LocalDb.serializer(), next))
                if (!temp.renameTo(file)) {
                    file.writeText(temp.readText())
                    temp.delete()
                }
            }
            state.value = next
        }
    }

    override val vouchers: Flow<List<Voucher>> = flowOf { it.vouchers }
    override val settings: Flow<Settings> = flowOf { it.settings }
    override val syncRuns: Flow<List<SyncRun>> = flowOf { it.syncRuns }
    override val purchases: Flow<List<PurchaseRecord>> = flowOf { it.purchases }
    override val balanceChecks: Flow<List<BalanceCheck>> = flowOf { it.balanceChecks }

    override suspend fun upsert(vouchers: List<Voucher>) {
        if (vouchers.isEmpty()) return
        change { db ->
            val incoming = vouchers.associateBy { it.orderId }
            val kept = db.vouchers.map { incoming[it.orderId] ?: it }
            val known = db.vouchers.mapTo(HashSet()) { it.orderId }
            db.copy(vouchers = kept + vouchers.filter { it.orderId !in known })
        }
    }

    override suspend fun saveSynced(vouchers: List<Voucher>) {
        if (vouchers.isEmpty()) return
        change { db ->
            // Inside the store's lock: the marks taken are the ones stored right now.
            val incoming = vouchers.associateBy { it.orderId }
            val kept = db.vouchers.map { current -> incoming[current.orderId]?.let { current.withTenbisFieldsOf(it) } ?: current }
            val known = db.vouchers.mapTo(HashSet()) { it.orderId }
            db.copy(vouchers = kept + vouchers.filter { it.orderId !in known })
        }
    }

    override suspend fun update(orderId: String, transform: (Voucher) -> Voucher) =
        change { db -> db.copy(vouchers = db.vouchers.map { if (it.orderId == orderId) transform(it) else it }) }

    override suspend fun updateSettings(transform: (Settings) -> Settings) = change { it.copy(settings = transform(it.settings)) }

    override suspend fun addSyncRun(run: SyncRun) = change { it.copy(syncRuns = (listOf(run) + it.syncRuns).take(MAX_SYNC_RUNS)) }

    override suspend fun addBalanceCheck(check: BalanceCheck) =
        change { it.copy(balanceChecks = (listOf(check) + it.balanceChecks).take(MAX_BALANCE_CHECKS)) }

    override suspend fun savePurchase(record: PurchaseRecord) =
        change { db -> db.copy(purchases = listOf(record) + db.purchases.filter { it.id != record.id }) }

    override suspend fun clear() = change { LocalDb() }
}
