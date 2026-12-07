package tenbis.app.ui.checkout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tenbis.app.R
import tenbis.app.runSuspendCatching
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.KeepScreenBright
import tenbis.app.ui.components.NoticeRow
import tenbis.app.ui.components.PrimaryButton
import tenbis.app.ui.components.STUB_ROW_MAX
import tenbis.app.ui.components.SecondaryButton
import tenbis.app.ui.components.StubRow
import tenbis.app.ui.components.shekel
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.ScanResult
import tenbis.core.Voucher
import tenbis.core.chain

/**
 * Step 2: one barcode, full screen. "נסרק" / "לא נסרק" each move to the next barcode in one tap;
 * the screen is simply redrawn with the next voucher, with no animation and nothing in between.
 */
@Composable
internal fun BarcodeStep(
    state: CheckoutUiState.Barcode,
    onAnswer: (voucherId: String, result: ScanResult) -> Unit,
    onScanAnyway: (voucherId: String) -> Unit,
    onClose: () -> Unit,
) {
    KeepScreenBright()
    val barcodeShown = state.voucher != null && !state.warningPending
    Column(Modifier.fillMaxSize()) {
        Counter(state.position, state.total, onClose)
        val bars = rememberBarsInView(barcodeShown)
        BarcodeBody(state, bars, onAnswer, onScanAnyway)
        // The two big buttons sit at the bottom, under the thumb. While the 10bis warning is up
        // they are not here: its own buttons are in the card above, so tapping "נסרק" in rhythm
        // can never dismiss a warning unread.
        if (!state.warningPending) BarcodeButtons(state, onAnswer)
    }
}

/**
 * One scroll position for the whole sequence, so nothing moves between barcodes. It only
 * scrolls at all when the text is very large; then the bars are brought into view once.
 */
@Composable
private fun rememberBarsInView(barcodeShown: Boolean): BringIntoViewRequester {
    val bars = remember { BringIntoViewRequester() }
    LaunchedEffect(barcodeShown) {
        if (!barcodeShown) return@LaunchedEffect
        withFrameNanos { }
        runSuspendCatching { bars.bringIntoView() }
    }
    return bars
}

@Composable
private fun ColumnScope.BarcodeBody(
    state: CheckoutUiState.Barcode,
    bars: BringIntoViewRequester,
    onAnswer: (voucherId: String, result: ScanResult) -> Unit,
    onScanAnyway: (voucherId: String) -> Unit,
) {
    Column(Modifier.weight(1f).bodyScroll(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val voucher = state.voucher
        when {
            voucher == null -> BarcodeGone()
            state.warningPending ->
                TenbisUsedWarning(
                    voucher = voucher,
                    onScanAnyway = { onScanAnyway(state.voucherId) },
                    onSkip = { onAnswer(state.voucherId, ScanResult.NOT_SCANNED) },
                )
            else -> ShownBarcode(state, voucher, bars)
        }
    }
}

@Composable
private fun Modifier.bodyScroll(): Modifier =
    verticalScroll(rememberScrollState()).padding(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, top = 4.dp)

@Composable
private fun BarcodeGone() {
    NoticeRow(container = AppColors.Surface) {
        Text(stringResource(R.string.barcode_gone), style = AppType.Body, color = AppColors.TextPrimary)
    }
}

@Composable
private fun ColumnScope.ShownBarcode(state: CheckoutUiState.Barcode, voucher: Voucher, bars: BringIntoViewRequester) {
    if (state.tenbisUsed) TenbisUsedNote()
    BarcodeCard(voucher, state.expiry, state.expiringSoon, bars)
    Text(
        stringResource(R.string.barcode_brightness),
        style = AppType.Caption,
        color = AppColors.TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
    )
}

@Composable
private fun TenbisUsedNote() {
    NoticeRow(container = AppColors.WarningContainer, border = AppColors.Warning) {
        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AppColors.Warning, modifier = Modifier.size(22.dp))
        Text(
            stringResource(R.string.barcode_tenbis_used_note),
            style = AppType.Caption,
            color = AppColors.TextPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BarcodeButtons(state: CheckoutUiState.Barcode, onAnswer: (voucherId: String, result: ScanResult) -> Unit) {
    Column(
        Modifier.padding(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (state.voucher == null) GoneButton(state, onAnswer) else ScanButtons(state, onAnswer)
    }
}

/** The voucher is gone from the list: nothing to scan, only the way on. */
@Composable
private fun GoneButton(state: CheckoutUiState.Barcode, onAnswer: (voucherId: String, result: ScanResult) -> Unit) {
    val next = if (state.isLast) R.string.barcode_to_summary else R.string.barcode_next
    PrimaryButton(stringResource(next), { onAnswer(state.voucherId, ScanResult.NOT_SCANNED) }, height = 64.dp)
}

@Composable
private fun ColumnScope.ScanButtons(state: CheckoutUiState.Barcode, onAnswer: (voucherId: String, result: ScanResult) -> Unit) {
    val next = if (state.isLast) R.string.barcode_scanned_to_summary else R.string.barcode_scanned_next
    PrimaryButton(stringResource(next), { onAnswer(state.voucherId, ScanResult.SCANNED) }, height = 64.dp)
    SecondaryButton(stringResource(R.string.barcode_not_scanned), { onAnswer(state.voucherId, ScanResult.NOT_SCANNED) }, height = 56.dp)
}

/** "4 מתוך 12" with the progress bar, and the way out. Leaving keeps the progress and marks nothing. */
@Composable
private fun Counter(position: Int, total: Int, onClose: () -> Unit) {
    val positionDescription = stringResource(R.string.barcode_position, position, total)
    Row(
        Modifier.fillMaxWidth().padding(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, top = 20.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).announced(positionDescription), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CounterText(position, total)
            CounterProgress(position, total)
        }
        CloseButton(stringResource(R.string.barcode_exit), onClose)
    }
}

private fun Modifier.announced(description: String): Modifier =
    clearAndSetSemantics {
        contentDescription = description
        liveRegion = LiveRegionMode.Polite
    }

@Composable
private fun CounterText(position: Int, total: Int) {
    val big = AppType.Title.copy(fontSize = 26.sp).cappedAt(40.dp)
    val small = AppType.Section.copy(fontWeight = FontWeight.SemiBold).cappedAt(28.dp)
    Text(
        buildAnnotatedString {
            append("$position ")
            withStyle(SpanStyle(fontSize = small.fontSize, fontWeight = small.fontWeight, color = AppColors.TextSecondary)) {
                append(stringResource(R.string.barcode_of_total, total))
            }
        },
        style = big,
        color = AppColors.TextPrimary,
    )
}

@Composable
private fun CounterProgress(position: Int, total: Int) {
    if (total <= STUB_ROW_MAX) {
        // One stub per barcode: the scanned ones torn off, this one in yellow.
        StubRow(total = total, done = position - 1, current = position - 1)
    } else {
        ProgressBar(position.toFloat() / total.coerceAtLeast(1))
    }
}

@Composable
private fun ProgressBar(fraction: Float) {
    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(AppColors.DividerStrong)) {
        Box(
            Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .clip(RoundedCornerShape(4.dp))
                .background(AppColors.Money),
        )
    }
}

/**
 * Shown instead of the barcode when 10bis already reports the voucher as used: the warning comes
 * before the scan, and I decide whether to try it.
 */
@Composable
private fun TenbisUsedWarning(voucher: Voucher, onScanAnyway: () -> Unit, onSkip: () -> Unit) {
    Column(Modifier.warningFrame(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AppColors.Warning, modifier = Modifier.size(36.dp))
        WarningText(voucher)
        Gap(4.dp)
        PrimaryButton(stringResource(R.string.barcode_scan_anyway), onScanAnyway)
        SecondaryButton(stringResource(R.string.barcode_skip), onSkip, height = 56.dp)
    }
}

private fun Modifier.warningFrame(): Modifier {
    val shape = RoundedCornerShape(Dimens.HeroRadius)
    return fillMaxWidth().clip(shape).background(AppColors.Surface).border(2.dp, AppColors.Accent, shape).padding(20.dp)
}

@Composable
private fun ColumnScope.WarningText(voucher: Voucher) {
    Text(
        stringResource(R.string.barcode_warning_title),
        style = AppType.TitleSmall,
        color = AppColors.TextPrimary,
        modifier = Modifier.liveHeading(),
    )
    Text(
        stringResource(R.string.barcode_warning_body, voucher.chain.name, shekel(voucher.amount)),
        style = AppType.Body,
        color = AppColors.TextBody,
    )
}

private fun Modifier.liveHeading(): Modifier =
    semantics {
        heading()
        liveRegion = LiveRegionMode.Polite
    }
