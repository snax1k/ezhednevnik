package com.snax1k.chekki.reminders

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.snax1k.chekki.ChekkiApplication
import com.snax1k.chekki.R
import com.snax1k.chekki.ui.theme.ChekkiTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Отдельное окно будильника без названия задачи и без доступа к ежедневнику. */
class TaskAlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val key = intent.data
        val stop = IntentCompat.getParcelableExtra(intent, EXTRA_STOP, PendingIntent::class.java)
        if (key == null || stop == null || TaskAlarmService.activeKey.value != key) {
            finishAndRemoveTask()
            return
        }
        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        val theme = (application as ChekkiApplication).container.themeSettings.theme.value
        enableEdgeToEdge()
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = theme.isLight
            isAppearanceLightNavigationBars = theme.isLight
        }
        lifecycleScope.launch {
            TaskAlarmService.activeKey.first { it != key }
            finishAndRemoveTask()
        }
        setContent {
            ChekkiTheme(theme) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        Modifier.safeDrawingPadding().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically)
                    ) {
                        Text(
                            stringResource(R.string.task_alarm_ringing),
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = {
                                try {
                                    stop.send()
                                } catch (_: PendingIntent.CanceledException) {
                                    finishAndRemoveTask()
                                }
                            },
                            modifier = Modifier.heightIn(min = 56.dp)
                        ) {
                            Text(stringResource(R.string.task_alarm_stop))
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_STOP = "stop"

        internal fun openIntent(context: Context, key: Uri, stop: PendingIntent): PendingIntent =
            PendingIntent.getActivity(
                context, 0,
                Intent(context, TaskAlarmActivity::class.java).setData(key).putExtra(EXTRA_STOP, stop)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
                PendingIntent.FLAG_IMMUTABLE
            )
    }
}
