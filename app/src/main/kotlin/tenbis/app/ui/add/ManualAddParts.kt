package tenbis.app.ui.add

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import tenbis.app.R
import tenbis.app.ui.components.Code128
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.Hebrew
import tenbis.app.ui.components.Ltr
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.Chain
import tenbis.core.IsraelZone
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Above this system font scale the chains stand one under the other. */
private const val LARGE_FONT = 1.3f

/** Up to this many chains fit side by side on one line. */
private const val CHAINS_IN_ROW = 3

/** שופרסל / ויקטורי / the other chains I hold / אחר. The chosen one has a tick next to its name, not only another colour. */
@Composable
internal fun ChainPicker(chains: List<Chain>, selected: Chain, enabled: Boolean, onSelect: (Chain) -> Unit) {
    // Three side by side; one under the other when the system font is large. More chains wrap to more lines.
    when {
        LocalDensity.current.fontScale > LARGE_FONT -> StackedChains(chains, selected, enabled, onSelect)
        chains.size <= CHAINS_IN_ROW -> ChainRow(chains, selected, enabled, onSelect)
        else -> WrappedChains(chains, selected, enabled, onSelect)
    }
}

@Composable
private fun StackedChains(chains: List<Chain>, selected: Chain, enabled: Boolean, onSelect: (Chain) -> Unit) {
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        chains.forEach { ChainOption(it, it.key == selected.key, enabled, onSelect, Modifier.fillMaxWidth()) }
    }
}

@Composable
private fun ChainRow(chains: List<Chain>, selected: Chain, enabled: Boolean, onSelect: (Chain) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        chains.forEach { ChainOption(it, it.key == selected.key, enabled, onSelect, Modifier.weight(1f)) }
    }
}

@Composable
private fun WrappedChains(chains: List<Chain>, selected: Chain, enabled: Boolean, onSelect: (Chain) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chains.forEach { ChainOption(it, it.key == selected.key, enabled, onSelect, Modifier.widthIn(min = 96.dp)) }
    }
}

@Composable
private fun ChainOption(chain: Chain, isSelected: Boolean, enabled: Boolean, onSelect: (Chain) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .optionFrame(isSelected)
            .selectable(selected = isSelected, enabled = enabled, role = Role.RadioButton, onClick = { onSelect(chain) })
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        if (isSelected) Icon(Icons.Filled.Check, contentDescription = null, tint = AppColors.Accent, modifier = Modifier.size(18.dp))
        Text(chain.name, style = AppType.BodyLarge, color = AppColors.TextPrimary, textAlign = TextAlign.Center)
    }
}

private fun Modifier.optionFrame(isSelected: Boolean): Modifier =
    heightIn(min = Dimens.SecondaryButtonHeight)
        .clip(FieldShape)
        .background(if (isSelected) AppColors.NavIndicator else AppColors.Surface)
        .border(1.5.dp, if (isSelected) AppColors.Accent else AppColors.OutlineStrong, FieldShape)

private val PreviewShape = RoundedCornerShape(Dimens.CardRadius)

/** The barcode as the scanner will see it: always black on white, also in the dark theme. */
@Composable
internal fun BarcodePreview(barcode: String, complete: Boolean) {
    if (complete) CompletePreview(barcode) else PendingPreview()
}

@Composable
private fun CompletePreview(barcode: String) {
    Column(
        Modifier.fillMaxWidth().clip(PreviewShape).background(AppColors.BarcodeCard).padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.add_preview), style = AppType.Caption, color = AppColors.OnAccent)
        Code128(barcode, height = 110.dp)
        Ltr { PreviewDigits(barcode) }
    }
}

@Composable
private fun PreviewDigits(barcode: String) {
    Text(
        Hebrew.barcodeGroups(barcode),
        style = AppType.Mono.copy(textDirection = TextDirection.Ltr),
        color = AppColors.BarcodeInk,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PendingPreview() {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).border(1.5.dp, AppColors.OutlineStrong, PreviewShape).padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            stringResource(R.string.add_preview_later, ManualAddViewModel.BARCODE_MIN),
            style = AppType.BodyMedium,
            color = AppColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Material 3 date picker; a voucher that already expired is not something to add, so the past is closed.
 * A picked day goes to [onPick], then the dialog closes through [onDismiss].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExpiryDialog(current: LocalDate?, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val picker = rememberExpiryPicker(current)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = { PickButton(picked = picker.selectedDateMillis, onPick = onPick, onDone = onDismiss) },
        dismissButton = { CancelButton(onDismiss) },
    ) {
        DatePicker(state = picker)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun rememberExpiryPicker(current: LocalDate?): DatePickerState {
    val today = remember { LocalDate.now(IsraelZone) }
    val todayUtc = remember(today) { today.utcMillis() }
    return rememberDatePickerState(
        initialSelectedDateMillis = (current ?: today).utcMillis(),
        yearRange = today.year..today.year + 10,
        selectableDates = remember(todayUtc) { FromToday(today, todayUtc) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
private class FromToday(private val today: LocalDate, private val todayUtc: Long) : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis >= todayUtc

    override fun isSelectableYear(year: Int): Boolean = year >= today.year
}

private fun LocalDate.utcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

@Composable
private fun PickButton(picked: Long?, onPick: (LocalDate) -> Unit, onDone: () -> Unit) {
    TextButton(
        onClick = {
            if (picked != null) {
                onPick(Instant.ofEpochMilli(picked).atZone(ZoneOffset.UTC).toLocalDate())
                onDone()
            }
        },
        enabled = picked != null,
        modifier = Modifier.heightIn(min = Dimens.MinTouch),
    ) { Text(stringResource(R.string.ok), style = AppType.BodyLarge) }
}

@Composable
private fun CancelButton(onDismiss: () -> Unit) {
    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Dimens.MinTouch)) {
        Text(stringResource(R.string.cancel), style = AppType.BodyLarge, color = AppColors.TextPrimary)
    }
}
