package tenbis.app.ui.onboarding

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import tenbis.app.data.DeviceStateStore
import tenbis.app.sync.SyncProgress
import tenbis.app.sync.TenbisAccount
import tenbis.core.Settings
import tenbis.core.SyncError
import tenbis.core.Vendor
import java.time.LocalDate
import javax.inject.Inject

internal enum class OnboardingStep(val afterLogin: Boolean) {
    WELCOME(false),

    /** Email and one-time code; which of the two is in [LoginUiState.stage]. */
    TENBIS(false),

    /** First sync, its summary, and the quick check of old vouchers. */
    SYNC(true),
    PERMISSIONS(true),
    WIDGET(true),
}

internal const val FIRST_SYNC_MONTHS = 6

/** One row of the quick check: all active vouchers of one chain and value that may already be used. */
internal data class CheckGroup(
    val key: String,
    val vendor: Vendor,
    /** The chain's name, as the list shows it. */
    val chainName: String,
    val amount: Int,
    /** Closest to expiry first: the ones I would have used first. */
    val orderIds: List<String>,
    val boughtFrom: LocalDate?,
    val boughtTo: LocalDate?,
    val used: Boolean = false,
    /** How many of them I already used, when [used]. */
    val usedCount: Int = 1,
) {
    val count: Int get() = orderIds.size
}

internal sealed interface FirstSync {
    data class Running(val progress: SyncProgress? = null) : FirstSync

    /** @param error null when the sync stopped for a reason it could not name */
    data class Failed(val error: SyncError?) : FirstSync

    data class Done(val voucherCount: Int, val activeCount: Int, val activeTotal: Int, val checks: List<CheckGroup>) : FirstSync
}

internal data class OnboardingUiState(
    /** False until the saved position was read; nothing is drawn before that. */
    val ready: Boolean = false,
    val step: OnboardingStep = OnboardingStep.WELCOME,
    val sync: FirstSync = FirstSync.Running(),
    val reminderMinutes: Int = Settings().reminderMinutes,
) {
    private val order: List<OnboardingStep>
        get() =
            listOf(
                OnboardingStep.WELCOME,
                OnboardingStep.TENBIS,
                OnboardingStep.SYNC,
                OnboardingStep.PERMISSIONS,
            )

    /** Step 2 of 4, said as "שלב 2 מתוך 4"; the closing widget offer is not a numbered step. */
    val stepNumber: Int?
        get() = order.indexOf(step).takeIf { it >= 0 }?.plus(1)

    val stepCount: Int get() = order.size
}

@HiltViewModel
internal class OnboardingViewModel
    @Inject
    constructor(
        account: TenbisAccount,
        private val backend: OnboardingBackend,
        private val device: DeviceStateStore,
        private val saved: SavedStateHandle,
    ) : ViewModel() {
        private val _state = MutableStateFlow(OnboardingUiState())
        val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

        /** 10bis accepted a code on this device (now, or before the process was restarted). */
        private var loggedIn = false

        val login =
            TenbisLogin(account, viewModelScope, onLoggedIn = {
                loggedIn = true
                goTo(OnboardingStep.SYNC)
            })

        private var syncJob: Job? = null

        init {
            viewModelScope.launch { backend.reminderMinutes.collect { minutes -> _state.update { it.copy(reminderMinutes = minutes) } } }
            viewModelScope.launch { backend.progress.collect(::showProgress) }
            viewModelScope.launch { restore() }
        }

        private fun showProgress(progress: SyncProgress?) =
            _state.update { if (it.sync is FirstSync.Running && progress != null) it.copy(sync = FirstSync.Running(progress)) else it }

        /**
         * Where to resume. Only the step name is saved (never the email or the code), so after the
         * process was killed the login restarts at the email, and anything after the login resumes.
         */
        private suspend fun restore() {
            val deviceState = device.now()
            deviceState.tenbisEmail?.let(login::prefillEmail)
            val savedStep = saved.get<String>(KEY_STEP)?.let { name -> OnboardingStep.entries.firstOrNull { it.name == name } }
            loggedIn = deviceState.tenbisEmail != null
            goTo(resumeAt(savedStep))
            _state.update { it.copy(ready = true) }
        }

        private fun resumeAt(savedStep: OnboardingStep?): OnboardingStep =
            when {
                loggedIn -> savedStep?.takeIf { it.afterLogin } ?: OnboardingStep.SYNC
                savedStep == OnboardingStep.TENBIS -> OnboardingStep.TENBIS
                else -> OnboardingStep.WELCOME
            }

        private fun goTo(step: OnboardingStep) {
            saved[KEY_STEP] = step.name
            _state.update { it.copy(step = step) }
            if (step == OnboardingStep.SYNC) enterSync()
        }

        // --- Moving between steps ---------------------------------------------------------------

        fun start() = goTo(if (loggedIn) OnboardingStep.SYNC else OnboardingStep.TENBIS)

        fun back() {
            when (_state.value.step) {
                OnboardingStep.TENBIS -> backFromLogin()
                OnboardingStep.WIDGET -> goTo(OnboardingStep.PERMISSIONS)
                else -> Unit
            }
        }

        private fun backFromLogin() {
            when {
                login.state.value.busy -> Unit
                login.state.value.stage == LoginStage.CODE -> login.backToEmail()
                else -> goTo(OnboardingStep.WELCOME)
            }
        }

        // --- First sync -------------------------------------------------------------------------

        private fun enterSync() {
            viewModelScope.launch {
                if (syncJob?.isActive == true) {
                    _state.update { it.copy(sync = FirstSync.Running(backend.progress.value)) }
                } else if (device.now().firstSyncDone) {
                    showSummary()
                } else {
                    startSync()
                }
            }
        }

        fun startSync() {
            if (syncJob?.isActive == true) return
            _state.update { it.copy(sync = FirstSync.Running()) }
            syncJob = backend.startFirstSync { failed -> if (failed == null) showSummary() else _state.update { it.copy(sync = failed) } }
        }

        private suspend fun showSummary() {
            val done = backend.summary()
            _state.update { it.copy(sync = done) }
        }

        /** The session died before the first sync could run: back to the email step for a new code. */
        fun loginAgain() {
            loggedIn = false
            login.reset()
            goTo(OnboardingStep.TENBIS)
        }

        // --- Quick check ------------------------------------------------------------------------

        fun answerCheck(key: String, used: Boolean) = updateCheck(key) { it.copy(used = used) }

        fun setUsedCount(key: String, count: Int) = updateCheck(key) { it.copy(usedCount = count.coerceIn(1, it.count)) }

        private fun updateCheck(key: String, change: (CheckGroup) -> CheckGroup) =
            _state.update { state ->
                val done = state.sync as? FirstSync.Done ?: return@update state
                state.copy(sync = done.copy(checks = done.checks.map { if (it.key == key) change(it) else it }))
            }

        /**
         * Leaves the sync step. With [applyAnswers], vouchers answered "כבר השתמשתי" are marked used,
         * closest to expiry first (undoable later from the voucher or the history).
         */
        fun continueFromSync(applyAnswers: Boolean) {
            val done = _state.value.sync as? FirstSync.Done
            if (applyAnswers && done != null) {
                val used = done.checks.filter { it.used }.flatMap { it.orderIds.take(it.usedCount) }
                if (used.isNotEmpty()) backend.markUsed(used)
            }
            goTo(OnboardingStep.PERMISSIONS)
        }

        // --- Reminders and the end --------------------------------------------------------------

        fun setReminderTime(minutes: Int) {
            _state.update { it.copy(reminderMinutes = minutes) }
            backend.saveReminderTime(minutes)
        }

        fun continueFromPermissions() = goTo(OnboardingStep.WIDGET)

        private companion object {
            const val KEY_STEP = "step"
        }
    }
