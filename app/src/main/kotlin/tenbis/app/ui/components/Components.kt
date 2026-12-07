package tenbis.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import tenbis.app.R
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.VoucherStatus

/**
 * Small stamp-like tag. Filled when [container] is set, outlined otherwise ([dashed] for "not settled yet").
 * State is always written in words.
 */
@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = AppColors.TextPrimary,
    container: Color? = null,
    dashed: Boolean = false,
) {
    PillText(text, color, AppType.CaptionBold, modifier.pillFrame(color, container, dashed))
}

/** A [Pill] in caption size, for a date stamp or a status that must stand out. Never dashed. */
@Composable
fun LargePill(text: String, modifier: Modifier = Modifier, color: Color = AppColors.TextPrimary, container: Color? = null) {
    PillText(text, color, AppType.Caption.copy(fontWeight = FontWeight.Bold), modifier.pillFrame(color, container, dashed = false))
}

private fun Modifier.pillFrame(color: Color, container: Color?, dashed: Boolean): Modifier {
    val shape = RoundedCornerShape(6.dp)
    return when {
        container != null -> clip(shape).background(container)
        dashed -> dashedBorder(color, 6.dp)
        else -> border(1.5.dp, color, shape)
    }
}

@Composable
private fun PillText(text: String, color: Color, style: TextStyle, modifier: Modifier = Modifier) {
    Text(text, style = style, color = color, modifier = modifier.padding(horizontal = 10.dp, vertical = 5.dp))
}

/**
 * The status of a voucher: a word plus a shape (check, dashed circle), never colour alone and never a pill pile.
 * Red is kept for expiry.
 */
@Composable
fun StatusTag(status: VoucherStatus, modifier: Modifier = Modifier) {
    val look = statusLook(status)
    val color = look.color
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        when (look.mark) {
            StatusMark.CHECK -> Icon(Icons.Rounded.Check, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            StatusMark.PENDING -> Box(Modifier.size(14.dp).dashedBorder(color, 7.dp))
            StatusMark.REVIEW -> Icon(Icons.Rounded.PriorityHigh, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            StatusMark.NONE -> Unit
        }
        Text(stringResource(look.text), style = AppType.CaptionBold.copy(fontSize = AppType.Caption.fontSize), color = color)
    }
}

private enum class StatusMark { NONE, CHECK, PENDING, REVIEW }

private data class StatusLook(val text: Int, val color: Color, val mark: StatusMark)

private fun statusLook(status: VoucherStatus): StatusLook =
    when (status) {
        VoucherStatus.ACTIVE -> StatusLook(R.string.status_active, AppColors.TextPrimary, StatusMark.NONE)
        VoucherStatus.USED_PENDING -> StatusLook(R.string.summary_used_pending, AppColors.TextPrimary, StatusMark.PENDING)
        VoucherStatus.USED_CONFIRMED -> StatusLook(R.string.status_used_confirmed, AppColors.TextSecondary, StatusMark.CHECK)
        VoucherStatus.EXPIRED -> StatusLook(R.string.expiry_expired, AppColors.Expiry, StatusMark.NONE)
        VoucherStatus.REVIEW_UNCONFIRMED -> StatusLook(R.string.review_title, AppColors.TextPrimary, StatusMark.REVIEW)
        VoucherStatus.CANCELLED -> StatusLook(R.string.details_cancelled, AppColors.TextSecondary, StatusMark.NONE)
    }

/** Row used by banners and notices: text block, optional action on the trailing side. */
@Composable
fun NoticeRow(container: Color, modifier: Modifier = Modifier, border: Color? = null, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(Dimens.CardRadius)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(container)
            .then(if (border != null) Modifier.border(1.5.dp, border, shape) else Modifier)
            .defaultMinSize(minHeight = Dimens.MinTouch)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
