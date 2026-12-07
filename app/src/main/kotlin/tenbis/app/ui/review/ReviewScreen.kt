package tenbis.app.ui.review

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.PrimaryButton
import tenbis.app.ui.components.SecondaryButton
import tenbis.app.ui.nav.AppNavigator
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.app.ui.voucher.AppSnackbarHost
import tenbis.app.ui.voucher.BackHeader
import tenbis.app.ui.voucher.ReviewAnswer
import tenbis.app.ui.voucher.ReviewQuestion
import tenbis.app.ui.voucher.UndoSnackbarEffect
import tenbis.core.Voucher

private const val CLOSE_DELAY_MS = 350L

/** Above this system font scale the two answers stand one under the other. */
private const val LARGE_FONT = 1.3f

private val ANSWER_HEIGHT = 50.dp

private val StripTitle = AppType.Section.copy(fontWeight = FontWeight.ExtraBold)
private val StripSource = AppType.CaptionBold.copy(fontWeight = FontWeight.SemiBold)

/** stringResource(R.string.review_title): my mark and 10bis disagree, and only I know what happened at the checkout. */
@Composable
fun ReviewScreen(nav: AppNavigator, modifier: Modifier = Modifier, viewModel: ReviewViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    UndoSnackbarEffect(state.undo, snackbar, onUndo = viewModel::undo, onDismiss = viewModel::undoGone, duration = SnackbarDuration.Short)
    CloseWhenFinished(state.finished, onClose = nav::back)

    Box(modifier.fillMaxSize().background(AppColors.Background)) {
        ReviewList(state, nav, onAnswer = viewModel::answer)
        AppSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

/** Nothing left to decide: this screen has no reason to exist. The short wait lets an undo land first. */
@Composable
private fun CloseWhenFinished(finished: Boolean, onClose: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(finished) {
        if (!finished) return@LaunchedEffect
        delay(CLOSE_DELAY_MS)
        // Not while this screen is already on its way out (I pressed back myself).
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) close()
    }
}

@Composable
private fun ReviewList(state: ReviewUiState, nav: AppNavigator, onAnswer: (Voucher, ReviewAnswer) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
        item(key = "header") { ReviewHeader(state, onBack = nav::back) }
        items(state.cards, key = { it.voucher.orderId }, contentType = { "conflict" }) { card ->
            ConflictCard(
                card = card,
                onAnswer = { answer -> onAnswer(card.voucher, answer) },
                onOpen = { nav.toVoucher(card.voucher.orderId) },
                modifier = Modifier.padding(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, bottom = 14.dp),
            )
        }
    }
}

@Composable
private fun ReviewHeader(state: ReviewUiState, onBack: () -> Unit) {
    Column {
        BackHeader(stringResource(R.string.review_title), onBack = onBack)
        Text(
            stringResource(if (state.loading || state.cards.isNotEmpty()) R.string.review_intro else R.string.review_none_left),
            style = AppType.Body,
            color = AppColors.TextTertiary,
            modifier = Modifier.padding(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, top = 8.dp, bottom = 20.dp),
        )
    }
}

@Composable
private fun ConflictCard(card: ReviewCard, onAnswer: (ReviewAnswer) -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(Dimens.CardRadius)).background(AppColors.Surface)) {
        ConflictStrip(card)
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ConflictBody(card, onAnswer, onOpen)
        }
    }
}

/** A white header strip: this card waits for my decision (white = what I act on). The words carry the meaning. */
@Composable
private fun ConflictStrip(card: ReviewCard) {
    FlowRow(
        Modifier.fillMaxWidth().background(AppColors.Accent).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val title = Modifier.alignByBaseline().padding(end = 12.dp).semantics { heading() }
        Text(card.title, style = StripTitle, color = AppColors.OnAccent, modifier = title)
        Text(card.question.source, style = StripSource, color = AppColors.OnAccent, modifier = Modifier.alignByBaseline())
    }
}

@Composable
private fun ColumnScope.ConflictBody(card: ReviewCard, onAnswer: (ReviewAnswer) -> Unit, onOpen: () -> Unit) {
    val question = card.question
    if (card.detail.isNotEmpty()) Text(card.detail, style = AppType.Caption, color = AppColors.TextSecondary)
    Text(question.headline, style = AppType.BodyLarge, color = AppColors.TextPrimary)
    Text(question.explanation, style = AppType.BodyMedium.copy(fontWeight = FontWeight.Normal), color = AppColors.TextBody)
    // Side by side as in the design; stacked when the text is enlarged, so labels stay whole.
    if (LocalDensity.current.fontScale > LARGE_FONT) StackedAnswers(question, onAnswer) else PairedAnswers(question, onAnswer)
    Text(question.footnote, style = AppType.CaptionBold.copy(fontWeight = FontWeight.Normal), color = AppColors.TextSecondary)
    TextButton(onClick = onOpen, modifier = Modifier.heightIn(min = Dimens.MinTouch).align(Alignment.Start)) {
        Text(
            stringResource(R.string.review_open_voucher),
            style = AppType.Caption.copy(textDecoration = TextDecoration.Underline),
            color = AppColors.TextPrimary,
        )
    }
}

@Composable
private fun StackedAnswers(question: ReviewQuestion, onAnswer: (ReviewAnswer) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PrimaryButton(question.primary.label, onClick = { onAnswer(question.primary) }, height = ANSWER_HEIGHT)
        SecondaryButton(question.secondary.label, onClick = { onAnswer(question.secondary) }, height = ANSWER_HEIGHT)
    }
}

/** Equal heights also when one label wraps to two lines. */
@Composable
private fun PairedAnswers(question: ReviewQuestion, onAnswer: (ReviewAnswer) -> Unit) {
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val half = Modifier.weight(1f).fillMaxHeight()
        PrimaryButton(question.primary.label, onClick = { onAnswer(question.primary) }, modifier = half, height = ANSWER_HEIGHT)
        SecondaryButton(question.secondary.label, onClick = { onAnswer(question.secondary) }, modifier = half, height = ANSWER_HEIGHT)
    }
}
