package tenbis.app.ui.voucher

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.Pill
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

@Composable
internal fun ColumnScope.GroupLines(content: GroupCardContent, onVoucherClick: (String) -> Unit) {
    AnimatedVisibility(visible = content.expandable && (content.expanded || content.alwaysOpen)) {
        Column {
            content.sections.forEach { section -> SectionLines(section, onVoucherClick) }
        }
    }
}

@Composable
private fun ColumnScope.SectionLines(section: LineSection, onVoucherClick: (String) -> Unit) {
    if (section.title != null) SectionRow(section.title, section.summary)
    section.lines.forEachIndexed { index, line ->
        if (index > 0 || section.title == null) HorizontalDivider(color = AppColors.Divider)
        VoucherLineRow(line, onClick = { onVoucherClick(line.orderId) })
    }
}

/** "נקנו בספטמבר 2026" on one side, "5 שוברים · ₪75" on the other. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SectionRow(title: String, summary: String?) {
    FlowRow(
        Modifier.fillMaxWidth().background(AppColors.Background.copy(alpha = 0.45f)).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            title,
            style = AppType.CaptionBold,
            color = AppColors.TextTertiary,
            modifier = Modifier.padding(end = 12.dp).semantics { heading() },
        )
        if (summary != null) Text(summary, style = AppType.Caption, color = AppColors.TextSecondary)
    }
}

@Composable
private fun VoucherLineRow(line: VoucherLine, onClick: () -> Unit) {
    val openLabel = stringResource(R.string.open_voucher)
    Row(
        Modifier.lineRow(openLabel, onClick),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LineText(line)
        if (line.code.isNotEmpty()) LineCode(line.code)
        OpenArrow()
    }
}

/** Decorative: the row's click label says what it opens. */
@Composable
private fun OpenArrow() {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = AppColors.TextSecondary,
        modifier = Modifier.size(20.dp),
    )
}

private fun Modifier.lineRow(openLabel: String, onClick: () -> Unit): Modifier =
    fillMaxWidth()
        .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onClick)
        .heightIn(min = Dimens.MinTouch)
        .padding(horizontal = 16.dp, vertical = 12.dp)

/** The date on its own line; the markers under it, with room between them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RowScope.LineText(line: VoucherLine) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(line.title, style = AppType.BodyMedium, color = AppColors.TextPrimary)
        if (line.tags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                line.tags.forEach { TagPill(it) }
            }
        }
    }
}

@Composable
private fun LineCode(code: String) {
    val codeDescription = stringResource(R.string.line_barcode_ends, code)
    Text(
        "\u2066…$code\u2069",
        style = AppType.Caption.copy(fontFamily = FontFamily.Monospace),
        color = AppColors.TextSecondary,
        modifier = Modifier.semantics { contentDescription = codeDescription },
    )
}

@Composable
internal fun TagPill(tag: LineTag, modifier: Modifier = Modifier, onPaper: Boolean = false) {
    if (onPaper) {
        PaperTagPill(tag, modifier)
        return
    }
    when (tag.tone) {
        TagTone.NEW -> Pill(tag.text, modifier, color = AppColors.OnAccent, container = AppColors.Accent)
        TagTone.NEXT -> Pill(tag.text, modifier, color = AppColors.TextPrimary)
        TagTone.WARNING -> Pill(tag.text, modifier, color = AppColors.TextPrimary, dashed = true)
        TagTone.EXPIRY -> Pill(tag.text, modifier, color = AppColors.Expiry)
    }
}

/** The same markers on a store's paper. */
@Composable
private fun PaperTagPill(tag: LineTag, modifier: Modifier = Modifier) {
    when (tag.tone) {
        TagTone.NEW -> Pill(tag.text, modifier, color = AppColors.TextPrimary, container = AppColors.OnTicket)
        TagTone.NEXT -> Pill(tag.text, modifier, color = AppColors.OnTicket)
        TagTone.WARNING -> Pill(tag.text, modifier, color = AppColors.OnTicket, dashed = true)
        TagTone.EXPIRY -> Pill(tag.text, modifier, color = AppColors.ExpiryOnTicket)
    }
}
