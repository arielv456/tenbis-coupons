package tenbis.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withTimeoutOrNull
import tenbis.app.R
import tenbis.app.data.AppStore
import tenbis.app.data.DeviceState
import tenbis.app.data.DeviceStateStore
import tenbis.app.notify.Notifications
import tenbis.app.notify.OpenTarget
import tenbis.app.runSuspendCatching
import tenbis.app.ui.components.shekel
import tenbis.app.ui.theme.AppColors
import tenbis.core.Voucher
import tenbis.core.available

/** The widget is not injected by Hilt, so it reaches the app's singletons through this door. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun store(): AppStore

    fun deviceState(): DeviceStateStore
}

/** What the 2×1 widget says. Always words, and one tap target: the whole widget. */
internal sealed interface WidgetState {
    /** "₪260 · לקופה". Tapping opens the checkout. Shown whenever there is something to pay with. */
    data class Checkout(val total: Int, val count: Int, val loginNeeded: Boolean) : WidgetState

    /** "אין שוברים פעילים". Tapping opens the app. */
    data object Empty : WidgetState

    /** context.getString(R.string.widget_login_title). Tapping opens [target]: the re-login screen, or the app while it was never set up. */
    data class LoginNeeded(val target: String) : WidgetState
}

/**
 * The checkout comes first: stored vouchers stay usable when the 10bis session is gone, so a
 * widget with something to pay with always leads to the checkout. "Login needed" takes over only
 * when there is nothing to pay with.
 */
internal fun widgetState(vouchers: List<Voucher>, device: DeviceState, nowMillis: Long): WidgetState {
    val (total, count) = vouchers.available(nowMillis)
    val loginNeeded = device.sessionExpired || device.tenbisEmail == null
    return when {
        count > 0 -> WidgetState.Checkout(total, count, loginNeeded)
        loginNeeded -> WidgetState.LoginNeeded(if (device.onboardingDone) OpenTarget.RECONNECT else OpenTarget.HOME)
        else -> WidgetState.Empty
    }
}

/** Home-screen widget (2×1): the usable total and a shortcut to the checkout. */
class CheckoutWidget : GlanceAppWidget() {
    /** The text size is fitted to the real width, so the widget is told its exact size. */
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val entry =
            runCatching {
                EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
            }.getOrNull()
        val vouchersFlow: Flow<List<Voucher>> = entry?.store()?.vouchers?.catch { emit(emptyList()) } ?: flowOf(emptyList())
        val deviceFlow: Flow<DeviceState> = entry?.deviceState()?.state?.catch { emit(DeviceState()) } ?: flowOf(DeviceState())
        // Read once before drawing, so the widget does not flash "no vouchers" on every update.
        val firstVouchers = withTimeoutOrNull(FIRST_READ_MS) { vouchersFlow.first() }.orEmpty()
        val firstDevice = withTimeoutOrNull(FIRST_READ_MS) { deviceFlow.first() } ?: DeviceState()

        provideContent {
            val vouchers by vouchersFlow.collectAsState(initial = firstVouchers)
            val device by deviceFlow.collectAsState(initial = firstDevice)
            WidgetContent(widgetState(vouchers, device, System.currentTimeMillis()))
        }
    }

    private companion object {
        const val FIRST_READ_MS = 3_000L
    }
}

private const val RLM = "\u200f"

@Composable
private fun WidgetContent(state: WidgetState) {
    val context = LocalContext.current
    val size = LocalSize.current
    val fit = Fit(size.width, context.resources.configuration.fontScale.coerceAtLeast(0.5f))
    Column(modifier = widgetFrame(context, state)) {
        // A second line or strip only where a taller widget leaves room for it.
        WidgetBody(state, fit, tall = size.height >= 72.dp)
    }
}

/** The whole widget is one tap target, read out as one sentence. */
private fun widgetFrame(context: Context, state: WidgetState): GlanceModifier {
    val spoken = spoken(context, state)
    // Yellow is money I can spend now: only the checkout state has it. The rest are dark.
    val background = if (state is WidgetState.Checkout) AppColors.Money else AppColors.Background
    return GlanceModifier
        .fillMaxSize()
        .appWidgetBackground()
        .background(ColorProvider(background))
        .cornerRadius(20.dp)
        .clickable(actionStartActivity(Notifications.openIntent(context, target(state))))
        .semantics { contentDescription = spoken }
}

/** What TalkBack reads: the whole widget is one tap target. */
private fun spoken(context: Context, state: WidgetState): String =
    when (state) {
        is WidgetState.Checkout -> {
            val vouchers = context.resources.getQuantityString(R.plurals.vouchers, state.count, state.count)
            val checkout = context.getString(R.string.widget_spoken_checkout, shekel(state.total), vouchers)
            if (state.loginNeeded) checkout + " " + context.getString(R.string.widget_login_needed) else checkout
        }
        WidgetState.Empty -> context.getString(R.string.widget_spoken_empty)
        is WidgetState.LoginNeeded -> context.getString(R.string.widget_login_needed) + " " + context.getString(R.string.widget_open_app)
    }

private fun target(state: WidgetState): String =
    when (state) {
        is WidgetState.Checkout -> OpenTarget.CHECKOUT
        WidgetState.Empty -> OpenTarget.HOME
        is WidgetState.LoginNeeded -> state.target
    }

@Composable
private fun ColumnScope.WidgetBody(state: WidgetState, fit: Fit, tall: Boolean) {
    when (state) {
        is WidgetState.Checkout -> {
            CheckoutTag(state.total, fit, GlanceModifier.defaultWeight())
            // The vouchers still work at the till; the strip says the connection needs me.
            if (state.loginNeeded && tall) SessionStrip(fit)
        }
        WidgetState.Empty -> DarkState(R.string.widget_empty_title, R.string.widget_empty_caption, AppColors.TextPrimary, fit, tall)
        is WidgetState.LoginNeeded -> DarkState(R.string.widget_login_title, R.string.widget_login_caption, AppColors.Expiry, fit, tall)
    }
}

@Composable
private fun SessionStrip(fit: Fit) {
    val strip = GlanceModifier.fillMaxWidth().background(ColorProvider(AppColors.Background))
    Box(strip.padding(horizontal = SIDE_PADDING.dp, vertical = 4.dp)) {
        Line(LocalContext.current.getString(R.string.widget_session_strip), AppColors.Expiry, fit, CAPTION)
    }
}

/** "לקופה" over the amount, with the ticket's stub where the widget is wide enough for it. */
@Composable
private fun CheckoutTag(total: Int, fit: Fit, modifier: GlanceModifier = GlanceModifier) {
    val withStub = fit.width >= 150.dp
    Row(modifier.fillMaxWidth().padding(start = SIDE_PADDING.dp), verticalAlignment = Alignment.CenterVertically) {
        CheckoutText(total, if (withStub) fit.narrowerBy(STUB_WIDTH.dp) else fit, GlanceModifier.defaultWeight())
        if (withStub) {
            Image(
                provider = ImageProvider(R.drawable.widget_stub),
                contentDescription = null,
                modifier = GlanceModifier.width(STUB_WIDTH.dp).fillMaxHeight().padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun CheckoutText(total: Int, fit: Fit, modifier: GlanceModifier = GlanceModifier) {
    val ink = ColorProvider(AppColors.OnAccent)
    val amount = "$RLM${shekel(total)}"
    Column(modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val label = LocalContext.current.getString(R.string.widget_label)
        Text(label, style = TextStyle(color = ink, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        Text(amount, style = TextStyle(color = ink, fontSize = fit.size(amount, AMOUNT), fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

/** A title, and under it a [caption] when the widget is [tall] enough. */
@Composable
private fun DarkState(title: Int, caption: Int, titleColor: Color, fit: Fit, tall: Boolean) {
    val context = LocalContext.current
    Column(
        GlanceModifier.fillMaxSize().padding(horizontal = SIDE_PADDING.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Line(context.getString(title), titleColor, fit, TITLE, bold = true)
        if (tall) Line(context.getString(caption), AppColors.TextTertiary, fit, CAPTION)
    }
}

@Composable
private fun Line(text: String, color: Color, fit: Fit, size: TextSize, bold: Boolean = false) {
    val weight = if (bold) FontWeight.Bold else FontWeight.Medium
    Text(text, style = TextStyle(color = ColorProvider(color), fontSize = fit.size(text, size), fontWeight = weight), maxLines = 2)
}

private const val STUB_WIDTH = 44

private const val SIDE_PADDING = 12

/** A text's size at 100% font scale ([base]) and the smallest it may get on screen ([floor]), in sp. */
private class TextSize(val base: Float, val floor: Float = 15f)

private val AMOUNT = TextSize(base = 30f, floor = 18f)
private val TITLE = TextSize(base = 17f)
private val CAPTION = TextSize(base = 13f, floor = 12f)

/** The room a text has: the widget's width, and the system font scale. */
private class Fit(val width: Dp, val fontScale: Float) {
    fun narrowerBy(amount: Dp) = Fit(width - amount, fontScale)

    /**
     * A text size that grows with the system font scale only as far as the widget's width allows:
     * at 200% the text stays as large as fits on a line instead of being cut off. Never smaller on
     * screen than the size's floor (two lines are allowed for the title).
     */
    fun size(text: String, size: TextSize): TextUnit {
        val letters = text.count { !it.isBidiControl() }.coerceAtLeast(1)
        val room = (width.value - 2 * SIDE_PADDING).coerceAtLeast(80f)
        val fits = room / (letters * AVERAGE_LETTER_WIDTH)
        val onScreen = minOf(size.base * fontScale, maxOf(fits, size.floor))
        return (onScreen / fontScale).sp
    }
}

/** Average width of a bold Hebrew letter or digit, as a share of the font size. */
private const val AVERAGE_LETTER_WIDTH = 0.58f

private fun Char.isBidiControl(): Boolean = this == '\u200e' || this == '\u200f' || this in '\u202a'..'\u202e' || this in '\u2066'..'\u2069'

class CheckoutWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CheckoutWidget()
}

object WidgetUpdater {
    /** Redraws every instance of the home-screen widget. Safe to call from anywhere; never throws. */
    suspend fun refresh(context: Context) {
        runSuspendCatching { CheckoutWidget().updateAll(context.applicationContext) }
    }
}
