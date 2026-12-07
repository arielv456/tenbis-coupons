package tenbis.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import tenbis.app.data.AppStore
import tenbis.app.data.DeviceStateStore
import tenbis.app.di.AppDispatchers
import tenbis.app.sync.TenbisSession
import tenbis.app.ui.text.Strings
import tenbis.app.ui.voucher.minuteTicker
import javax.inject.Inject

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        store: AppStore,
        private val device: DeviceStateStore,
        private val session: TenbisSession,
        text: Strings,
        dispatchers: AppDispatchers,
    ) : ViewModel() {
        /** True from the pull until the sync it started is over (and at least long enough to be seen). */
        private val pulled = MutableStateFlow(false)

        private val busy = combine(session.syncing, pulled) { syncing, pulled -> syncing || pulled }

        val state: StateFlow<HomeUiState> =
            combine(store.vouchers, store.settings, device.state, busy, minuteTicker()) { vouchers, settings, deviceState, syncing, now ->
                homeState(text, HomeInputs(vouchers, settings, deviceState, syncing), now)
            }.flowOn(dispatchers.default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

        /** Pull to refresh. The outcome shows up through the device state: sync time, offline line or a banner. */
        fun refresh() {
            if (pulled.value) return
            pulled.value = true
            viewModelScope.launch {
                val startedAt = System.currentTimeMillis()
                try {
                    // Nothing here yet: bring the same half year the onboarding would.
                    session.sync(monthsBack = if (device.now().firstSyncDone) REFRESH_MONTHS else FIRST_SYNC_MONTHS)
                    // An instant failure (no network) would otherwise never show the indicator at all.
                    delay((MIN_REFRESH_MS - (System.currentTimeMillis() - startedAt)).coerceAtLeast(0))
                } finally {
                    pulled.value = false
                }
            }
        }

        private companion object {
            const val MIN_REFRESH_MS = 600L
            const val REFRESH_MONTHS = 2
            const val FIRST_SYNC_MONTHS = 6
        }
    }
