package com.snax1k.chekki.ui.tasks

import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.snax1k.chekki.R
import com.snax1k.chekki.ui.components.formatShortDate
import com.snax1k.chekki.ui.components.formatTime
import com.snax1k.chekki.ui.category.categoryColor
import com.snax1k.chekki.ui.icons.ChekkiIcons
import com.snax1k.chekki.ui.theme.ChekkiTheme
import com.snax1k.chekki.ui.theme.surfaceAccent
import java.time.LocalDate

/**
 * Задача в списке: отметка, название, строка свойств и флажок приоритета.
 * Нажатие на строку ([onClick]) открывает карточку, на кружок — только ставит или снимает отметку,
 * удержание ([onLongClick]) — окно смены даты (с 23.11.2026).
 */
@Composable
fun TaskRow(
    task: TaskUi,
    onToggleDone: () -> Unit,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null
) {
    val priorityColor = task.priority?.let { priorityColor(it) }
    val checkColor = checkboxColor(task.category?.colorIndex)
    val titleColor by animateColorAsState(
        if (task.done) ChekkiTheme.colors.taskDoneTitle else MaterialTheme.colorScheme.onSurface,
        label = "taskTitleColor"
    )
    val openLabel = stringResource(R.string.task_open)
    val changeDateLabel = stringResource(R.string.task_change_date)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .then(
                if (onClick != null) {
                    Modifier.combinedClickable(
                        onClickLabel = openLabel,
                        role = Role.Button,
                        onLongClickLabel = if (onLongClick != null) changeDateLabel else null,
                        onLongClick = onLongClick,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .padding(start = 4.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Top
    ) {
        TaskCheckbox(task.done, task.title, checkColor, onToggleDone)
        // Отступ сверху ставит первую строку названия по центру отметки (48 / 2 − 20 / 2)
        Column(
            Modifier
                .weight(1f)
                .padding(start = 4.dp, top = 14.dp)
        ) {
            Text(
                text = highlightedTitle(task),
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor,
                textDecoration = if (task.done) TextDecoration.LineThrough else null
            )
            if (task.matchSnippet != null) {
                // Поиск нашёл слово не в названии, а в заметке или подзадаче
                Text(
                    text = task.matchSnippet,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TaskDetails(task, Modifier.padding(top = 3.dp))
        }
        if (task.priority != null && priorityColor != null && !task.done) {
            Icon(
                ChekkiIcons.PriorityFlag,
                contentDescription = stringResource(R.string.priority_named, task.priority.name),
                modifier = Modifier
                    .padding(start = 8.dp, top = 15.dp)
                    .size(18.dp),
                tint = priorityColor
            )
        }
    }
}

/**
 * Цвет кольца отметки — всегда цвет категории задачи (решено 26.10.2026: приоритет показывает только флажок),
 * у задачи без категории — светло-серый (как точка задачи без категории в календаре).
 */
@Composable
internal fun checkboxColor(categoryColorIndex: Int?): Color {
    return categoryColorIndex?.let { categoryColor(it) }
        ?: MaterialTheme.colorScheme.onSurfaceVariant
}

/**
 * Отметка выполнения: кольцо цвета [ringColor] (см. [checkboxColor]) с лёгкой заливкой,
 * после нажатия — заливка с галочкой. Зона нажатия 48 dp.
 */
@Composable
internal fun TaskCheckbox(done: Boolean, title: String, ringColor: Color, onToggleDone: () -> Unit) {
    val description = stringResource(
        if (done) R.string.task_mark_undone else R.string.task_mark_done,
        title
    )
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .toggleable(value = done, role = Role.Checkbox, onValueChange = { onToggleDone() })
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        if (!done) {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(ringColor.copy(alpha = 0.10f))
                    .border(2.dp, ringColor, CircleShape)
            )
        }
        AnimatedVisibility(
            visible = done,
            enter = scaleIn(
                initialScale = 0.55f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)
            ) + fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(ChekkiTheme.colors.taskDone),
                contentAlignment = Alignment.Center
            ) {
                Icon(ChekkiIcons.Check, contentDescription = null, Modifier.size(14.dp), tint = ChekkiTheme.colors.onTaskDone)
            }
        }
    }
}

/** Название; найденное поиском слово — на подложке акцентного цвета, как в макете «Поиск». */
@Composable
private fun highlightedTitle(task: TaskUi): AnnotatedString {
    val range = task.titleHighlight?.takeIf { it.first >= 0 && it.last < task.title.length }
        ?: return AnnotatedString(task.title)
    val background = MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
    return buildAnnotatedString {
        append(task.title)
        addStyle(SpanStyle(background = background), range.first, range.last + 1)
    }
}

/** Строка свойств: дата (в поиске и разделах приоритета; у задачи без даты — «Без даты»), время, категория, подзадачи, повтор, напоминание. */
@Composable
private fun TaskDetails(task: TaskUi, modifier: Modifier = Modifier) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val timeText = task.time?.let { formatTime(it) } ?: stringResource(R.string.task_all_day)
        DetailWithIcon(
            icon = ChekkiIcons.Clock,
            iconDescription = null,
            text = when {
                !task.showDate -> timeText
                task.date != null -> stringResource(R.string.task_date_time, formatShortDate(task.date, LocalDate.now()), timeText)
                else -> stringResource(R.string.group_no_date)
            }
        )
        if (task.category != null) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(categoryColor(task.category.colorIndex))
                )
                DetailText(task.category.name)
            }
        }
        if (task.subtasksTotal > 0) {
            DetailWithIcon(
                icon = ChekkiIcons.Subtasks,
                iconDescription = stringResource(R.string.task_subtasks),
                text = "${task.subtasksDone}/${task.subtasksTotal}"
            )
        }
        if (task.attachments > 0) {
            DetailWithIcon(
                icon = ChekkiIcons.Attachment,
                iconDescription = stringResource(R.string.task_attachments),
                text = task.attachments.toString()
            )
        }
        if (task.repeats) {
            DetailIcon(ChekkiIcons.Repeat, stringResource(R.string.task_repeats))
        }
        if (task.hasReminder) {
            DetailIcon(ChekkiIcons.Reminder, stringResource(R.string.task_reminder))
        }
    }
}

@Composable
private fun DetailWithIcon(icon: ImageVector, iconDescription: String?, text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DetailIcon(icon, iconDescription)
        DetailText(text)
    }
}

@Composable
private fun DetailIcon(icon: ImageVector, contentDescription: String?) {
    Icon(icon, contentDescription, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun DetailText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** Цвет флажка уровня важности. */
@Composable
internal fun priorityColor(priority: Priority): Color = surfaceAccent(Color(priority.color))
