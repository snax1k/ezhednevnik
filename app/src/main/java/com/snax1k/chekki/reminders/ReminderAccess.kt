package com.snax1k.chekki.reminders

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.snax1k.chekki.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TaskReminderMode(val key: String, @param:StringRes val label: Int) {
    Alarm("alarm", R.string.task_reminders_sound_vibration),
    Vibrate("vibrate", R.string.task_reminders_vibration),
    Notification("notification", R.string.task_reminders_notification);

    companion object {
        fun fromKey(key: String?): TaskReminderMode = entries.firstOrNull { it.key == key } ?: Alarm
    }
}

/** Разрешения напоминаний для панели новой задачи и переходы в системные настройки. */
class ReminderAccess(context: Context) {

    private val appContext = context.applicationContext
    private val alarmManager: AlarmManager = appContext.getSystemService(AlarmManager::class.java)
    private val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val selectedTaskMode = MutableStateFlow(
        TaskReminderMode.fromKey(preferences.getString(KEY_TASK_MODE, null))
    )
    val taskMode = selectedTaskMode.asStateFlow()

    fun selectTaskMode(mode: TaskReminderMode) {
        preferences.edit { putString(KEY_TASK_MODE, mode.key) }
        selectedTaskMode.value = mode
    }

    fun canScheduleExactAlarms(): Boolean = canScheduleExactAlarms(alarmManager)

    /** Объяснение про точные будильники показываем один раз, что бы пользователь ни ответил. */
    var exactAlarmExplained: Boolean
        get() = preferences.getBoolean(KEY_EXACT_ALARM_EXPLAINED, false)
        set(value) = preferences.edit { putBoolean(KEY_EXACT_ALARM_EXPLAINED, value) }

    private companion object {
        const val PREFERENCES = "reminders"
        const val KEY_EXACT_ALARM_EXPLAINED = "exact_alarm_explained"
        const val KEY_TASK_MODE = "task_mode"
    }
}

/** Экран «Будильники и напоминания» для приложения (Android 12+). */
fun exactAlarmSettingsIntent(context: Context): Intent? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
    } else {
        null
    }

/** Настройки уведомлений приложения. */
fun notificationSettingsIntent(context: Context): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
