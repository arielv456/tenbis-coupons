package tenbis.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

/** The primary action: white, the colour of everything you act on. Text on it is always dark. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = Dimens.PrimaryButtonHeight,
) {
    PrimaryButtonFrame(onClick, modifier, enabled, height) { PrimaryLabel(text) }
}

/** A [PrimaryButton] with more than its words in it, such as an icon before them. */
@Composable
fun PrimaryButtonFrame(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = Dimens.PrimaryButtonHeight,
    content: @Composable RowScope.() -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = height),
        shape = RoundedCornerShape(Dimens.ButtonRadius),
        colors = primaryColors(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        content = content,
    )
}

@Composable
private fun primaryColors() =
    ButtonDefaults.buttonColors(
        containerColor = AppColors.Accent,
        contentColor = AppColors.OnAccent,
        disabledContainerColor = AppColors.Outline,
        disabledContentColor = AppColors.TextSecondary,
    )

/** The words of a [PrimaryButton]. */
@Composable
fun PrimaryLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = AppType.TitleSmall.copy(fontSize = AppType.Section.fontSize), textAlign = TextAlign.Center)
}

/** Outlined secondary action. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = Dimens.SecondaryButtonHeight,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = height),
        shape = RoundedCornerShape(Dimens.ButtonRadius),
        border = BorderStroke(1.5.dp, AppColors.OutlineStrong),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = AppColors.TextPrimary),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(text, style = AppType.BodyLarge, textAlign = TextAlign.Center)
    }
}
