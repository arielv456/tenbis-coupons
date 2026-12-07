package tenbis.app.ui.purchase

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

private val SheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)

/** A bottom sheet over a dimmed backdrop. Tapping the backdrop closes without buying. */
@Composable
internal fun Sheet(onScrimClick: (() -> Unit)?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(AppColors.DividerStrong)) {
        Scrim(onScrimClick)
        SheetBody(content)
    }
}

@Composable
private fun Scrim(onScrimClick: (() -> Unit)?) {
    val scrim = Modifier.fillMaxSize().background(AppColors.Background.copy(alpha = 0.55f))
    Box(if (onScrimClick == null) scrim else scrim.closeOnTap(onScrimClick))
}

@Composable
private fun Modifier.closeOnTap(onClick: () -> Unit): Modifier {
    val closeLabel = stringResource(R.string.purchase_close_without_buying)
    return clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = closeLabel }
}

@Composable
private fun BoxScope.SheetBody(content: @Composable ColumnScope.() -> Unit) {
    val paneLabel = stringResource(R.string.purchase_pane)
    Column(
        Modifier.align(Alignment.BottomCenter).sheetFrame(paneLabel, rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).handle())
        content()
    }
}

private fun Modifier.handle(): Modifier =
    size(width = 44.dp, height = 5.dp).clip(RoundedCornerShape(3.dp)).background(AppColors.OutlineStrong)

private fun Modifier.sheetFrame(paneLabel: String, scroll: ScrollState): Modifier =
    fillMaxWidth()
        .clip(SheetShape)
        .background(AppColors.Surface)
        .semantics { paneTitle = paneLabel }
        .verticalScroll(scroll)
        .padding(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, top = 12.dp, bottom = 28.dp)

@Composable
internal fun SheetTitle(text: String, icon: ImageVector? = null, tint: Color = AppColors.TextPrimary, live: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // Decorative: the title next to it says the same thing in words.
        if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
        Text(
            text,
            style = AppType.Title,
            color = AppColors.TextPrimary,
            modifier =
                Modifier.weight(1f).semantics {
                    heading()
                    if (live) liveRegion = LiveRegionMode.Polite
                },
        )
    }
}

@Composable
internal fun BodyText(text: String, quiet: Boolean = false) {
    Text(text, style = AppType.Body, color = if (quiet) AppColors.TextSecondary else AppColors.TextBody)
}

@Composable
internal fun Progress(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        CircularProgressIndicator(Modifier.size(28.dp), color = AppColors.Accent, trackColor = AppColors.Outline, strokeWidth = 3.dp)
        Text(text, style = AppType.Body, color = AppColors.TextBody, modifier = Modifier.weight(1f))
    }
}

/** Underlined text action, like "ביטול" in the design. */
@Composable
internal fun LinkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = Dimens.SecondaryButtonHeight),
        shape = RoundedCornerShape(16.dp),
    ) {
        Text(
            text,
            style = AppType.BodyLarge.copy(textDecoration = TextDecoration.Underline),
            color = if (enabled) AppColors.TextPrimary else AppColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun Footer(text: String) {
    Text(
        text,
        style = AppType.Caption.copy(fontSize = 13.sp),
        color = AppColors.TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}
