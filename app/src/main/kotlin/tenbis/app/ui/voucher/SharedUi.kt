package tenbis.app.ui.voucher

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.StubTicket
import tenbis.app.ui.components.TicketLook
import tenbis.app.ui.components.dashedBorder
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

/** Top row of a sub-screen: a back tile and the title. */
@Composable
internal fun BackHeader(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, top = 24.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackTile(onBack)
        Text(title, style = AppType.Title, color = AppColors.TextPrimary, modifier = Modifier.weight(1f).semantics { heading() })
    }
}

@Composable
private fun BackTile(onBack: () -> Unit) {
    val backLabel = stringResource(R.string.back)
    Box(
        Modifier
            .size(Dimens.MinTouch)
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.Surface)
            .clickable(role = Role.Button, onClick = onBack)
            .semantics { contentDescription = backLabel },
        contentAlignment = Alignment.Center,
    ) {
        // Auto-mirrored: in this right-to-left app "back" points to the right.
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, tint = AppColors.TextPrimary)
    }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = AppType.Section, color = AppColors.TextPrimary, modifier = modifier.semantics { heading() })
}

/** An empty ticket, title and a sentence, for "nothing here" states. */
@Composable
internal fun EmptyState(title: String, body: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        EmptyTicket()
        val heading = Modifier.padding(top = 8.dp).semantics { heading() }
        Text(title, style = AppType.TitleSmall, color = AppColors.TextPrimary, textAlign = TextAlign.Center, modifier = heading)
        Text(body, style = AppType.Body, color = AppColors.TextTertiary, textAlign = TextAlign.Center)
    }
}

/** The outline of what would be here. Decorative. */
@Composable
private fun EmptyTicket() {
    Row(Modifier.size(width = 168.dp, height = 78.dp).dashedBorder(AppColors.OutlineStrong, Dimens.CardRadius, width = 2.dp)) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxHeight().padding(vertical = 8.dp).width(2.dp).dashedBorder(AppColors.OutlineStrong, 0.dp, width = 1.dp))
        Spacer(Modifier.width(48.dp))
    }
}

@Composable
internal fun AppSnackbarHost(host: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(host, modifier) { data ->
        Snackbar(
            snackbarData = data,
            shape = RoundedCornerShape(Dimens.SmallRadius),
            containerColor = AppColors.NavIndicator,
            contentColor = AppColors.TextPrimary,
            actionColor = AppColors.Accent,
        )
    }
}

/** Shows [offer] as a snackbar with "ביטול". A newer offer replaces the one on screen. */
@Composable
internal fun UndoSnackbarEffect(
    offer: UndoOffer?,
    host: SnackbarHostState,
    onUndo: (Long) -> Unit,
    onDismiss: (Long) -> Unit,
    duration: SnackbarDuration = SnackbarDuration.Long,
) {
    val undoLabel = stringResource(R.string.cancel)
    val undo by rememberUpdatedState(onUndo)
    val dismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(offer?.id) {
        if (offer == null) return@LaunchedEffect
        val result = host.showSnackbar(offer.message, actionLabel = undoLabel, duration = duration)
        if (result == SnackbarResult.ActionPerformed) undo(offer.id) else dismiss(offer.id)
    }
}

/** A short marker on a voucher row. Always words; the colour only repeats them. */
data class LineTag(val text: String, val tone: TagTone)

enum class TagTone { NEW, NEXT, WARNING, EXPIRY }

/**
 * One voucher as one line: what tells it apart ([title], usually the day it was bought), markers
 * that need my attention ([tags]) and the last digits of its barcode ([code]).
 */
data class VoucherLine(val orderId: String, val title: String, val code: String = "", val tags: List<LineTag> = emptyList())

/** Vouchers under one sub-header ("נקנו בספטמבר 2026 · 5 שוברים"). No [title] = no sub-header. */
data class LineSection(val lines: List<VoucherLine>, val title: String? = null, val summary: String? = null)

/**
 * What a [VoucherGroupCard] lists. With [alwaysOpen] the vouchers are simply listed under the
 * header, which then is a title and not a button.
 */
internal data class GroupCardContent(val sections: List<LineSection>, val expanded: Boolean, val alwaysOpen: Boolean = false) {
    val expandable: Boolean get() = sections.sumOf { it.lines.size } > 1
}

/**
 * How a [VoucherGroupCard] header looks. With a [stub] the header is a ticket whose stub holds the
 * count; [paper] and [stubPaper] are the store's colour on the body and on the stub.
 */
internal data class GroupCardLook(val stub: (@Composable () -> Unit)? = null, val paper: Color? = null, val stubPaper: Color? = null)

/**
 * A list card for several vouchers of one kind. With more than one voucher, tapping the header
 * opens the single vouchers underneath; each of them opens its details.
 */
@Composable
internal fun VoucherGroupCard(
    content: GroupCardContent,
    onHeaderClick: () -> Unit,
    onVoucherClick: (String) -> Unit,
    look: GroupCardLook = GroupCardLook(),
    header: @Composable RowScope.() -> Unit,
) {
    val headerAction = Modifier.headerAction(content, onHeaderClick)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Dimens.CardRadius)).background(AppColors.Surface)) {
        if (look.stub != null) {
            TicketHeader(look, look.stub, headerAction, header)
        } else {
            PlainHeader(headerAction, header)
        }
        GroupLines(content, onVoucherClick)
    }
}

@Composable
@ReadOnlyComposable
private fun Modifier.headerAction(content: GroupCardContent, onHeaderClick: () -> Unit): Modifier {
    val expandable = content.expandable
    if (expandable && content.alwaysOpen) return semantics(mergeDescendants = true) { }
    val expandState = stringResource(if (content.expanded) R.string.summary_open else R.string.summary_closed)
    return clickable(onClickLabel = headerClickLabel(expandable, content.expanded), role = Role.Button, onClick = onHeaderClick)
        .semantics { if (expandable) stateDescription = expandState }
}

@Composable
@ReadOnlyComposable
private fun headerClickLabel(expandable: Boolean, expanded: Boolean): String =
    when {
        !expandable -> stringResource(R.string.open_voucher)
        expanded -> stringResource(R.string.group_hide)
        else -> stringResource(R.string.group_show)
    }

/** The group's header as a ticket: its stub holds the count. */
@Composable
private fun TicketHeader(
    look: GroupCardLook,
    stub: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable RowScope.() -> Unit,
) {
    StubTicket(
        modifier = modifier.heightIn(min = 72.dp),
        stub = stub,
        look = ticketLook(look),
        main = {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically, content = header)
        },
    )
}

private fun ticketLook(look: GroupCardLook): TicketLook =
    TicketLook(
        container = look.paper ?: AppColors.Surface,
        perforation = if (look.paper != null || look.stubPaper != null) AppColors.OnTicket else AppColors.OutlineStrong,
        shape = RectangleShape,
        stubContainer = look.stubPaper,
    )

@Composable
private fun PlainHeader(modifier: Modifier = Modifier, header: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().then(modifier).heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = header,
    )
}
