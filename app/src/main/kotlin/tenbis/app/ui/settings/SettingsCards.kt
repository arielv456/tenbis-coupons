package tenbis.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tenbis.app.R
import tenbis.app.ui.components.ago
import tenbis.app.ui.onboarding.SmallButton
import tenbis.app.ui.onboarding.ltr
import tenbis.app.ui.text.rememberStrings
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType
import tenbis.core.SyncError

// --- 10bis connection -------------------------------------------------------------------------

@Composable
internal fun ConnectionCard(state: SettingsUiState, now: Long, actions: SettingsActions, onDisconnect: () -> Unit) {
    SettingsCard(Modifier.padding(16.dp), spacing = 12) {
        ConnectionStatus(state)
        Text(lastSyncText(state.lastSyncOkAt, now), style = AppType.Caption, color = AppColors.TextTertiary)
        connectionNote(state)?.let { Text(it, style = AppType.Caption, color = AppColors.TextTertiary) }
        state.syncMessage?.let { SyncMessage(it, failed = state.syncFailed) }
        ConnectionButtons(state, actions, onDisconnect)
    }
}

@Composable
private fun SyncMessage(message: String, failed: Boolean) {
    Text(
        message,
        style = AppType.Caption.copy(fontWeight = FontWeight.Bold),
        color = if (failed) AppColors.Critical else AppColors.TextPrimary,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun ConnectionStatus(state: SettingsUiState) {
    Row(
        Modifier.semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(connectionDot(state.connection))
        Text(
            connectionWord(state.connection),
            style = AppType.Body.copy(fontWeight = FontWeight.Bold),
            color = connectionInk(state.connection),
        )
        TrailingEmail(state.tenbisEmail)
    }
}

private fun connectionDot(connection: Connection): Color =
    when (connection) {
        Connection.CONNECTED -> AppColors.Success
        Connection.EXPIRED -> AppColors.Critical
        Connection.BROKEN -> AppColors.Warning
        Connection.DISCONNECTED -> AppColors.TextSecondary
    }

private fun connectionInk(connection: Connection): Color =
    when (connection) {
        Connection.CONNECTED -> AppColors.Live
        Connection.EXPIRED -> AppColors.Expiry
        else -> AppColors.TextPrimary
    }

@Composable
@ReadOnlyComposable
private fun connectionWord(connection: Connection): String =
    when (connection) {
        Connection.CONNECTED -> stringResource(R.string.settings_connected)
        Connection.EXPIRED -> stringResource(R.string.settings_expired)
        Connection.BROKEN -> stringResource(R.string.settings_broken)
        Connection.DISCONNECTED -> stringResource(R.string.settings_disconnected)
    }

@Composable
private fun RowScope.TrailingEmail(email: String?) {
    Text(
        email?.let(::ltr).orEmpty(),
        style = AppType.Caption,
        color = AppColors.TextSecondary,
        textAlign = TextAlign.End,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
    )
}

@Composable
private fun lastSyncText(lastSyncOkAt: Long?, now: Long): String {
    val text = rememberStrings()
    if (lastSyncOkAt == null) return stringResource(R.string.settings_no_sync_yet)
    return stringResource(R.string.settings_last_sync_ok, text.ago(lastSyncOkAt, now))
}

@Composable
@ReadOnlyComposable
private fun connectionNote(state: SettingsUiState): String? =
    when {
        state.connection == Connection.EXPIRED -> stringResource(R.string.settings_expired_note)
        state.connection == Connection.BROKEN -> stringResource(R.string.settings_broken_note)
        state.connection == Connection.DISCONNECTED -> stringResource(R.string.settings_disconnected_note)
        state.lastSyncError == SyncError.OFFLINE -> stringResource(R.string.settings_offline_note)
        else -> null
    }

@Composable
private fun ColumnScope.ConnectionButtons(state: SettingsUiState, actions: SettingsActions, onDisconnect: () -> Unit) {
    if (state.connection == Connection.DISCONNECTED) {
        val connect = stringResource(R.string.settings_connect)
        SmallButton(connect, onClick = actions.reconnect, modifier = Modifier.fillMaxWidth(), filled = true)
        return
    }
    SyncButtons(state, actions)
    SmallButton(stringResource(R.string.settings_disconnect), onClick = onDisconnect, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun SyncButtons(state: SettingsUiState, actions: SettingsActions) {
    val expired = state.connection == Connection.EXPIRED
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallButton(
            stringResource(if (state.syncing) R.string.sync_running else R.string.settings_sync_now),
            onClick = actions.sync,
            modifier = Modifier.weight(1f).fillMaxHeight(),
            filled = !expired,
            enabled = !state.syncing,
        )
        ReconnectButton(expired, onClick = actions.reconnect)
    }
}

@Composable
private fun RowScope.ReconnectButton(expired: Boolean, onClick: () -> Unit) {
    SmallButton(
        stringResource(R.string.settings_reconnect),
        onClick = onClick,
        modifier = Modifier.weight(1f).fillMaxHeight(),
        filled = expired,
    )
}
