package tenbis.app.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tenbis.app.data.AppStore
import tenbis.app.di.AppDispatchers
import tenbis.app.ui.text.Strings
import tenbis.app.ui.voucher.MarkEditor
import tenbis.app.ui.voucher.ReviewAnswer
import tenbis.app.ui.voucher.UndoOffer
import tenbis.app.ui.voucher.minuteTicker
import tenbis.core.Voucher
import javax.inject.Inject

@HiltViewModel
class ReviewViewModel
    @Inject
    constructor(
        store: AppStore,
        private val marks: MarkEditor,
        text: Strings,
        dispatchers: AppDispatchers,
    ) : ViewModel() {
        private val undoOffer = MutableStateFlow<UndoOffer?>(null)

        val state: StateFlow<ReviewUiState> =
            combine(store.vouchers, minuteTicker(), undoOffer) { vouchers, now, undo -> reviewState(text, vouchers, now, undo) }
                .flowOn(dispatchers.default)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReviewUiState())

        /** My decision about one conflict. It can be taken back from the snackbar, and later from the voucher itself. */
        fun answer(voucher: Voucher, answer: ReviewAnswer) {
            undoOffer.value = marks.apply(voucher, answer.change, answer.doneMessage)
        }

        fun undo(offerId: Long) {
            val offer = undoOffer.value?.takeIf { it.id == offerId } ?: return
            // The offer stays until the voucher is back in the list, so the screen does not close as "all done" in between.
            viewModelScope.launch {
                marks.undo(offer).join()
                undoOffer.update { if (it?.id == offerId) null else it }
            }
        }

        /** The snackbar went away without "ביטול". */
        fun undoGone(offerId: Long) {
            undoOffer.update { if (it?.id == offerId) null else it }
        }
    }
