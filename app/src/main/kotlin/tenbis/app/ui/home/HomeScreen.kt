package tenbis.app.ui.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.shekel
import tenbis.app.ui.nav.AppNavigator
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.app.ui.voucher.EmptyState
import tenbis.app.ui.voucher.SectionTitle

/** The vouchers tab: checkout first, then what needs me, then what I have. */
@Composable
fun HomeScreen(nav: AppNavigator, modifier: Modifier = Modifier, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeContent(state = state, onRefresh = viewModel::refresh, nav = nav, modifier = modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeContent(state: HomeUiState, onRefresh: () -> Unit, nav: AppNavigator, modifier: Modifier = Modifier) {
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = state.syncing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize(),
        state = pullState,
        indicator = { RefreshIndicator(pullState, state.syncing) },
    ) {
        HomeList(state, onRefresh, nav)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoxScope.RefreshIndicator(pullState: PullToRefreshState, syncing: Boolean) {
    PullToRefreshDefaults.Indicator(
        state = pullState,
        isRefreshing = syncing,
        modifier = Modifier.align(Alignment.TopCenter),
        containerColor = AppColors.Surface,
        color = AppColors.TextPrimary,
    )
}

@Composable
private fun HomeList(state: HomeUiState, onRefresh: () -> Unit, nav: AppNavigator) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "header") { HomeHeader(state.syncLine) }
        if (state.loading) return@LazyColumn
        banner(state, nav, onRefresh)
        if (state.firstSyncPending) firstSync(state, onRefresh) else vouchers(state, nav, context)
        item(key = "manual-add") { ManualAddLink(nav::toManualAdd) }
    }
}

private fun LazyListScope.banner(state: HomeUiState, nav: AppNavigator, onRefresh: () -> Unit) {
    when (val banner = state.banner) {
        HomeBanner.SessionExpired -> item(key = "banner") { SessionExpiredBanner(onReconnect = nav::toReconnect) }
        is HomeBanner.SyncBroken -> item(key = "banner") { SyncBrokenBanner(banner.since, state.syncing, onRetry = onRefresh) }
        null -> Unit
    }
}

private fun LazyListScope.firstSync(state: HomeUiState, onRefresh: () -> Unit) {
    if (state.offline) item(key = "offline") { OfflineLine() }
    item(key = "first-sync") { FirstSync(state.syncing, state.sessionExpired, onSync = onRefresh) }
}

private fun LazyListScope.vouchers(state: HomeUiState, nav: AppNavigator, context: Context) {
    if (state.availableCount > 0) item(key = "hero") { Hero(state, nav) }
    if (state.offline) item(key = "offline") { OfflineLine() }
    if (state.pendingTotal > 0) item(key = "pending") { PendingLine(state.pendingTotal) }
    notices(state, nav, context)
    if (state.availableCount == 0) {
        item(key = "empty") { HomeEmpty(state.sessionExpired) }
    } else {
        voucherList(state, nav)
    }
}

@Composable
private fun Hero(state: HomeUiState, nav: AppNavigator) {
    CheckoutHero(state.availableTotal, state.availableCount, onClick = { nav.toCheckout() }, modifier = Modifier.padding(top = 4.dp))
}

private fun LazyListScope.notices(state: HomeUiState, nav: AppNavigator, context: Context) {
    if (state.reviewCount > 0) {
        item(key = "review") {
            // White: it waits for my hand, like every other action.
            NoticeLink(
                look = NoticeLook(Icons.Outlined.WarningAmber, AppColors.OnAccent, AppColors.Accent, AppColors.Accent, AppColors.OnAccent),
                title = pluralStringResource(R.plurals.to_review, state.reviewCount, state.reviewCount),
                onClick = nav::toReview,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
    if (state.reminderMissed) item(key = "reminder") { ReminderMissed(onClick = { openBatterySettings(context) }) }
}

private fun LazyListScope.expiring(state: HomeUiState, nav: AppNavigator) {
    item(key = "expiring-title", contentType = "section-title") {
        SectionTitle(stringResource(R.string.home_section_expiring), Modifier.padding(top = 16.dp, bottom = 4.dp))
    }
    items(state.expiring, key = { "expiring-${it.key}" }, contentType = { "expiring" }) { row ->
        ExpiringRow(row, onClick = { nav.toCheckout(row.firstVoucherId) })
    }
}

private fun LazyListScope.voucherList(state: HomeUiState, nav: AppNavigator) {
    if (state.expiring.isNotEmpty()) expiring(state, nav)
    item(key = "all-title", contentType = "section-title") {
        SectionTitle(stringResource(R.string.home_section_all), Modifier.padding(top = 16.dp, bottom = 4.dp))
    }
    items(state.groups, key = { "group-${it.key}" }, contentType = { "group" }) { row ->
        GroupCard(row = row, onHeaderClick = { nav.toVoucher(row.firstVoucherId) }, onVoucherClick = nav::toVoucher)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeHeader(syncLine: String) {
    // Wraps: at a large font size the sync line moves under the title.
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(R.string.app_name),
            style = AppType.Headline,
            color = AppColors.TextPrimary,
            modifier = Modifier.alignByBaseline().semantics { heading() },
        )
        Text(syncLine, style = AppType.Caption, color = AppColors.TextSecondary, modifier = Modifier.alignByBaseline())
    }
}

@Composable
private fun PendingLine(pendingTotal: Int) {
    Text(
        stringResource(R.string.home_pending, shekel(pendingTotal)),
        style = AppType.Caption,
        color = AppColors.TextSecondary,
        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp),
    )
}

@Composable
private fun ReminderMissed(onClick: () -> Unit) {
    NoticeLink(
        look = NoticeLook(Icons.Outlined.NotificationsOff, tint = AppColors.TextSecondary, border = AppColors.OutlineStrong),
        title = stringResource(R.string.home_reminder_missed_title),
        body = stringResource(R.string.home_reminder_missed_body),
        onClick = onClick,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun HomeEmpty(sessionExpired: Boolean) {
    EmptyState(
        title = stringResource(R.string.home_empty_title),
        body = stringResource(if (sessionExpired) R.string.home_empty_body_logged_out else R.string.home_empty_body),
    )
}

@Composable
private fun ManualAddLink(onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
        TextButton(
            onClick = onClick,
            modifier = Modifier.heightIn(min = Dimens.MinTouch),
            colors = ButtonDefaults.textButtonColors(contentColor = AppColors.TextTertiary),
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(end = 6.dp).size(18.dp))
            Text(stringResource(R.string.home_manual_add), style = AppType.BodyMedium)
        }
    }
}

/** The system list where the app can be excused from battery saving, so the daily reminder runs. */
private fun openBatterySettings(context: Context) {
    val battery = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(battery)
    } catch (_: ActivityNotFoundException) {
        runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
