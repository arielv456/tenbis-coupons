package tenbis.app.ui.onboarding

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.Ltr
import tenbis.app.ui.components.StubCount
import tenbis.app.ui.components.StubTicket
import tenbis.app.ui.components.TicketLook
import tenbis.app.ui.components.shekel
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.IsraelZone
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MonthName = DateTimeFormatter.ofPattern("LLLL", Locale.forLanguageTag("he"))

/** With the year: vouchers are valid for two years, so "19.11 עד 28.10" can span more than one. */
private val DayMonth = DateTimeFormatter.ofPattern("dd.MM.yy")

@Composable
@ReadOnlyComposable
private fun boughtLabel(group: CheckGroup): String {
    val from = group.boughtFrom
    val to = group.boughtTo
    return when {
        from == null || to == null -> stringResource(R.string.section_bought_unknown)
        from == to -> stringResource(boughtOneDay(group.count), ltr(from.format(DayMonth)))
        else -> stringResource(R.string.first_sync_bought_range, ltr(from.format(DayMonth)), ltr(to.format(DayMonth)))
    }
}

@StringRes
private fun boughtOneDay(count: Int): Int = if (count == 1) R.string.first_sync_bought_one else R.string.first_sync_bought_many

/**
 * One group of the quick check. "עדיין יש" is the default; "כבר השתמשתי" on a group of several
 * asks how many, so twelve ₪15 vouchers are one answer and not twelve.
 */
@Composable
internal fun CheckCard(group: CheckGroup, onAnswer: (Boolean) -> Unit, onCount: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Dimens.CardRadius)).background(AppColors.Surface)) {
        CheckTicket(group)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AnswerChoices(group.used, onAnswer)
            if (group.used && group.count > 1) UsedCount(group, onCount)
        }
    }
}

/** The vouchers found, as a ticket on the store's paper with the count on its stub. */
@Composable
private fun CheckTicket(group: CheckGroup) {
    StubTicket(
        modifier = Modifier.semantics(mergeDescendants = true) { }.heightIn(min = 64.dp),
        look = TicketLook(container = AppColors.ticket(group.vendor), perforation = AppColors.OnTicket, shape = RectangleShape),
        main = {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(group.chainName + " " + shekel(group.amount), style = RowTitle, color = AppColors.OnTicket)
                Text(boughtLabel(group), style = AppType.Caption, color = AppColors.OnTicketQuiet)
            }
        },
        stub = { StubCount(group.count, group.amount * group.count, color = AppColors.OnTicket, quiet = AppColors.OnTicketQuiet) },
    )
}

@Composable
private fun AnswerChoices(used: Boolean, onAnswer: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AnswerChoice(stringResource(R.string.first_sync_still_have), selected = !used) { onAnswer(false) }
        AnswerChoice(stringResource(R.string.first_sync_already_used), selected = used) { onAnswer(true) }
    }
}

@Composable
private fun RowScope.AnswerChoice(text: String, selected: Boolean, onClick: () -> Unit) {
    Choice(text, selected = selected, onClick = onClick, modifier = Modifier.weight(1f).fillMaxHeight())
}

@Composable
private fun UsedCount(group: CheckGroup, onCount: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.first_sync_how_many_used), style = AppType.BodyMedium, color = AppColors.TextPrimary)
            Text(stringResource(R.string.first_sync_closest_marked), style = AppType.Caption, color = AppColors.TextSecondary)
        }
        Ltr { CountStepper(group, onCount) }
    }
}

@Composable
private fun CountStepper(group: CheckGroup, onCount: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val fewer = stringResource(R.string.first_sync_fewer)
        StepperButton(Icons.Rounded.Remove, fewer, filled = false, enabled = group.usedCount > 1) { onCount(group.usedCount - 1) }
        Text(
            "${group.usedCount}",
            style = AppType.TitleSmall,
            color = AppColors.TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 32.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
        val more = stringResource(R.string.first_sync_more)
        StepperButton(Icons.Rounded.Add, more, filled = true, enabled = group.usedCount < group.count) { onCount(group.usedCount + 1) }
    }
}

/** One of two answers. The chosen one is white with a check mark; the other is outlined. */
@Composable
internal fun Choice(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val content = if (selected) AppColors.OnAccent else AppColors.TextPrimary
    Row(
        modifier.choiceFrame(selected, onClick),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
        ChoiceText(text, selected, content)
    }
}

@Composable
private fun RowScope.ChoiceText(text: String, selected: Boolean, color: Color) {
    Text(
        text,
        style = AppType.BodyMedium.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold),
        color = color,
        textAlign = TextAlign.Center,
        modifier = Modifier.weight(1f, fill = false),
    )
}

private fun Modifier.choiceFrame(selected: Boolean, onClick: () -> Unit): Modifier {
    val shape = RoundedCornerShape(12.dp)
    return defaultMinSize(minHeight = Dimens.MinTouch)
        .clip(shape)
        .then(if (selected) Modifier.background(AppColors.TextPrimary) else Modifier.border(1.5.dp, AppColors.OutlineStrong, shape))
        .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 10.dp)
}

@Composable
private fun StepperButton(icon: ImageVector, label: String, filled: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.stepperFrame(filled, enabled, onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = label, tint = stepperTint(filled, enabled))
    }
}

private fun stepperTint(filled: Boolean, enabled: Boolean) =
    when {
        !enabled -> AppColors.TextSecondary
        filled -> AppColors.OnAccent
        else -> AppColors.TextPrimary
    }

private fun Modifier.stepperFrame(filled: Boolean, enabled: Boolean, onClick: () -> Unit): Modifier {
    val shape = RoundedCornerShape(Dimens.SmallRadius)
    val fill =
        when {
            filled && enabled -> Modifier.background(AppColors.TextPrimary)
            filled -> Modifier.background(AppColors.Outline)
            else -> Modifier.border(1.5.dp, if (enabled) AppColors.OutlineStrong else AppColors.Outline, shape)
        }
    return size(Dimens.MinTouch).clip(shape).then(fill).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
}

/** "נסרקו 6 חודשים · יוני עד נובמבר". */
@Composable
internal fun ScannedRow() {
    val today = LocalDate.now(IsraelZone)
    val first = today.minusMonths(FIRST_SYNC_MONTHS - 1L)
    Row(Modifier.quietCard(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        CheckTile()
        Text(
            stringResource(R.string.first_sync_scanned, FIRST_SYNC_MONTHS, first.format(MonthName), today.format(MonthName)),
            style = AppType.BodyMedium,
            color = AppColors.TextBody,
            modifier = Modifier.weight(1f),
        )
    }
}
