package tenbis.app.ui.add

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tenbis.app.data.AppStore
import tenbis.app.runSuspendCatching
import tenbis.core.Chain
import tenbis.core.Vendor
import tenbis.core.Voucher
import tenbis.core.chain
import tenbis.core.VoucherSource
import java.time.LocalDate
import javax.inject.Inject
import tenbis.app.R
import tenbis.app.ui.text.Strings

/** The "add a voucher by hand" form. Errors are sentences, shown under the field they belong to. */
data class ManualAddUiState(
    /** Shufersal, Victory, every other chain I already hold a voucher of, and "אחר". */
    val chains: List<Chain> = ManualAddViewModel.chainOptions(emptyList()),
    val chain: Chain = ManualAddViewModel.BASE_CHAINS.first(),
    /** The chain's name, typed when [chain] is "אחר". */
    val otherName: String = "",
    /** Whole shekels, as typed. */
    val amount: String = "15",
    /** Digits only. */
    val barcode: String = "",
    val expiry: LocalDate? = null,
    val note: String = "",
    val amountError: String? = null,
    val barcodeError: String? = null,
    val saveError: String? = null,
    val saving: Boolean = false,
    /** The voucher is stored; the screen closes. */
    val saved: Boolean = false,
) {
    val vendor: Vendor get() = chain.vendor

    /** "אחר" is chosen: the chain's name is typed. */
    val typingName: Boolean get() = chain.key == ManualAddViewModel.OTHER_KEY

    /** Long enough to draw and to save. */
    val barcodeComplete: Boolean get() = barcode.length in ManualAddViewModel.BARCODE_MIN..ManualAddViewModel.BARCODE_MAX
}

/** Adds a voucher that did not come from 10bis (spec, phase 4). It is stored like any other voucher. */
@HiltViewModel
class ManualAddViewModel @Inject constructor(
        private val store: AppStore,
    private val text: Strings,
) : ViewModel() {
    private val _state = MutableStateFlow(ManualAddUiState())
    val state: StateFlow<ManualAddUiState> = _state.asStateFlow()

    /** Barcodes already stored, to refuse a duplicate while typing. Checked again on save. */
    private var knownBarcodes: Set<String> = emptySet()

    /** Chain id and full name of each chain I already hold a voucher of, by [Chain.key]. */
    private var storedChains: Map<String, Voucher> = emptyMap()

    /** After the first save attempt, a too-short barcode is an error and not just "keep typing". */
    private var saveAttempted = false

    init {
        viewModelScope.launch {
            store.vouchers.catch { }.collect { vouchers ->
                knownBarcodes = vouchers.mapTo(HashSet()) { it.barcode }
                storedChains = vouchers.filter { it.vendor == Vendor.OTHER && it.chain.key != OTHER_KEY }
                    .sortedByDescending { it.chainId != null }
                    .associateBy { it.chain.key }
                val chains = chainOptions(storedChains.values.map { it.chain })
                _state.update { if (it.saving || it.saved) it else withChains(it, chains) }
            }
        }
    }

    private fun withChains(form: ManualAddUiState, chains: List<Chain>): ManualAddUiState =
        form.copy(
            chains = chains,
            chain = chains.firstOrNull { it.key == form.chain.key } ?: form.chain,
            barcodeError = barcodeProblem(form.barcode),
        )

    fun setChain(chain: Chain) = _state.update { it.copy(chain = chain) }

    fun setOtherName(input: String) = _state.update { it.copy(otherName = input.take(NAME_MAX)) }

    fun setAmount(input: String) {
        val digits = input.filter { it in '0'..'9' }.take(4)
        _state.update { it.copy(amount = digits, amountError = if (saveAttempted) amountProblem(digits) else null, saveError = null) }
    }

    /** Keeps digits only (a pasted number may carry spaces or dashes) and caps the length. */
    fun setBarcode(input: String) {
        val digits = input.filter { it in '0'..'9' }.take(BARCODE_MAX)
        _state.update { it.copy(barcode = digits, barcodeError = barcodeProblem(digits), saveError = null) }
    }

    fun setExpiry(day: LocalDate?) = _state.update { it.copy(expiry = day) }

    fun setNote(input: String) = _state.update { it.copy(note = input.take(NOTE_MAX)) }

    fun save() {
        val form = _state.value
        if (form.saving || form.saved) return
        saveAttempted = true
        if (!fieldsAreValid(form)) return
        _state.update { it.copy(saving = true, amountError = null, barcodeError = null, saveError = null) }
        viewModelScope.launch {
            runSuspendCatching { saveNew(form) }
                .getOrElse { _ -> _state.update { it.copy(saving = false, saveError = text.get(R.string.add_save_failed)) } }
        }
    }

    /** Shows what to fix when the amount or the barcode is wrong. */
    private fun fieldsAreValid(form: ManualAddUiState): Boolean {
        val amountError = amountProblem(form.amount)
        val barcodeError = barcodeProblem(form.barcode)
        if (amountError == null && barcodeError == null) return true
        _state.update { it.copy(amountError = amountError, barcodeError = barcodeError, saveError = text.get(R.string.add_fix_fields)) }
        return false
    }

    /** Stores the voucher, unless a voucher with this barcode is already stored. */
    private suspend fun saveNew(form: ManualAddUiState) {
        val voucher = manualVoucher(form)
        if (store.vouchers.first().any { it.barcode == form.barcode || it.orderId == voucher.orderId }) {
            _state.update { it.copy(saving = false, barcodeError = text.get(R.string.add_duplicate)) }
            return
        }
        store.upsert(listOf(voucher))
        _state.update { it.copy(saving = false, saved = true) }
    }

    private fun manualVoucher(form: ManualAddUiState): Voucher {
        val stored = storedChains[form.chain.key].takeUnless { form.typingName }
        return Voucher(
            orderId = "manual-${form.barcode}",
            barcode = form.barcode,
            vendor = form.vendor,
            chainId = stored?.chainId,
            chainName = if (form.typingName) form.otherName.trim().ifEmpty { null } else stored?.chainName,
            amount = form.amount.toInt(),
            expiresOn = form.expiry?.toString(),
            source = VoucherSource.MANUAL,
            addedAt = System.currentTimeMillis(),
            note = form.note.trim(),
        )
    }

    private fun amountProblem(amount: String): String? {
        val value = amount.toIntOrNull()
        return if (value == null || value !in 1..AMOUNT_MAX) text.get(R.string.add_amount_range, AMOUNT_MAX) else null
    }

    private fun barcodeProblem(barcode: String): String? = when {
        barcode.isEmpty() -> if (saveAttempted) text.get(R.string.add_barcode_missing) else null
        barcode in knownBarcodes -> text.get(R.string.add_duplicate)
        barcode.length < BARCODE_MIN -> if (saveAttempted) text.get(R.string.add_barcode_short, barcode.length, BARCODE_MIN) else null
        else -> null
    }

    companion object {
        const val BARCODE_MIN = 8
        const val BARCODE_MAX = 30
        const val AMOUNT_MAX = 2000
        const val NOTE_MAX = 200
        const val NAME_MAX = 40
        const val OTHER_KEY = "OTHER"

        /** The chains every form offers; "אחר" is last. */
        val BASE_CHAINS: List<Chain> = listOf(Vendor.SHUFERSAL, Vendor.VICTORY).map { Chain(it.name, it.hebrewName, it) }

        private val OTHER = Chain(OTHER_KEY, Vendor.OTHER.hebrewName, Vendor.OTHER)

        internal fun chainOptions(stored: List<Chain>): List<Chain> =
            BASE_CHAINS + stored.distinctBy { it.key }.sortedBy { it.name } + OTHER
    }
}
