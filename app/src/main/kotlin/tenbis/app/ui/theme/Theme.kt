package tenbis.app.ui.theme

import androidx.compose.foundation.text.LocalAutofillHighlightColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import tenbis.app.R
import tenbis.core.Vendor

/**
 * Colour tokens from docs/design-system.md ("Stub"). Every colour has one job:
 * white = what you act on, [Money] yellow = money you can spend now (and the days it arrives),
 * [Expiry] red = expiry and broken session, [Live] green = on / working / done, ticket paper = which store.
 * The UI is dark only; the barcode card is always white.
 */
object AppColors {
    val Background = Color(0xFF181817)
    val Surface = Color(0xFF242422)
    val SurfaceNav = Color(0xFF121211)
    val NavIndicator = Color(0xFF3B3B38)
    val Divider = Color(0xFF2E2E2B)
    val DividerStrong = Color(0xFF33332F)
    val Outline = Color(0xFF3B3B38)
    val OutlineStrong = Color(0xFF5A5A55)
    val TextPrimary = Color(0xFFF4F4F0)
    val TextSecondary = Color(0xFFB3B3AC)
    val TextTertiary = Color(0xFFD6D6D0)
    val TextBody = Color(0xFFE2E2DC)

    /** Actions: primary buttons, switches, focus, progress. Text on it is [OnAccent]. */
    val Accent = Color(0xFFFFFFFF)

    /** Text and icons on [Accent], [Money] and the barcode card. */
    val OnAccent = Color(0xFF111110)

    /** Price-tag yellow: only money you can spend now (home tag, checkout total, the voucher being bought, widget). */
    val Money = Color(0xFFFFD21A)

    /**
     * Status green: something is on, working or done (connected, synced, switch on, permission
     * granted, code checked). Text, dots, stamps and switch tracks on the dark ground; never ticket paper.
     * Hue 127°, 44° from Shufersal turquoise. ≥ 8.9:1 on Surface; ink on it ≥ 10:1.
     */
    val Live = Color(0xFF6DDB7A)

    /** Expiry stamps on the dark ground. */
    val Expiry = Color(0xFFFF6A5C)

    /**
     * Ticket paper, one colour per store: the job is "which store". Away from yellow (money), red
     * (expiry), white (act) and [Live] green. Shown wherever a store's vouchers are: home tickets on
     * whole paper; history, checkout summary and the first-sync check as a paper stub.
     */
    val TicketShufersal = Color(0xFF5FD3C3)
    val TicketVictory = Color(0xFF8EC3FF)
    val TicketOther = Color(0xFFD8D5CC)

    /** Text on ticket paper: ink ≥ 10:1, quiet ≥ 7.6:1, expiry red ≥ 4.9:1 on all three. */
    val OnTicket = Color(0xFF111110)
    val OnTicketQuiet = Color(0xFF2C2C29)
    val ExpiryOnTicket = Color(0xFF8C1D18)

    fun ticket(vendor: Vendor): Color =
        when (vendor) {
            Vendor.SHUFERSAL -> TicketShufersal
            Vendor.VICTORY -> TicketVictory
            Vendor.OTHER -> TicketOther
        }

    /** Attention that is neither expiry nor error (review, not scanned, sync trouble): ink plus words, no hue. */
    val Warning = Color(0xFFF4F4F0)
    val WarningContainer = Surface
    val Critical = Expiry
    val CriticalContainer = Surface
    val Success = Live
    val BarcodeCard = Color(0xFFFFFFFF)
    val BarcodeInk = Color(0xFF000000)
}

val Rubik =
    FontFamily(
        Font(R.font.rubik_regular, FontWeight.Normal),
        Font(R.font.rubik_medium, FontWeight.Medium),
        Font(R.font.rubik_semibold, FontWeight.SemiBold),
        Font(R.font.rubik_bold, FontWeight.Bold),
        Font(R.font.rubik_extrabold, FontWeight.ExtraBold),
        Font(R.font.rubik_black, FontWeight.Black),
    )

val JetBrainsMono = FontFamily(Font(R.font.jetbrains_mono_medium, FontWeight.Medium))

/** Type scale from docs/design-system.md. Sizes are sp, so they follow the system font scale. */
object AppType {
    private fun style(size: Int, weight: FontWeight, lineHeight: Int = (size * 1.3).toInt(), spacing: Double = 0.0) =
        TextStyle(fontFamily = Rubik, fontSize = size.sp, fontWeight = weight, lineHeight = lineHeight.sp, letterSpacing = spacing.sp)

    val Display = style(64, FontWeight.Black, 68, -1.5)
    val DisplaySmall = style(44, FontWeight.Black, 48, -1.0)
    val Headline = style(30, FontWeight.ExtraBold, 36)
    val Title = style(24, FontWeight.ExtraBold, 30)
    val TitleSmall = style(22, FontWeight.ExtraBold, 28)
    val Section = style(18, FontWeight.Bold, 24)
    val BodyLarge = style(17, FontWeight.SemiBold, 24)
    val Body = style(16, FontWeight.Normal, 24)
    val BodyMedium = style(15, FontWeight.Medium, 22)
    val Caption = style(14, FontWeight.Medium, 20)
    val CaptionBold = style(13, FontWeight.Bold, 18)

    /** Barcode digits, the one place a monospace face earns its keep. */
    val Mono = TextStyle(fontFamily = JetBrainsMono, fontSize = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.sp)
}

private val Scheme =
    darkColorScheme(
        primary = AppColors.Accent,
        onPrimary = AppColors.OnAccent,
        secondary = AppColors.Money,
        onSecondary = AppColors.OnAccent,
        background = AppColors.Background,
        onBackground = AppColors.TextPrimary,
        surface = AppColors.Surface,
        onSurface = AppColors.TextPrimary,
        surfaceVariant = AppColors.Surface,
        onSurfaceVariant = AppColors.TextSecondary,
        surfaceContainer = AppColors.Surface,
        surfaceContainerHigh = AppColors.Surface,
        surfaceContainerLow = AppColors.SurfaceNav,
        outline = AppColors.Outline,
        outlineVariant = AppColors.Divider,
        error = AppColors.Critical,
        errorContainer = AppColors.CriticalContainer,
        onError = AppColors.OnAccent,
    )

private val MaterialType =
    Typography().run {
        copy(
            displayLarge = AppType.Display,
            headlineLarge = AppType.Headline,
            headlineMedium = AppType.Title,
            titleLarge = AppType.TitleSmall,
            titleMedium = AppType.Section,
            titleSmall = AppType.BodyLarge,
            bodyLarge = AppType.Body,
            bodyMedium = AppType.BodyMedium,
            bodySmall = AppType.Caption,
            labelLarge = AppType.BodyLarge,
            labelMedium = AppType.Caption,
            labelSmall = AppType.CaptionBold,
        )
    }

/** Hebrew app: right-to-left everywhere, whatever the device language. */
@Composable
fun TenbisTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = MaterialType) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl,
            // Compose paints a yellow square over a field the phone filled in (email, SMS code).
            // It ignores the field's rounded shape, so it is switched off; the text is the feedback.
            LocalAutofillHighlightColor provides Color.Transparent,
            content = content,
        )
    }
}
