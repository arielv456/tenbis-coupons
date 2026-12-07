package tenbis.app.ui.add

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.Hebrew
import tenbis.app.ui.components.Ltr
import tenbis.app.ui.components.NoticeRow
import tenbis.app.ui.components.PrimaryButton
import tenbis.app.ui.components.SecondaryButton
import tenbis.app.ui.nav.AppNavigator
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.Chain

/** What the form can ask for; built once from the ViewModel and the screen's own date dialog. */
private data class AddActions(
    val setChain: (Chain) -> Unit,
    val setOtherName: (String) -> Unit,
    val setAmount: (String) -> Unit,
    val setBarcode: (String) -> Unit,
    val setNote: (String) -> Unit,
    val pickExpiry: () -> Unit,
    val clearExpiry: () -> Unit,
    val back: () -> Unit,
    val save: () -> Unit,
)

private fun addActions(model: ManualAddViewModel, nav: AppNavigator, onPickExpiry: () -> Unit) =
    AddActions(
        setChain = model::setChain,
        setOtherName = model::setOtherName,
        setAmount = model::setAmount,
        setBarcode = model::setBarcode,
        setNote = model::setNote,
        pickExpiry = onPickExpiry,
        clearExpiry = { model.setExpiry(null) },
        back = nav::back,
        save = model::save,
    )

/**
 * "הוספת שובר ידנית": a voucher that did not come from 10bis, typed in by hand. The barcode is
 * drawn live on a white card, exactly as it will look at the checkout, so a typo is easy to see.
 */
@Composable
fun ManualAddScreen(nav: AppNavigator, modifier: Modifier = Modifier, viewModel: ManualAddViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var pickingDate by rememberSaveable { mutableStateOf(false) }

    SideEffect(state.saved) { if (state.saved) nav.back() }

    val actions = remember(viewModel, nav) { addActions(viewModel, nav) { pickingDate = true } }
    ManualAddForm(state, actions, modifier)
    if (pickingDate) ExpiryDialog(current = state.expiry, onPick = viewModel::setExpiry, onDismiss = { pickingDate = false })
}

@Composable
private fun ManualAddForm(state: ManualAddUiState, actions: AddActions, modifier: Modifier = Modifier) {
    Column(modifier.formFrame(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        AddHeader(onBack = actions.back)
        ChainFields(state, actions)
        AmountField(state, onChange = actions.setAmount)
        BarcodeField(state, onChange = actions.setBarcode)
        BarcodePreview(barcode = state.barcode, complete = state.barcodeComplete)
        ExpiryField(state, actions)
        Field(label = stringResource(R.string.add_note_label)) { NoteInput(state, onChange = actions.setNote) }
        SaveError(state.saveError)
        SaveButton(saving = state.saving, onSave = actions.save)
    }
}

@Composable
private fun SaveButton(saving: Boolean, onSave: () -> Unit) {
    PrimaryButton(text = stringResource(if (saving) R.string.add_saving else R.string.add_save), onClick = onSave, enabled = !saving)
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun Modifier.formFrame(): Modifier =
    fillMaxSize()
        .background(AppColors.Background)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = Dimens.ScreenPadding)
        .padding(top = 8.dp, bottom = 24.dp)

@Composable
private fun AddHeader(onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        IconButton(onClick = onBack, modifier = Modifier.size(Dimens.MinTouch)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back), tint = AppColors.TextPrimary)
        }
        Text(
            stringResource(R.string.settings_manual_add),
            style = AppType.Title,
            color = AppColors.TextPrimary,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
    }
}

@Composable
private fun ChainFields(state: ManualAddUiState, actions: AddActions) {
    Field(label = stringResource(R.string.details_vendor)) {
        ChainPicker(chains = state.chains, selected = state.chain, enabled = !state.saving, onSelect = actions.setChain)
    }
    if (state.typingName) {
        Field(label = stringResource(R.string.add_chain_name_label)) { NameInput(state, onChange = actions.setOtherName) }
    }
}

@Composable
private fun AmountField(state: ManualAddUiState, onChange: (String) -> Unit) {
    Field(label = stringResource(R.string.add_amount_label), error = state.amountError) {
        // Digits read left-to-right also inside the Hebrew screen.
        Ltr { AmountInput(state, onChange) }
    }
}

@Composable
private fun BarcodeField(state: ManualAddUiState, onChange: (String) -> Unit) {
    Field(
        label = stringResource(R.string.add_barcode_label),
        error = state.barcodeError,
        hint =
            stringResource(
                R.string.add_barcode_hint,
                ManualAddViewModel.BARCODE_MIN,
                ManualAddViewModel.BARCODE_MAX,
                state.barcode.length,
            ),
    ) { Ltr { BarcodeInput(state, onChange) } }
}

@Composable
private fun ExpiryField(state: ManualAddUiState, actions: AddActions) {
    Field(
        label = stringResource(R.string.add_expiry_label),
        hint = if (state.expiry == null) stringResource(R.string.add_no_expiry_hint) else null,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExpiryButtons(state, actions)
        }
    }
}

@Composable
private fun RowScope.ExpiryButtons(state: ManualAddUiState, actions: AddActions) {
    SecondaryButton(
        text =
            state.expiry?.let { stringResource(R.string.add_valid_until_change, Hebrew.date(it)) }
                ?: stringResource(R.string.add_pick_expiry),
        onClick = actions.pickExpiry,
        modifier = Modifier.weight(1f),
        enabled = !state.saving,
    )
    if (state.expiry != null) {
        IconButton(onClick = actions.clearExpiry, enabled = !state.saving, modifier = Modifier.size(Dimens.MinTouch)) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.add_remove_expiry), tint = AppColors.TextPrimary)
        }
    }
}

@Composable
private fun SaveError(error: String?) {
    if (error == null) return
    NoticeRow(container = AppColors.CriticalContainer, border = AppColors.Critical) {
        Text(
            error,
            style = AppType.BodyMedium,
            color = AppColors.TextPrimary,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}
