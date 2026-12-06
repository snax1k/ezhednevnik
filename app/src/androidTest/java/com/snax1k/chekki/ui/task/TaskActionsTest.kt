package com.snax1k.chekki.ui.task

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.snax1k.chekki.ChekkiApplication
import com.snax1k.chekki.MainActivity
import com.snax1k.chekki.R
import com.snax1k.chekki.data.db.PriorityLevels
import com.snax1k.chekki.data.db.RepeatRule
import com.snax1k.chekki.data.db.RepeatUnit
import com.snax1k.chekki.ui.VisibleUi
import com.snax1k.chekki.ui.components.formatDayTitle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@RunWith(AndroidJUnit4::class)
class TaskActionsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val repository = (context.applicationContext as ChekkiApplication).container.taskRepository
    private val ui = VisibleUi()

    @Test
    fun удержаниеЗадачиПереносВремяКопированиеПоделитьсяИУдаление() {
        val today = LocalDate.now()
        val title = "Проверка меню ${System.nanoTime()}"
        val id = runBlocking {
            repository.addTask(title, "Текст заметки", null, null, null, PriorityLevels.NONE, subtasks = listOf("Подзадача"))
        }
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                ui.click(R.string.group_no_date)
                ui.longClick(title)
                ui.click(R.string.task_actions_move)
                ui.click(R.string.task_pick_date)
                ui.requireText(R.string.date_picker_title)
                if (today.dayOfMonth > 1) {
                    ui.requireDisabled(formatDayTitle(today.minusDays(1)))
                }
                ui.click(R.string.action_cancel)
                ui.click(R.string.quick_date_tomorrow)
                ui.click(R.string.task_actions_move_confirm)
                ui.requireText(R.string.action_undo)
                assertEquals(today.plusDays(1), runBlocking { repository.getTaskWithDetails(id)?.task?.date })
                ui.click(R.string.action_undo)
                ui.requireText(title)
                assertEquals(null, runBlocking { repository.getTaskWithDetails(id)?.task?.date })

                ui.waitForWindow()
                ui.longClick(title)
                ui.click(R.string.task_actions_share)
                ui.await("Открылась системная панель «Поделиться»") {
                    val pkg = instrumentation.uiAutomation.rootInActiveWindow?.packageName?.toString()
                    pkg == "android" || pkg?.contains("intentresolver") == true
                }
                instrumentation.uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
                ui.requireText(title)

                ui.longClick(title)
                ui.click(R.string.task_actions_time)
                ui.click("15:00")
                ui.click(R.string.task_save)
                ui.await("Задача получила дату и время") {
                    runBlocking { repository.getTaskWithDetails(id)?.task?.time == LocalTime.of(15, 0) }
                }
                assertEquals(today, runBlocking { repository.getTaskWithDetails(id)?.task?.date })

                ui.click(R.string.action_back)
                ui.revealText(context.getString(R.string.group_today))
                ui.click(R.string.group_today)
                ui.revealText(title)
                ui.longClick(title)
                ui.click(R.string.task_delete)
                ui.requireText(R.string.task_actions_delete_confirm)
                ui.click(R.string.swipe_delete)
                ui.requireText(R.string.task_deleted)
                assertEquals(null, runBlocking { repository.getTaskWithDetails(id) })
                ui.waitForWindow()
                ui.click(R.string.action_undo)
                ui.await("Отмена восстановила задачу") {
                    runBlocking { repository.getTaskWithDetails(id) != null }
                }
                ui.revealText(title)
                ui.waitForWindow()

                ui.longClick(title)
                ui.click(R.string.task_actions_copy)
                ui.requireText(R.string.task_actions_copied)
                assertEquals(2, runBlocking {
                    repository.observeTasksOn(today).first().count { it.task.title == title }
                })
                ui.waitForWindow()
                ui.click(R.string.action_undo)
                ui.await("Копия удалена после отмены") {
                    runBlocking { repository.observeTasksOn(today).first().count { it.task.title == title } == 1 }
                }
            }
        } finally {
            runBlocking {
                val copies = repository.observeTasksOn(today).first().filter { it.task.title == title }
                repository.deleteTasks(copies.mapTo(mutableSetOf(id)) { it.task.id })
            }
        }
    }

    @Test
    fun выборНесколькихНаГлавнойИУдалениеСерииСОтменой() {
        val today = LocalDate.now()
        val title = "Проверка серии ${System.nanoTime()}"
        val singleTitle = "Проверка выбора ${System.nanoTime()}"
        val ids = runBlocking {
            val original = repository.addTask(
                title, "", today.minusDays(1), LocalTime.MIDNIGHT, null, PriorityLevels.HIGH,
                repeat = RepeatRule(RepeatUnit.Day, every = 1, weekdays = 0)
            )
            repository.toggleDone(original, today = today)
            val next = (context.applicationContext as ChekkiApplication).container.database.taskDao().getOpenRepeatIds(original).single()
            val single = repository.addTask(singleTitle, "", today, LocalTime.of(0, 1), null, PriorityLevels.HIGH)
            listOf(original, next, single)
        }
        val (original, next, single) = ids
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                ui.revealText(title)
                ui.longClick(title)
                ui.click(R.string.task_actions_bulk)
                ui.waitForWindow()
                ui.click(R.string.task_actions_select_all)
                ui.requireText(R.string.task_actions_clear_selection)
                ui.waitForWindow()
                ui.click(R.string.task_actions_clear_selection)
                ui.requireText(R.string.task_actions_select_all)
                val date = today.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
                ui.click("$title · $date")
                val count = runBlocking { repository.observeTasksOn(today).first().count { !it.task.isDone } }
                ui.requireText(context.getString(R.string.task_actions_selected, 1, count))
                ui.click("$singleTitle · $date")
                ui.requireText(context.getString(R.string.task_actions_selected, 2, count))
                ui.click(R.string.swipe_delete)
                ui.requireText(R.string.task_actions_bulk_confirm)
                ui.click(R.string.swipe_delete)
                ui.requireText(context.getString(R.string.task_actions_deleted_multiple, 2))
                ui.waitForWindow()
                runBlocking {
                    assertEquals(null, repository.getTaskWithDetails(next))
                    assertEquals(null, repository.getTaskWithDetails(single))
                }
                ui.click(R.string.action_undo)
                ui.requireText(title)

                ui.longClick(title)
                ui.click(R.string.task_delete)
                ui.click(R.string.task_actions_delete_series)
                ui.click(R.string.swipe_delete)
                ui.requireText(context.getString(R.string.task_actions_deleted_multiple, 2))
                ui.waitForWindow()
                runBlocking {
                    assertEquals(null, repository.getTaskWithDetails(original))
                    assertEquals(null, repository.getTaskWithDetails(next))
                    assertEquals(single, repository.getTaskWithDetails(single)?.task?.id)
                }
                ui.click(R.string.action_undo)
                ui.await("Отмена восстановила связь между экземплярами повтора") {
                    runBlocking { repository.getTaskWithDetails(next)?.task?.repeatedFromId == original }
                }
            }
        } finally {
            runBlocking { repository.deleteTasks(ids.toSet()) }
        }
    }
}
