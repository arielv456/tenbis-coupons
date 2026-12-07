package tenbis.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import tenbis.app.data.AppStore
import tenbis.app.di.AppDispatchers
import tenbis.app.ui.text.Strings
import tenbis.app.ui.voucher.minuteTicker
import javax.inject.Inject

@HiltViewModel
class HistoryViewModel
    @Inject
    constructor(store: AppStore, text: Strings, dispatchers: AppDispatchers) : ViewModel() {
        val state: StateFlow<HistoryUiState> =
            combine(store.vouchers, minuteTicker()) { vouchers, now -> historyState(text, vouchers, now) }
                .flowOn(dispatchers.default)
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())
    }
