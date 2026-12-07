package tenbis.app.ui.checkout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.shekel
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

/** "שוברים של ₪15" with − count +. The app picks which ones: closest to expiry first. */
@Composable
internal fun StepperRow(row: ValueRow, onStep: (delta: Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Dimens.CardRadius)).background(AppColors.Surface).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepperLabel(row)
        val value = shekel(row.value)
        val less = stringResource(R.string.amount_one_less, value)
        StepButton(Icons.Rounded.Remove, less, filled = false, enabled = row.canRemove) { onStep(-1) }
        StepperCount(row)
        StepButton(Icons.Rounded.Add, stringResource(R.string.amount_one_more, value), filled = true, enabled = row.canAdd) { onStep(1) }
    }
}

@Composable
private fun RowScope.StepperLabel(row: ValueRow) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val title = stringResource(R.string.amount_vouchers_of, shekel(row.value))
        Text(title, style = AppType.BodyLarge.copy(fontWeight = FontWeight.Bold), color = AppColors.TextPrimary)
        Text(pluralStringResource(R.plurals.amount_you_have, row.have, row.have), style = AppType.Caption, color = AppColors.TextSecondary)
    }
}

@Composable
private fun StepperCount(row: ValueRow) {
    val countDescription =
        stringResource(R.string.amount_count_of, pluralStringResource(R.plurals.vouchers, row.count, row.count), shekel(row.value))
    Text(
        "${row.count}",
        style = AppType.Title.copy(fontSize = 26.sp),
        color = AppColors.TextPrimary,
        textAlign = TextAlign.Center,
        modifier =
            Modifier.widthIn(min = 36.dp).semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = countDescription
            },
    )
}

@Composable
private fun StepButton(icon: ImageVector, description: String, filled: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val clickable = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    Box(Modifier.stepButton(filled, enabled).then(clickable), contentAlignment = Alignment.Center) {
        val tint = if (filled) AppColors.OnAccent else AppColors.TextPrimary
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(24.dp))
    }
}

private fun Modifier.stepButton(filled: Boolean, enabled: Boolean): Modifier {
    val shape = RoundedCornerShape(Dimens.SmallRadius)
    return size(Dimens.MinTouch)
        .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
        .clip(shape)
        .then(if (filled) Modifier.background(AppColors.TextPrimary) else Modifier.border(1.5.dp, AppColors.OutlineStrong, shape))
}

/** A single voucher of another value: in or out ("שובר של ₪50"). */
@Composable
internal fun ToggleRow(row: ValueRow, purchaseAmount: Int?, onToggle: (Boolean) -> Unit) {
    val on = row.count > 0
    val note = toggleNote(row, purchaseAmount)
    Row(
        Modifier.toggleFrame(on, on || row.canAdd, onToggle),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = on, onCheckedChange = null, enabled = on || row.canAdd, colors = toggleColors())
        ToggleText(stringResource(R.string.amount_voucher_of, shekel(row.value)), note)
    }
}

private fun Modifier.toggleFrame(on: Boolean, enabled: Boolean, onToggle: (Boolean) -> Unit): Modifier =
    fillMaxWidth()
        .heightIn(min = 64.dp)
        .clip(RoundedCornerShape(Dimens.CardRadius))
        .background(AppColors.Surface)
        .toggleable(value = on, enabled = enabled, role = Role.Checkbox, onValueChange = onToggle)
        .padding(horizontal = 16.dp, vertical = 10.dp)

@Composable
private fun RowScope.ToggleText(title: String, note: String) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = AppType.BodyLarge.copy(fontSize = 16.sp), color = AppColors.TextPrimary)
        Text(note, style = AppType.Caption, color = AppColors.TextSecondary)
    }
}

@Composable
@ReadOnlyComposable
private fun toggleNote(row: ValueRow, purchaseAmount: Int?): String =
    when {
        purchaseAmount != null && row.value > purchaseAmount -> stringResource(R.string.amount_bigger_than_purchase)
        row.count > 0 -> stringResource(R.string.amount_in_use)
        row.max == 0 -> stringResource(R.string.amount_no_room)
        else -> stringResource(R.string.amount_not_used)
    }

@Composable
private fun toggleColors() =
    CheckboxDefaults.colors(
        checkedColor = AppColors.Accent,
        checkmarkColor = AppColors.OnAccent,
        uncheckedColor = AppColors.TextPrimary,
        disabledUncheckedColor = AppColors.OutlineStrong,
    )

@Composable
internal fun TotalLine(label: String, amount: String, large: Boolean, money: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = AppType.Body, color = AppColors.TextTertiary)
        val style = if (large) LargeTotal else SmallTotal
        // Yellow: the money in vouchers that this purchase will spend.
        Text(amount, style = style, color = if (money) AppColors.Money else AppColors.TextPrimary)
    }
}

private val LargeTotal = AppType.Headline.copy(fontWeight = FontWeight.Black)
private val SmallTotal = AppType.TitleSmall.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold)

/** Takes the place of the primary button when there is nothing to scan. Announced to TalkBack. */
@Composable
internal fun StatusBox(text: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.PrimaryButtonHeight)
            .clip(RoundedCornerShape(Dimens.ButtonRadius))
            .background(AppColors.Surface)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = AppType.BodyLarge.copy(fontSize = 16.sp), color = AppColors.TextPrimary, textAlign = TextAlign.Center)
    }
}
