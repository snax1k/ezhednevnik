package com.snax1k.chekki.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.snax1k.chekki.data.db.AttachmentKind
import com.snax1k.chekki.data.db.CategoryIcon
import com.snax1k.chekki.data.db.ChekkiDatabase
import com.snax1k.chekki.data.db.GroupCounts
import com.snax1k.chekki.data.db.InitialDataCallback
import com.snax1k.chekki.data.db.RepeatRule
import com.snax1k.chekki.data.db.RepeatUnit
import com.snax1k.chekki.data.db.TaskEntity
import com.snax1k.chekki.data.db.PriorityLevels
import com.snax1k.chekki.reminders.ReminderScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * Проверка базы на устройстве: база в памяти с начальными данными отладочной сборки.
 * «Сегодня» — четверг 22 октября 2026: завтра 23.10, неделя 24–25.10, месяц 26–31.10, потом с 1.11.
 */
@RunWith(AndroidJUnit4::class)
class TaskRepositoryTest {

    private val today = LocalDate.of(2026, 10, 22)
    private lateinit var database: ChekkiDatabase
    private lateinit var repository: TaskRepository

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, ChekkiDatabase::class.java)
            .addCallback(InitialDataCallback(today = { today }))
            .build()
        repository = TaskRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun категорииСоздаютсяВместеСБазой() {
        val names = database.openHelper.readableDatabase
            .query("SELECT name FROM categories ORDER BY position")
            .use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }
        assertEquals(listOf("Работа", "Личное", "Дом", "Здоровье", "Учёба", "Финансы"), names)
    }

    @Test
    fun задачиНаСегодняИдутПоПриоритетуПотомПоВремениАВесьДеньВКонце() {
        runBlocking {
            val tasks = repository.observeTasksOn(today).first()
            assertEquals(
                listOf(
                    // Высокий, средний, низкий, без приоритета; внутри — по времени, «на весь день» в конце
                    "Созвон с командой", "Оплатить коммуналку", "Отправить отчёт за квартал", "Прочитать 30 страниц",
                    "Утренняя пробежка", "Купить продукты", "Позвонить маме", "Полить цветы"
                ),
                tasks.map { it.task.title }
            )
            assertEquals(1, tasks.count { it.task.isDone })
            val shopping = tasks.single { it.task.title == "Купить продукты" }
            assertEquals(2, shopping.subtasksDone)
            assertEquals(5, shopping.subtasksTotal)
            assertEquals("Дом", shopping.categoryName)
            assertEquals(2, shopping.categoryColorIndex)
        }
    }

    @Test
    fun счётчикиГрупп() {
        runBlocking {
            assertEquals(
                GroupCounts(noDate = 3, overdue = 3, tomorrow = 3, thisWeek = 1, thisMonth = 1, later = 4),
                repository.observeGroupCounts(today).first()
            )
        }
    }

    @Test
    fun просроченныеПоПриоритетуПотомСамыеСтарыеСверху() {
        runBlocking {
            // «Оплатить интернет» — с высоким приоритетом, поэтому выше более старой задачи
            assertEquals(
                listOf("Оплатить интернет", "Вернуть книгу в библиотеку"),
                repository.observeOverdueTitles(today, limit = 2).first()
            )
        }
    }

    @Test
    fun задачиНаЗавтраИдутПоВремени() {
        runBlocking {
            val tomorrow = today.plusDays(1)
            assertEquals(
                listOf("Утренняя пробежка", "Стоматолог", "Забрать посылку"),
                repository.observeOpenTasksBetween(tomorrow..tomorrow).first().map { it.task.title }
            )
        }
    }

    @Test
    fun отмеченнаяНаЭкранеЗадачаОстаётсяВСпискеПокаЕёДержат() {
        runBlocking {
            val tomorrow = today.plusDays(1)
            val dentist = repository.observeOpenTasksBetween(tomorrow..tomorrow).first()
                .single { it.task.title == "Стоматолог" }
            repository.toggleDone(dentist.task.id, today = today)

            val kept = repository.observeOpenTasksBetween(tomorrow..tomorrow, keepIds = setOf(dentist.task.id)).first()
            assertTrue(kept.single { it.task.id == dentist.task.id }.task.isDone)
            val fresh = repository.observeOpenTasksBetween(tomorrow..tomorrow).first()
            assertTrue(fresh.none { it.task.id == dentist.task.id })
        }
    }

    @Test
    fun просроченныеИПотомБерутсяОткрытымиДиапазонами() {
        runBlocking {
            assertEquals(
                listOf("Оплатить интернет", "Вернуть книгу в библиотеку", "Записаться к врачу"),
                repository.observeOpenTasksBetween(LocalDate.MIN..today.minusDays(1)).first().map { it.task.title }
            )
            assertEquals(
                // «Продлить страховку» — с приоритетом, поэтому первой, хотя позже остальных
                listOf("Продлить страховку", "Поменять масло в машине", "Сдать показания счётчиков", "Забронировать отель на отпуск"),
                repository.observeOpenTasksBetween(GroupRanges.of(today).laterFrom..LocalDate.MAX).first().map { it.task.title }
            )
        }
    }

    @Test
    fun выполненноеСвежееСверхуИСОграничением() {
        runBlocking {
            // Из тестовых задач выполнены две: пробежка и резюме, резюме создано позже
            assertEquals(2, repository.observeDoneCount().first())
            assertEquals(
                listOf("Отправить резюме", "Утренняя пробежка"),
                repository.observeDoneTasks(limit = 10).first().map { it.task.title }
            )
            assertEquals(listOf("Отправить резюме"), repository.observeDoneTasks(limit = 1).first().map { it.task.title })
        }
    }

    @Test
    fun снятаяНаЭкранеВыполненногоЗадачаОстаётсяВСписке() {
        runBlocking {
            val resume = repository.observeDoneTasks(limit = 1).first().single()
            repository.toggleDone(resume.task.id, today = today)

            assertEquals(1, repository.observeDoneCount().first())
            val kept = repository.observeDoneTasks(limit = 1, keepIds = setOf(resume.task.id)).first()
            // Вернувшаяся в работу задача не вытесняет выполненные из первой страницы
            assertEquals(listOf("Утренняя пробежка", "Отправить резюме"), kept.map { it.task.title })
            assertFalse(kept.single { it.task.id == resume.task.id }.task.isDone)
        }
    }

    @Test
    fun задачиБезДатыНовыеСверху() {
        runBlocking {
            assertEquals(
                listOf("Записаться на курсы английского", "Выбрать подарок Ане", "Разобрать антресоль"),
                repository.observeOpenTasksWithoutDate().first().map { it.task.title }
            )
        }
    }

    @Test
    fun выполнениеПовтораСоздаётКопиюАСнятиеОтметкиЕёУбирает() {
        runBlocking {
            val call = repository.observeTasksOn(today).first().single { it.task.title == "Позвонить маме" }

            repository.toggleDone(call.task.id, today = today)
            assertTrue(repository.observeTasksOn(today).first().single { it.task.id == call.task.id }.task.isDone)
            val copy = repository.observeTasksOn(today.plusWeeks(1)).first().single { it.task.title == "Позвонить маме" }
            assertFalse(copy.task.isDone)
            assertEquals(call.task.id, copy.task.repeatedFromId)

            repository.toggleDone(call.task.id, today = today)
            assertFalse(repository.observeTasksOn(today).first().single { it.task.id == call.task.id }.task.isDone)
            assertTrue(repository.observeTasksOn(today.plusWeeks(1)).first().none { it.task.title == "Позвонить маме" })
        }
    }

    @Test
    fun копияПовтораПолучаетНеотмеченныеПодзадачи() {
        runBlocking {
            val report = repository.observeTasksOn(today).first().single { it.task.title == "Отправить отчёт за квартал" }
            repository.toggleDone(report.task.id, today = today)
            val copy = repository.observeTasksOn(today.plusMonths(3)).first()
                .single { it.task.title == "Отправить отчёт за квартал" }
            assertEquals(0, copy.subtasksDone)
            assertEquals(3, copy.subtasksTotal)
        }
    }

    @Test
    fun обычнаяЗадачаВыполняетсяБезКопии() {
        runBlocking {
            val before = countTasks()
            val shopping = repository.observeTasksOn(today).first().single { it.task.title == "Купить продукты" }
            repository.toggleDone(shopping.task.id, today = today)
            assertTrue(repository.observeTasksOn(today).first().single { it.task.id == shopping.task.id }.task.isDone)
            assertEquals(before, countTasks())
            // Счётчик «Сегодня» на главном считается по списку дня, а группы — только по невыполненным
            assertEquals(3, repository.observeGroupCounts(today).first().overdue)
        }
    }

    @Test
    fun категорииПриходятВПорядкеСписка() {
        runBlocking {
            val categories = repository.observeCategories().first()
            assertEquals(listOf("Работа", "Личное", "Дом", "Здоровье", "Учёба", "Финансы"), categories.map { it.name })
            assertEquals((0..5).toList(), categories.map { it.colorIndex })
        }
    }

    @Test
    fun новаяЗадачаПоявляетсяВСпискеДняИВСчётчиках() {
        runBlocking {
            val countsBefore = repository.observeGroupCounts(today).first()
            val workId = repository.observeCategories().first().first { it.name == "Работа" }.id

            repository.addTask(
                title = "Купить подарок",
                note = "Что-нибудь к чаю",
                date = today,
                time = null,
                categoryId = workId,
                priority = PriorityLevels.HIGH
            )
            repository.addTask(
                title = "Разобрать почту",
                note = "",
                date = null,
                time = null,
                categoryId = null,
                priority = PriorityLevels.NONE
            )

            val added = repository.observeTasksOn(today).first().first { it.task.title == "Купить подарок" }
            assertEquals("Купить подарок", added.task.title)
            assertEquals("Что-нибудь к чаю", added.task.note)
            assertEquals(null, added.task.time)
            assertEquals("Работа", added.categoryName)
            assertEquals(PriorityLevels.HIGH, added.task.priority)
            assertEquals(countsBefore.noDate + 1, repository.observeGroupCounts(today).first().noDate)
        }
    }

    @Test
    fun задачаСоВременемВстаётВСписокПоВремени() {
        runBlocking {
            repository.addTask(
                title = "Обед с Олей",
                note = "",
                date = today,
                time = LocalTime.of(12, 0),
                categoryId = null,
                priority = PriorityLevels.NONE
            )
            val titles = repository.observeTasksOn(today).first().map { it.task.title }
            // Среди задач без приоритета — между пробежкой в 07:30 и продуктами в 18:00
            assertEquals(titles.indexOf("Утренняя пробежка") + 1, titles.indexOf("Обед с Олей"))
            assertEquals(titles.indexOf("Обед с Олей") + 1, titles.indexOf("Купить продукты"))
        }
    }

    @Test
    fun новаяЗадачаСохраняетсяСПодзадачамиПоПорядку() {
        runBlocking {
            val taskId = repository.addTask(
                title = "Собрать рюкзак",
                note = "",
                date = today,
                time = null,
                categoryId = null,
                priority = PriorityLevels.NONE,
                subtasks = listOf("Палатка", "Спальник", "Фонарик")
            )
            val added = repository.observeTasksOn(today).first().single { it.task.id == taskId }
            assertEquals(0, added.subtasksDone)
            assertEquals(3, added.subtasksTotal)
            val titles = database.openHelper.readableDatabase
                .query("SELECT title FROM subtasks WHERE task_id = $taskId ORDER BY position")
                .use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }
            assertEquals(listOf("Палатка", "Спальник", "Фонарик"), titles)
        }
    }

    @Test
    fun новаяПовторяющаясяЗадачаСНапоминаниемРаботаетКакОстальные() {
        runBlocking {
            val weekly = RepeatRule(RepeatUnit.Week, every = 1, weekdays = 0)
            val taskId = repository.addTask(
                title = "Тренировка",
                note = "",
                date = today,
                time = LocalTime.of(20, 0),
                categoryId = null,
                priority = PriorityLevels.NONE,
                repeat = weekly,
                reminderMinutesBefore = 30
            )
            val added = repository.observeTasksOn(today).first().single { it.task.id == taskId }
            assertEquals(weekly, added.task.repeat)
            assertEquals(30, added.task.reminderMinutesBefore)

            // Выполнение создаёт копию через неделю с тем же повтором и напоминанием
            repository.toggleDone(taskId, today = today)
            val copy = repository.observeTasksOn(today.plusWeeks(1)).first().single { it.task.title == "Тренировка" }
            assertEquals(weekly, copy.task.repeat)
            assertEquals(30, copy.task.reminderMinutesBefore)
        }
    }

    @Test
    fun подзадачиИзКарточкиСохраняютсяЦеликом() {
        runBlocking {
            val taskId = repository.addTask(
                title = "Поход",
                note = "",
                date = today,
                time = null,
                categoryId = null,
                priority = PriorityLevels.NONE,
                subtasks = listOf("Палатка", "Спальник", "Фонарик")
            )
            val (tent, bag, _) = repository.getSubtasks(taskId)
            // Палатку переименовали и отметили, спальник оставили, фонарик удалили, добавили котелок
            repository.saveSubtasks(
                taskId,
                listOf(
                    EditedSubtask(tent.id, "Палатка двухместная", isDone = true),
                    EditedSubtask(bag.id, "Спальник", isDone = false),
                    EditedSubtask(null, "Котелок", isDone = false)
                )
            )
            val after = repository.getSubtasks(taskId)
            assertEquals(listOf("Палатка двухместная", "Спальник", "Котелок"), after.map { it.title })
            assertEquals(listOf(true, false, false), after.map { it.isDone })
            assertEquals(tent.id, after[0].id)
        }
    }

    @Test
    fun повторДоДатыПослеНеёКопийНеСоздаёт() {
        runBlocking {
            // Каждый день до завтра: выполнение сегодня создаёт копию на завтра, а выполнение завтрашней — уже нет
            val untilTomorrow = RepeatRule(RepeatUnit.Day, every = 1, weekdays = 0, until = today.plusDays(1))
            val taskId = repository.addTask(
                title = "Курс таблеток",
                note = "",
                date = today,
                time = null,
                categoryId = null,
                priority = PriorityLevels.NONE,
                repeat = untilTomorrow
            )
            repository.toggleDone(taskId, today = today)
            val copy = repository.observeTasksOn(today.plusDays(1)).first().single { it.task.title == "Курс таблеток" }
            assertEquals(untilTomorrow, copy.task.repeat)
            repository.toggleDone(copy.task.id, today = today.plusDays(1))
            assertEquals(
                emptyList<String>(),
                repository.observeTasksOn(today.plusDays(2)).first().map { it.task.title }
            )
        }
    }

    /** Записывает, какие будильники репозиторий просил поставить и снять. */
    private class RecordingScheduler : ReminderScheduler {
        val updated = mutableListOf<TaskEntity>()
        val cancelled = mutableListOf<Long>()
        override fun update(task: TaskEntity) {
            updated += task
        }
        override fun cancel(taskId: Long) {
            cancelled += taskId
        }
    }

    @Test
    fun будильникСтавитсяДляНовойЗадачи() {
        runBlocking {
            val scheduler = RecordingScheduler()
            val repository = TaskRepository(database, scheduler)
            val taskId = repository.addTask(
                title = "Тренировка",
                note = "",
                date = today,
                time = LocalTime.of(20, 0),
                categoryId = null,
                priority = PriorityLevels.NONE,
                reminderMinutesBefore = 30
            )
            val scheduled = scheduler.updated.single()
            assertEquals(taskId, scheduled.id)
            assertEquals(30, scheduled.reminderMinutesBefore)
        }
    }

    @Test
    fun выполнениеСнимаетБудильникИСтавитЕгоКопии() {
        runBlocking {
            val scheduler = RecordingScheduler()
            val repository = TaskRepository(database, scheduler)
            val call = repository.observeTasksOn(today).first().single { it.task.title == "Позвонить маме" }

            repository.toggleDone(call.task.id, today = today)
            assertEquals(listOf(call.task.id), scheduler.cancelled)
            val copy = scheduler.updated.single()
            assertEquals(call.task.id, copy.repeatedFromId)
            assertEquals(today.plusWeeks(1), copy.date)

            // Отметку сняли: будильник копии снимается, исходной задачи — ставится снова
            scheduler.updated.clear()
            scheduler.cancelled.clear()
            repository.toggleDone(call.task.id, today = today)
            assertEquals(listOf(copy.id), scheduler.cancelled)
            assertEquals(listOf(call.task.id), scheduler.updated.map { it.id })
            assertFalse(scheduler.updated.single().isDone)
        }
    }

    @Test
    fun перепланированиеБерётБудущиеНевыполненныеНапоминания() {
        runBlocking {
            val scheduler = RecordingScheduler()
            TaskRepository(database, scheduler).rescheduleAllReminders(today)
            assertEquals(
                setOf(
                    "Созвон с командой", "Отправить отчёт за квартал", "Позвонить маме",
                    "Оплатить коммуналку", "Стоматолог", "День рождения Пети"
                ),
                scheduler.updated.map { it.title }.toSet()
            )
        }
    }

    @Test
    fun изменениеЗадачиМеняетПоляИПереставляетБудильник() {
        runBlocking {
            val scheduler = RecordingScheduler()
            val repository = TaskRepository(database, scheduler)
            val run = repository.observeTasksOn(today).first().single { it.task.title == "Утренняя пробежка" }

            repository.updateTask(
                id = run.task.id,
                title = "Пробежка 5 км",
                note = "По набережной",
                date = today.plusDays(2),
                time = LocalTime.of(8, 0),
                categoryId = null,
                priority = PriorityLevels.HIGH,
                repeat = RepeatRule.None,
                reminderMinutesBefore = 15
            )
            val updated = repository.getTaskWithDetails(run.task.id)!!.task
            assertEquals("Пробежка 5 км", updated.title)
            assertEquals("По набережной", updated.note)
            assertEquals(today.plusDays(2), updated.date)
            assertEquals(LocalTime.of(8, 0), updated.time)
            assertEquals(null, updated.categoryId)
            assertEquals(PriorityLevels.HIGH, updated.priority)
            assertEquals(RepeatRule.None, updated.repeat)
            // Отметку выполнения и время выполнения изменение не трогает
            assertTrue(updated.isDone)
            assertEquals(run.task.completedAt, updated.completedAt)
            assertEquals(listOf(updated), scheduler.updated)
        }
    }

    @Test
    fun удалениеИОтменаВозвращаютЗадачуЦеликом() {
        runBlocking {
            val scheduler = RecordingScheduler()
            val repository = TaskRepository(database, scheduler)
            val before = countTasks()
            val report = repository.observeTasksOn(today).first().single { it.task.title == "Отправить отчёт за квартал" }
            val subtasks = repository.observeSubtasks(report.task.id).first()

            val deleted = repository.deleteTask(report.task.id)!!
            assertEquals(before - 1, countTasks())
            assertEquals(null, repository.getTaskWithDetails(report.task.id))
            assertTrue(repository.observeSubtasks(report.task.id).first().isEmpty())
            assertEquals(listOf(report.task.id), scheduler.cancelled)

            repository.restoreTask(deleted)
            assertEquals(before, countTasks())
            assertEquals(report, repository.getTaskWithDetails(report.task.id))
            assertEquals(subtasks, repository.observeSubtasks(report.task.id).first())
            assertEquals(listOf(report.task.id), scheduler.updated.map { it.id })
        }
    }

    private fun storedFile(name: String, kind: AttachmentKind = AttachmentKind.Photo) =
        StoredFile(fileName = name, displayName = name, mimeType = "image/jpeg", size = 100, durationMs = null, kind = kind)

    @Test
    fun вложенияДобавляютсяВКонецУдаляютсяИВозвращаются() {
        runBlocking {
            val call = repository.observeTasksOn(today).first().single { it.task.title == "Позвонить маме" }
            repository.addAttachment(call.task.id, storedFile("a.jpg"))
            repository.addAttachment(call.task.id, storedFile("b.m4a", AttachmentKind.Audio))
            val attachments = repository.observeAttachments(call.task.id).first()
            assertEquals(listOf("a.jpg", "b.m4a"), attachments.map { it.fileName })
            assertEquals(listOf(0, 1), attachments.map { it.position })
            assertEquals(2, repository.getTaskWithDetails(call.task.id)!!.attachmentsTotal)

            val deleted = repository.deleteAttachment(attachments.first().id)!!
            assertEquals(listOf("b.m4a"), repository.observeAttachments(call.task.id).first().map { it.fileName })
            assertEquals(setOf("b.m4a"), repository.attachmentFileNames())

            repository.restoreAttachment(deleted)
            assertEquals(attachments, repository.observeAttachments(call.task.id).first())
        }
    }

    @Test
    fun отменаУдаленияЗадачиВозвращаетВложения() {
        runBlocking {
            val report = repository.observeTasksOn(today).first().single { it.task.title == "Отправить отчёт за квартал" }
            repository.addAttachment(report.task.id, storedFile("report.pdf", AttachmentKind.Document))
            val attachments = repository.observeAttachments(report.task.id).first()

            val deleted = repository.deleteTask(report.task.id)!!
            assertTrue(repository.attachmentFileNames().isEmpty())

            repository.restoreTask(deleted)
            assertEquals(attachments, repository.observeAttachments(report.task.id).first())
        }
    }

    @Test
    fun копияПовтораПолучаетВложенияНаТеЖеФайлы() {
        runBlocking {
            val call = repository.observeTasksOn(today).first().single { it.task.title == "Позвонить маме" }
            repository.addAttachment(call.task.id, storedFile("a.jpg"))
            repository.toggleDone(call.task.id, today = today)
            val copy = repository.observeTasksOn(today.plusWeeks(1)).first().single { it.task.title == "Позвонить маме" }
            assertEquals(1, copy.attachmentsTotal)
            assertEquals(listOf("a.jpg"), repository.observeAttachments(copy.task.id).first().map { it.fileName })

            // Сняли отметку — копия удалилась, а файл всё ещё нужен исходной задаче
            repository.toggleDone(call.task.id, today = today)
            assertEquals(setOf("a.jpg"), repository.attachmentFileNames())
        }
    }

    @Test
    fun отменаУдаленияВозвращаетСвязьСКопиейПовтора() {
        runBlocking {
            // У выполненной пробежки уже есть копия на завтра
            val run = repository.observeTasksOn(today).first().single { it.task.title == "Утренняя пробежка" }
            val copy = repository.observeTasksOn(today.plusDays(1)).first().single { it.task.title == "Утренняя пробежка" }
            assertEquals(run.task.id, copy.task.repeatedFromId)

            val deleted = repository.deleteTask(run.task.id)!!
            assertEquals(null, repository.getTaskWithDetails(copy.task.id)!!.task.repeatedFromId)

            repository.restoreTask(deleted)
            assertEquals(run.task.id, repository.getTaskWithDetails(copy.task.id)!!.task.repeatedFromId)
        }
    }

    @Test
    fun подзадачуМожноОтметить() {
        runBlocking {
            val shopping = repository.observeTasksOn(today).first().single { it.task.title == "Купить продукты" }
            val eggs = repository.observeSubtasks(shopping.task.id).first().single { it.title == "Яйца" }

            repository.setSubtaskDone(eggs.id, isDone = true)
            assertTrue(repository.observeSubtasks(shopping.task.id).first().single { it.id == eggs.id }.isDone)
            assertEquals(3, repository.getTaskWithDetails(shopping.task.id)!!.subtasksDone)
        }
    }

    @Test
    fun подзадачиДобавляютсяВКонецПереименовываютсяИУдаляются() {
        runBlocking {
            val shopping = repository.observeTasksOn(today).first().single { it.task.title == "Купить продукты" }
            val taskId = shopping.task.id

            val sourCream = repository.addSubtask(taskId, "Сметана")
            assertEquals(
                listOf("Молоко", "Хлеб", "Яйца", "Сыр", "Яблоки", "Сметана"),
                repository.observeSubtasks(taskId).first().map { it.title }
            )
            assertFalse(repository.observeSubtasks(taskId).first().last().isDone)

            repository.renameSubtask(sourCream, "Сметана 20%")
            val cheese = repository.observeSubtasks(taskId).first().single { it.title == "Сыр" }
            repository.deleteSubtask(cheese.id)
            assertEquals(
                listOf("Молоко", "Хлеб", "Яйца", "Яблоки", "Сметана 20%"),
                repository.observeSubtasks(taskId).first().map { it.title }
            )
            // После удаления новая подзадача всё равно встаёт в конец
            repository.addSubtask(taskId, "Укроп")
            assertEquals("Укроп", repository.observeSubtasks(taskId).first().last().title)
            assertEquals(6, repository.getTaskWithDetails(taskId)!!.subtasksTotal)
        }
    }

    @Test
    fun перваяПодзадачаУЗадачиБезПодзадач() {
        runBlocking {
            val mom = repository.observeTasksOn(today).first().single { it.task.title == "Позвонить маме" }
            repository.addSubtask(mom.task.id, "Спросить про выходные")
            val subtasks = repository.observeSubtasks(mom.task.id).first()
            assertEquals(listOf("Спросить про выходные"), subtasks.map { it.title })
            assertEquals(0, subtasks.single().position)
        }
    }

    @Test
    fun переносЗадачиМеняетТолькоДатуИПереставляетБудильник() {
        runBlocking {
            val scheduler = RecordingScheduler()
            val repository = TaskRepository(database, scheduler)
            val call = repository.observeTasksOn(today).first().single { it.task.title == "Позвонить маме" }

            val moved = repository.moveTask(call.task.id, today.plusDays(1), today)!!
            assertEquals(today, moved.previousDate)
            val updated = repository.getTaskWithDetails(call.task.id)!!.task
            assertEquals(today.plusDays(1), updated.date)
            // Время, повтор и напоминание остаются как были
            assertEquals(call.task.time, updated.time)
            assertEquals(call.task.repeat, updated.repeat)
            assertEquals(call.task.reminderMinutesBefore, updated.reminderMinutesBefore)
            assertEquals(listOf(updated), scheduler.updated)

            // «Отменить» возвращает прежнюю дату
            repository.undoTaskMove(moved)
            assertEquals(today, repository.getTaskWithDetails(call.task.id)!!.task.date)
        }
    }

    @Test
    fun задачуБезДатыМожноОтложитьИВернутьБезДаты() {
        runBlocking {
            val shelf = repository.observeOpenTasksWithoutDate().first().single { it.task.title == "Разобрать антресоль" }
            val moved = repository.moveTask(shelf.task.id, today.plusDays(1), today)!!
            assertEquals(null, moved.previousDate)
            assertTrue(repository.observeOpenTasksWithoutDate().first().none { it.task.id == shelf.task.id })

            repository.undoTaskMove(moved)
            assertTrue(repository.observeOpenTasksWithoutDate().first().any { it.task.id == shelf.task.id })
        }
    }

    @Test
    fun переносВПрошлоеЗапрещёнНоОтменаВосстанавливаетПрежнююДату() = runBlocking {
        val overdue = repository.observeOpenTasksBetween(LocalDate.MIN..today.minusDays(1)).first().first().task
        assertEquals(null, repository.moveTask(overdue.id, today.minusDays(1), today))
        assertEquals(overdue.date, repository.getTaskWithDetails(overdue.id)!!.task.date)
        val moved = repository.moveTask(overdue.id, today, today)!!
        assertEquals(today, repository.getTaskWithDetails(overdue.id)!!.task.date)
        repository.undoTaskMove(moved)
        assertEquals(overdue.date, repository.getTaskWithDetails(overdue.id)!!.task.date)
    }

    @Test
    fun изменениеВремениСохраняетДатуИОбновляетНапоминание() = runBlocking {
        val scheduler = RecordingScheduler()
        val repository = TaskRepository(database, scheduler)
        val time = LocalTime.of(15, 0)
        val id = repository.addTask("Проверка времени", "", today.minusDays(1), time, null, PriorityLevels.NONE,
            reminderMinutesBefore = 15)
        assertTrue(repository.changeTaskTime(id, null, today))
        val updated = repository.getTaskWithDetails(id)!!.task
        assertEquals(today.minusDays(1), updated.date)
        assertEquals(null, updated.time)
        assertEquals(0, updated.reminderMinutesBefore)
        assertEquals(updated, scheduler.updated.last())

        val undated = repository.addTask("Проверка без даты", "", null, null, null, PriorityLevels.NONE)
        assertTrue(repository.changeTaskTime(undated, time, today))
        assertEquals(today, repository.getTaskWithDetails(undated)!!.task.date)
    }

    @Test
    fun ручнаяКопияНезависимаИСохраняетСодержимое() = runBlocking {
        val run = repository.observeTasksOn(today).first().single { it.task.title == "Утренняя пробежка" }.task
        val subtaskTitle = "Проверка копии"
        val subtaskId = repository.addSubtask(run.id, subtaskTitle)
        repository.setSubtaskDone(subtaskId, true)
        repository.addAttachment(run.id, storedFile("test-copy.jpg"))
        val copyId = repository.copyTask(run.id, today.plusDays(1))!!
        val copy = repository.getTaskWithDetails(copyId)!!.task
        assertEquals(run.title, copy.title)
        assertEquals(run.repeat, copy.repeat)
        assertEquals(run.note, copy.note)
        assertEquals(run.reminderMinutesBefore, copy.reminderMinutesBefore)
        assertEquals(today.plusDays(1), copy.date)
        assertEquals(null, copy.repeatedFromId)
        assertEquals(null, copy.completedAt)
        assertFalse(copy.isDone)
        val copiedSubtask = repository.getSubtasks(copyId).single { it.title == subtaskTitle }
        assertFalse(copiedSubtask.isDone)
        assertEquals("test-copy.jpg", repository.observeAttachments(copyId).first().single().fileName)
    }

    @Test
    fun удалениеСерииИГруппыНеТрогаетОдноимённуюЗадачу() = runBlocking {
        val run = repository.observeTasksOn(today).first().single { it.task.title == "Утренняя пробежка" }.task
        val next = repository.observeTasksOn(today.plusDays(1)).first().single { it.task.title == run.title }.task
        val independent = repository.copyTask(run.id, today)!!
        val deleted = repository.deleteTasks(setOf(next.id), withRepeatSeries = true)
        assertEquals(setOf(run.id, next.id), deleted.mapTo(mutableSetOf()) { it.task.id })
        assertTrue(repository.getTaskWithDetails(independent) != null)
        repository.restoreTasks(deleted)
        assertEquals(run.id, repository.getTaskWithDetails(next.id)!!.task.repeatedFromId)
        val bulk = repository.deleteTasks(setOf(next.id, independent))
        assertEquals(2, bulk.size)
        assertTrue(repository.getTaskWithDetails(run.id) != null)
        repository.restoreTasks(bulk)
        assertEquals(run.id, repository.getTaskWithDetails(next.id)!!.task.repeatedFromId)
        assertTrue(repository.getTaskWithDetails(independent) != null)
    }

    private fun countTasks(): Int =
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM tasks").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    /** Новая категория «Поездки» в конце списка: так счётчики не зависят от тестовых задач. */
    private fun insertTripsCategory(): Long =
        database.openHelper.writableDatabase.run {
            execSQL("INSERT INTO categories (name, color_index, icon, position, is_archived) VALUES ('Поездки', 8, 9, 10, 0)")
            query("SELECT id FROM categories WHERE name = 'Поездки'").use { cursor ->
                cursor.moveToFirst()
                cursor.getLong(0)
            }
        }

    @Test
    fun счётчикиКатегории() {
        runBlocking {
            val trips = insertTripsCategory()
            repository.addTask("Купить билеты", "", today, null, trips, PriorityLevels.NONE)
            val packed = repository.addTask("Собрать чемодан", "", today, null, trips, PriorityLevels.NONE)
            repository.addTask("Забронировать отель", "", today.plusDays(3), null, trips, PriorityLevels.NONE)
            repository.addTask("Выбрать маршрут", "", null, null, trips, PriorityLevels.NONE)
            repository.toggleDone(packed)

            val summary = repository.observeCategorySummaries(today).first().last()
            assertEquals("Поездки", summary.category.name)
            assertEquals(3, summary.openCount)
            assertEquals(2, summary.todayTotal)
            assertEquals(1, summary.todayDone)
        }
    }

    @Test
    fun задачиКатегорииПоДатеБезДатыВКонцеНовыеСверху() {
        runBlocking {
            val trips = insertTripsCategory()
            val start = Instant.parse("2026-10-20T10:00:00Z")
            repository.addTask("Старая без даты", "", null, null, trips, PriorityLevels.NONE, now = start)
            repository.addTask("Новая без даты", "", null, null, trips, PriorityLevels.NONE, now = start.plusSeconds(60))
            repository.addTask("Отель", "", today.plusDays(3), null, trips, PriorityLevels.NONE)
            repository.addTask("Билеты", "", today, LocalTime.of(18, 0), trips, PriorityLevels.NONE)
            repository.addTask("Виза", "", today.minusDays(2), null, trips, PriorityLevels.NONE)

            val titles = repository.observeOpenTasksOfCategory(trips).first().map { it.task.title }
            assertEquals(listOf("Виза", "Билеты", "Отель", "Новая без даты", "Старая без даты"), titles)
        }
    }

    @Test
    fun сначалаВысокийПриоритетПотомПоДатеИВремени() {
        runBlocking {
            // Далёкий день, чтобы не задеть другие задачи базы
            val day = today.plusYears(5)
            repository.addTask("Без приоритета утром", "", day, LocalTime.of(8, 0), null, PriorityLevels.NONE)
            repository.addTask("Низкий", "", day, LocalTime.of(9, 0), null, PriorityLevels.LOW)
            repository.addTask("Высокий вечером", "", day, LocalTime.of(20, 0), null, PriorityLevels.HIGH)
            repository.addTask("Высокий на весь день", "", day, null, null, PriorityLevels.HIGH)
            repository.addTask("Средний", "", day, LocalTime.of(12, 0), null, PriorityLevels.MEDIUM)
            repository.addTask("Высокий утром", "", day, LocalTime.of(7, 0), null, PriorityLevels.HIGH)
            repository.addTask("Завтра высокий", "", day.plusDays(1), LocalTime.of(7, 0), null, PriorityLevels.HIGH)
            val expected = listOf(
                "Высокий утром", "Высокий вечером", "Высокий на весь день", "Средний", "Низкий", "Без приоритета утром"
            )

            assertEquals(expected, repository.observeTasksOn(day).first().map { it.task.title })
            // На несколько дней приоритет важнее даты: высокий завтрашний выше среднего сегодняшнего
            assertEquals(
                expected.take(3) + "Завтра высокий" + expected.drop(3),
                repository.observeOpenTasksBetween(day..day.plusDays(1)).first().map { it.task.title }
            )
        }
    }

    @Test
    fun безДатыСначалаПоПриоритетуПотомНовыеСверху() {
        runBlocking {
            val trips = insertTripsCategory()
            val start = Instant.parse("2026-10-20T10:00:00Z")
            repository.addTask("Старая высокая", "", null, null, trips, PriorityLevels.HIGH, now = start)
            repository.addTask("Новая обычная", "", null, null, trips, PriorityLevels.NONE, now = start.plusSeconds(60))
            repository.addTask("Новая высокая", "", null, null, trips, PriorityLevels.HIGH, now = start.plusSeconds(120))
            repository.addTask("Средняя", "", null, null, trips, PriorityLevels.MEDIUM, now = start.plusSeconds(30))

            val titles = repository.observeOpenTasksWithoutDate().first()
                .filter { it.task.categoryId == trips }
                .map { it.task.title }
            assertEquals(listOf("Новая высокая", "Старая высокая", "Средняя", "Новая обычная"), titles)
        }
    }

    @Test
    fun выполненоСегодня_задачиДняИВыполненныеСегодняИзДругихДней() {
        runBlocking {
            val zone = java.time.ZoneId.systemDefault()
            val day = today.plusYears(6)
            val dayStart = day.atStartOfDay(zone).toInstant()
            val ofDay = repository.addTask("Задача дня", "", day, null, null, PriorityLevels.NONE)
            val fromPast = repository.addTask("Из прошлого", "", day.minusDays(3), null, null, PriorityLevels.NONE)
            val doneLongAgo = repository.addTask("Выполнена давно", "", day.minusDays(3), null, null, PriorityLevels.NONE)
            repository.addTask("Не выполнена", "", day, null, null, PriorityLevels.NONE)
            repository.toggleDone(ofDay, today = day, now = dayStart.plusSeconds(3600))
            repository.toggleDone(fromPast, today = day, now = dayStart.plusSeconds(7200))
            repository.toggleDone(doneLongAgo, today = day, now = dayStart.minusSeconds(3600))

            val titles = repository.observeDoneToday(day, zone).first().map { it.task.title }
            // Свежие сверху; выполненная накануне задача другого дня сюда не попадает
            assertEquals(listOf("Из прошлого", "Задача дня"), titles)
        }
    }

    @Test
    fun порядокУровнейМеняетСортировкуЗадач() {
        runBlocking {
            val day = today.plusYears(7)
            repository.addTask("Низкая", "", day, null, null, PriorityLevels.LOW)
            repository.addTask("Высокая", "", day, null, null, PriorityLevels.HIGH)
            val urgent = repository.addPriorityLevel("Срочно", 0xFFB89CFF.toInt())!!
            repository.addTask("Срочная", "", day, null, null, urgent)
            // Новый уровень встал последним: срочная — после низкой, но выше задач без приоритета
            repository.addTask("Без приоритета", "", day, null, null, PriorityLevels.NONE)
            assertEquals(
                listOf("Высокая", "Низкая", "Срочная", "Без приоритета"),
                repository.observeTasksOn(day).first().map { it.task.title }
            )
            // «Срочно» — наверх
            repository.reorderPriorityLevels(listOf(urgent, PriorityLevels.HIGH, PriorityLevels.MEDIUM, PriorityLevels.LOW))
            assertEquals(
                listOf("Срочная", "Высокая", "Низкая", "Без приоритета"),
                repository.observeTasksOn(day).first().map { it.task.title }
            )
        }
    }

    @Test
    fun удалённыйУровеньВозвращаетсяСЗадачами() {
        runBlocking {
            val day = today.plusYears(8)
            val taskId = repository.addTask("Средняя", "", day, null, null, PriorityLevels.MEDIUM)
            val deleted = repository.deletePriorityLevel(PriorityLevels.MEDIUM)!!
            assertEquals(PriorityLevels.NONE, repository.getTaskWithDetails(taskId)!!.task.priority)
            assertEquals(listOf("Высокий", "Низкий"), repository.getPriorityLevels().map { it.name })

            repository.restorePriorityLevel(deleted)
            val restored = repository.getTaskWithDetails(taskId)!!
            assertEquals(PriorityLevels.MEDIUM, restored.task.priority)
            assertEquals("Средний", restored.priorityName)
            assertEquals(listOf("Высокий", "Средний", "Низкий"), repository.getPriorityLevels().map { it.name })
        }
    }

    @Test
    fun уровнейНеБольшеВосьми() {
        runBlocking {
            repeat(PriorityLevels.MAX - 3) { repository.addPriorityLevel("Уровень $it", 0xFF8AB4FF.toInt()) }
            assertEquals(null, repository.addPriorityLevel("Лишний", 0xFF8AB4FF.toInt()))
            assertEquals(PriorityLevels.MAX, repository.getPriorityLevels().size)
        }
    }

    @Test
    fun задачиБезКатегории() {
        runBlocking {
            val before = repository.observeUncategorizedOpenCount().first()
            repository.addTask("Без категории", "", null, null, null, PriorityLevels.NONE)
            assertEquals(before + 1, repository.observeUncategorizedOpenCount().first())
            val tasks = repository.observeOpenTasksOfCategory(null).first()
            assertEquals(before + 1, tasks.size)
            assertTrue(tasks.all { it.task.categoryId == null && !it.task.isDone })
        }
    }

    @Test
    fun новаяКатегорияВКонцеСписка() {
        runBlocking {
            val id = repository.addCategory("Поездки", CategoryIcon.Travel, colorIndex = 8)
            val last = repository.observeCategorySummaries(today).first().last().category
            assertEquals(id, last.id)
            assertEquals("Поездки", last.name)
            assertEquals(CategoryIcon.Travel, last.icon)
            assertEquals(8, last.colorIndex)
        }
    }

    @Test
    fun изменениеКатегории() {
        runBlocking {
            // «Дом» — третья категория
            repository.updateCategory(3, "Квартира", CategoryIcon.Home, colorIndex = 10)
            val home = repository.getCategory(3)!!
            assertEquals("Квартира", home.name)
            assertEquals(10, home.colorIndex)
            // Задачи видят новое название
            val shopping = repository.observeTasksOn(today).first().single { it.task.title == "Купить продукты" }
            assertEquals("Квартира", shopping.categoryName)
        }
    }

    @Test
    fun удалениеКатегорииОставляетЗадачиАОтменаВозвращает() {
        runBlocking {
            val homeTasks = repository.observeOpenTasksOfCategory(3).first().map { it.task.id }
            assertTrue(homeTasks.isNotEmpty())

            val deleted = repository.deleteCategory(3)!!
            assertEquals(null, repository.getCategory(3))
            val uncategorized = repository.observeOpenTasksOfCategory(null).first().map { it.task.id }
            assertTrue(uncategorized.containsAll(homeTasks))

            repository.restoreCategory(deleted)
            assertEquals("Дом", repository.getCategory(3)!!.name)
            assertEquals(homeTasks, repository.observeOpenTasksOfCategory(3).first().map { it.task.id })
            assertEquals("Дом", repository.observeCategorySummaries(today).first()[2].category.name)
        }
    }

    @Test
    fun новыйПорядокКатегорий() {
        runBlocking {
            // «Финансы» перетащили в начало
            repository.reorderCategories(listOf(6, 1, 2, 3, 4, 5))
            assertEquals(
                listOf("Финансы", "Работа", "Личное", "Дом", "Здоровье", "Учёба"),
                repository.observeCategorySummaries(today).first().map { it.category.name }
            )
        }
    }

    @Test
    fun архивУбираетКатегориюИзПлитокАВозвратСтавитВКонец() {
        runBlocking {
            val homeTasks = repository.observeOpenTasksOfCategory(3).first().size
            repository.setCategoryArchived(3, archived = true)
            assertTrue(repository.observeCategorySummaries(today).first().none { it.category.id == 3L })
            val archived = repository.observeCategorySummaries(today, archived = true).first().single()
            assertEquals("Дом", archived.category.name)
            // Задачи остаются в категории
            assertEquals(homeTasks, archived.openCount)

            repository.setCategoryArchived(3, archived = false)
            assertEquals("Дом", repository.observeCategorySummaries(today).first().last().category.name)
            assertTrue(repository.observeCategorySummaries(today, archived = true).first().isEmpty())
        }
    }

    @Test
    fun точкиКалендаряЗаПериод() {
        runBlocking {
            val marks = repository.observeCalendarMarks(today.minusDays(7), today.plusDays(7), today).first()
            // Сегодня есть и выполненные, и невыполненные задачи — точки по категориям невыполненных
            val todayMarks = marks.getValue(today)
            assertFalse(todayMarks.allDone)
            assertTrue(todayMarks.openColors.size in 1..3)
            // Задачи без даты в календарь не попадают, а дни вне периода — тоже
            assertTrue(marks.keys.all { it in today.minusDays(7)..today.plusDays(7) })

            // Отметили все сегодняшние задачи — день стал «всё выполнено»
            repository.observeTasksOn(today).first().filter { !it.task.isDone }.forEach { repository.toggleDone(it.task.id, today) }
            assertTrue(repository.observeCalendarMarks(today, today, today).first().getValue(today).allDone)
        }
    }

    @Test
    fun будущиеПовторыВТочкахИВСпискеДня() {
        runBlocking {
            val weekly = RepeatRule(RepeatUnit.Week, every = 1, weekdays = 0)
            val inThreeDays = today.plusDays(3)
            val id = repository.addTask("Планёрка", "", inThreeDays, LocalTime.of(10, 0), 1, PriorityLevels.NONE, repeat = weekly)
            val nextWeek = inThreeDays.plusWeeks(1)

            // Повтор через неделю виден в точках и в списке того дня, хотя задачи в базе ещё нет
            val marks = repository.observeCalendarMarks(nextWeek, nextWeek, today).first()
            assertTrue(marks.getValue(nextWeek).openColors.contains(0))
            // В тестовых данных есть и ежедневные задачи, их повторы на этот день тоже придут
            assertTrue(id in repository.observeRepeatsOn(nextWeek, today).first().map { it.task.id })
            assertTrue(repository.observeTasksOn(nextWeek).first().none { it.task.title == "Планёрка" })
            // На саму дату задачи повтора нет — там настоящая задача
            assertTrue(repository.observeRepeatsOn(inThreeDays, today).first().none { it.task.id == id })
        }
    }

    @Test
    fun задачиДляПоискаСПодзадачами() {
        runBlocking {
            val all = repository.observeSearchableTasks().first()
            val shopping = all.single { it.task.title == "Купить продукты" }
            assertEquals(5, shopping.subtasks.size)
            assertEquals("Дом", shopping.categoryName)
            // Задача без подзадач — пустой список, а не одна пустая строка
            val withoutSubtasks = all.first { it.subtasksTotal == 0 }
            assertTrue(withoutSubtasks.subtasks.isEmpty())
        }
    }
}
