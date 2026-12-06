package com.snax1k.chekki.reminders

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.snax1k.chekki.ChekkiApplication
import com.snax1k.chekki.data.db.TaskWithDetails
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/** Пока звучит будильник, Android показывает уведомление с кнопкой остановки. */
class TaskAlarmService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val container get() = (application as ChekkiApplication).container
    private val signal by lazy { TaskAlarmSignal(this) }
    private var active: Alarm? = null
    private var timeout: Job? = null
    private var observeChanges: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RING -> ring(intent)
            ACTION_STOP, ACTION_DISMISS -> {
                if (active?.key == intent.data) {
                    finishActive(keepNotification = intent.action == ACTION_STOP)
                    stopSelf()
                }
            }
        }
        if (active == null) stopSelfResult(startId)
        return START_NOT_STICKY
    }

    private fun ring(intent: Intent) {
        val key = intent.data ?: return
        val taskId = intent.getLongExtra(ReminderReceiver.EXTRA_TASK_ID, -1)
        val triggerAt = intent.getLongExtra(ReminderReceiver.EXTRA_TRIGGER_AT, -1)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: return
        val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
        val access = container.reminderAccess
        val mode = access.taskMode.value
        if (active?.key == key) return
        if (mode == TaskReminderMode.Notification ||
            !access.canScheduleExactAlarms() || !TaskNotifications.canShowAlarm(this)
        ) {
            TaskNotifications.showReminder(this, taskId, title, text)
            return
        }
        val alarm = Alarm(key, taskId, triggerAt, title, text)
        finishActive(keepNotification = true)
        val stop = stopIntent(alarm, ACTION_STOP)
        val screen = TaskAlarmActivity.openIntent(this, key, stop)
        val notification = TaskNotifications.ringing(
            this, title, text, stop, stopIntent(alarm, ACTION_DISMISS), screen
        )
        ringingKey.value = key
        try {
            val id = TaskNotifications.notificationId(taskId)
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                    startForeground(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                    startForeground(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE)
                else -> startForeground(id, notification)
            }
        } catch (_: IllegalStateException) {
            ringingKey.value = null
            TaskNotifications.showReminder(this, taskId, title, text)
            return
        } catch (_: SecurityException) {
            ringingKey.value = null
            TaskNotifications.showReminder(this, taskId, title, text)
            return
        }
        active = alarm
        signal.start(playSound = mode == TaskReminderMode.Alarm)
        timeout = scope.launch {
            delay(TASK_ALARM_DURATION_MS)
            finishActive(keepNotification = true)
            stopSelf()
        }
        observeChanges = scope.launch {
            val taskStillScheduled = combine(container.taskRepository.observeTask(taskId), access.taskMode) { details, selected ->
                val reminder = details?.task?.reminderTrigger(ZoneId.systemDefault())?.toEpochMilli()
                (reminder == alarm.triggerAt) to selected
            }.first { (stillScheduled, selected) -> !stillScheduled || selected != mode }.first
            finishActive(keepNotification = taskStillScheduled)
            stopSelf()
        }
    }

    private fun finishActive(keepNotification: Boolean) {
        val alarm = active ?: return
        active = null
        ringingKey.value = null
        timeout?.cancel()
        observeChanges?.cancel()
        signal.stop()
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (keepNotification) {
            TaskNotifications.showReminder(this, alarm.taskId, alarm.title, alarm.text, silent = true)
        }
    }

    override fun onDestroy() {
        finishActive(keepNotification = false)
        scope.cancel()
        super.onDestroy()
    }

    private fun stopIntent(alarm: Alarm, action: String): PendingIntent = PendingIntent.getService(
        this, 0,
        Intent(this, TaskAlarmService::class.java).setAction(action).setData(alarm.key),
        PendingIntent.FLAG_IMMUTABLE
    )

    private data class Alarm(val key: Uri, val taskId: Long, val triggerAt: Long, val title: String, val text: String)

    companion object {
        private val ringingKey = MutableStateFlow<Uri?>(null)
        internal val activeKey = ringingKey.asStateFlow()

        private const val ACTION_RING = "com.snax1k.chekki.ring_task_alarm"
        private const val ACTION_STOP = "com.snax1k.chekki.stop_task_alarm"
        private const val ACTION_DISMISS = "com.snax1k.chekki.dismiss_task_alarm"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_TEXT = "text"

        /** false — система не разрешает будильник, получатель покажет обычное уведомление. */
        internal fun start(context: Context, details: TaskWithDetails, triggerAt: Long, today: LocalDate): Boolean {
            val taskId = details.task.id
            val intent = Intent(context, TaskAlarmService::class.java)
                .setAction(ACTION_RING)
                .setData("chekki://task-alarm/$taskId/$triggerAt".toUri())
                .putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
                .putExtra(ReminderReceiver.EXTRA_TRIGGER_AT, triggerAt)
                .putExtra(EXTRA_TITLE, details.task.title)
                .putExtra(EXTRA_TEXT, TaskNotifications.whenText(context, details, today))
            return try {
                ContextCompat.startForegroundService(context, intent) != null
            } catch (_: IllegalStateException) {
                false
            } catch (_: SecurityException) {
                false
            }
        }
    }
}
