package tenbis.app.ui.checkout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.PrimaryButton
import tenbis.app.ui.components.SecondaryButton
import tenbis.app.ui.components.screenSides
import tenbis.app.ui.components.shekel
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.Chain

/**
 * Step 1, "כמה לממש": the purchase amount (optional), and how many vouchers of each value to scan.
 * The app fills in the suggestion; the stepper only moves within what fits the purchase.
 */
@Composable
internal fun AmountStep(state: CheckoutUiState.Amount, actions: AmountActions) {
    Column(Modifier.fillMaxSize()) {
        StepHeader(stringResource(R.string.widget_label), stringResource(R.string.close), actions.onClose)

        if (state.plan.problem == AmountProblem.NO_VOUCHERS) {
            NoVouchers(actions.onClose)
        } else {
            AmountContent(state, actions)
        }
    }
}

@Composable
private fun ColumnScope.NoVouchers(onClose: () -> Unit) {
    StepBody {
        StepHeadline(stringResource(R.string.home_empty_title))
        Text(stringResource(R.string.amount_no_vouchers_body), style = AppType.Body, color = AppColors.TextTertiary)
    }
    Box(Modifier.screenSides(top = 12.dp, bottom = 20.dp)) {
        SecondaryButton(stringResource(R.string.back), onClose, height = 56.dp)
    }
}

@Composable
private fun ColumnScope.AmountContent(state: CheckoutUiState.Amount, actions: AmountActions) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        AmountChoice(state, actions)
        ValueRows(state.plan, actions.onChangeCount)
    }

    HorizontalDivider(color = AppColors.Divider)
    AmountFooter(state.plan, actions.onShowBarcodes)
}

/** Where (when I hold more than one chain), how much, or no amount at all. */
@Composable
private fun ColumnScope.AmountChoice(state: CheckoutUiState.Amount, actions: AmountActions) {
    val plan = state.plan
    if (plan.chains.size > 1) ChainChooser(plan.chains, plan.chain, actions.onChain)

    Text(
        stringResource(R.string.amount_question),
        style = AppType.BodyLarge.copy(fontSize = 16.sp),
        color = AppColors.TextTertiary,
        modifier = Modifier.screenSides(top = 12.dp, bottom = 10.dp),
    )
    AmountField(state.amountText, actions.onAmount)
    LinkText(stringResource(R.string.amount_no_amount), actions.onSkipAmount, Modifier.screenSides(top = 10.dp))
}

@Composable
private fun ColumnScope.ValueRows(plan: AmountPlan, onChangeCount: (value: Int, delta: Int) -> Unit) {
    ScanHeading()
    Column(Modifier.padding(horizontal = Dimens.ScreenPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        plan.rows.forEach { row -> ValueRowControl(row, plan.purchaseAmount, onChangeCount) }
    }
    Text(
        stringResource(R.string.amount_rule),
        style = AppType.Caption,
        color = AppColors.TextSecondary,
        modifier = Modifier.screenSides(top = 12.dp, bottom = 16.dp),
    )
}

@Composable
private fun ScanHeading() {
    Text(
        stringResource(R.string.amount_vouchers_to_scan),
        style = AppType.Section,
        color = AppColors.TextPrimary,
        modifier = Modifier.screenSides(top = 16.dp, bottom = 10.dp).semantics { heading() },
    )
}

@Composable
private fun ValueRowControl(row: ValueRow, purchaseAmount: Int?, onChangeCount: (value: Int, delta: Int) -> Unit) {
    if (row.isToggle) {
        ToggleRow(row, purchaseAmount) { on -> onChangeCount(row.value, if (on) 1 else -1) }
    } else {
        StepperRow(row) { delta -> onChangeCount(row.value, delta) }
    }
}

/** What the vouchers cover, what is left for the card, and the button (or why there is none). */
@Composable
private fun AmountFooter(plan: AmountPlan, onShowBarcodes: () -> Unit) {
    Column(Modifier.screenSides(top = 16.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TotalLine(stringResource(R.string.amount_in_vouchers), shekel(plan.covered), large = true, money = true)
        plan.byCard?.let { TotalLine(stringResource(R.string.amount_by_card), shekel(it), large = false) }
        when (plan.problem) {
            null -> PrimaryButton(pluralStringResource(R.plurals.amount_show_barcodes, plan.count, plan.count), onShowBarcodes)
            AmountProblem.PURCHASE_TOO_SMALL -> StatusBox(stringResource(R.string.amount_too_small))
            else -> StatusBox(stringResource(R.string.amount_none_chosen))
        }
    }
}

/** Shown only when I hold vouchers of more than one chain: a voucher works only at its own chain. */
@Composable
private fun ChainChooser(chains: List<Chain>, selected: Chain?, onChain: (Chain) -> Unit) {
    Column(Modifier.screenSides(top = 12.dp)) {
        Text(stringResource(R.string.amount_where), style = AppType.BodyLarge.copy(fontSize = 16.sp), color = AppColors.TextTertiary)
        Gap(10.dp)
        // Wraps to a second line at large font sizes instead of breaking a chain name in two.
        androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            chains.forEach { chain -> ChainChip(chain, chain.key == selected?.key, onChain) }
        }
    }
}

@Composable
private fun ChainChip(chain: Chain, isSelected: Boolean, onChain: (Chain) -> Unit) {
    Row(
        Modifier
            .chainChip(chain, isSelected)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onChain(chain) })
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The tick, not only the fill, says which chain is chosen.
        if (isSelected) Icon(Icons.Rounded.Check, contentDescription = null, tint = AppColors.OnAccent, modifier = Modifier.size(18.dp))
        val color = if (isSelected) AppColors.OnAccent else AppColors.TextPrimary
        Text(chain.name, style = AppType.BodyLarge, color = color, textAlign = TextAlign.Center)
    }
}

private fun Modifier.chainChip(chain: Chain, isSelected: Boolean): Modifier {
    val shape = RoundedCornerShape(Dimens.SmallRadius)
    // The chosen chain in its own paper colour (the tick says it too).
    val frame =
        if (isSelected) Modifier.background(AppColors.ticket(chain.vendor)) else Modifier.border(1.5.dp, AppColors.OutlineStrong, shape)
    return widthIn(min = 104.dp).heightIn(min = Dimens.MinTouch).clip(shape).then(frame)
}

@Composable
private fun AmountField(amountText: String, onAmount: (String) -> Unit) {
    // The field keeps its own text: typing must never wait for the state to come back round.
    var text by rememberSaveable { mutableStateOf(amountText) }
    val focus = remember { FocusRequester() }
    val currentOnAmount by rememberUpdatedState(onAmount)
    LaunchedEffect(Unit) {
        // After the system restored the screen, the field may remember an amount the flow does not.
        if (text != amountText) currentOnAmount(text)
        runCatching { focus.requestFocus() }
    }
    AmountBox(text, focus) { typed ->
        text = typed.filter(Char::isDigit).take(AmountPlanner.MAX_AMOUNT_DIGITS)
        onAmount(text)
    }
}

@Composable
private fun AmountBox(text: String, focus: FocusRequester, onValueChange: (String) -> Unit) {
    Row(Modifier.amountFrame(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        ShekelSign()
        val fieldDescription = stringResource(R.string.amount_field_description)
        BasicTextField(
            value = text,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = fieldDescription },
            textStyle = AppType.DisplaySmall.copy(fontSize = 46.sp, lineHeight = 52.sp, color = AppColors.TextPrimary),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            cursorBrush = SolidColor(AppColors.Accent),
        )
    }
}

@Composable
private fun ShekelSign() {
    val sign = AppType.DisplaySmall.copy(fontSize = 38.sp)
    Text("₪", style = sign, color = AppColors.TextSecondary, modifier = Modifier.clearAndSetSemantics { })
}

private fun Modifier.amountFrame(): Modifier {
    val shape = RoundedCornerShape(Dimens.CardRadius)
    return padding(horizontal = Dimens.ScreenPadding)
        .fillMaxWidth()
        .heightIn(min = 80.dp)
        .clip(shape)
        .background(AppColors.Surface)
        .border(2.dp, AppColors.Accent, shape)
        .padding(horizontal = 20.dp, vertical = 8.dp)
}
