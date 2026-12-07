package tenbis.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.util.Locale

/** Shared spacing from docs/design-system.md. */
object Dimens {
    val ScreenPadding = 20.dp
    val CardRadius = 12.dp
    val HeroRadius = 12.dp
    val ButtonRadius = 12.dp
    val SmallRadius = 10.dp

    /** Width of a ticket's stub (the torn-off end that holds the count). */
    val StubWidth = 84.dp
    val PrimaryButtonHeight = 60.dp
    val SecondaryButtonHeight = 52.dp
    val MinTouch = 48.dp
}

/** The screen's side margins, plus [top] and [bottom]. */
fun Modifier.screenSides(top: Dp = 0.dp, bottom: Dp = 0.dp): Modifier =
    padding(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, top = top, bottom = bottom)

/** "₪15": the sign and digits always read left-to-right, also inside Hebrew text. */
fun shekel(amount: Int): String = "\u2066₪$amount\u2069"

fun shekel(amount: Double): String =
    if (amount % 1.0 == 0.0) shekel(amount.toInt()) else "\u2066₪" + String.format(Locale.ROOT, "%.2f", amount) + "\u2069"

/** Content that must stay left-to-right inside the RTL app: barcodes, digit groups. */
@Composable
fun Ltr(content: @Composable () -> Unit) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)
