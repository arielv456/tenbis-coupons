package tenbis.app.ui.checkout

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.PrimaryButton
import tenbis.app.ui.components.STUB_ROW_MAX
import tenbis.app.ui.components.StubRow
import tenbis.app.ui.components.StubRowLook
import tenbis.app.ui.components.shekel
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

/**
 * Step 3: what was marked used, grouped by chain and value, with undo.
 * Vouchers that were not scanned are shown apart, in words, and stay active.
 */
@Composable
internal fun SummaryStep(
    state: CheckoutUiState.Summary,
    onMark: (orderIds: List<String>, used: Boolean) -> Unit,
    onToggleDetails: (groupKey: String) -> Unit,
    onDone: () -> Unit,
) {
    val online = rememberOnline()
    Column(Modifier.fillMaxSize()) {
        SummaryBody(state, online, onMark, onToggleDetails)
        Box(Modifier.padding(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, top = 12.dp, bottom = 20.dp)) {
            PrimaryButton(stringResource(R.string.summary_done), onDone)
        }
    }
}

@Composable
private fun ColumnScope.SummaryBody(
    state: CheckoutUiState.Summary,
    online: Boolean,
    onMark: (orderIds: List<String>, used: Boolean) -> Unit,
    onToggleDetails: (groupKey: String) -> Unit,
) {
    val summary = state.summary
    Column(Modifier.weight(1f).summaryScroll()) {
        Gap(8.dp)
        UsedHeadline(summary)
        CardLine(summary)
        SummaryStubs(summary)
        Gap(24.dp)
        Groups(state, onMark, onToggleDetails)
        UndoAll(summary, onMark)
        SummaryNotes(summary, online)
        Gap(16.dp)
    }
}

@Composable
private fun UndoAll(summary: CheckoutSummary, onMark: (orderIds: List<String>, used: Boolean) -> Unit) {
    if (summary.usedCount > 1) {
        LinkText(stringResource(R.string.summary_undo_all), { onMark(summary.usedIds, false) }, Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Modifier.summaryScroll(): Modifier =
    verticalScroll(rememberScrollState()).padding(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, top = 32.dp)

/** Read as one sentence: "מימשת 11 שוברים, ₪165". Announced again after an undo. */
@Composable
private fun UsedHeadline(summary: CheckoutSummary) {
    Column(Modifier.announcedHeading()) {
        Text(
            usedTitle(summary.usedCount),
            style = AppType.Headline.copy(fontSize = 32.sp, lineHeight = 38.sp),
            color = AppColors.TextPrimary,
        )
        Gap(8.dp)
        // Spent money is ink, not yellow: yellow is only money still to spend.
        Text(shekel(summary.usedTotal), style = AppType.Display, color = AppColors.TextPrimary)
    }
}

private fun Modifier.announcedHeading(): Modifier =
    semantics(mergeDescendants = true) {
        heading()
        liveRegion = LiveRegionMode.Polite
    }

@Composable
@ReadOnlyComposable
private fun usedTitle(count: Int): String =
    when (count) {
        0 -> stringResource(R.string.summary_none_used)
        else -> pluralStringResource(R.plurals.summary_used, count, count)
    }

@Composable
private fun ColumnScope.CardLine(summary: CheckoutSummary) {
    val line = cardLine(summary) ?: return
    Gap(4.dp)
    Text(line, style = AppType.Body, color = AppColors.TextTertiary)
}

/** "ועוד ₪15 בכרטיס, מתוך קנייה של ₪180": only when the purchase amount was typed. */
@Composable
@ReadOnlyComposable
private fun cardLine(summary: CheckoutSummary): String? {
    val purchase = summary.purchaseAmount ?: return null
    val byCard = summary.byCard ?: return null
    return if (byCard == 0) {
        stringResource(R.string.summary_all_vouchers, shekel(purchase))
    } else {
        stringResource(R.string.summary_rest_by_card, shekel(byCard), shekel(purchase))
    }
}

/** The torn-off stubs of this checkout; a dashed one was not scanned and stays active. */
@Composable
private fun ColumnScope.SummaryStubs(summary: CheckoutSummary) {
    val stubs = summary.groups.sumOf { it.count }
    if (stubs !in 2..STUB_ROW_MAX) return
    Gap(18.dp)
    StubRow(total = stubs, done = summary.usedCount, current = null, look = StubRowLook(height = 28.dp, pendingDashed = true))
}

@Composable
private fun Groups(
    state: CheckoutUiState.Summary,
    onMark: (orderIds: List<String>, used: Boolean) -> Unit,
    onToggleDetails: (groupKey: String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.summary.groups.forEach { group ->
            GroupRow(
                group = group,
                positions = state.summary.positions,
                expanded = group.key in state.expanded,
                onToggleDetails = { onToggleDetails(group.key) },
                onMark = onMark,
            )
        }
    }
}

@Composable
private fun ColumnScope.SummaryNotes(summary: CheckoutSummary, online: Boolean) {
    if (summary.usedCount > 0 && !summary.used.all { it.confirmed }) {
        Gap(20.dp)
        PendingNote()
    }
    if (!online) {
        Gap(12.dp)
        Text(stringResource(R.string.summary_offline), style = AppType.Caption, color = AppColors.TextSecondary)
    }
}

@Composable
private fun PendingNote() {
    val shape = RoundedCornerShape(Dimens.CardRadius)
    Row(
        Modifier.fillMaxWidth().border(1.dp, AppColors.Outline, shape).padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Outlined.Schedule, contentDescription = null, tint = AppColors.TextSecondary, modifier = Modifier.size(22.dp))
        Text(
            stringResource(R.string.summary_pending_note),
            style = AppType.BodyMedium.copy(fontWeight = FontWeight.Normal),
            color = AppColors.TextTertiary,
            modifier = Modifier.weight(1f),
        )
    }
}

/** A one-time look at the connection, for the quiet "saved for later" line. Marks are saved either way. */
@Composable
private fun rememberOnline(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            manager.getNetworkCapabilities(manager.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        }.getOrDefault(true)
    }
}
