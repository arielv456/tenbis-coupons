package tenbis.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SyncProblem
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

@Composable
internal fun SessionExpiredBanner(onReconnect: () -> Unit) {
    Banner(
        look = BannerLook(Icons.Outlined.Lock, color = AppColors.Critical, container = AppColors.CriticalContainer),
        text =
            BannerText(
                title = stringResource(R.string.home_session_title),
                body = stringResource(R.string.home_session_body),
                action = stringResource(R.string.home_reconnect),
            ),
        onAction = onReconnect,
    )
}

@Composable
internal fun SyncBrokenBanner(since: String?, syncing: Boolean, onRetry: () -> Unit) {
    Banner(
        look = BannerLook(Icons.Outlined.SyncProblem, color = AppColors.Warning, container = AppColors.WarningContainer),
        text =
            BannerText(
                title = since?.let { stringResource(R.string.home_sync_broken_since, it) } ?: stringResource(R.string.home_sync_broken),
                body = stringResource(R.string.home_sync_broken_body),
                action = stringResource(if (syncing) R.string.home_retrying else R.string.home_retry),
            ),
        onAction = onRetry,
        actionEnabled = !syncing,
    )
}

private data class BannerLook(val icon: ImageVector, val color: Color, val container: Color)

private data class BannerText(val title: String, val body: String, val action: String)

/** Only for "the data is at risk". Announced by TalkBack when it appears. */
@Composable
private fun Banner(look: BannerLook, text: BannerText, onAction: () -> Unit, actionEnabled: Boolean = true) {
    Column(Modifier.bannerFrame(look), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BannerWords(look, text)
        BannerButton(text.action, actionEnabled, onAction)
    }
}

private fun Modifier.bannerFrame(look: BannerLook): Modifier {
    val shape = RoundedCornerShape(Dimens.CardRadius)
    return fillMaxWidth()
        .clip(shape)
        .background(look.container)
        .border(2.dp, look.color, shape)
        .padding(16.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }
}

@Composable
private fun BannerWords(look: BannerLook, text: BannerText) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(look.icon, contentDescription = null, tint = look.color, modifier = Modifier.padding(top = 2.dp).size(22.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text.title, style = AppType.BodyLarge.copy(fontWeight = FontWeight.ExtraBold), color = look.color)
            Text(text.body, style = AppType.Caption, color = AppColors.TextBody)
        }
    }
}

@Composable
private fun BannerButton(action: String, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = Dimens.MinTouch),
        shape = RoundedCornerShape(Dimens.SmallRadius),
        colors = bannerButtonColors(),
    ) {
        Text(action, style = AppType.BodyLarge.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold), textAlign = TextAlign.Center)
    }
}

@Composable
private fun bannerButtonColors(): ButtonColors =
    ButtonDefaults.buttonColors(
        containerColor = AppColors.TextPrimary,
        contentColor = AppColors.OnAccent,
        disabledContainerColor = AppColors.Outline,
        disabledContentColor = AppColors.TextPrimary,
    )
