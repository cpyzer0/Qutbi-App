package com.qutbi.app.prayer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.qutbi.app.MainActivity
import com.qutbi.app.R
import com.qutbi.app.data.Prefs
import com.qutbi.app.ui.theme.LocaleNumberFormatter
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId

private const val ACTION_STOP = "com.qutbi.app.ADHAN_STOP"
private const val NOTIFICATION = 4100

/** A recording chosen by the user; without one the built-in res/raw/adhan.mp3 is played. */
fun adhanFile(context: Context) = File(context.filesDir, "adhan.audio")

/** The adhan being played now, for the screen that accompanies it. */
object AdhanState {
    var prayer by mutableStateOf<String?>(null)
        internal set
    var startedAt by mutableStateOf(0L)
        internal set
    /** Length of the recording in milliseconds. */
    var duration by mutableStateOf(0L)
        internal set
}

/** "13:05" for a moment given in milliseconds. */
fun clockText(millis: Long): String =
    LocaleNumberFormatter.clock(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

/** A [test] only plays the sound: it does not cover the app. */
fun startAdhan(context: Context, prayer: String, test: Boolean = false) {
    context.startForegroundService(
        Intent(context, AdhanService::class.java).putExtra("prayer", prayer).putExtra("test", test)
    )
}

fun stopAdhan(context: Context) {
    context.stopService(Intent(context, AdhanService::class.java))
}

/** Plays the whole adhan, with a button to stop it. */
class AdhanService : Service() {
    private var player: MediaPlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val prayer = intent.getStringExtra("prayer") ?: "Fajr"
        // Shown at once; the times are added when the length of the recording is known.
        val notification = notification(prayer, 0, 0)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION, notification)
        }
        val length = play()
        if (length > 0) {
            val start = System.currentTimeMillis()
            getSystemService(NotificationManager::class.java)
                .notify(NOTIFICATION, notification(prayer, start, start + length))
            if (!intent.getBooleanExtra("test", false)) {
                AdhanState.startedAt = start
                AdhanState.duration = length
                AdhanState.prayer = prayer
            }
        }
        return START_NOT_STICKY
    }

    private fun notification(prayer: String, start: Long, end: Long): Notification {
        val local = Prefs.localized(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("adhan", local.getString(R.string.adhan), NotificationManager.IMPORTANCE_HIGH)
                .apply { setSound(null, null) }
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, AdhanService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        val title = local.getString(R.string.adhan_title, local.getString(prayerLabel(prayer)))
        val text = if (end > 0) {
            local.getString(R.string.adhan_range, clockText(start), clockText(end))
        } else {
            local.getString(R.string.adhan_call)
        }
        val builder = Notification.Builder(this, "adhan")
            .setSmallIcon(R.drawable.ic_prayer)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text + "\n" + local.getString(R.string.adhan_call)))
            .setLargeIcon(com.qutbi.app.ui.bearIcon())
            .setColor(0xFF1F5F7A.toInt())
            .setColorized(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .setDeleteIntent(stop)
            .addAction(Notification.Action.Builder(null, local.getString(R.string.adhan_stop), stop).build())
        // A live count of what is left of the adhan.
        if (end > 0) builder.setWhen(end).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
        return builder.build()
    }

    /** Starts the recording and returns its length, or 0 when it cannot be played. */
    private fun play(): Long {
        player?.release()
        val next = MediaPlayer()
        player = next
        try {
            next.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            next.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK)
            val chosen = adhanFile(this)
            if (chosen.exists()) {
                next.setDataSource(chosen.path)
            } else {
                resources.openRawResourceFd(R.raw.adhan).use {
                    next.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
            }
            next.setOnCompletionListener { stopSelf() }
            next.setOnErrorListener { _, _, _ -> stopSelf(); true }
            next.prepare()
            next.start()
            return next.duration.toLong().coerceAtLeast(0)
        } catch (e: IOException) {
            stopSelf()
        } catch (e: RuntimeException) {
            stopSelf()
        }
        return 0
    }

    override fun onDestroy() {
        player?.release()
        player = null
        AdhanState.prayer = null
        super.onDestroy()
    }
}
