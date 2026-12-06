package com.snax1k.chekki.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.snax1k.chekki.R
import com.snax1k.chekki.data.db.TaskWithDetails
import com.snax1k.chekki.ui.components.formatDayMonthShort
import com.snax1k.chekki.ui.components.formatShortWeekday
import com.snax1k.chekki.ui.components.formatTime
import java.time.LocalDate

/** Уведомления о задачах: канал «Напоминания о задачах» и само уведомление. */
object TaskNotifications {

    private const val CHANNEL_REMINDERS = "task_reminders"
    private const val CHANNEL_ALARM = "task_alarm"

    /** Каналы создаются при запуске приложения; повторное создание ничего не меняет. */
    fun createChannels(context: Context) {
        val reminder = NotificationChannelCompat.Builder(CHANNEL_REMINDERS, NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName(context.getString(R.string.notification_channel_reminders))
            .setDescription(context.getString(R.string.notification_channel_reminders_description))
            .build()
        // Звук и вибрацию будильника останавливает сервис. Канал отвечает за его видимую кнопку.
        val alarm = NotificationChannelCompat.Builder(CHANNEL_ALARM, NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName(context.getString(R.string.notification_channel_task_alarm))
            .setDescription(context.getString(R.string.notification_channel_task_alarm_description))
            .setSound(null, null)
            .setVibrationEnabled(false)
            .build()
        NotificationManagerCompat.from(context).createNotificationChannelsCompat(listOf(reminder, alarm))
    }

    /** Можно ли показывать уведомления: с Android 13 нужно разрешение, и пользователь мог выключить их в настройках. */
    fun canPost(context: Context): Boolean {
        val permissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return permissionGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun notificationId(taskId: Long): Int = taskId.toInt()

    fun canShowAlarm(context: Context): Boolean =
        canPost(context) && (NotificationManagerCompat.from(context).getNotificationChannel(CHANNEL_ALARM)
            ?.importance ?: NotificationManagerCompat.IMPORTANCE_NONE) >= NotificationManagerCompat.IMPORTANCE_DEFAULT

    fun show(context: Context, details: TaskWithDetails, today: LocalDate) =
        showReminder(context, details.task.id, details.task.title, whenText(context, details, today))

    @SuppressLint("MissingPermission")
    internal fun showReminder(context: Context, taskId: Long, title: String, text: String, silent: Boolean = false) {
        if (!canPost(context)) return
        val notification = builder(context, CHANNEL_REMINDERS, title, text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setSilent(silent)
            .build()
        NotificationManagerCompat.from(context).notify(notificationId(taskId), notification)
    }

    internal fun ringing(
        context: Context, title: String, text: String, stop: PendingIntent, dismiss: PendingIntent,
        screen: PendingIntent
    ): Notification {
        val stopLabel = context.getString(R.string.task_alarm_stop)
        val public = builder(context, CHANNEL_ALARM, context.getString(R.string.task_alarm_ringing), "")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(screen)
            .addAction(R.drawable.ic_notification, stopLabel, stop)
            .build()
        return builder(context, CHANNEL_ALARM, title, text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setOngoing(true)
            .setContentIntent(screen)
            .setFullScreenIntent(screen.takeIf { canShowAlarmScreen(context) }, true)
            .setDeleteIntent(dismiss)
            .addAction(R.drawable.ic_notification, stopLabel, stop)
            .build()
    }

    internal fun canShowAlarmScreen(context: Context): Boolean =
        Build.VERSION.SDK_INT < 34 || context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    internal fun alarmScreenSettings(context: Context): Intent? =
        if (Build.VERSION.SDK_INT >= 34) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, "package:${context.packageName}".toUri())
        } else {
            null
        }

    private fun builder(context: Context, channel: String, title: String, text: String) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.chekki_accent))
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openAppIntent(context))

    /** «Сегодня в 19:00 · Работа», «Завтра, весь день», «Сб, 24 окт в 10:00». */
    internal fun whenText(context: Context, details: TaskWithDetails, today: LocalDate): String {
        val date = details.task.date ?: return details.categoryName.orEmpty()
        val day = when (date) {
            today -> context.getString(R.string.quick_date_today)
            today.plusDays(1) -> context.getString(R.string.quick_date_tomorrow)
            else -> "${formatShortWeekday(date)}, ${formatDayMonthShort(date)}"
        }
        val time = details.task.time
        val dayAndTime = if (time != null) {
            context.getString(R.string.notification_when_time, day, formatTime(time))
        } else {
            context.getString(R.string.notification_when_all_day, day)
        }
        return details.categoryName?.let { context.getString(R.string.notification_with_category, dayAndTime, it) }
            ?: dayAndTime
    }

    /** Нажатие открывает приложение так же, как значок на рабочем столе. Общее с уведомлениями привычек. */
    internal fun openAppIntent(context: Context): PendingIntent? {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
