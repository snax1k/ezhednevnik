package com.snax1k.chekki.data

import androidx.room.withTransaction
import com.snax1k.chekki.data.db.CategoryEntity
import com.snax1k.chekki.data.db.CategoryIcon
import com.snax1k.chekki.data.db.CalendarTaskMark
import com.snax1k.chekki.data.db.CategorySummary
import com.snax1k.chekki.data.db.SearchableTask
import com.snax1k.chekki.data.db.ChekkiDatabase
import com.snax1k.chekki.data.db.GroupCounts
import com.snax1k.chekki.data.db.RepeatRule
import com.snax1k.chekki.data.db.RepeatUnit
import com.snax1k.chekki.data.db.SubtaskEntity
import com.snax1k.chekki.data.db.TaskEntity
import com.snax1k.chekki.data.db.AttachmentEntity
import com.snax1k.chekki.data.db.PriorityLevelEntity
import com.snax1k.chekki.data.db.PriorityLevels
import com.snax1k.chekki.data.db.TaskWithDetails
import com.snax1k.chekki.reminders.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Задачи для экранов. Все списки и счётчики — потоки: при изменении базы экраны обновятся сами.
 * Об изменениях задач с напоминаниями сообщает [reminders], чтобы будильники совпадали с базой.
 */
class TaskRepository(
    private val database: ChekkiDatabase,
    private val reminders: ReminderScheduler = ReminderScheduler.None
) {

    private val taskDao = database.taskDao()
    private val categoryDao = database.categoryDao()

    /** Все категории в порядке списка. */
    fun observeCategories(): Flow<List<CategoryEntity>> = categoryDao.observeAll()

    /** Категория; null — её удалили. */
    fun observeCategory(id: Long): Flow<CategoryEntity?> = categoryDao.observeCategory(id)

    /** Категории не в архиве (или, при [archived], архивные) со счётчиками на [today]. */
    fun observeCategorySummaries(today: LocalDate, archived: Boolean = false): Flow<List<CategorySummary>> =
        categoryDao.observeSummaries(today, archived)

    /** Новый порядок категорий не в архиве (перетаскивание на экране «Категории»): места по порядку списка. */
    suspend fun reorderCategories(categoryIds: List<Long>) = database.withTransaction {
        categoryIds.forEachIndexed { index, id -> categoryDao.setPosition(id, index) }
    }

    /**
     * Категория уходит в архив или возвращается из него. Архивная не предлагается при выборе категории,
     * её задачи остаются. Вернувшаяся встаёт в конец списка.
     */
    suspend fun setCategoryArchived(id: Long, archived: Boolean) = database.withTransaction {
        if (!archived) categoryDao.setPosition(id, categoryDao.nextPosition())
        categoryDao.setArchived(id, archived)
    }

    /** Сколько невыполненных задач без категории. */
    fun observeUncategorizedOpenCount(): Flow<Int> = categoryDao.observeUncategorizedOpenCount()

    suspend fun getCategory(id: Long): CategoryEntity? = categoryDao.getCategory(id)

    /** Цвета, которые уже заняты категориями. */
    suspend fun getCategoryColorIndexes(): List<Int> = categoryDao.getColorIndexes()

    /** Новая категория в конце списка. Возвращает её id. */
    suspend fun addCategory(name: String, icon: CategoryIcon, colorIndex: Int): Long =
        database.withTransaction {
            categoryDao.insertCategory(
                CategoryEntity(name = name, colorIndex = colorIndex, icon = icon, position = categoryDao.nextPosition())
            )
        }

    suspend fun updateCategory(id: Long, name: String, icon: CategoryIcon, colorIndex: Int) =
        categoryDao.updateCategory(id, name, icon, colorIndex)

    /**
     * Удаляет категорию. Задачи остаются без категории; возвращает всё, что нужно для [restoreCategory].
     * null — категории уже нет.
     */
    suspend fun deleteCategory(id: Long): DeletedCategory? = database.withTransaction {
        val category = categoryDao.getCategory(id) ?: return@withTransaction null
        val taskIds = categoryDao.getTaskIds(id)
        categoryDao.deleteCategory(id)
        DeletedCategory(category, taskIds)
    }

    /**
     * Возвращает удалённую категорию с тем же id и местом и снова ставит её задачам. Задачи, которые
     * успели удалить или перевести в другую категорию, не трогаются.
     */
    suspend fun restoreCategory(deleted: DeletedCategory) = database.withTransaction {
        categoryDao.insertCategory(deleted.category)
        if (deleted.taskIds.isNotEmpty()) categoryDao.setCategory(deleted.taskIds, deleted.category.id)
    }

    // Уровни важности (свои у пользователя, схема 6)

    private val priorityDao get() = database.priorityLevelDao()

    /** Уровни важности, самый важный первым. */
    fun observePriorityLevels(): Flow<List<PriorityLevelEntity>> = priorityDao.observeAll()

    suspend fun getPriorityLevels(): List<PriorityLevelEntity> = priorityDao.getAll()

    /** Новый уровень встаёт последним — наименее важным. Больше [PriorityLevels.MAX] уровней не бывает: null. */
    suspend fun addPriorityLevel(name: String, color: Int): Long? = database.withTransaction {
        if (priorityDao.getAll().size >= PriorityLevels.MAX) return@withTransaction null
        priorityDao.insert(PriorityLevelEntity(name = name, color = color, position = priorityDao.nextPosition()))
    }

    suspend fun updatePriorityLevel(id: Long, name: String, color: Int) {
        val level = priorityDao.get(id) ?: return
        priorityDao.update(level.copy(name = name, color = color))
    }

    /** Новый порядок: первым — самый важный. Сразу меняет сортировку задач. */
    suspend fun reorderPriorityLevels(ids: List<Long>) = database.withTransaction {
        ids.forEachIndexed { index, id -> priorityDao.setPosition(id, index) }
    }

    /** Удаляет уровень; его задачи становятся без приоритета. Возвращает всё, что нужно для «Отменить». */
    suspend fun deletePriorityLevel(id: Long): DeletedPriorityLevel? = database.withTransaction {
        val level = priorityDao.get(id) ?: return@withTransaction null
        val taskIds = priorityDao.getTaskIds(id)
        priorityDao.clearFromTasks(id)
        priorityDao.delete(id)
        DeletedPriorityLevel(level, taskIds)
    }

    /** «Отменить» удаление: уровень возвращается с тем же id и местом, задачам — их уровень. */
    suspend fun restorePriorityLevel(deleted: DeletedPriorityLevel) = database.withTransaction {
        priorityDao.insert(deleted.level)
        if (deleted.taskIds.isNotEmpty()) priorityDao.setOnTasks(deleted.level.id, deleted.taskIds)
    }

    /** Невыполненные задачи категории ([categoryId] null — без категории), задачи без даты в конце. */
    fun observeOpenTasksOfCategory(categoryId: Long?, keepIds: Set<Long> = emptySet()): Flow<List<TaskWithDetails>> =
        taskDao.observeOpenTasksOfCategory(categoryId, keepIds.toList())

    /**
     * Новая задача. [time] null — на весь день; [reminderMinutesBefore] null — без напоминания.
     * Подзадачи сохраняются в том же порядке, неотмеченными. Возвращает id задачи.
     */
    suspend fun addTask(
        title: String,
        note: String,
        date: LocalDate?,
        time: LocalTime?,
        categoryId: Long?,
        priority: Long,
        repeat: RepeatRule = RepeatRule.None,
        reminderMinutesBefore: Int? = null,
        subtasks: List<String> = emptyList(),
        now: Instant = Instant.now()
    ): Long {
        val task = TaskEntity(
            title = title,
            note = note,
            date = date,
            time = time,
            categoryId = categoryId,
            priority = priority,
            repeat = repeat,
            reminderMinutesBefore = reminderMinutesBefore,
            createdAt = now
        )
        val taskId = database.withTransaction {
            val taskId = taskDao.insertTask(task)
            if (subtasks.isNotEmpty()) {
                taskDao.insertSubtasks(
                    subtasks.mapIndexed { index, subtaskTitle ->
                        SubtaskEntity(taskId = taskId, title = subtaskTitle, position = index)
                    }
                )
            }
            taskId
        }
        reminders.update(task.copy(id = taskId))
        return taskId
    }

    /** Задача с категорией и подзадачами; null — задачи уже нет. */
    suspend fun getTaskWithDetails(id: Long): TaskWithDetails? = taskDao.getTaskWithDetails(id)

    /** Задача для карточки: поток обновляется при любом её изменении; null — задачи нет. */
    fun observeTask(id: Long): Flow<TaskWithDetails?> = taskDao.observeTaskWithDetails(id)

    /** Подзадачи по порядку. */
    fun observeSubtasks(taskId: Long): Flow<List<SubtaskEntity>> = taskDao.observeSubtasks(taskId)

    /**
     * Меняет поля задачи из карточки и переставляет будильник. Отметку выполнения не трогает:
     * её меняет только [toggleDone], поэтому запоздавшее сохранение названия её не перезапишет.
     */
    suspend fun updateTask(
        id: Long,
        title: String,
        note: String,
        date: LocalDate?,
        time: LocalTime?,
        categoryId: Long?,
        priority: Long,
        repeat: RepeatRule,
        reminderMinutesBefore: Int?
    ) {
        val updated = database.withTransaction {
            taskDao.updateEditableFields(
                id = id,
                title = title,
                note = note,
                date = date,
                time = time,
                categoryId = categoryId,
                priority = priority,
                repeatUnit = repeat.unit,
                repeatEvery = repeat.every,
                repeatWeekdays = repeat.weekdays,
                repeatWeekdays2 = repeat.weekdays2,
                repeatMonthDays = repeat.monthDays,
                repeatUntil = repeat.until,
                reminderMinutesBefore = reminderMinutesBefore
            )
            taskDao.getTask(id)
        } ?: return
        reminders.update(updated)
    }

    /**
     * Переносит задачу на [date] («Отложить»): время, повтор и напоминание остаются, будильник
     * переставляется на новую дату. Возвращает прежнюю дату для отмены; null — задачи нет.
     */
    suspend fun moveTask(id: Long, date: LocalDate?, today: LocalDate = LocalDate.now()): MovedTask? {
        if (date != null && date < today) return null
        return changeTaskDate(id, date)
    }

    suspend fun undoTaskMove(moved: MovedTask) {
        changeTaskDate(moved.taskId, moved.previousDate, originalMove = moved)
    }

    private suspend fun changeTaskDate(id: Long, date: LocalDate?, originalMove: MovedTask? = null): MovedTask? {
        val moved = database.withTransaction {
            val task = taskDao.getTask(id) ?: return@withTransaction null
            if (task.date == date || (originalMove != null && task.date != originalMove.newDate)) {
                return@withTransaction null
            }
            taskDao.setDate(id, date)
            task.copy(date = date) to MovedTask(id, previousDate = task.date, newDate = date)
        } ?: return null
        reminders.update(moved.first)
        return moved.second
    }

    /** Меняет время, сохраняя день и правило напоминания. Для задачи без даты ставит сегодняшний день. */
    suspend fun changeTaskTime(id: Long, time: LocalTime?, today: LocalDate = LocalDate.now()): Boolean {
        val updated = database.withTransaction {
            val task = taskDao.getTask(id) ?: return@withTransaction null
            if (task.time == time) return@withTransaction null
            val date = task.date ?: today
            val reminder = task.reminderMinutesBefore
            val adjusted = reminderOffsetForTime(time, reminder)
            taskDao.setDateAndTime(id, date, time, adjusted)
            task.copy(date = date, time = time, reminderMinutesBefore = adjusted)
        } ?: return false
        reminders.update(updated)
        return true
    }

    /** Делает активную независимую копию, включая подзадачи и вложения. */
    suspend fun copyTask(id: Long, today: LocalDate = LocalDate.now(), now: Instant = Instant.now()): Long? {
        val copy = database.withTransaction {
            val source = taskDao.getTask(id) ?: return@withTransaction null
            insertTaskCopy(
                source,
                source.copy(
                    id = 0, date = source.date?.coerceAtLeast(today), isDone = false,
                    completedAt = null, createdAt = now, repeatedFromId = null
                )
            )
        } ?: return null
        reminders.update(copy)
        return copy.id
    }

    /**
     * Удаляет задачу вместе с подзадачами и будильником. Возвращает всё, что нужно для [restoreTask];
     * null — задачи уже не было.
     */
    suspend fun deleteTask(id: Long): DeletedTask? = deleteTasks(setOf(id)).singleOrNull()

    suspend fun deleteTasks(ids: Set<Long>, withRepeatSeries: Boolean = false): List<DeletedTask> {
        val deleted = database.withTransaction {
            val taskIds = if (withRepeatSeries) repeatSeriesIds(ids) else ids
            val snapshots = taskIds.mapNotNull { id ->
                val task = taskDao.getTask(id) ?: return@mapNotNull null
                DeletedTask(task, taskDao.getSubtasks(id), attachmentDao.getForTask(id), taskDao.getRepeatCopyIds(id))
            }
            snapshots.forEach { taskDao.deleteTask(it.task.id) }
            snapshots
        }
        deleted.forEach { reminders.cancel(it.task.id) }
        return deleted
    }

    private suspend fun repeatSeriesIds(ids: Set<Long>): Set<Long> {
        val pending = ArrayDeque(ids)
        val visited = mutableSetOf<Long>()
        while (pending.isNotEmpty()) {
            val id = pending.removeFirst()
            if (!visited.add(id)) continue
            taskDao.getTask(id)?.repeatedFromId?.let(pending::addLast)
            pending.addAll(taskDao.getRepeatCopyIds(id))
        }
        return visited
    }

    /** Возвращает удалённую задачу как была: с тем же id, подзадачами, связью с копиями повтора и будильником. */
    suspend fun restoreTask(deleted: DeletedTask) = restoreTasks(listOf(deleted))

    suspend fun restoreTasks(deleted: List<DeletedTask>) {
        database.withTransaction {
            deleted.forEach { snapshot ->
                taskDao.insertTask(snapshot.task.copy(repeatedFromId = null))
                if (snapshot.subtasks.isNotEmpty()) taskDao.insertSubtasks(snapshot.subtasks)
                if (snapshot.attachments.isNotEmpty()) attachmentDao.insertAll(snapshot.attachments)
            }
            deleted.forEach { snapshot ->
                val parent = snapshot.task.repeatedFromId
                if (parent != null && taskDao.getTask(parent) != null) {
                    taskDao.setRepeatedFrom(listOf(snapshot.task.id), parent)
                }
                if (snapshot.repeatCopyIds.isNotEmpty()) {
                    taskDao.setRepeatedFrom(snapshot.repeatCopyIds, snapshot.task.id)
                }
            }
        }
        deleted.forEach { reminders.update(it.task) }
    }

    // Вложения (схема 7)

    private val attachmentDao get() = database.attachmentDao()

    fun observeAttachments(taskId: Long): Flow<List<AttachmentEntity>> = attachmentDao.observeForTask(taskId)

    /** Вложение в конец списка задачи. Файл уже лежит у приложения ([StoredFile]). */
    suspend fun addAttachment(taskId: Long, file: StoredFile, now: Instant = Instant.now()): Long = database.withTransaction {
        attachmentDao.insert(
            AttachmentEntity(
                taskId = taskId,
                kind = file.kind,
                fileName = file.fileName,
                displayName = file.displayName,
                mimeType = file.mimeType,
                size = file.size,
                durationMs = file.durationMs,
                createdAt = now,
                position = attachmentDao.nextPosition(taskId)
            )
        )
    }

    /** Удаляет вложение; файл остаётся до следующего запуска — для «Отменить». */
    suspend fun deleteAttachment(id: Long): AttachmentEntity? = database.withTransaction {
        val attachment = attachmentDao.get(id) ?: return@withTransaction null
        attachmentDao.delete(id)
        attachment
    }

    suspend fun restoreAttachment(attachment: AttachmentEntity) {
        attachmentDao.insert(attachment)
    }

    /** Файлы, на которые есть строки: остальные в папке вложений можно удалять. */
    suspend fun attachmentFileNames(): Set<String> = attachmentDao.allFileNames().toSet()

    suspend fun setSubtaskDone(id: Long, isDone: Boolean) = taskDao.setSubtaskDone(id, isDone)

    /** Новая неотмеченная подзадача в конце списка. Возвращает её id. */
    suspend fun addSubtask(taskId: Long, title: String): Long = database.withTransaction {
        taskDao.insertSubtask(SubtaskEntity(taskId = taskId, title = title, position = taskDao.nextSubtaskPosition(taskId)))
    }

    suspend fun renameSubtask(id: Long, title: String) = taskDao.renameSubtask(id, title)

    suspend fun deleteSubtask(id: Long) = taskDao.deleteSubtask(id)

    /**
     * Подзадачи из карточки задачи целиком, по «Сохранить» (с 23.11.2026): в базе станет ровно [rows] в этом порядке.
     * Строки без id добавляются, с id — обновляются, подзадачи задачи, которых нет в [rows], удаляются.
     */
    suspend fun saveSubtasks(taskId: Long, rows: List<EditedSubtask>) = database.withTransaction {
        val kept = rows.mapNotNull { it.id }.toSet()
        taskDao.getSubtasks(taskId).filter { it.id !in kept }.forEach { taskDao.deleteSubtask(it.id) }
        rows.forEachIndexed { position, row ->
            if (row.id == null) {
                taskDao.insertSubtask(SubtaskEntity(taskId = taskId, title = row.title, isDone = row.isDone, position = position))
            } else {
                taskDao.updateSubtask(row.id, row.title, row.isDone, position)
            }
        }
    }

    /** Подзадачи задачи по порядку. */
    suspend fun getSubtasks(taskId: Long): List<SubtaskEntity> = taskDao.getSubtasks(taskId)

    /** Задачи на дату, включая выполненные. */
    fun observeTasksOn(date: LocalDate): Flow<List<TaskWithDetails>> = taskDao.observeTasksOn(date)

    /** Выполненные задачи на [today] и все, выполненные сегодня по часам телефона ([zone]). Свежие сверху. */
    fun observeDoneToday(today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Flow<List<TaskWithDetails>> =
        taskDao.observeDoneToday(
            today,
            today.atStartOfDay(zone).toInstant(),
            today.plusDays(1).atStartOfDay(zone).toInstant()
        )

    /**
     * Невыполненные задачи в диапазоне дат. Задачи из [keepIds] остаются в списке, даже если их выполнили.
     * Для открытых диапазонов («Просроченные», «Потом») границей служат `LocalDate.MIN` и `LocalDate.MAX`:
     * в базе это просто очень большие числа дней.
     */
    fun observeOpenTasksBetween(
        dates: ClosedRange<LocalDate>,
        keepIds: Set<Long> = emptySet()
    ): Flow<List<TaskWithDetails>> =
        taskDao.observeOpenTasksBetween(dates.start, dates.endInclusive, keepIds.toList())

    /** Невыполненные задачи без даты, новые сверху. [keepIds] — как в [observeOpenTasksBetween]. */
    fun observeOpenTasksWithoutDate(keepIds: Set<Long> = emptySet()): Flow<List<TaskWithDetails>> =
        taskDao.observeOpenTasksWithoutDate(keepIds.toList())

    /** Последние [limit] выполненных задач, свежие сверху, и задачи из [keepIds], даже если с них сняли отметку. */
    fun observeDoneTasks(limit: Int, keepIds: Set<Long> = emptySet()): Flow<List<TaskWithDetails>> =
        taskDao.observeDoneTasks(limit, keepIds.toList())

    /** Сколько всего выполненных задач: по нему экран решает, показывать ли «Показать ещё». */
    fun observeDoneCount(): Flow<Int> = taskDao.observeDoneCount()

    /** Выполненные задачи для статистики. */
    fun observeCompletedTasks(): Flow<List<CompletedTask>> = taskDao.observeCompletedTasks()

    /** Все задачи с названиями подзадач — для поиска. */
    fun observeSearchableTasks(): Flow<List<SearchableTask>> = taskDao.observeSearchableTasks()

    /** Точки календаря за дни с [from] по [to], вместе с будущими повторами (считая от [today]). */
    fun observeCalendarMarks(from: LocalDate, to: LocalDate, today: LocalDate): Flow<Map<LocalDate, DayMarks>> =
        combine(taskDao.observeCalendarMarks(from, to), taskDao.observeOpenRepeatingTasks()) { tasks, repeating ->
            val repeats = repeating.flatMap { details ->
                repeatDates(details.task.repeat, details.task.date!!, from, to, today)
                    .map { date -> CalendarTaskMark(date, isDone = false, categoryColorIndex = details.categoryColorIndex) }
            }
            calendarMarks(tasks + repeats)
        }

    /** Будущие повторы на день [date]: задачи, чей повтор придётся на этот день (считая от [today]). */
    fun observeRepeatsOn(date: LocalDate, today: LocalDate): Flow<List<TaskWithDetails>> =
        taskDao.observeOpenRepeatingTasks().map { repeating ->
            repeating.filter { details -> date in repeatDates(details.task.repeat, details.task.date!!, date, date, today) }
        }

    /** Число невыполненных задач по группам главного экрана для дня [today]. */
    fun observeGroupCounts(today: LocalDate): Flow<GroupCounts> {
        val ranges = GroupRanges.of(today)
        return taskDao.observeGroupCounts(
            today = today,
            tomorrow = ranges.tomorrow,
            weekStart = ranges.thisWeek.start,
            weekEnd = ranges.thisWeek.endInclusive,
            monthStart = ranges.thisMonth.start,
            monthEnd = ranges.thisMonth.endInclusive,
            laterFrom = ranges.laterFrom
        )
    }

    /** Названия первых [limit] просроченных задач. */
    fun observeOverdueTitles(today: LocalDate, limit: Int): Flow<List<String>> =
        taskDao.observeOverdueTitles(today, limit)

    /**
     * Ставит или снимает отметку выполнения.
     * Выполненная повторяющаяся задача остаётся выполненной, а рядом создаётся копия на следующую дату
     * с неотмеченными подзадачами. Если отметку снять, эта копия удаляется, пока её саму не выполнили.
     */
    suspend fun toggleDone(taskId: Long, today: LocalDate = LocalDate.now(), now: Instant = Instant.now()) =
        changeCompletion(taskId, today, now, finishRepeat = false)

    /** Завершает текущую задачу без следующей копии. «Вернуть» снова делает её активной с тем же правилом. */
    suspend fun finishRecurringTask(taskId: Long, now: Instant = Instant.now()) =
        changeCompletion(taskId, LocalDate.now(), now, finishRepeat = true)

    private suspend fun changeCompletion(taskId: Long, today: LocalDate, now: Instant, finishRepeat: Boolean) {
        // Будильники трогаем после транзакции, когда изменения уже в базе
        val remindersToUpdate = mutableListOf<TaskEntity>()
        val remindersToCancel = mutableListOf<Long>()
        database.withTransaction {
            val task = taskDao.getTask(taskId) ?: return@withTransaction
            if (finishRepeat && (task.isDone || task.repeat.unit == RepeatUnit.None)) return@withTransaction
            if (task.isDone) {
                taskDao.setDone(taskId, isDone = false, completedAt = null)
                remindersToCancel += taskDao.getOpenRepeatIds(taskId)
                taskDao.deleteOpenRepeatsOf(taskId)
                remindersToUpdate += task.copy(isDone = false, completedAt = null)
                return@withTransaction
            }
            taskDao.setDone(taskId, isDone = true, completedAt = now)
            remindersToCancel += taskId
            if (finishRepeat) return@withTransaction
            val nextDate = task.date?.let { task.repeat.nextOccurrence(after = it, notBefore = today) }
                ?: return@withTransaction
            val copy = task.copy(
                id = 0,
                date = nextDate,
                isDone = false,
                completedAt = null,
                createdAt = now,
                repeatedFromId = task.id
            )
            remindersToUpdate += insertTaskCopy(task, copy)
        }
        remindersToCancel.forEach(reminders::cancel)
        remindersToUpdate.forEach(reminders::update)
    }

    private suspend fun insertTaskCopy(source: TaskEntity, copy: TaskEntity): TaskEntity {
        val copyId = taskDao.insertTask(copy)
        val subtasks = taskDao.getSubtasks(source.id)
        if (subtasks.isNotEmpty()) {
            taskDao.insertSubtasks(subtasks.map { it.copy(id = 0, taskId = copyId, isDone = false) })
        }
        val attachments = attachmentDao.getForTask(source.id)
        if (attachments.isNotEmpty()) {
            attachmentDao.insertAll(attachments.map { it.copy(id = 0, taskId = copyId) })
        }
        return copy.copy(id = copyId)
    }

    /**
     * Ставит будильники всех будущих напоминаний заново: при запуске приложения, после перезагрузки,
     * смены времени или часового пояса.
     */
    /** Снимает будильники и уведомления всех задач — перед переносом с заменой. */
    suspend fun cancelAllReminders() {
        database.taskDao().getAllTaskIds().forEach(reminders::cancel)
    }

    suspend fun rescheduleAllReminders(today: LocalDate = LocalDate.now()) {
        taskDao.getUpcomingReminders(today).forEach(reminders::update)
    }
}

/** Удалённая задача со всем, что нужно, чтобы вернуть её кнопкой «Отменить». */
data class DeletedTask(
    val task: TaskEntity,
    val subtasks: List<SubtaskEntity>,
    /** Строки вложений; файлы при удалении задачи остаются до следующего запуска — «Отменить» их вернёт. */
    val attachments: List<AttachmentEntity> = emptyList(),
    /** Копии повтора, созданные из этой задачи: при удалении их связь обнуляется, при отмене возвращается. */
    val repeatCopyIds: List<Long>
)

/** Перенесённая задача: прежняя дата нужна, чтобы вернуть её кнопкой «Отменить». */
data class MovedTask(
    val taskId: Long,
    val previousDate: LocalDate?,
    val newDate: LocalDate?
)

/** Удалённая категория и задачи, которые в ней были, — чтобы вернуть всё кнопкой «Отменить». */
data class DeletedCategory(val category: CategoryEntity, val taskIds: List<Long>)

/** Удалённый уровень важности и задачи, у которых он был: для «Отменить». */
data class DeletedPriorityLevel(val level: PriorityLevelEntity, val taskIds: List<Long>)

/** Подзадача для [TaskRepository.saveSubtasks]: [id] null — новая. */
data class EditedSubtask(val id: Long?, val title: String, val isDone: Boolean)
