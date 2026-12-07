package tenbis.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import tenbis.app.data.AppStore
import tenbis.app.data.DeviceStateStore
import tenbis.app.notify.OpenTarget
import tenbis.app.ui.nav.AppNav
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.TenbisTheme
import tenbis.core.IsraelZone
import java.time.LocalDate
import javax.inject.Inject

/** Single activity. A FragmentActivity because the biometric prompt needs one. */
@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject lateinit var device: DeviceStateStore

    @Inject lateinit var store: AppStore

    private val openTarget = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Dark app: light status-bar and navigation-bar icons.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) openTarget.value = intent?.getStringExtra(OpenTarget.EXTRA)
        // Debug builds can be started with made-up vouchers (see DebugHooks); a no-op in release.
        lifecycleScope.launch { DebugHooks.onLaunch(intent, store, device) }
        setContent { TenbisTheme { AppRoot() } }
    }

    @Composable
    private fun AppRoot() {
        val onboardingDone by onboardingDoneState()
        val target by openTarget.collectAsState()
        val scope = rememberCoroutineScope()
        Box(Modifier.fillMaxSize().background(AppColors.Background).safeDrawingPadding()) {
            // Wait for the first read so a returning user never flashes the onboarding.
            // Keyed: the start screen is chosen once per value, also when it changes later.
            onboardingDone?.let { done ->
                key(done) {
                    AppNav(done, target, onConsumeTarget = ::consumeTarget, onFinishOnboarding = { scope.launch { finishOnboarding() } })
                }
            }
        }
    }

    @Composable
    private fun onboardingDoneState(): State<Boolean?> {
        // Built once: a new Flow on every recomposition would restart the collection each time.
        val onboardingFlow = remember { device.state.map<_, Boolean?> { it.onboardingDone }.distinctUntilChanged() }
        return onboardingFlow.collectAsState(initial = null)
    }

    private fun consumeTarget() {
        openTarget.value = null
    }

    /** Day one counts as "ran": the reminder was only just scheduled. */
    private suspend fun finishOnboarding() {
        val today = LocalDate.now(IsraelZone).toString()
        device.update { it.copy(onboardingDone = true, reminderRanDay = it.reminderRanDay ?: today) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(OpenTarget.EXTRA)?.let { openTarget.value = it }
    }
}
