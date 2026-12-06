package com.snax1k.chekki.reminders

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.SystemClock
import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.snax1k.chekki.ChekkiApplication
import com.snax1k.chekki.R
import com.snax1k.chekki.data.db.PriorityLevels
import com.snax1k.chekki.ui.VisibleUi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class TaskAlarmDeliveryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val container = (context.applicationContext as ChekkiApplication).container
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val audio = context.getSystemService(AudioManager::class.java)

    @Test
    fun звуковойБудильникЗапускаетсяИОстанавливаетсяКнопкой() = runBlocking {
        withReminder(TaskReminderMode.Alarm, useTaskTime = true) { id, wait ->
            val ringing = awaitNotification(id, Notification.CATEGORY_ALARM, wait)
            assertNotEquals(0, ringing.flags and Notification.FLAG_FOREGROUND_SERVICE)
            await("Системный звук будильника запустился") { alarmSoundActive() }
            val stop = ringing.actions.single()
            assertEquals(context.getString(R.string.task_alarm_stop), stop.title.toString())
            val public = ringing.publicVersion
            assertEquals(context.getString(R.string.task_alarm_ringing), public.extras.getString(Notification.EXTRA_TITLE))
            val publicStop = public.actions.single()
            assertEquals(stop.title.toString(), publicStop.title.toString())
            publicStop.actionIntent.send()
            awaitNotification(id, Notification.CATEGORY_REMINDER)
            await("Звук будильника остановился") { !alarmSoundActive() }
        }
    }

    @Test
    fun экранБлокировкиПозволяетОстановитьБудильникБезЕжедневника() = runBlocking {
        assumeTrue("На тестовом эмуляторе разрешён полноэкранный будильник", TaskNotifications.canShowAlarmScreen(context))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = instrumentation.uiAutomation
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        val wasLocked = keyguard.isKeyguardLocked
        automation.executeShellCommand("input keyevent KEYCODE_HOME").use { }
        automation.executeShellCommand("input keyevent KEYCODE_SLEEP").use { }
        try {
            await("Экран заблокирован перед сигналом") { keyguard.isKeyguardLocked }
            withReminder(TaskReminderMode.Alarm) { id, wait ->
                val alarm = awaitNotification(id, Notification.CATEGORY_ALARM, wait)
                assertTrue(alarm.fullScreenIntent != null)
                val ui = VisibleUi()
                ui.requireText(R.string.task_alarm_ringing)
                assertTrue(keyguard.isKeyguardLocked)
                await("Звук будильника запустился") { alarmSoundActive() }
                ui.click(R.string.task_alarm_stop)
                awaitNotification(id, Notification.CATEGORY_REMINDER)
                await("Будильник остановился и закрыл окно") {
                    !alarmSoundActive() && automation.rootInActiveWindow?.packageName != context.packageName
                }
                assertTrue(keyguard.isKeyguardLocked)
            }
        } finally {
            automation.executeShellCommand("input keyevent KEYCODE_WAKEUP").use { }
            if (!wasLocked) {
                automation.executeShellCommand("wm dismiss-keyguard").use { }
                await("Состояние блокировки восстановилось") { !keyguard.isKeyguardLocked }
            }
        }
    }

    @Test
    fun режимВибрацииОстанавливаетсяСамИОставляетУведомление() = runBlocking {
        withReminder(TaskReminderMode.Vibrate) { id, wait ->
            awaitNotification(id, Notification.CATEGORY_ALARM, wait)
            assertFalse(alarmSoundActive())
            awaitNotification(id, Notification.CATEGORY_REMINDER, TASK_ALARM_DURATION_MS + 5_000)
        }
    }

    @Test
    fun обычноеНапоминаниеПриходитБезСервисаБудильника() = runBlocking {
        withReminder(TaskReminderMode.Notification) { id, wait ->
            val reminder = awaitNotification(id, Notification.CATEGORY_REMINDER, wait)
            assertEquals(0, reminder.flags and Notification.FLAG_FOREGROUND_SERVICE)
        }
    }

    private fun alarmSoundActive(): Boolean =
        audio.activePlaybackConfigurations.any { it.audioAttributes.usage == AudioAttributes.USAGE_ALARM }

    private suspend fun awaitNotification(id: Int, category: String, timeout: Long = 8_000): Notification {
        await("Уведомление задачи категории $category", timeout) {
            notifications.activeNotifications.any { it.id == id && it.notification.category == category }
        }
        return notifications.activeNotifications.first { it.id == id && it.notification.category == category }.notification
    }

    private suspend fun await(message: String, timeout: Long = 5_000, condition: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + timeout
        while (!condition() && SystemClock.elapsedRealtime() < end) delay(100)
        assertTrue(message, condition())
    }

    @SuppressLint("ScheduleExactAlarm")
    private suspend fun withReminder(
        mode: TaskReminderMode,
        useTaskTime: Boolean = false,
        check: suspend (Int, Long) -> Unit
    ) {
        val access = container.reminderAccess
        assumeTrue("На тестовом эмуляторе разрешены точные будильники", access.canScheduleExactAlarms())
        assumeTrue("На тестовом эмуляторе разрешены уведомления", TaskNotifications.canShowAlarm(context))
        val previous = access.taskMode.value
        val repository = container.taskRepository
        val now = LocalDateTime.now()
        val time = if (useTaskTime) now.plusSeconds(5).plusMinutes(1) else now
        val scheduled = time.withSecond(0).withNano(0)
        val triggerAt = scheduled.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val taskId = repository.addTask(
            title = "Проверка будильника",
            note = "",
            date = scheduled.toLocalDate(),
            time = scheduled.toLocalTime(),
            categoryId = null,
            priority = PriorityLevels.NONE,
            reminderMinutesBefore = 0
        )
        val id = TaskNotifications.notificationId(taskId)
        val intent = Intent(context, ReminderReceiver::class.java)
            .setData("chekki://test-alarm/$taskId".toUri())
            .putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
            .putExtra(ReminderReceiver.EXTRA_TRIGGER_AT, triggerAt)
        val event = PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_IMMUTABLE)
        try {
            access.selectTaskMode(mode)
            if (!useTaskTime) {
                // Для остальных сценариев сокращаем ожидание, сохраняя системную доставку.
                alarms.setExact(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 1_000, event)
            }
            val wait = 8_000 + (triggerAt - System.currentTimeMillis()).coerceAtLeast(0)
            check(id, wait)
        } finally {
            alarms.cancel(event)
            event.cancel()
            repository.deleteTask(taskId)
            access.selectTaskMode(previous)
        }
    }
}
