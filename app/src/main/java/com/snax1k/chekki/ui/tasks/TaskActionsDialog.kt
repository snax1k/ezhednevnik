package com.snax1k.chekki.ui.tasks

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.snax1k.chekki.R
import com.snax1k.chekki.ui.addtask.TaskDatePickerDialog
import com.snax1k.chekki.ui.addtask.TaskTimePickerDialog
import com.snax1k.chekki.ui.addtask.nextFullHour
import com.snax1k.chekki.ui.icons.ChekkiIcons
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private enum class Step { Menu, Move, Date, Time, Delete, Select, BulkConfirm }

private val TimePresets = listOf(LocalTime.of(8, 0), LocalTime.of(15, 0), LocalTime.of(20, 0))

@Composable
internal fun TaskActionsDialog(
    task: TaskUi,
    tasks: List<TaskUi>,
    today: LocalDate,
    onDismiss: () -> Unit,
    onMove: (LocalDate) -> Unit,
    onTime: (LocalTime?) -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDelete: (ids: Set<Long>, withRepeatSeries: Boolean) -> Unit
) {
    var step by remember(task.id) { mutableStateOf(Step.Menu) }
    var selectedIds by remember(task.id) { mutableStateOf(setOf(task.id)) }
    var deleteSeries by remember(task.id) { mutableStateOf(false) }
    val cancel: @Composable () -> Unit = {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
    }

    when (step) {
        Step.Menu -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(task.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ActionRow(R.string.task_actions_move, ChekkiIcons.Postpone) { step = Step.Move }
                    ActionRow(R.string.task_actions_time, ChekkiIcons.Clock) { step = Step.Time }
                    ActionRow(R.string.task_actions_copy, ChekkiIcons.Copy) { onDismiss(); onCopy() }
                    ActionRow(R.string.task_actions_share, ChekkiIcons.Share) { onDismiss(); onShare() }
                    ActionRow(R.string.task_delete, ChekkiIcons.Delete) { step = Step.Delete }
                    ActionRow(R.string.task_actions_bulk, ChekkiIcons.Done) { step = Step.Select }
                }
            },
            confirmButton = cancel
        )
        Step.Move -> {
            val tomorrow = today.plusDays(1)
            var target by remember { mutableStateOf<LocalDate?>(null) }
            AlertDialog(
                onDismissRequest = onDismiss,
                title = { Text(stringResource(R.string.task_actions_move)) },
                text = {
                    Column(Modifier.selectableGroup()) {
                        if (task.date != today) {
                            MoveOption(R.string.quick_date_today, target == today) { target = today }
                        }
                        if (task.date != tomorrow) {
                            MoveOption(R.string.quick_date_tomorrow, target == tomorrow) { target = tomorrow }
                        }
                        ActionRow(R.string.task_pick_date, ChekkiIcons.Calendar) { step = Step.Date }
                    }
                },
                confirmButton = {
                    val date = target?.takeIf { it >= today && it != task.date }
                    TextButton(enabled = date != null, onClick = { date?.let(onMove) }) {
                        Text(stringResource(R.string.task_actions_move_confirm))
                    }
                },
                dismissButton = cancel
            )
        }
        Step.Date -> TaskDatePickerDialog(
            initialDate = task.date ?: today,
            onDismiss = { step = Step.Move },
            onNext = onMove,
            confirmLabel = R.string.task_actions_move_confirm,
            firstSelectableDate = today
        )
        Step.Time -> TaskTimePickerDialog(
            initialTime = task.time ?: nextFullHour(),
            onDismiss = onDismiss,
            onAllDay = if (task.time == null) null else ({ onTime(null) }),
            presets = TimePresets,
            onDone = onTime
        )
        Step.Delete -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.task_actions_delete_confirm)) },
            text = {
                Column {
                    Text(task.title)
                    if (task.repeats) {
                        SelectionRow(stringResource(R.string.task_actions_delete_series), deleteSeries) {
                            deleteSeries = it
                        }
                    }
                }
            },
            confirmButton = {
                DeleteButton { onDelete(setOf(task.id), deleteSeries) }
            },
            dismissButton = cancel
        )
        Step.Select -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.task_actions_bulk)) },
            text = {
                Column {
                    Text(stringResource(R.string.task_actions_selected, selectedIds.size, tasks.size))
                    val allSelected = selectedIds.size == tasks.size
                    TextButton(onClick = {
                        selectedIds = if (allSelected) emptySet() else tasks.mapTo(mutableSetOf()) { it.id }
                    }) {
                        Text(stringResource(if (allSelected) R.string.task_actions_clear_selection else R.string.task_actions_select_all))
                    }
                    LazyColumn(Modifier.heightIn(max = 300.dp).weight(1f, fill = false)) {
                        items(tasks, key = { it.id }) { candidate ->
                            val label = candidate.date?.let { "${candidate.title} · ${it.format(BulkTaskDate)}" } ?: candidate.title
                            SelectionRow(label, candidate.id in selectedIds, maxLines = 3) { checked ->
                                selectedIds = if (checked) selectedIds + candidate.id else selectedIds - candidate.id
                            }
                        }
                    }
                }
            },
            confirmButton = { DeleteButton(enabled = selectedIds.isNotEmpty()) { step = Step.BulkConfirm } },
            dismissButton = cancel
        )
        Step.BulkConfirm -> AlertDialog(
            onDismissRequest = { step = Step.Select },
            title = { Text(stringResource(R.string.task_actions_bulk_confirm)) },
            text = { Text(stringResource(R.string.task_actions_selected, selectedIds.size, tasks.size)) },
            confirmButton = { DeleteButton { onDelete(selectedIds, false) } },
            dismissButton = {
                TextButton(onClick = { step = Step.Select }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

private val BulkTaskDate = DateTimeFormatter.ofPattern("dd.MM.yyyy")

@Composable
private fun ActionRow(label: Int, icon: ImageVector, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun MoveOption(label: Int, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected, onClick = null)
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SelectionRow(label: String, selected: Boolean, maxLines: Int = Int.MAX_VALUE, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(selected, role = Role.Checkbox, onValueChange = onToggle).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(selected, onCheckedChange = null)
        Text(label, maxLines = maxLines, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun DeleteButton(enabled: Boolean = true, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled) {
        Text(stringResource(R.string.swipe_delete), color = if (enabled) MaterialTheme.colorScheme.error else Color.Unspecified)
    }
}
