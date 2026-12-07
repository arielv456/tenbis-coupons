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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tenbis.app.R
import tenbis.app.ui.components.Code128
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.Hebrew
import tenbis.app.ui.components.Ltr
import tenbis.app.ui.components.Pill
import tenbis.app.ui.components.SecondaryButton
import tenbis.app.ui.components.expiry
import tenbis.app.ui.components.shekel
import tenbis.app.ui.text.rememberStrings
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.Voucher
import tenbis.core.VoucherStatus
import tenbis.core.chain
import tenbis.core.daysLeft

/** Always white with black bars, whatever the theme: scanners need it. */
@Composable
internal fun BarcodeCard(voucher: Voucher, status: VoucherStatus, nowMillis: Long) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.HeroRadius))
            .background(AppColors.BarcodeCard)
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CardTop(voucher, status, nowMillis)
        Text(shekel(voucher.amount), style = AppType.Display, color = AppColors.OnAccent, modifier = Modifier.padding(top = 10.dp))
        CardBarcode(voucher.barcode)
    }
}

@Composable
private fun CardTop(voucher: Voucher, status: VoucherStatus, nowMillis: Long) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            voucher.chain.name,
            style = AppType.BodyLarge.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
            color = AppColors.OnAccent,
            modifier = Modifier.weight(1f),
        )
        CardStamp(voucher, status, nowMillis)
    }
}

/** Why the voucher cannot be used, or how soon it expires when that is within two weeks. */
@Composable
private fun CardStamp(voucher: Voucher, status: VoucherStatus, nowMillis: Long) {
    val text = rememberStrings()
    val notUsable = notUsableWords(text, status)
    val days = voucher.daysLeft(nowMillis)
    when {
        notUsable != null -> Pill(notUsable, color = AppColors.OnAccent)
        days != null && days <= 14 -> Pill(text.expiry(voucher, nowMillis), color = AppColors.OnAccent, container = AppColors.Warning)
    }
}

@Composable
private fun ColumnScope.CardBarcode(barcode: String) {
    if (barcode.isBlank()) {
        NoBarcode()
        return
    }
    Code128(barcode, Modifier.padding(top = 18.dp))
    Ltr { CardDigits(barcode) }
}

@Composable
private fun NoBarcode() {
    Text(
        stringResource(R.string.details_no_barcode),
        style = AppType.BodyMedium,
        color = AppColors.OnAccent,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(vertical = 24.dp),
    )
}

@Composable
private fun CardDigits(barcode: String) {
    Text(
        Hebrew.barcodeGroups(barcode),
        style = AppType.Mono,
        color = AppColors.BarcodeInk,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
}

/** נקנה ← סומן כמומש ← אומת בתן ביס, top to bottom. A full dot is a step that happened. */
@Composable
internal fun Timeline(steps: List<TimelineStep>) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Dimens.CardRadius)).background(AppColors.Surface).padding(18.dp)) {
        steps.forEachIndexed { index, step -> TimelineRow(step, steps.getOrNull(index + 1)) }
    }
}

/** @param next the step after this one, or null for the last step */
@Composable
private fun TimelineRow(step: TimelineStep, next: TimelineStep?) {
    val stepState = stringResource(if (step.done) R.string.details_happened else R.string.details_not_happened)
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).semantics(mergeDescendants = true) { stateDescription = stepState },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TimelineRail(step.done, next)
        Column(Modifier.weight(1f).padding(bottom = if (next == null) 0.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(step.title, style = AppType.BodyLarge, color = if (step.done) AppColors.TextPrimary else AppColors.TextTertiary)
            Text(step.detail, style = AppType.Caption, color = AppColors.TextSecondary)
        }
    }
}

@Composable
private fun TimelineRail(done: Boolean, next: TimelineStep?) {
    Column(Modifier.width(16.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        val dot = Modifier.padding(top = 5.dp).size(14.dp)
        Box(if (done) dot.clip(CircleShape).background(AppColors.Accent) else dot.border(2.dp, AppColors.TextSecondary, CircleShape))
        if (next != null) {
            val reached = done && next.done
            Box(Modifier.padding(top = 4.dp).width(2.dp).weight(1f).background(if (reached) AppColors.Accent else AppColors.OutlineStrong))
        }
    }
}

@Composable
internal fun Facts(voucher: Voucher) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Dimens.CardRadius)).background(AppColors.Surface).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Fact(stringResource(R.string.details_amount), shekel(voucher.amount))
        Fact(stringResource(R.string.details_vendor), voucher.chain.name)
        Fact(
            stringResource(R.string.details_expiry),
            voucher.expiryDate?.let { Hebrew.date(it) } ?: stringResource(R.string.details_unknown),
        )
        Fact(stringResource(R.string.details_order_number), "\u2066${voucher.orderId}\u2069")
    }
}

/** Label and value on one line; the value drops to its own line when they do not fit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Fact(label: String, value: String) {
    FlowRow(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = AppType.BodyMedium, color = AppColors.TextSecondary, modifier = Modifier.padding(end = 12.dp))
        Text(value, style = AppType.BodyMedium.copy(fontWeight = FontWeight.SemiBold), color = AppColors.TextPrimary)
    }
}

@Composable
internal fun NoteField(note: String, dirty: Boolean, saved: Boolean, onChange: (String) -> Unit, onSave: () -> Unit) {
    val focus = LocalFocusManager.current
    val saveAndClose: () -> Unit = {
        onSave()
        focus.clearFocus()
    }
    Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NoteInput(note, onChange, onDone = saveAndClose)
        when {
            dirty -> SecondaryButton(stringResource(R.string.details_save_note), onClick = saveAndClose)
            saved -> Text(stringResource(R.string.details_note_saved), style = AppType.Caption, color = AppColors.TextSecondary)
        }
    }
}

@Composable
private fun NoteInput(note: String, onChange: (String) -> Unit, onDone: () -> Unit) {
    OutlinedTextField(
        value = note,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        textStyle = AppType.Body,
        label = { Text(stringResource(R.string.details_note)) },
        placeholder = { Text(stringResource(R.string.details_note_placeholder), style = AppType.Body) },
        minLines = 2,
        shape = RoundedCornerShape(Dimens.SmallRadius),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        colors = noteColors(),
    )
}

@Composable
private fun noteColors(): TextFieldColors =
    OutlinedTextFieldDefaults.colors(
        focusedTextColor = AppColors.TextPrimary,
        unfocusedTextColor = AppColors.TextPrimary,
        focusedBorderColor = AppColors.Accent,
        unfocusedBorderColor = AppColors.OutlineStrong,
        focusedLabelColor = AppColors.Accent,
        unfocusedLabelColor = AppColors.TextSecondary,
        focusedPlaceholderColor = AppColors.TextSecondary,
        unfocusedPlaceholderColor = AppColors.TextSecondary,
        cursorColor = AppColors.Accent,
    )
