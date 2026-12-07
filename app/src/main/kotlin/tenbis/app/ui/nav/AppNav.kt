package tenbis.app.ui.nav

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemColors
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import tenbis.app.R
import tenbis.app.notify.OpenTarget
import tenbis.app.ui.add.ManualAddScreen
import tenbis.app.ui.checkout.CheckoutFlow
import tenbis.app.ui.history.HistoryScreen
import tenbis.app.ui.home.HomeScreen
import tenbis.app.ui.onboarding.OnboardingFlow
import tenbis.app.ui.onboarding.ReconnectScreen
import tenbis.app.ui.purchase.PurchaseScreen
import tenbis.app.ui.review.ReviewScreen
import tenbis.app.ui.settings.SettingsScreen
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.app.ui.voucher.VoucherDetailsScreen

/** How screens move around. Screens get this instead of the NavController. */
interface AppNavigator {
    fun back()

    fun toHome()

    /** Opens the full-screen checkout. With [startVoucherId], that voucher is scanned first. */
    fun toCheckout(startVoucherId: String? = null)

    fun toVoucher(orderId: String)

    fun toReview()

    fun toHistory()

    fun toSettings()

    /** The purchase confirm sheet (daily reminder → "לקנייה"). */
    fun toPurchase()

    /** One-screen 10bis re-login with a new one-time code. */
    fun toReconnect()

    fun toManualAdd()
}

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val CHECKOUT = "checkout?voucher={voucher}"
    const val VOUCHER = "voucher/{id}"
    const val REVIEW = "review"
    const val PURCHASE = "purchase"
    const val RECONNECT = "reconnect"
    const val MANUAL_ADD = "add"
}

private class Navigator(private val controller: NavHostController) : AppNavigator {
    override fun back() {
        if (!controller.popBackStack()) toHome()
    }

    override fun toHome() = tab(Routes.HOME)

    override fun toHistory() = tab(Routes.HISTORY)

    override fun toSettings() = tab(Routes.SETTINGS)

    private fun tab(route: String) =
        controller.navigate(route) {
            popUpTo(Routes.HOME) { inclusive = route == Routes.HOME }
            launchSingleTop = true
        }

    override fun toCheckout(startVoucherId: String?) =
        controller.navigate(if (startVoucherId == null) "checkout" else "checkout?voucher=$startVoucherId") { launchSingleTop = true }

    override fun toVoucher(orderId: String) = controller.navigate("voucher/$orderId")

    override fun toReview() = controller.navigate(Routes.REVIEW) { launchSingleTop = true }

    override fun toPurchase() = controller.navigate(Routes.PURCHASE) { launchSingleTop = true }

    override fun toReconnect() = controller.navigate(Routes.RECONNECT) { launchSingleTop = true }

    override fun toManualAdd() = controller.navigate(Routes.MANUAL_ADD) { launchSingleTop = true }
}

/**
 * @param onboardingDone decides the start screen
 * @param openTarget where a notification / widget / shortcut asked to land ([OpenTarget]); consumed once
 */
@Composable
fun AppNav(
    onboardingDone: Boolean,
    openTarget: String?,
    onConsumeTarget: () -> Unit,
    onFinishOnboarding: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val controller = rememberNavController()
    val nav: AppNavigator = remember(controller) { Navigator(controller) }
    OpenTargetEffect(openTarget, onboardingDone, nav, onConsumeTarget)
    NavHost(
        navController = controller,
        startDestination = if (onboardingDone) Routes.HOME else Routes.ONBOARDING,
        modifier = modifier.fillMaxSize().background(AppColors.Background),
    ) {
        onboarding(controller, onFinishOnboarding)
        tabs(nav)
        screens(nav)
    }
}

@Composable
private fun OpenTargetEffect(openTarget: String?, onboardingDone: Boolean, nav: AppNavigator, onConsume: () -> Unit) {
    SideEffect(openTarget, onboardingDone) {
        if (openTarget == null || !onboardingDone) return@SideEffect
        nav.open(openTarget)
        onConsume()
    }
}

private fun AppNavigator.open(target: String) {
    when (target) {
        OpenTarget.CHECKOUT -> toCheckout()
        OpenTarget.PURCHASE -> toPurchase()
        OpenTarget.REVIEW -> toReview()
        OpenTarget.RECONNECT -> toReconnect()
        OpenTarget.SETTINGS -> toSettings()
    }
}

private fun NavGraphBuilder.onboarding(controller: NavHostController, onFinishOnboarding: () -> Unit) {
    composable(Routes.ONBOARDING) {
        OnboardingFlow(onFinish = {
            onFinishOnboarding()
            controller.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
        })
    }
}

private fun NavGraphBuilder.tabs(nav: AppNavigator) {
    composable(Routes.HOME) { WithBottomBar(Routes.HOME, nav) { HomeScreen(nav) } }
    composable(Routes.HISTORY) { WithBottomBar(Routes.HISTORY, nav) { HistoryScreen(nav) } }
    composable(Routes.SETTINGS) { WithBottomBar(Routes.SETTINGS, nav) { SettingsScreen(nav) } }
}

private val CheckoutArguments =
    listOf(
        navArgument("voucher") {
            type = NavType.StringType
            nullable = true
            defaultValue = null
        },
    )

private fun NavGraphBuilder.screens(nav: AppNavigator) {
    composable(Routes.CHECKOUT, arguments = CheckoutArguments) { entry ->
        CheckoutFlow(startVoucherId = entry.arguments?.getString("voucher"), nav = nav)
    }
    composable(Routes.VOUCHER, arguments = listOf(navArgument("id") { type = NavType.StringType })) { entry ->
        VoucherDetailsScreen(orderId = entry.arguments?.getString("id").orEmpty(), nav = nav)
    }
    composable(Routes.REVIEW) { ReviewScreen(nav) }
    composable(Routes.PURCHASE) { PurchaseScreen(nav) }
    composable(Routes.RECONNECT) { ReconnectScreen(nav) }
    composable(Routes.MANUAL_ADD) { ManualAddScreen(nav) }
}

private class Tab(
    val route: String,
    @StringRes val label: Int,
    val icon: ImageVector,
    val go: (AppNavigator) -> Unit,
)

private val Tabs =
    listOf(
        Tab(Routes.HOME, R.string.tab_vouchers, Icons.Outlined.ConfirmationNumber) { it.toHome() },
        Tab(Routes.HISTORY, R.string.history_title, Icons.Outlined.History) { it.toHistory() },
        Tab(Routes.SETTINGS, R.string.settings_title, Icons.Outlined.Settings) { it.toSettings() },
    )

/** The three bottom tabs: שוברים · היסטוריה · הגדרות. The selected one shows its icon in a pill. */
@Composable
private fun WithBottomBar(current: String, nav: AppNavigator, content: @Composable () -> Unit) {
    Scaffold(
        containerColor = AppColors.Background,
        bottomBar = { BottomBar(current, nav) },
    ) { padding -> Box(Modifier.fillMaxSize().padding(padding)) { content() } }
}

@Composable
private fun BottomBar(current: String, nav: AppNavigator) {
    NavigationBar(containerColor = AppColors.SurfaceNav, contentColor = AppColors.TextPrimary) {
        Tabs.forEach { tab -> TabItem(tab, selected = tab.route == current, onClick = { if (tab.route != current) tab.go(nav) }) }
    }
}

@Composable
private fun RowScope.TabItem(tab: Tab, selected: Boolean, onClick: () -> Unit) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(tab.icon, contentDescription = null) },
        label = { Text(stringResource(tab.label), style = AppType.CaptionBold) },
        colors = tabColors(),
    )
}

@Composable
private fun tabColors(): NavigationBarItemColors =
    NavigationBarItemDefaults.colors(
        selectedIconColor = AppColors.TextPrimary,
        selectedTextColor = AppColors.TextPrimary,
        indicatorColor = AppColors.NavIndicator,
        unselectedIconColor = AppColors.TextSecondary,
        unselectedTextColor = AppColors.TextSecondary,
    )
