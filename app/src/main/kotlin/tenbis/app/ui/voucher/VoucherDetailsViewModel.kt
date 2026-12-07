package tenbis.app.ui.voucher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import tenbis.app.data.AppStore
import tenbis.app.ui.text.Strings
import tenbis.core.forgotten
import javax.inject.Inject

@HiltViewModel
class VoucherDetailsViewModel
    @Inject
    constructor(store: AppStore, private val marks: MarkEditor, text: Strings) : ViewModel() {
        private val orderId = MutableStateFlow<String?>(null)
        private val local = MutableStateFlow(DetailsDraft())

        @OptIn(ExperimentalCoroutinesApi::class)
        private val all =
            orderId
                .filterNotNull()
                .flatMapLatest { id -> store.vouchers.map { list -> id to list } }
                .distinctUntilChanged()

        val state: StateFlow<VoucherDetailsUiState> =
            combine(all, minuteTicker(), local) { (id, vouchers), now, local ->
                val voucher = vouchers.firstOrNull { it.orderId == id }
                voucherDetailsState(text, voucher, now, local, forgotten = id in vouchers.forgotten(now))
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VoucherDetailsUiState())

        /** Which voucher this screen is about. */
        fun show(id: String) {
            if (orderId.value == id) return
            orderId.value = id
            local.value = DetailsDraft()
        }

        /** Marks used / back to active / answers a review question, and offers to take it back. */
        fun act(action: VoucherActionUi) {
            val current = state.value.voucher ?: return
            val offer = marks.apply(current, action.change, action.doneMessage)
            local.update { it.copy(undo = offer) }
        }

        fun undo(offerId: Long) {
            val offer = local.value.undo?.takeIf { it.id == offerId } ?: return
            marks.undo(offer)
            local.update { it.copy(undo = null) }
        }

        /** The snackbar went away without "ביטול". */
        fun undoGone(offerId: Long) {
            local.update { if (it.undo?.id == offerId) it.copy(undo = null) else it }
        }

        fun editNote(text: String) {
            local.update { it.copy(noteDraft = text.take(NOTE_MAX_LENGTH)) }
        }

        fun saveNote() {
            val current = state.value
            val voucher = current.voucher ?: return
            if (current.noteDirty) marks.saveNote(voucher.orderId, current.note.trim())
        }
    }
