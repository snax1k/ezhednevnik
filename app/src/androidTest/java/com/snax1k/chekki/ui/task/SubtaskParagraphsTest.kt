package com.snax1k.chekki.ui.task

import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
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
import com.snax1k.chekki.reminders.ReminderAccess
import com.snax1k.chekki.ui.VisibleUi
import com.snax1k.chekki.ui.addtask.AddTaskSheet
import com.snax1k.chekki.ui.addtask.AddTaskViewModel
import com.snax1k.chekki.ui.theme.ChekkiTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class SubtaskParagraphsTest {
    @get:Rule val activity = ActivityScenarioRule(ComponentActivity::class.java)

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val today = LocalDate.now()
    private val database = Room.inMemoryDatabaseBuilder(context, ChekkiDatabase::class.java).build()
    private val repository = TaskRepository(database)

    @After
    fun tearDown() {
        activity.scenario.close()
        database.close()
    }

    @Test
    fun enterСохраняетАбзацыПриСозданииИПравкеПодзадачи() {
        val ui = VisibleUi()
        lateinit var creation: AddTaskViewModel
        activity.scenario.onActivity { screen ->
            creation = ViewModelProvider.create(screen, viewModelFactory {
                initializer { AddTaskViewModel(repository, flowOf(today), ReminderAccess(context)) }
            })[AddTaskViewModel::class]
            creation.onTitleChange("Проверка абзацев")
            screen.setContent { ChekkiTheme { AddTaskSheet(creation, onDismiss = {}) } }
        }
        ui.requireText(R.string.add_task_header)
        ui.waitForWindow()
        val add = context.getString(R.string.add_task_add_subtask)
        addSubtask(ui, add)
        instrumentation.sendStringSync("111")
        repeat(2) { instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER) }
        instrumentation.sendStringSync("222")
        val first = "111\n\n222"
        instrumentation.waitForIdleSync()
        assertEquals(listOf(first), creation.draft.subtasks.map { it.title })
        addSubtask(ui, add)
        instrumentation.sendStringSync("444")
        instrumentation.waitForIdleSync()
        assertEquals(listOf(first, "444"), creation.draft.filledSubtasks)
        ui.click(R.string.main_add_task)
        val id = runBlocking {
            withTimeout(5_000) { repository.observeTasksOn(today).first { it.isNotEmpty() }.single().task.id }
        }
        fun titles() = runBlocking { repository.getSubtasks(id).map { it.title } }
        assertEquals(listOf(first, "444"), titles())

        ui.waitForWindow()
        activity.scenario.onActivity { screen ->
            val model = ViewModelProvider.create(screen, viewModelFactory {
                initializer { TaskViewModel(id, repository, flowOf(today), ReminderAccess(context)) }
            })[TaskViewModel::class]
            screen.setContent {
                ChekkiTheme { TaskScreen(model, onBack = {}, onDeleted = {}, onPostponed = {}) }
            }
        }
        ui.requireText(R.string.task_subtasks)
        ui.revealText(first)
        ui.click(first)
        ui.waitForWindow()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
        instrumentation.sendStringSync("333")
        val edited = "$first\n333"
        ui.requireText(edited)
        ui.click(R.string.task_save)
        ui.await("Абзацы сохранились в первой подзадаче") { titles() == listOf(edited, "444") }
        ui.revealText(edited)
    }

    private fun addSubtask(ui: VisibleUi, add: String) {
        val automation = instrumentation.uiAutomation
        // С открытой клавиатурой кнопка может оказаться за нижней границей панели.
        val bounds = Rect()
        val root = automation.rootInActiveWindow
        root.getBoundsInScreen(bounds)
        val x = bounds.centerX()
        val start = bounds.top + bounds.height() * 2 / 5
        val end = bounds.top + bounds.height() / 5
        val swipe = automation.executeShellCommand("input swipe $x $start $x $end 250")
        ParcelFileDescriptor.AutoCloseInputStream(swipe).use { it.readBytes() }
        ui.waitForWindow()
        ui.revealText(add)
        ui.click(add)
        ui.await("Курсор в новой подзадаче") {
            val field = automation.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            field?.isEditable == true && field.text.isNullOrEmpty()
        }
        ui.waitForWindow()
    }
}
