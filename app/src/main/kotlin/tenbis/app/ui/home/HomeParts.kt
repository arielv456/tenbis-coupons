package tenbis.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.PrimaryButton
import tenbis.app.ui.components.StubCount
import tenbis.app.ui.components.StubTicket
import tenbis.app.ui.components.TicketLook
import tenbis.app.ui.components.shekel
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.app.ui.voucher.GroupCardContent
import tenbis.app.ui.voucher.GroupCardLook
import tenbis.app.ui.voucher.TagPill
import tenbis.app.ui.voucher.VoucherGroupCard

/**
 * The main action of the app: straight to the checkout. A yellow price tag (yellow = money you can
 * spend now) drawn as a ticket, compact so the vouchers themselves start high on the screen.
 */
@Composable
internal fun CheckoutHero(total: Int, count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val openLabel = stringResource(R.string.home_open_checkout)
    StubTicket(
        modifier = modifier.heightIn(min = 84.dp).clickable(onClickLabel = openLabel, role = Role.Button, onClick = onClick),
        look = TicketLook(container = AppColors.Money, perforation = AppColors.OnAccent, stubWidth = 64.dp),
        main = {
            HeroText(count)
            HeroAmount(total)
        },
        stub = { BarcodeGlyph(AppColors.OnAccent) },
    )
}

@Composable
private fun HeroAmount(total: Int) {
    Text(
        shekel(total),
        style = AppType.DisplaySmall.copy(fontSize = 40.sp, lineHeight = 44.sp),
        color = AppColors.OnAccent,
        maxLines = 1,
    )
}

@Composable
private fun RowScope.HeroText(count: Int) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.home_checkout), style = AppType.Title, color = AppColors.OnAccent)
        Text(
            pluralStringResource(R.plurals.available_in, count, count),
            style = AppType.Caption.copy(fontWeight = FontWeight.SemiBold),
            color = AppColors.OnAccent,
        )
    }
}

private val GlyphBars = floatArrayOf(4f, 8f, 11f, 15f, 18f, 21f)

/** Six bars: the barcode mark on the checkout tag. Decorative. */
@Composable
private fun BarcodeGlyph(color: Color) {
    Spacer(Modifier.size(28.dp).barcodeGlyph(color))
}

private fun Modifier.barcodeGlyph(color: Color): Modifier =
    drawWithCache {
        val unit = size.width / 24f
        onDrawBehind {
            for (x in GlyphBars) {
                drawLine(color, Offset(x * unit, 3f * unit), Offset(x * unit, 21f * unit), strokeWidth = 2.2f * unit, cap = StrokeCap.Butt)
            }
        }
    }

@Composable
internal fun OfflineLine() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.CloudOff, contentDescription = null, tint = AppColors.TextSecondary, modifier = Modifier.size(18.dp))
        Text(
            stringResource(R.string.home_offline),
            style = AppType.Caption,
            color = AppColors.TextSecondary,
            modifier = Modifier.weight(1f),
        )
    }
}

/** How a [NoticeLink] looks: its icon, the icon's tint, the outline, and the fill with the text on it. */
internal data class NoticeLook(
    val icon: ImageVector,
    val tint: Color,
    val border: Color,
    val container: Color = Color.Transparent,
    val content: Color = AppColors.TextPrimary,
)

/** Compact row under the hero: something wants my attention, but the checkout comes first. */
@Composable
internal fun NoticeLink(look: NoticeLook, title: String, onClick: () -> Unit, modifier: Modifier = Modifier, body: String? = null) {
    Row(
        modifier.noticeFrame(look, onClick),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(look.icon, contentDescription = null, tint = look.tint, modifier = Modifier.size(18.dp))
        NoticeWords(look, title, body)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = look.content, modifier = Modifier.size(20.dp))
    }
}

private fun Modifier.noticeFrame(look: NoticeLook, onClick: () -> Unit): Modifier {
    val shape = RoundedCornerShape(Dimens.SmallRadius)
    return fillMaxWidth()
        .clip(shape)
        .background(look.container)
        .border(1.5.dp, look.border, shape)
        .clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = Dimens.MinTouch)
        .padding(horizontal = 14.dp, vertical = 10.dp)
}

@Composable
private fun RowScope.NoticeWords(look: NoticeLook, title: String, body: String?) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = AppType.BodyMedium.copy(fontWeight = FontWeight.Bold), color = look.content)
        if (body != null) {
            Text(body, style = AppType.Caption, color = if (look.container == Color.Transparent) AppColors.TextSecondary else look.content)
        }
    }
}

/** "להשתמש קודם": opens the checkout starting with these vouchers. Red is the expiry stamp. */
@Composable
internal fun ExpiringRow(row: GroupRow, onClick: () -> Unit) {
    val checkoutLabel = stringResource(R.string.home_checkout_with_these)
    StubTicket(
        modifier = Modifier.heightIn(min = 78.dp).clickable(onClickLabel = checkoutLabel, role = Role.Button, onClick = onClick),
        look = TicketLook(container = AppColors.ticket(row.vendor), perforation = AppColors.OnTicket, border = AppColors.Expiry),
        main = { ExpiringWords(row) },
        stub = { StubCount(row.count, row.total, color = AppColors.OnTicket, quiet = AppColors.OnTicketQuiet) },
    )
}

@Composable
private fun RowScope.ExpiringWords(row: GroupRow) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(row.title, style = AppType.BodyLarge.copy(fontWeight = FontWeight.Bold), color = AppColors.OnTicket)
        Text(row.expiryLine, style = AppType.Caption.copy(fontWeight = FontWeight.Bold), color = AppColors.ExpiryOnTicket)
    }
}

/**
 * Every active voucher is listed under its group title; nothing is hidden behind a tap.
 * A group of one has no list: its title opens the voucher itself.
 */
@Composable
internal fun GroupCard(row: GroupRow, onHeaderClick: () -> Unit, onVoucherClick: (String) -> Unit) {
    VoucherGroupCard(
        content = GroupCardContent(row.sections, expanded = true, alwaysOpen = true),
        onHeaderClick = onHeaderClick,
        onVoucherClick = onVoucherClick,
        look =
            GroupCardLook(
                paper = AppColors.ticket(row.vendor),
                stub = { StubCount(row.count, row.total, color = AppColors.OnTicket, quiet = AppColors.OnTicketQuiet) },
            ),
    ) { GroupHeader(row) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RowScope.GroupHeader(row: GroupRow) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(row.title, style = AppType.BodyLarge.copy(fontWeight = FontWeight.Bold), color = AppColors.OnTicket)
        Text(row.expiryLine, style = AppType.Caption.copy(fontWeight = FontWeight.Medium), color = AppColors.OnTicketQuiet)
        if (row.tags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                row.tags.forEach { TagPill(it, onPaper = true) }
            }
        }
    }
}

/** Nothing was ever synced to this phone (normally the onboarding does it). */
@Composable
internal fun FirstSync(syncing: Boolean, sessionExpired: Boolean, onSync: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (syncing) Syncing() else NotSynced(sessionExpired, onSync)
    }
}

@Composable
private fun ColumnScope.Syncing() {
    CircularProgressIndicator(color = AppColors.TextPrimary, trackColor = AppColors.DividerStrong)
    CenteredTitle(stringResource(R.string.home_first_sync_title), Modifier.padding(top = 8.dp))
    CenteredBody(stringResource(R.string.home_first_sync_body))
}

@Composable
private fun ColumnScope.NotSynced(sessionExpired: Boolean, onSync: () -> Unit) {
    CenteredTitle(stringResource(R.string.home_not_synced_title))
    CenteredBody(stringResource(if (sessionExpired) R.string.home_not_synced_logged_out else R.string.home_not_synced_body))
    if (!sessionExpired) {
        PrimaryButton(stringResource(R.string.home_sync_now), onClick = onSync, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun CenteredTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = AppType.TitleSmall,
        color = AppColors.TextPrimary,
        textAlign = TextAlign.Center,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
private fun CenteredBody(text: String) {
    Text(text, style = AppType.Body, color = AppColors.TextTertiary, textAlign = TextAlign.Center)
}
