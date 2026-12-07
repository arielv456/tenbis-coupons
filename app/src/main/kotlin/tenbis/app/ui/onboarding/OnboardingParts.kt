package tenbis.app.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.NoticeRow
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

internal val StepTitle = AppType.Headline.copy(fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.5).sp)
internal val StepBody = AppType.Body.copy(fontSize = 17.sp, lineHeight = 26.sp)
internal val RowTitle = AppType.Body.copy(fontWeight = FontWeight.SemiBold)
internal val FieldLabel = AppType.BodyMedium.copy(fontWeight = FontWeight.SemiBold)

/** Left-to-right run inside Hebrew text: emails, dates, "₪15 × 3". */
internal fun ltr(text: String): String = "\u2066$text\u2069"

/** The top of an onboarding step: back button, "שלב 3 מתוך 5", title and text. */
internal data class StepIntro(val title: String, val stepLabel: String? = null, val body: String? = null, val onBack: (() -> Unit)? = null)

/**
 * One onboarding step: the intro, the step's own content, and the actions at the bottom. Everything
 * scrolls together, so the screen survives a 200% font size and the keyboard; with room to spare the
 * actions sit at the bottom edge as in the design.
 */
@Composable
internal fun StepScaffold(
    intro: StepIntro,
    modifier: Modifier = Modifier,
    actions: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit = {},
) {
    BoxWithConstraints(modifier.fillMaxSize().background(AppColors.Background)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).stepPadding(bottom = 28.dp)) {
            StepHeader(intro)
            content()
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(24.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = actions)
        }
    }
}

/**
 * A step whose actions stay on screen while only the text above them scrolls. For steps with no
 * keyboard and a single button, so the way forward is never below the fold.
 */
@Composable
internal fun PinnedStepScaffold(
    intro: StepIntro,
    modifier: Modifier = Modifier,
    actions: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Column(modifier.fillMaxSize().background(AppColors.Background)) {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).stepPadding(bottom = 16.dp)) {
            StepHeader(intro)
            content()
        }
        Column(
            Modifier.fillMaxWidth().padding(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = actions,
        )
    }
}

private fun Modifier.stepPadding(bottom: Dp): Modifier =
    padding(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, top = 24.dp, bottom = bottom)

@Composable
private fun ColumnScope.StepHeader(intro: StepIntro) {
    BackRow(intro.onBack)
    if (intro.stepLabel != null) {
        Text(intro.stepLabel, style = FieldLabel, color = AppColors.Accent)
        Spacer(Modifier.height(8.dp))
    }
    Text(intro.title, style = StepTitle, color = AppColors.TextPrimary, modifier = Modifier.semantics { heading() })
    if (intro.body != null) {
        Spacer(Modifier.height(12.dp))
        Text(intro.body, style = StepBody, color = AppColors.TextTertiary)
    }
}

@Composable
private fun ColumnScope.BackRow(onBack: (() -> Unit)?) {
    if (onBack != null) {
        BackButton(onBack)
        Spacer(Modifier.height(40.dp))
    } else {
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
internal fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(48.dp)
            .clip(RoundedCornerShape(Dimens.CardRadius))
            .background(AppColors.Surface)
            .clickable(role = Role.Button, onClick = onBack),
        contentAlignment = Alignment.Center,
    ) {
        // Mirrored by the RTL layout: points right, which is "back" in Hebrew.
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = stringResource(R.string.back), tint = AppColors.TextPrimary)
    }
}

/** Quiet card with an icon and a sentence, e.g. "the 10bis login stays on this phone". */
@Composable
internal fun InfoCard(text: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Outlined.Lock) {
    Row(modifier.quietCard(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, contentDescription = null, tint = AppColors.TextSecondary, modifier = Modifier.padding(top = 2.dp).size(22.dp))
        Text(text, style = AppType.BodyMedium, color = AppColors.TextTertiary, modifier = Modifier.weight(1f))
    }
}

/** The quiet card of a row on the onboarding screens: surface colour, rounded, padded. */
internal fun Modifier.quietCard(): Modifier =
    fillMaxWidth().clip(RoundedCornerShape(Dimens.CardRadius)).background(AppColors.Surface).padding(horizontal = 16.dp, vertical = 14.dp)

/** A failure, in words, with an icon that also says what kind. Announced by TalkBack when it appears. */
@Composable
internal fun ErrorNotice(message: String, modifier: Modifier = Modifier, hint: String? = null, offline: Boolean = false) {
    NoticeRow(
        modifier = modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        container = AppColors.CriticalContainer,
        border = AppColors.Critical,
    ) {
        ErrorIcon(offline)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(message, style = RowTitle, color = AppColors.TextPrimary)
            if (hint != null) Text(hint, style = AppType.BodyMedium, color = AppColors.TextTertiary)
        }
    }
}

@Composable
private fun ErrorIcon(offline: Boolean) {
    Icon(
        if (offline) Icons.Rounded.WifiOff else Icons.Rounded.ErrorOutline,
        contentDescription = if (offline) stringResource(R.string.onboarding_offline) else stringResource(R.string.onboarding_error),
        tint = AppColors.Critical,
    )
}

/** A heads-up that is not a failure. */
@Composable
internal fun WarningNotice(message: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.Rounded.Schedule) {
    NoticeRow(
        modifier = modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        container = AppColors.WarningContainer,
        border = AppColors.Warning,
    ) {
        Icon(icon, contentDescription = stringResource(R.string.onboarding_attention), tint = AppColors.Warning)
        Text(message, style = AppType.BodyMedium, color = AppColors.TextPrimary, modifier = Modifier.weight(1f))
    }
}

/** Underlined text action below the primary button ("דלג", "שלח קוד חדש"). */
@Composable
internal fun LinkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = Dimens.MinTouch),
        colors = ButtonDefaults.textButtonColors(contentColor = AppColors.TextPrimary, disabledContentColor = AppColors.TextSecondary),
    ) {
        Text(
            text,
            style = RowTitle.copy(textDecoration = if (enabled) TextDecoration.Underline else TextDecoration.None),
            textAlign = TextAlign.Center,
        )
    }
}

/** The compact button of cards: white when it is the suggested action, outlined otherwise. */
@Composable
internal fun SmallButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    enabled: Boolean = true,
) {
    val sized = modifier.heightIn(min = Dimens.MinTouch)
    if (filled) FilledSmallButton(text, onClick, enabled, sized) else OutlinedSmallButton(text, onClick, enabled, sized)
}

private val SmallShape = RoundedCornerShape(12.dp)
private val SmallPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)

@Composable
private fun FilledSmallButton(text: String, onClick: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = SmallShape,
        contentPadding = SmallPadding,
        colors = filledSmallColors(),
    ) { Text(text, style = AppType.BodyMedium.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.Center) }
}

@Composable
private fun filledSmallColors(): ButtonColors =
    ButtonDefaults.buttonColors(
        containerColor = AppColors.TextPrimary,
        contentColor = AppColors.OnAccent,
        disabledContainerColor = AppColors.Outline,
        disabledContentColor = AppColors.TextSecondary,
    )

@Composable
private fun OutlinedSmallButton(text: String, onClick: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = SmallShape,
        contentPadding = SmallPadding,
        border = BorderStroke(1.5.dp, if (enabled) AppColors.OutlineStrong else AppColors.Outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.TextPrimary, disabledContentColor = AppColors.TextSecondary),
    ) { Text(text, style = AppType.BodyMedium.copy(fontWeight = FontWeight.SemiBold), textAlign = TextAlign.Center) }
}

/** A plain check mark (no tile), as on the "scanned 6 months" row. Decorative: the text next to it says it. */
@Composable
internal fun CheckTile(modifier: Modifier = Modifier) {
    Icon(Icons.Rounded.Check, contentDescription = null, tint = AppColors.Live, modifier = modifier.size(26.dp))
}

@Composable
internal fun Gap(height: Int) = Spacer(Modifier.height(height.dp))

/** "שלב 3 מתוך 5", or null for a step that is not numbered. */
@Composable
internal fun OnboardingUiState.stepLabel(): String? = stepNumber?.let { stringResource(R.string.onboarding_step_of, it, stepCount) }
