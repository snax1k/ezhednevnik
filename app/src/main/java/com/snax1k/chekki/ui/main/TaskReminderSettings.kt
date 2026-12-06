package com.snax1k.chekki.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.snax1k.chekki.R
import com.snax1k.chekki.reminders.ReminderAccess
import com.snax1k.chekki.reminders.TaskNotifications
import com.snax1k.chekki.reminders.TaskReminderMode
import com.snax1k.chekki.reminders.exactAlarmSettingsIntent
import com.snax1k.chekki.reminders.notificationSettingsIntent

@Composable
internal fun TaskReminderSettings(access: ReminderAccess, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val mode by access.taskMode.collectAsStateWithLifecycle()
    var exact by remember { mutableStateOf(access.canScheduleExactAlarms()) }
    var canNotify by remember { mutableStateOf(TaskNotifications.canShowAlarm(context)) }
    var canShowAlarmScreen by remember { mutableStateOf(TaskNotifications.canShowAlarmScreen(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        exact = access.canScheduleExactAlarms()
        canNotify = TaskNotifications.canShowAlarm(context)
        canShowAlarmScreen = TaskNotifications.canShowAlarmScreen(context)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.notification_channel_reminders)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Column(Modifier.selectableGroup()) {
                    for (option in TaskReminderMode.entries) {
                        val selected = option == mode
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .selectable(selected, role = Role.RadioButton, onClick = { access.selectTaskMode(option) }),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selected, onClick = null)
                            Text(
                                stringResource(option.label),
                                Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
                if (mode != TaskReminderMode.Notification) {
                    Text(
                        stringResource(if (exact) R.string.task_reminders_alarm_duration else R.string.task_reminders_exact_needed),
                        Modifier.padding(top = 12.dp)
                    )
                    if (!exact) {
                        TextButton(onClick = { exactAlarmSettingsIntent(context)?.let(context::startActivity) }) {
                            Text(stringResource(R.string.task_reminders_enable_exact))
                        }
                    }
                    if (!canNotify) {
                        TextButton(onClick = { context.startActivity(notificationSettingsIntent(context)) }) {
                            Text(stringResource(R.string.task_reminders_enable_notifications))
                        }
                    }
                    if (!canShowAlarmScreen) {
                        TextButton(onClick = { TaskNotifications.alarmScreenSettings(context)?.let(context::startActivity) }) {
                            Text(stringResource(R.string.task_alarm_enable_screen))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_done)) } }
    )
}
