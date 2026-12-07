package tenbis.app.ui.checkout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.StoreStub
import tenbis.app.ui.components.dashedBorder
import tenbis.app.ui.components.shekel
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.Voucher

/**
 * "שופרסל · ₪15 × 11" with what happened to it, in words. A group of one voucher is undone (or
 * marked "בעצם נסרק") right on the row; a larger one opens ("פירוט") to the vouchers one by one
 * and an action for the whole group.
 */
@Composable
internal fun GroupRow(
    group: SummaryGroup,
    positions: Map<String, Int>,
    expanded: Boolean,
    onToggleDetails: () -> Unit,
    onMark: (orderIds: List<String>, used: Boolean) -> Unit,
) {
    Column(Modifier.groupFrame(group.used)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            GroupMain(group, expanded, onToggleDetails, onMark)
            GroupStub(group)
        }
        if (expanded && group.count != 1) GroupDetails(group, positions, onMark)
    }
}

private fun Modifier.groupFrame(used: Boolean): Modifier =
    fillMaxWidth()
        .clip(RoundedCornerShape(Dimens.CardRadius))
        .then(if (used) Modifier.background(AppColors.Surface) else Modifier.dashedBorder(AppColors.TextPrimary, Dimens.CardRadius))

@Composable
private fun RowScope.GroupMain(
    group: SummaryGroup,
    expanded: Boolean,
    onToggleDetails: () -> Unit,
    onMark: (orderIds: List<String>, used: Boolean) -> Unit,
) {
    Row(
        Modifier.weight(1f).heightIn(min = 68.dp).padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GroupText(group)
        if (group.count == 1) SingleButton(group, onMark) else DetailsButton(group.used, expanded, onToggleDetails)
    }
}

@Composable
private fun RowScope.GroupText(group: SummaryGroup) {
    Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.summary_group_title, group.chain.name, shekel(group.amount), group.count),
            style = AppType.BodyLarge.copy(fontSize = 16.sp),
            color = AppColors.TextPrimary,
        )
        Text(
            groupStatus(group),
            style = if (group.used) AppType.Caption else AppType.Caption.copy(fontWeight = FontWeight.Bold),
            color = if (group.used) AppColors.TextSecondary else AppColors.TextPrimary,
        )
    }
}

@Composable
@ReadOnlyComposable
private fun groupStatus(group: SummaryGroup): String =
    when {
        group.confirmed -> stringResource(R.string.summary_used_confirmed)
        group.used -> stringResource(R.string.summary_used_pending)
        group.count == 1 -> stringResource(R.string.summary_one_not_scanned)
        else -> stringResource(R.string.summary_many_not_scanned)
    }

@Composable
@ReadOnlyComposable
private fun groupAction(used: Boolean): String = stringResource(if (used) R.string.cancel else R.string.summary_was_scanned)

@Composable
private fun SingleButton(group: SummaryGroup, onMark: (orderIds: List<String>, used: Boolean) -> Unit) {
    val description = stringResource(if (group.used) R.string.summary_undo_one_description else R.string.summary_mark_one_description)
    RowButton(groupAction(group.used), { onMark(group.ids, !group.used) }, Modifier.semantics { contentDescription = description })
}

@Composable
private fun DetailsButton(used: Boolean, expanded: Boolean, onToggleDetails: () -> Unit) {
    val description = stringResource(if (used) R.string.summary_details_used_description else R.string.summary_details_unused_description)
    val detailsState = stringResource(if (expanded) R.string.summary_open else R.string.summary_closed)
    RowButton(
        stringResource(if (expanded) R.string.close else R.string.summary_details),
        onToggleDetails,
        Modifier.semantics {
            contentDescription = description
            stateDescription = detailsState
        },
    )
}

/** Which store, on its paper; the stub of a voucher I handed over (or the dashed outline of one I did not). */
@Composable
private fun GroupStub(group: SummaryGroup) {
    StoreStub(AppColors.ticket(group.vendor), width = 64.dp) {
        Text(
            shekel(group.total),
            style = AppType.BodyLarge.copy(fontWeight = FontWeight.ExtraBold),
            color = AppColors.OnTicket,
            maxLines = 1,
        )
    }
}

@Composable
private fun ColumnScope.GroupDetails(
    group: SummaryGroup,
    positions: Map<String, Int>,
    onMark: (orderIds: List<String>, used: Boolean) -> Unit,
) {
    HorizontalDivider(color = AppColors.Divider)
    Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        group.vouchers.forEach { voucher -> VoucherLine(voucher, positions[voucher.orderId], group.used, onMark) }
        RowButton(
            stringResource(if (group.used) R.string.summary_undo_group else R.string.summary_all_scanned, group.count),
            { onMark(group.ids, !group.used) },
            Modifier.fillMaxWidth(),
        )
    }
}

/** The place in the sequence and the last digits are enough to tell which one it was. */
@Composable
private fun VoucherLine(voucher: Voucher, position: Int?, used: Boolean, onMark: (orderIds: List<String>, used: Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.summary_barcode_row, position?.toString() ?: "?", voucher.barcode.takeLast(4)),
            style = AppType.BodyMedium,
            color = AppColors.TextTertiary,
            modifier = Modifier.weight(1f),
        )
        RowButton(groupAction(used), { onMark(listOf(voucher.orderId), !used) })
    }
}
