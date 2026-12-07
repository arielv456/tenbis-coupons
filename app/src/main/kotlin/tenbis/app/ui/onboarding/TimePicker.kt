package tenbis.app.ui.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerColors
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import tenbis.app.R
import tenbis.app.ui.components.Dimens
import tenbis.app.ui.components.Ltr
import tenbis.app.ui.theme.AppColors
import tenbis.app.ui.theme.AppType

/** Material 3 time picker in the app's colours. Hours and minutes stay left-to-right. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimePickerDialog(title: String, initialMinutes: Int, onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = initialMinutes / 60 % 24, initialMinute = initialMinutes % 60, is24Hour = true)
    var typing by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.Surface,
        titleContentColor = AppColors.TextPrimary,
        textContentColor = AppColors.TextTertiary,
        title = { TimeTitle(title, typing) { typing = !typing } },
        text = { TimeBody(state, typing) },
        confirmButton = { DialogButton(stringResource(R.string.ok), AppColors.Accent) { onConfirm(state.hour * 60 + state.minute) } },
        dismissButton = { DialogButton(stringResource(R.string.cancel), AppColors.TextPrimary, onDismiss) },
    )
}

@Composable
private fun TimeTitle(title: String, typing: Boolean, onToggleTyping: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = AppType.Section, modifier = Modifier.weight(1f).semantics { heading() })
        IconButton(onClick = onToggleTyping) {
            Icon(
                if (typing) Icons.Rounded.Schedule else Icons.Rounded.Keyboard,
                contentDescription = if (typing) stringResource(R.string.time_pick_clock) else stringResource(R.string.time_type),
                tint = AppColors.TextPrimary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeBody(state: TimePickerState, typing: Boolean) {
    val colors = timePickerColors()
    Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) {
        Ltr { if (typing) TimeInput(state = state, colors = colors) else TimePicker(state = state, colors = colors) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun timePickerColors(): TimePickerColors =
    TimePickerDefaults.colors(
        clockDialColor = AppColors.Background,
        selectorColor = AppColors.Accent,
        containerColor = AppColors.Surface,
        clockDialSelectedContentColor = AppColors.OnAccent,
        clockDialUnselectedContentColor = AppColors.TextPrimary,
        timeSelectorSelectedContainerColor = AppColors.Accent,
        timeSelectorUnselectedContainerColor = AppColors.Background,
        timeSelectorSelectedContentColor = AppColors.OnAccent,
        timeSelectorUnselectedContentColor = AppColors.TextPrimary,
    )

@Composable
internal fun DialogButton(text: String, color: Color, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = Dimens.MinTouch),
        colors = ButtonDefaults.textButtonColors(contentColor = color),
    ) {
        Text(text, style = RowTitle)
    }
}
