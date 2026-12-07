package tenbis.app.ui.voucher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.Hebrew
import tenbis.app.ui.components.KeepScreenBright
import tenbis.app.ui.components.PrimaryButton
import tenbis.app.ui.components.SecondaryButton
import tenbis.app.ui.components.StatusTag
import tenbis.app.ui.components.expiry
import tenbis.app.ui.components.shekel
import tenbis.app.ui.nav.AppNavigator
import tenbis.app.ui.text.rememberStrings
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.Voucher
import tenbis.core.VoucherStatus
import tenbis.core.chain

/** What the voucher screen can ask for. */
private data class DetailsActions(val onAction: (VoucherActionUi) -> Unit, val onNoteChange: (String) -> Unit, val onSaveNote: () -> Unit)

/** One voucher: its barcode, where it stands, what happened to it, and my mark and note. */
@Composable
fun VoucherDetailsScreen(
    orderId: String,
    nav: AppNavigator,
    modifier: Modifier = Modifier,
    viewModel: VoucherDetailsViewModel = hiltViewModel(),
) {
    SideEffect(orderId) { viewModel.show(orderId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    UndoSnackbarEffect(state.undo, snackbar, onUndo = viewModel::undo, onDismiss = viewModel::undoGone)
    val actions = remember(viewModel) { DetailsActions(viewModel::act, viewModel::editNote, viewModel::saveNote) }
    Box(modifier.fillMaxSize().background(AppColors.Background)) {
        DetailsPage(state, actions, nav::back)
        AppSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun DetailsPage(state: VoucherDetailsUiState, actions: DetailsActions, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 96.dp)) {
        BackHeader(title = detailsTitle(state.voucher), onBack = onBack)
        val voucher = state.voucher
        when {
            state.loading -> Unit
            voucher == null -> NotFound(onBack)
            else -> VoucherBody(state, voucher, actions)
        }
    }
}

@Composable
@ReadOnlyComposable
private fun detailsTitle(voucher: Voucher?): String =
    if (voucher != null) {
        stringResource(R.string.details_title, voucher.chain.name, shekel(voucher.amount))
    } else {
        stringResource(R.string.details_voucher)
    }

@Composable
private fun ColumnScope.NotFound(onBack: () -> Unit) {
    EmptyState(stringResource(R.string.details_not_found), stringResource(R.string.details_maybe_deleted))
    SecondaryButton(stringResource(R.string.back), onClick = onBack, modifier = Modifier.padding(horizontal = Dimens.ScreenPadding))
}

@Composable
private fun VoucherBody(state: VoucherDetailsUiState, voucher: Voucher, actions: DetailsActions) {
    val scannable = state.status.isUsable && voucher.barcode.isNotBlank()
    if (scannable) KeepScreenBright()
    Column(Modifier.detailsBody(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StatusLine(voucher, state.status, state.nowMillis)
        BarcodeCard(voucher, state.status, state.nowMillis)
        if (scannable) BrightnessHint()
        if (state.forgotten) ForgottenCard(actions.onAction)
        Decision(state, actions.onAction)
        DetailsHistory(state, voucher, actions)
    }
}

private fun Modifier.detailsBody(): Modifier = fillMaxWidth().padding(horizontal = Dimens.ScreenPadding).padding(top = 8.dp)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusLine(voucher: Voucher, status: VoucherStatus, nowMillis: Long) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        StatusTag(status, Modifier.align(Alignment.CenterVertically))
        Text(
            expiryWords(voucher, status, nowMillis),
            style = AppType.Caption,
            color = AppColors.TextSecondary,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
    }
}

@Composable
private fun expiryWords(voucher: Voucher, status: VoucherStatus, nowMillis: Long): String {
    val expiry = voucher.expiryDate ?: return stringResource(R.string.expiry_unknown)
    return if (status.isUsable) {
        rememberStrings().expiry(voucher, nowMillis)
    } else {
        stringResource(R.string.details_expiry_date, Hebrew.date(expiry))
    }
}

@Composable
private fun BrightnessHint() {
    Text(
        stringResource(R.string.barcode_brightness),
        style = AppType.Caption,
        color = AppColors.TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ForgottenCard(onAction: (VoucherActionUi) -> Unit) {
    Column(Modifier.forgottenFrame(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ForgottenIcon()
            ForgottenWords()
        }
        val stillMine = stillMine(rememberStrings())
        SecondaryButton(stillMine.label, onClick = { onAction(stillMine) }, height = 48.dp)
    }
}

private fun Modifier.forgottenFrame(): Modifier {
    val shape = RoundedCornerShape(Dimens.CardRadius)
    return fillMaxWidth().clip(shape).background(AppColors.WarningContainer).border(1.5.dp, AppColors.Warning, shape).padding(16.dp)
}

@Composable
private fun ForgottenIcon() {
    Icon(
        Icons.Outlined.WarningAmber,
        contentDescription = null,
        tint = AppColors.Warning,
        modifier = Modifier.padding(top = 2.dp).size(20.dp),
    )
}

@Composable
private fun RowScope.ForgottenWords() {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.tag_forgotten), style = AppType.BodyLarge.copy(fontSize = 16.sp), color = AppColors.TextPrimary)
        Text(stringResource(R.string.details_forgotten_body), style = AppType.Caption, color = AppColors.TextBody)
    }
}

/** The open question (or why the voucher stands where it does), the answers, and the footnote. */
@Composable
private fun ColumnScope.Decision(state: VoucherDetailsUiState, onAction: (VoucherActionUi) -> Unit) {
    state.question?.let { question ->
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(question.headline, style = AppType.BodyLarge, color = AppColors.TextPrimary)
            Text(question.explanation, style = AppType.BodyMedium.copy(fontWeight = FontWeight.Normal), color = AppColors.TextBody)
        }
    }
    state.explanation?.let { Text(it, style = AppType.BodyMedium.copy(fontWeight = FontWeight.Normal), color = AppColors.TextBody) }
    Actions(state.actions, onAction)
    state.question?.let { Text(it.footnote, style = AppType.Caption, color = AppColors.TextSecondary) }
}

@Composable
private fun ColumnScope.DetailsHistory(state: VoucherDetailsUiState, voucher: Voucher, actions: DetailsActions) {
    SectionTitle(stringResource(R.string.details_what_happened), Modifier.padding(top = 10.dp))
    Timeline(state.timeline)
    Facts(voucher)
    NoteField(state.note, state.noteDirty, saved = voucher.note.isNotEmpty(), onChange = actions.onNoteChange, onSave = actions.onSaveNote)
}

/** One or two answers. Side by side as in the design; stacked when the text is enlarged. */
@Composable
private fun Actions(actions: List<VoucherActionUi>, onAction: (VoucherActionUi) -> Unit) {
    if (actions.isEmpty()) return
    val stacked = actions.size == 1 || LocalDensity.current.fontScale > 1.3f
    if (stacked) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            actions.forEach { ActionButton(it, onAction) }
        }
    } else {
        // Equal heights also when one label wraps to two lines.
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            actions.forEach { ActionButton(it, onAction, Modifier.weight(1f).fillMaxHeight()) }
        }
    }
}

@Composable
private fun ActionButton(action: VoucherActionUi, onAction: (VoucherActionUi) -> Unit, modifier: Modifier = Modifier) {
    if (action.primary) {
        PrimaryButton(action.label, onClick = { onAction(action) }, modifier = modifier)
    } else {
        SecondaryButton(action.label, onClick = { onAction(action) }, modifier = modifier, height = Dimens.PrimaryButtonHeight)
    }
}
