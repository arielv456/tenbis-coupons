package tenbis.app.ui.checkout

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.PrimaryButton
import tenbis.app.ui.components.SecondaryButton
import tenbis.app.ui.nav.AppNavigator
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

/**
 * The checkout, full screen: how much → one barcode after another → summary.
 * The steps replace each other with no animation, so the next barcode is there on the tap.
 *
 * @param startVoucherId the voucher the checkout was opened from; then the amount step is skipped
 */
@Composable
fun CheckoutFlow(startVoucherId: String?, nav: AppNavigator, modifier: Modifier = Modifier, model: CheckoutViewModel = hiltViewModel()) {
    SideEffect(startVoucherId) { model.start(startVoucherId) }
    val state by model.state.collectAsStateWithLifecycle()
    val actions = remember(model, nav) { checkoutActions(model, nav) }
    Box(modifier.fillMaxSize().background(AppColors.Background)) {
        StepContent(state, actions)
    }
}

@Composable
private fun StepContent(state: CheckoutUiState, actions: CheckoutActions) {
    when (state) {
        CheckoutUiState.Loading -> Unit
        is CheckoutUiState.Resume -> ResumeStep(state, actions.resume, actions.startOver, actions.close)
        is CheckoutUiState.Amount -> AmountStep(state, actions.amount)
        // System back here leaves the flow; the progress is already saved and nothing is marked.
        is CheckoutUiState.Barcode -> BarcodeStep(state, actions.answer, actions.scanAnyway, actions.close)
        is CheckoutUiState.Summary -> {
            BackHandler { actions.done() }
            SummaryStep(state, onMark = actions.setUsed, onToggleDetails = actions.toggleDetails, onDone = actions.done)
        }
    }
}

/** stringResource(R.string.resume_title): a sequence was left in the middle less than an hour ago. */
@Composable
private fun ResumeStep(state: CheckoutUiState.Resume, onContinue: () -> Unit, onStartOver: () -> Unit, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        StepHeader(stringResource(R.string.widget_label), stringResource(R.string.close), onClose)
        StepBody { ResumeText(state) }
        StepButtons {
            PrimaryButton(stringResource(R.string.resume_continue, state.answered + 1), onContinue, height = 64.dp)
            SecondaryButton(stringResource(R.string.resume_start_over), onStartOver, height = 56.dp)
        }
    }
}

@Composable
private fun ColumnScope.ResumeText(state: CheckoutUiState.Resume) {
    StepHeadline(stringResource(R.string.resume_title))
    val where = stringResource(R.string.resume_where, state.answered + 1, state.total, state.startedAgo)
    Text(where, style = AppType.BodyLarge, color = AppColors.TextTertiary)
    Text(stringResource(R.string.resume_nothing_marked), style = AppType.Body, color = AppColors.TextSecondary)
    if (state.scanned > 0) {
        val lost = pluralStringResource(R.plurals.resume_scanned_lost, state.scanned, state.scanned)
        Text(lost, style = AppType.Body, color = AppColors.Warning)
    }
}

// --- Pieces shared by the steps ----------------------------------------------------------------

/** The step's scrolling middle, between its header and its buttons. */
@Composable
internal fun ColumnScope.StepBody(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Dimens.ScreenPadding, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** The buttons at the foot of a step. */
@Composable
internal fun StepButtons(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.padding(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/** A step's headline, marked as a heading for TalkBack. */
@Composable
internal fun StepHeadline(text: String) {
    Text(text, style = AppType.Headline, color = AppColors.TextPrimary, modifier = Modifier.semantics { heading() })
}

/** Close button + title, as on the amount step of the design. */
@Composable
internal fun StepHeader(title: String, closeDescription: String, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, top = 20.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CloseButton(closeDescription, onClose)
        Text(title, style = AppType.TitleSmall, color = AppColors.TextPrimary, modifier = Modifier.semantics { heading() })
    }
}

@Composable
internal fun CloseButton(description: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(Dimens.MinTouch)
            .clip(RoundedCornerShape(Dimens.SmallRadius))
            .background(AppColors.Surface)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Close, contentDescription = description, tint = AppColors.TextPrimary, modifier = Modifier.size(22.dp))
    }
}

/** Small outlined button inside a row ("פירוט", "ביטול", "בעצם נסרק"). Still a full 48dp target. */
@Composable
internal fun RowButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = Dimens.MinTouch),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, AppColors.OutlineStrong),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.TextPrimary),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(text, style = AppType.BodyMedium.copy(fontWeight = FontWeight.SemiBold), textAlign = TextAlign.Center)
    }
}

/** Underlined text action with a 48dp target ("בלי סכום…", "ביטול הכול"). */
@Composable
internal fun LinkText(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text,
        style = AppType.BodyLarge.copy(fontSize = AppType.Body.fontSize, textDecoration = TextDecoration.Underline),
        color = AppColors.TextPrimary,
        modifier =
            modifier
                .heightIn(min = Dimens.MinTouch)
                .clickable(role = Role.Button, onClick = onClick)
                .wrapContentHeight(Alignment.CenterVertically),
    )
}

@Composable
internal fun Gap(height: Dp) = Spacer(Modifier.height(height))

/**
 * The style, but never drawn larger than [max]. Display-size text is already huge; at a 200% font
 * scale it would push the barcode off the screen, so it stops growing there.
 */
@Composable
@ReadOnlyComposable
internal fun TextStyle.cappedAt(max: Dp): TextStyle =
    with(LocalDensity.current) {
        if (fontSize.toDp() <= max) this@cappedAt else copy(fontSize = max.toSp(), lineHeight = (max * 1.1f).toSp())
    }
