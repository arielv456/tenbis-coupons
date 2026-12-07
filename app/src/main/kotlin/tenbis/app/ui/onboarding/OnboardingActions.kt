package tenbis.app.ui.onboarding

/** Everything the onboarding steps can ask for. The steps get these, never the ViewModel. */
internal data class OnboardingActions(
    val start: () -> Unit,
    val back: () -> Unit,
    val sync: SyncActions,
    val permissions: PermissionActions,
    val finish: () -> Unit,
)

internal data class SyncActions(
    val onContinue: (applyAnswers: Boolean) -> Unit,
    val onRetry: () -> Unit,
    val onLoginAgain: () -> Unit,
    val onAnswer: (key: String, used: Boolean) -> Unit,
    val onCount: (key: String, count: Int) -> Unit,
)

internal data class PermissionActions(val onContinue: () -> Unit, val onReminderTime: (minutes: Int) -> Unit)

internal fun onboardingActions(model: OnboardingViewModel, onFinish: () -> Unit) =
    OnboardingActions(
        start = model::start,
        back = model::back,
        sync =
            SyncActions(
                onContinue = model::continueFromSync,
                onRetry = model::startSync,
                onLoginAgain = model::loginAgain,
                onAnswer = model::answerCheck,
                onCount = model::setUsedCount,
            ),
        permissions = PermissionActions(onContinue = model::continueFromPermissions, onReminderTime = model::setReminderTime),
        finish = onFinish,
    )
