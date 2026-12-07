package tenbis.app.ui.checkout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tenbis.app.ui.components.Code128
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.Hebrew
import tenbis.app.ui.components.LargePill
import tenbis.app.ui.components.Ltr
import tenbis.app.ui.components.shekel
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.Voucher
import tenbis.core.chain

/** The card the scanner reads. Always white with black bars, whatever the theme. */
@Composable
internal fun BarcodeCard(
    voucher: Voucher,
    expiry: String?,
    expiringSoon: Boolean,
    bars: BringIntoViewRequester,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(Dimens.HeroRadius + 2.dp)).background(AppColors.BarcodeCard),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The top of the ticket is the store's paper; the barcode below stays on white for the scanner.
        val paper = AppColors.ticket(voucher.vendor)
        TicketTop(voucher, expiry, expiringSoon, paper)
        TearLine(paper)
        TicketBars(voucher, bars)
    }
}

/** Chain on one side, expiry on the other; with very large text the expiry drops to its own line. */
@Composable
private fun TicketTop(voucher: Voucher, expiry: String?, expiringSoon: Boolean, paper: Color) {
    FlowRow(
        Modifier.fillMaxWidth().background(paper).padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(voucher.chain.name, style = ChainName, color = AppColors.OnAccent)
        if (expiry != null) {
            // A date stamp: red when it expires soon, quiet grey otherwise. The words say which.
            LargePill(expiry, color = if (expiringSoon) AppColors.ExpiryOnTicket else AppColors.OnTicketQuiet)
        }
    }
}

private val ChainName = AppType.BodyLarge.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold)

@Composable
private fun TicketBars(voucher: Voucher, bars: BringIntoViewRequester) {
    Column(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(shekel(voucher.amount), style = AppType.Display.cappedAt(84.dp), color = AppColors.OnAccent)
        Gap(18.dp)
        Code128(voucher.barcode, modifier = Modifier.bringIntoViewRequester(bars), height = 140.dp)
        Gap(12.dp)
        BarcodeDigits(voucher.barcode)
    }
}

@Composable
private fun BarcodeDigits(barcode: String) {
    Ltr {
        Text(
            Hebrew.barcodeGroups(barcode),
            // 18sp keeps a 20-digit code on one line across the card.
            style = AppType.Mono.copy(fontSize = 18.sp, lineHeight = 24.sp).cappedAt(26.dp),
            color = AppColors.BarcodeInk,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private val PaperQuiet = Color(0xFF55554F)

/** The card's tear line: dashed, with a notch punched out of each edge. Decorative. */
@Composable
private fun TearLine(paper: Color) {
    Spacer(Modifier.fillMaxWidth().height(22.dp).clearAndSetSemantics { }.tearLine(paper))
}

private fun Modifier.tearLine(paper: Color): Modifier =
    drawWithCache {
        val y = size.height / 2
        val r = 11.dp.toPx()
        val start = Offset(r + 8.dp.toPx(), y)
        val end = Offset(size.width - r - 8.dp.toPx(), y)
        val dashes = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
        onDrawBehind {
            drawRect(paper, size = androidx.compose.ui.geometry.Size(size.width, y))
            drawCircle(AppColors.Background, r, Offset(0f, y))
            drawCircle(AppColors.Background, r, Offset(size.width, y))
            drawLine(PaperQuiet, start, end, 2.dp.toPx(), pathEffect = dashes)
        }
    }
