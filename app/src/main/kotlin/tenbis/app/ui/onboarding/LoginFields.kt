package tenbis.app.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.Ltr
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import java.util.Locale

/** The 10bis email. Left-to-right, with the email keyboard and autofill. */
@Composable
internal fun EmailField(
    email: String,
    onEmailChange: (String) -> Unit,
    onSubmit: () -> Unit,
    isError: Boolean,
    focusRequester: FocusRequester,
) {
    Column {
        Text(stringResource(R.string.email_label), style = FieldLabel, color = AppColors.TextTertiary)
        Spacer(Modifier.height(12.dp))
        Ltr { EmailInput(email, onEmailChange, onSubmit, isError, focusRequester) }
    }
}

@Composable
private fun EmailInput(email: String, onEmailChange: (String) -> Unit, onSubmit: () -> Unit, isError: Boolean, focus: FocusRequester) {
    var focused by remember { mutableStateOf(false) }
    val emailLabel = stringResource(R.string.email_label)
    BasicTextField(
        value = email,
        onValueChange = onEmailChange,
        singleLine = true,
        textStyle = EmailText,
        cursorBrush = SolidColor(AppColors.Accent),
        keyboardOptions = EmailKeyboard,
        keyboardActions = KeyboardActions(onGo = { onSubmit() }),
        modifier = Modifier.fieldInput(focus, ContentType.EmailAddress, emailLabel) { focused = it },
        decorationBox = { field -> EmailBox(email.isEmpty(), emailBorder(isError, focused), field) },
    )
}

private val EmailText = StepBody.copy(color = AppColors.TextPrimary, fontWeight = FontWeight.Medium)

private val EmailKeyboard =
    KeyboardOptions(
        capitalization = KeyboardCapitalization.None,
        autoCorrectEnabled = false,
        keyboardType = KeyboardType.Email,
        imeAction = ImeAction.Go,
    )

private fun emailBorder(isError: Boolean, focused: Boolean): Color =
    when {
        isError -> AppColors.Critical
        focused -> AppColors.Accent
        else -> AppColors.OutlineStrong
    }

@Composable
private fun EmailBox(empty: Boolean, border: Color, field: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxWidth().cellFrame(border, minHeight = 60.dp).padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (empty) {
            Text("name@example.com", style = StepBody, color = AppColors.TextSecondary, modifier = Modifier.clearAndSetSemantics { })
        }
        field()
    }
}

private fun Modifier.fieldInput(focus: FocusRequester, type: ContentType, description: String, onFocus: (Boolean) -> Unit): Modifier =
    fillMaxWidth()
        .focusRequester(focus)
        .onFocusChanged { onFocus(it.isFocused) }
        .semantics {
            contentType = type
            contentDescription = description
        }

private fun Modifier.cellFrame(border: Color, minHeight: Dp): Modifier {
    val shape = RoundedCornerShape(Dimens.CardRadius)
    return heightIn(min = minHeight).clip(shape).background(AppColors.Surface).border(2.dp, border, shape)
}

/**
 * The one-time code: one text field drawn as five boxes. A single field (not five) is what lets the
 * keyboard offer the code from the SMS and paste it whole.
 */
@Composable
internal fun CodeField(
    code: String,
    onCodeChange: (String) -> Unit,
    onSubmit: () -> Unit,
    isError: Boolean,
    focusRequester: FocusRequester,
) {
    Column {
        Text(stringResource(R.string.code_label), style = FieldLabel, color = AppColors.TextTertiary)
        Spacer(Modifier.height(12.dp))
        // The real text is invisible, so its cursor handle and selection highlight must be too.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, LocalTextSelectionColors provides NoHandles) {
            CodeInput(code, onCodeChange, onSubmit, isError, focusRequester)
        }
    }
}

private val NoHandles = TextSelectionColors(handleColor = Color.Transparent, backgroundColor = Color.Transparent)

@Composable
private fun CodeInput(code: String, onCodeChange: (String) -> Unit, onSubmit: () -> Unit, isError: Boolean, focus: FocusRequester) {
    var focused by remember { mutableStateOf(false) }
    val codeDescription = stringResource(R.string.code_description, CODE_LENGTH)
    BasicTextField(
        value = code,
        onValueChange = onCodeChange,
        singleLine = true,
        // The digits are drawn by the boxes below; the field's own text stays invisible.
        textStyle = TextStyle(color = Color.Transparent, fontSize = 1.sp),
        cursorBrush = SolidColor(Color.Transparent),
        keyboardOptions = CodeKeyboard,
        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
        modifier = Modifier.fieldInput(focus, ContentType.SmsOtpCode, codeDescription) { focused = it },
        decorationBox = { field -> CodeBoxes(code, isError, focused, field) },
    )
}

private val CodeKeyboard =
    KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done)

@Composable
private fun CodeBoxes(code: String, isError: Boolean, focused: Boolean, field: @Composable () -> Unit) {
    Box {
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(CODE_LENGTH) { index ->
                val digit = code.getOrNull(index)
                CodeCell(digit, codeBorder(isError, digit != null || (focused && index == code.length)))
            }
        }
        Box(Modifier.matchParentSize().alpha(0f)) { field() }
    }
}

private fun codeBorder(isError: Boolean, active: Boolean): Color =
    when {
        isError -> AppColors.Critical
        active -> AppColors.Accent
        else -> AppColors.OutlineStrong
    }

@Composable
private fun RowScope.CodeCell(digit: Char?, border: Color) {
    Box(Modifier.weight(1f).cellFrame(border, minHeight = 68.dp), contentAlignment = Alignment.Center) {
        Text(
            digit?.toString().orEmpty(),
            style = AppType.Headline.copy(fontWeight = FontWeight.Bold),
            color = AppColors.TextPrimary,
        )
    }
}

/** "09:41"-style countdown for the resend link. */
internal fun countdown(seconds: Int): String = ltr(String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60))
