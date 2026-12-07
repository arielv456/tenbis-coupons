package tenbis.app.ui.onboarding

import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import tenbis.app.data.DeviceStateStore
import tenbis.app.runSuspendCatching
import tenbis.app.sync.TenbisAccount
import tenbis.app.sync.TenbisSession
import javax.inject.Inject

@HiltViewModel
internal class ReconnectViewModel
    @Inject
    constructor(
        account: TenbisAccount,
        session: TenbisSession,
        device: DeviceStateStore,
        /** Outlives the screen: the sync after the login runs while I am already back where I was. */
        appScope: CoroutineScope,
    ) : ViewModel() {
        private val _done = MutableStateFlow(false)

        /** True once 10bis accepted the code: the screen closes itself. */
        val done: StateFlow<Boolean> = _done.asStateFlow()

        val login =
            TenbisLogin(account, viewModelScope, onLoggedIn = {
                appScope.launch { runSuspendCatching { session.sync() } }
                _done.value = true
            })

        init {
            viewModelScope.launch { device.now().tenbisEmail?.let(login::prefillEmail) }
        }
    }
