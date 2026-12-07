package tenbis.app.ui.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

internal val FieldShape = RoundedCornerShape(Dimens.SmallRadius)

@Composable
private fun fieldColors(): TextFieldColors =
    OutlinedTextFieldDefaults
        .colors(
            focusedTextColor = AppColors.TextPrimary,
            unfocusedTextColor = AppColors.TextPrimary,
            disabledTextColor = AppColors.TextSecondary,
            errorTextColor = AppColors.TextPrimary,
            focusedContainerColor = AppColors.Surface,
            unfocusedContainerColor = AppColors.Surface,
            disabledContainerColor = AppColors.Surface,
            errorContainerColor = AppColors.Surface,
            cursorColor = AppColors.Accent,
            errorCursorColor = AppColors.Critical,
        ).withQuietParts()

/** Borders, the "₪" prefix and the placeholder; the same colours [OutlinedTextFieldDefaults.colors] would take. */
private fun TextFieldColors.withQuietParts(): TextFieldColors =
    copy(
        focusedIndicatorColor = AppColors.Accent,
        unfocusedIndicatorColor = AppColors.OutlineStrong,
        disabledIndicatorColor = AppColors.Outline,
        errorIndicatorColor = AppColors.Critical,
        focusedPrefixColor = AppColors.TextSecondary,
        unfocusedPrefixColor = AppColors.TextSecondary,
        disabledPrefixColor = AppColors.TextSecondary,
        errorPrefixColor = AppColors.TextSecondary,
        focusedPlaceholderColor = AppColors.TextSecondary,
        unfocusedPlaceholderColor = AppColors.TextSecondary,
    )

/** TalkBack reads the label (drawn above the field, outside it) and the error in words. */
private fun Modifier.fieldSemantics(label: String, error: String?): Modifier =
    semantics {
        contentDescription = label
        if (error != null) error(error)
    }

/** A labelled part of the form: label above, then the control, then the error or a quiet hint. */
@Composable
internal fun Field(label: String, error: String? = null, hint: String? = null, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = AppType.BodyLarge, color = AppColors.TextTertiary)
        content()
        if (error != null) FieldError(error)
        if (hint != null) Text(hint, style = AppType.Caption, color = AppColors.TextSecondary)
    }
}

/** The word "שגיאה" carries the state; the colour only repeats it. */
@Composable
private fun FieldError(error: String) {
    Text(
        stringResource(R.string.add_error, error),
        style = AppType.Caption,
        color = AppColors.Critical,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
internal fun NameInput(state: ManualAddUiState, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = state.otherName,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().fieldSemantics(stringResource(R.string.add_chain_name_label), null),
        enabled = !state.saving,
        singleLine = true,
        textStyle = AppType.Body,
        placeholder = { Text(stringResource(R.string.add_chain_name_placeholder), style = AppType.Body) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        shape = FieldShape,
        colors = fieldColors(),
    )
}

@Composable
internal fun AmountInput(state: ManualAddUiState, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = state.amount,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().fieldSemantics(stringResource(R.string.add_amount_label), state.amountError),
        enabled = !state.saving,
        singleLine = true,
        isError = state.amountError != null,
        textStyle = AppType.Section.copy(textDirection = TextDirection.Ltr),
        prefix = { Text("₪", style = AppType.Section) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        shape = FieldShape,
        colors = fieldColors(),
    )
}

@Composable
internal fun BarcodeInput(state: ManualAddUiState, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = state.barcode,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().fieldSemantics(stringResource(R.string.add_barcode_label), state.barcodeError),
        enabled = !state.saving,
        isError = state.barcodeError != null,
        textStyle = AppType.Mono.copy(textDirection = TextDirection.Ltr),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        maxLines = 3,
        shape = FieldShape,
        colors = fieldColors(),
    )
}

@Composable
internal fun NoteInput(state: ManualAddUiState, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = state.note,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().fieldSemantics(stringResource(R.string.details_note), null),
        enabled = !state.saving,
        textStyle = AppType.Body,
        placeholder = { Text(stringResource(R.string.add_note_placeholder), style = AppType.Body) },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        minLines = 2,
        maxLines = 4,
        shape = FieldShape,
        colors = fieldColors(),
    )
}
