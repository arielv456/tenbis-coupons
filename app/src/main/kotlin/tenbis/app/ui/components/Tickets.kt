package tenbis.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

/** A dashed outline: "not settled yet" (pending 10bis, not scanned, an empty stub). */
fun Modifier.dashedBorder(color: Color, radius: Dp, width: Dp = 1.5.dp, dash: Dp = 4.dp): Modifier =
    drawWithCache {
        // Built once per size, not on every frame.
        val stroke = Stroke(width.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash.toPx(), dash.toPx() * 0.75f)))
        val inset = width.toPx() / 2
        val topLeft = Offset(inset, inset)
        val box = Size(size.width - 2 * inset, size.height - 2 * inset)
        val corner = CornerRadius(radius.toPx())
        onDrawBehind { drawRoundRect(color, topLeft = topLeft, size = box, cornerRadius = corner, style = stroke) }
    }

/** How a [StubTicket] is drawn. [ground] is the colour behind the ticket, punched out at the notches. */
data class TicketLook(
    val container: Color = AppColors.Surface,
    val ground: Color = AppColors.Background,
    val perforation: Color = AppColors.OutlineStrong,
    val border: Color? = null,
    val stubWidth: Dp = Dimens.StubWidth,
    val shape: Shape = RoundedCornerShape(Dimens.CardRadius),
    val stubContainer: Color? = null,
)

/**
 * The signature of the design: a voucher drawn as a ticket. [main] is the body, [stub] the torn-off end
 * (on the left in RTL), split by a dashed tear line with a notch punched at each end.
 */
@Composable
fun StubTicket(
    stub: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    look: TicketLook = TicketLook(),
    main: @Composable RowScope.() -> Unit,
) {
    val border = if (look.border != null) Modifier.border(1.5.dp, look.border, look.shape) else Modifier
    Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(look.shape).background(look.container).then(border).perforation(look),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = main,
        )
        StubEnd(look, stub)
    }
}

@Composable
private fun StubEnd(look: TicketLook, stub: @Composable () -> Unit) {
    val stubPaper = if (look.stubContainer != null) Modifier.background(look.stubContainer) else Modifier
    Box(Modifier.width(look.stubWidth).fillMaxHeight().then(stubPaper).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        stub()
    }
}

/** The dashed tear line between a ticket's body and its stub, with a notch at each end. */
private fun Modifier.perforation(look: TicketLook): Modifier =
    drawWithCache {
        // In RTL the stub is the last child, at the left edge.
        val x = if (layoutDirection == LayoutDirection.Rtl) look.stubWidth.toPx() else size.width - look.stubWidth.toPx()
        val r = 7.dp.toPx()
        val top = Offset(x, r + 3.dp.toPx())
        val bottom = Offset(x, size.height - r - 3.dp.toPx())
        val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
        onDrawWithContent {
            drawContent()
            drawCircle(look.ground, r, Offset(x, 0f))
            drawCircle(look.ground, r, Offset(x, size.height))
            drawLine(look.perforation, top, bottom, 2.dp.toPx(), pathEffect = dashes)
        }
    }

/**
 * The stub of a store's ticket, kept after the voucher was handed over: a strip of the store's
 * paper at the row's end, with a dashed tear line on its inner edge. Fills the row's height.
 */
@Composable
fun StoreStub(paper: Color, modifier: Modifier = Modifier, width: Dp = Dimens.StubWidth, content: @Composable () -> Unit) {
    Box(
        modifier.width(width).fillMaxHeight().background(paper).innerTearLine().padding(vertical = 10.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

private fun Modifier.innerTearLine(): Modifier =
    drawWithCache {
        val x = if (layoutDirection == LayoutDirection.Rtl) size.width - 1.dp.toPx() else 1.dp.toPx()
        val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
        onDrawWithContent {
            drawContent()
            drawLine(AppColors.OnTicket, Offset(x, 6.dp.toPx()), Offset(x, size.height - 6.dp.toPx()), 2.dp.toPx(), pathEffect = dashes)
        }
    }

/** How a [StubRow] is drawn: [pendingDashed] outlines the stubs not torn off yet with dashes. */
data class StubRowLook(val height: Dp = 12.dp, val pendingDashed: Boolean = false)

/**
 * A row of small stubs, one per barcode of this checkout: [done] torn off, the current one in [AppColors.Money] yellow.
 * Past [STUB_ROW_MAX] the row would be too fine to read, so the caller shows only the count.
 */
@Composable
fun StubRow(total: Int, done: Int, current: Int?, modifier: Modifier = Modifier, look: StubRowLook = StubRowLook()) {
    Row(modifier.fillMaxWidth().clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(total) { i ->
            val cell = Modifier.weight(1f).height(look.height)
            val shape = RoundedCornerShape(3.dp)
            when {
                i == current -> Box(cell.clip(shape).background(AppColors.Money))
                i < done -> Box(cell.clip(shape).background(AppColors.OutlineStrong))
                look.pendingDashed -> Box(cell.dashedBorder(AppColors.TextPrimary, 3.dp))
                else -> Box(cell.border(1.5.dp, AppColors.OutlineStrong, shape))
            }
        }
    }
}

const val STUB_ROW_MAX = 24

/** "×10" over "₪150": what a ticket's stub holds. */
@Composable
fun StubCount(
    count: Int,
    total: Int,
    modifier: Modifier = Modifier,
    color: Color = AppColors.TextPrimary,
    quiet: Color = AppColors.TextSecondary,
) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("\u2066×$count\u2069", style = AppType.Title, color = color, maxLines = 1)
        Text(shekel(total), style = AppType.Caption, color = quiet, maxLines = 1)
    }
}
