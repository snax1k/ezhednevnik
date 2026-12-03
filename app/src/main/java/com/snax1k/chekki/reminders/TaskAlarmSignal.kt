package com.snax1k.chekki.reminders

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

internal const val TASK_ALARM_DURATION_MS = 30_000L

/** Удерживает сигнал только пока открыт будильник, используя системную громкость и мелодию будильника. */
internal class TaskAlarmSignal(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()
    private val wakeLock = context.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "chekki:taskAlarm")
        .apply { setReferenceCounted(false) }
    private val vibrator = alarmVibrator()
    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null

    fun start(playSound: Boolean) {
        wakeLock.acquire(TASK_ALARM_DURATION_MS + 1_000)
        vibrate()
        if (playSound) startSound()
    }

    fun stop() {
        stopSound()
        vibrator?.cancel()
        if (wakeLock.isHeld) wakeLock.release()
    }

    @Suppress("DEPRECATION")
    private fun alarmVibrator(): Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java).defaultVibrator
    } else {
        context.getSystemService(Vibrator::class.java)
    }

    @Suppress("DEPRECATION")
    private fun vibrate() {
        val motor = vibrator?.takeIf { it.hasVibrator() } ?: return
        val pattern = LongArray(1 + 2 * (TASK_ALARM_DURATION_MS / 1_000).toInt()) { index ->
            when {
                index == 0 -> 0L
                index % 2 == 1 -> 650L
                else -> 350L
            }
        }
        val effect = VibrationEffect.createWaveform(pattern, -1)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            motor.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            motor.vibrate(effect, attributes)
        }
    }

    private fun startSound() {
        if (RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM) == null) return
        val ringtone = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { change ->
                if (change < 0) stopSound()
            }
            .build()
        if (audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        focus = request
        runCatching {
            val media = MediaPlayer().also { player = it }
            media.setAudioAttributes(attributes)
            media.setDataSource(context, ringtone)
            media.isLooping = true
            media.setOnErrorListener { failed, _, _ ->
                if (player === failed) stopSound()
                true
            }
            media.setOnPreparedListener { prepared ->
                if (player === prepared) runCatching { prepared.start() }.onFailure { stopSound() }
            }
            media.prepareAsync()
        }.onFailure { stopSound() }
    }

    private fun stopSound() {
        player?.release()
        player = null
        focus?.let(audio::abandonAudioFocusRequest)
        focus = null
    }
}
