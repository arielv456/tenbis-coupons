package tenbis.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.Pill
import tenbis.app.ui.onboarding.DialogButton
import tenbis.app.ui.onboarding.RowTitle
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

@Composable
internal fun SectionHeader(text: String, first: Boolean = false) {
    // Sections are split by a full-width line, stronger than the inset lines between rows, so the groups read apart.
    Column {
        if (!first) Box(Modifier.padding(top = 20.dp).fillMaxWidth().height(1.dp).background(AppColors.OutlineStrong))
        Text(
            text,
            style = AppType.Section,
            color = AppColors.TextPrimary,
            modifier =
                Modifier
                    .padding(start = 4.dp, end = 4.dp, top = if (first) 4.dp else 20.dp, bottom = 4.dp)
                    .semantics { heading() },
        )
    }
}

/** @param modifier applied inside the card's surface, e.g. its padding */
@Composable
internal fun SettingsCard(
    modifier: Modifier = Modifier,
    spacing: Int = 0,
    // Lists of settings sit on the ground with dividers; only blocks with their own buttons get a surface.
    list: Boolean = spacing == 0,
    content: @Composable ColumnScope.() -> Unit,
) {
    val surface = if (list) Modifier else Modifier.clip(RoundedCornerShape(Dimens.CardRadius)).background(AppColors.Surface)
    Column(
        Modifier.fillMaxWidth().then(surface).then(modifier),
        verticalArrangement = Arrangement.spacedBy(spacing.dp),
        content = content,
    )
}

/** A list row is at least 60 high and grows with the text. */
internal fun Modifier.rowSize(): Modifier = heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 10.dp)

@Composable
internal fun RowDivider() {
    Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(AppColors.DividerStrong))
}

/** A heading with a quiet line under it, on top of a block of choices. */
@Composable
internal fun TitleWithHint(title: String, hint: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = RowTitle, color = AppColors.TextPrimary, modifier = Modifier.semantics { heading() })
        Text(hint, style = AppType.Caption, color = AppColors.TextSecondary)
    }
}

/**
 * Label + switch; the whole row is the touch target and reads as one switch to TalkBack.
 * The subtitle starts with the state in words ("פועלת" / "כבויה").
 */
@Composable
internal fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit, badge: String? = null) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).rowSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SwitchText(title, subtitle, badge)
        Switch(checked = checked, onCheckedChange = null, colors = switchColors())
    }
}

@Composable
private fun RowScope.SwitchText(title: String, subtitle: String, badge: String?) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (badge != null) Pill(badge, color = AppColors.Warning, container = AppColors.WarningContainer)
        Text(title, style = RowTitle, color = AppColors.TextPrimary)
        Text(subtitle, style = AppType.Caption, color = AppColors.TextSecondary)
    }
}

@Composable
private fun switchColors(): SwitchColors =
    SwitchDefaults.colors(
        checkedThumbColor = AppColors.OnAccent,
        checkedTrackColor = AppColors.Live,
        checkedBorderColor = AppColors.Live,
        uncheckedThumbColor = AppColors.TextSecondary,
        uncheckedTrackColor = AppColors.Background,
        uncheckedBorderColor = AppColors.OutlineStrong,
    )

/** A row that opens something: a time picker, another screen. */
@Composable
internal fun LinkRow(title: String, subtitle: String, actionLabel: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = actionLabel, role = Role.Button, onClick = onClick).rowSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = RowTitle, color = AppColors.TextPrimary)
            Text(subtitle, style = AppType.Caption, color = AppColors.TextSecondary)
        }
        // Mirrored by the RTL layout: points left, which is "forward" in Hebrew.
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = AppColors.TextSecondary)
    }
}

/** One weekday of the budget days. Chosen = yellow (a day money arrives) with a check mark; TalkBack hears the full day name. */
@Composable
internal fun DayChip(letter: String, name: String, selected: Boolean, onChange: (Boolean) -> Unit) {
    val content = if (selected) AppColors.OnAccent else AppColors.TextPrimary
    Row(
        Modifier.dayChip(selected, name, onChange),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
        Text(letter, style = AppType.Body.copy(fontWeight = FontWeight.Bold), color = content, modifier = Modifier.clearAndSetSemantics { })
    }
}

private fun Modifier.dayChip(selected: Boolean, name: String, onChange: (Boolean) -> Unit): Modifier {
    val shape = RoundedCornerShape(Dimens.SmallRadius)
    return defaultMinSize(minWidth = 56.dp, minHeight = Dimens.MinTouch)
        .clip(shape)
        .then(if (selected) Modifier.background(AppColors.Money) else Modifier.border(1.5.dp, AppColors.OutlineStrong, shape))
        .toggleable(value = selected, role = Role.Checkbox, onValueChange = onChange)
        .semantics { contentDescription = name }
        .padding(horizontal = 10.dp, vertical = 8.dp)
}

/** The words of a confirmation dialog: its title, the sentence, and the confirm button. */
internal data class ConfirmText(val title: String, val text: String, val confirm: String)

@Composable
internal fun ConfirmDialog(text: ConfirmText, onConfirm: () -> Unit, onDismiss: () -> Unit, destructive: Boolean = true) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.Surface,
        titleContentColor = AppColors.TextPrimary,
        textContentColor = AppColors.TextTertiary,
        title = { Text(text.title, style = AppType.Section, modifier = Modifier.semantics { heading() }) },
        text = { Text(text.text, style = AppType.BodyMedium) },
        confirmButton = { ConfirmButton(text.confirm, destructive, onConfirm, onDismiss) },
        dismissButton = { DialogButton(stringResource(R.string.cancel), AppColors.TextPrimary, onDismiss) },
    )
}

/** Does the thing, then closes the dialog. */
@Composable
private fun ConfirmButton(label: String, destructive: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    DialogButton(label, if (destructive) AppColors.Critical else AppColors.Accent) {
        onConfirm()
        onDismiss()
    }
}
