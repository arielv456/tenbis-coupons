package tenbis.app.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.SecondaryButton
import tenbis.app.ui.components.StatusTag
import tenbis.app.ui.components.shekel
import tenbis.app.ui.nav.AppNavigator
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.app.ui.voucher.EmptyState
import tenbis.app.ui.voucher.GroupCardContent
import tenbis.app.ui.voucher.GroupCardLook
import tenbis.app.ui.voucher.LineSection
import tenbis.app.ui.voucher.VoucherGroupCard

/** The history tab: what was used and what expired, month by month. */
@Composable
fun HistoryScreen(nav: AppNavigator, modifier: Modifier = Modifier, viewModel: HistoryViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HistoryContent(state, nav, modifier)
}

private val ExpandedSaver = listSaver<Set<String>, String>(save = { it.toList() }, restore = { it.toSet() })

/** Months on screen at first, and how many more each "older months" tap adds. */
private const val FIRST_MONTHS = 3
private const val MORE_MONTHS = 6

/** What a tap on a history card does; [isExpanded] is read inside the card. */
private class HistoryClicks(val isExpanded: (String) -> Boolean, val onHeader: (HistoryRow) -> Unit, val onVoucher: (String) -> Unit)

private fun historyClicks(nav: AppNavigator, expanded: MutableState<Set<String>>) =
    HistoryClicks(
        isExpanded = { it in expanded.value },
        onHeader = { row ->
            if (row.vouchers.size == 1) {
                nav.toVoucher(row.vouchers.first().orderId)
            } else {
                expanded.value = if (row.key in expanded.value) expanded.value - row.key else expanded.value + row.key
            }
        },
        onVoucher = nav::toVoucher,
    )

@Composable
private fun HistoryContent(state: HistoryUiState, nav: AppNavigator, modifier: Modifier = Modifier) {
    val expanded = rememberSaveable(stateSaver = ExpandedSaver) { mutableStateOf(emptySet<String>()) }
    var shownMonths by rememberSaveable { mutableIntStateOf(FIRST_MONTHS) }
    val clicks = historyClicks(nav, expanded)
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "header") { HistoryTitle() }
        if (!state.loading) history(state, shownMonths, clicks, onMore = { shownMonths += MORE_MONTHS })
    }
}

@Composable
private fun HistoryTitle() {
    Text(
        stringResource(R.string.history_title),
        style = AppType.Headline,
        color = AppColors.TextPrimary,
        modifier = Modifier.padding(top = 28.dp, bottom = 6.dp).semantics { heading() },
    )
}

private fun LazyListScope.history(state: HistoryUiState, shownMonths: Int, clicks: HistoryClicks, onMore: () -> Unit) {
    val summary = state.summary
    if (summary == null) {
        item(key = "empty") { HistoryEmpty() }
        return
    }
    item(key = "summary") { SummaryCard(summary) }
    state.months.take(shownMonths).forEach { month(it, clicks) }
    if (state.months.size > shownMonths) {
        item(key = "older") { OlderMonths(onMore) }
    }
}

@Composable
private fun HistoryEmpty() {
    EmptyState(title = stringResource(R.string.history_empty_title), body = stringResource(R.string.history_empty_body))
}

@Composable
private fun OlderMonths(onMore: () -> Unit) {
    SecondaryButton(stringResource(R.string.history_more_months), onClick = onMore, modifier = Modifier.padding(top = 12.dp))
}

private fun LazyListScope.month(month: HistoryMonth, clicks: HistoryClicks) {
    item(key = "month-${month.key}", contentType = "month") { MonthHeader(month) }
    items(month.rows, key = { "row-${it.key}" }, contentType = { "row" }) { row ->
        // The open set is read inside the card, so opening one card does not redo every item here.
        HistoryCard(
            row = row,
            isExpanded = { clicks.isExpanded(row.key) },
            onHeaderClick = { clicks.onHeader(row) },
            onVoucherClick = clicks.onVoucher,
        )
    }
}

@Composable
private fun SummaryCard(summary: MonthSummary) {
    // Plain numbers on the ground, no card: spent money is ink; expired money is red only when there is some.
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        SummaryNumber(summary.usedLabel, summary.usedTotal, AppColors.TextPrimary)
        SummaryNumber(
            stringResource(R.string.history_expired_unused),
            summary.expiredTotal,
            if (summary.expiredTotal > 0) AppColors.Expiry else AppColors.TextSecondary,
        )
    }
}

@Composable
private fun SummaryNumber(label: String, amount: Int, color: Color, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = AppType.Caption, color = AppColors.TextSecondary)
        Text(shekel(amount), style = AppType.Headline.copy(fontWeight = FontWeight.Black), color = color)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthHeader(month: HistoryMonth) {
    FlowRow(
        Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            month.title,
            style = AppType.Section.copy(fontSize = 17.sp),
            color = AppColors.TextTertiary,
            modifier = Modifier.alignByBaseline().padding(end = 12.dp).semantics { heading() },
        )
        Text(monthSummaryLine(month), style = AppType.Caption, color = AppColors.TextSecondary, modifier = Modifier.alignByBaseline())
    }
}

/** "מימשת ₪75" and, only when it happened, what expired unused. */
@Composable
private fun monthSummaryLine(month: HistoryMonth): String =
    buildString {
        append(stringResource(R.string.history_month_used, shekel(month.usedTotal)))
        if (month.expiredTotal > 0) append(stringResource(R.string.history_month_expired, shekel(month.expiredTotal)))
    }

@Composable
private fun HistoryCard(row: HistoryRow, isExpanded: () -> Boolean, onHeaderClick: () -> Unit, onVoucherClick: (String) -> Unit) {
    val expanded = isExpanded()
    // The stub I kept, on the store's paper: which store, and how much went.
    VoucherGroupCard(
        content = GroupCardContent(listOf(LineSection(row.vouchers)), expanded),
        onHeaderClick = onHeaderClick,
        onVoucherClick = onVoucherClick,
        look = historyLook(row, expanded),
    ) { HistoryHeader(row) }
}

private fun historyLook(row: HistoryRow, expanded: Boolean): GroupCardLook =
    GroupCardLook(stubPaper = AppColors.ticket(row.vendor), stub = { HistoryStub(row, expanded) })

@Composable
private fun HistoryStub(row: HistoryRow, expanded: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(shekel(row.total), style = AppType.TitleSmall.copy(fontSize = 20.sp), color = AppColors.OnTicket, maxLines = 1)
        if (row.vouchers.size > 1) {
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = AppColors.OnTicket,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun RowScope.HistoryHeader(row: HistoryRow) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(row.title, style = AppType.BodyLarge.copy(fontSize = 16.sp), color = AppColors.TextPrimary)
        if (row.place != null) Text(row.place, style = AppType.Caption, color = AppColors.TextSecondary)
        StatusTag(row.status)
    }
}
