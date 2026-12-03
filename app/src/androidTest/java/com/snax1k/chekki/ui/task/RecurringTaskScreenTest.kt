package com.snax1k.chekki.ui.task

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.snax1k.chekki.R
import com.snax1k.chekki.data.TaskRepository
import com.snax1k.chekki.data.db.ChekkiDatabase
import com.snax1k.chekki.data.db.PriorityLevels
import com.snax1k.chekki.data.db.RepeatRule
import com.snax1k.chekki.data.db.RepeatUnit
import com.snax1k.chekki.reminders.ReminderAccess
import com.snax1k.chekki.ui.VisibleUi
import com.snax1k.chekki.ui.components.formatDayMonth
import com.snax1k.chekki.ui.theme.AppTheme
import com.snax1k.chekki.ui.theme.ChekkiTheme
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class RecurringTaskScreenTest {
    @get:Rule val activity = ActivityScenarioRule(ComponentActivity::class.java)

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val today = LocalDate.now()
    private val until = today.plusDays(7)
    private val rule = RepeatRule(RepeatUnit.Day, every = 1, weekdays = 0, until = until)
    private lateinit var database: ChekkiDatabase
    private lateinit var repository: TaskRepository
    private var taskId = 0L

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, ChekkiDatabase::class.java).build()
        repository = TaskRepository(database)
        taskId = runBlocking {
            repository.addTask(
                title = "Проверка повтора",
                note = "",
                date = today,
                time = null,
                categoryId = null,
                priority = PriorityLevels.NONE,
                repeat = rule,
                subtasks = listOf("Проверка подзадачи")
            )
        }
    }

    @After
    fun tearDown() {
        activity.scenario.close()
        database.close()
    }

    @Test
    fun выполнениеСоздаётСледующуюЗадачуАПослеЗавершенияСерияОстанавливается() {
        val ui = showCard()
        ui.click(R.string.task_finish_repeat)
        ui.click(R.string.action_cancel)
        ui.requireText(R.string.task_finish_repeat)
        assertFalse(runBlocking { database.taskDao().getTask(taskId)!!.isDone })

        ui.click(R.string.task_complete_occurrence)
        ui.requireText(R.string.task_return)
        assertEquals(1, runBlocking { database.taskDao().getOpenRepeatIds(taskId).size })

        ui.click(R.string.task_return)
        ui.click(R.string.task_finish_repeat)
        ui.requireText(R.string.task_finish_repeat_confirmation)
        ui.click(R.string.task_finish_repeat)
        ui.requireText(R.string.task_return)
        runBlocking {
            assertTrue(database.taskDao().getTask(taskId)!!.isDone)
            assertTrue(database.taskDao().getOpenRepeatIds(taskId).isEmpty())
            assertEquals(rule, database.taskDao().getTask(taskId)!!.repeat)
        }
    }

    @Test
    fun срокПовтораВКарточкеРедактируетсяИСохраняетсяПоКнопке() {
        val ui = showCard()
        val untilText = formatDayMonth(until, today)
        ui.click(untilText)
        ui.click(R.string.repeat_until_forever)
        ui.waitForWindow()
        ui.click(R.string.task_cancel_changes)
        ui.requireText(R.string.task_finish_repeat)
        ui.revealText(untilText)

        ui.click(untilText)
        ui.click(R.string.repeat_until_forever)
        ui.waitForWindow()
        ui.click(R.string.task_save)
        ui.requireText(R.string.task_finish_repeat)
        runBlocking {
            val saved = database.taskDao().getTask(taskId)!!
            assertNull(saved.repeat.until)
            assertEquals(today, saved.date)
            assertEquals(RepeatUnit.Day, saved.repeat.unit)
        }
        ui.click(R.string.repeat_until_forever)
        ui.click(R.string.action_done)
        ui.click(R.string.task_save)
        ui.requireText(R.string.task_finish_repeat)
        assertEquals(today, runBlocking { database.taskDao().getTask(taskId)!!.repeat.until })
        ui.revealText("Проверка подзадачи")
    }

    private fun showCard(): VisibleUi {
        activity.scenario.onActivity { screen ->
            val model = ViewModelProvider.create(screen, viewModelFactory {
                initializer { TaskViewModel(taskId, repository, flowOf(today), ReminderAccess(context)) }
            })[TaskViewModel::class]
            screen.setContent {
                ChekkiTheme(AppTheme.Pink) {
                    TaskScreen(model, onBack = {}, onDeleted = {}, onPostponed = {})
                }
            }
        }
        return VisibleUi().also { it.requireText(R.string.task_finish_repeat) }
    }
}
