package com.qutbi.app.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import com.qutbi.app.MainActivity
import com.qutbi.app.R
import com.qutbi.app.data.Clock
import com.qutbi.app.data.FocusSettings
import com.qutbi.app.data.Outcome
import com.qutbi.app.data.Phase
import com.qutbi.app.data.Pomodoro
import com.qutbi.app.data.Prefs
import com.qutbi.app.data.Record
import com.qutbi.app.data.Run
import com.qutbi.app.data.Session
import com.qutbi.app.data.Step
import com.qutbi.app.data.TaskStore
import com.qutbi.app.ui.PandaSkin
import com.qutbi.app.ui.bearAvatar
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.json.JSONException
import org.json.JSONObject

const val KIND_FOCUS = "focus"

private const val FOCUS_PREFS = "pomodoro"
private const val ACTION_PHASE_END = "com.qutbi.app.FOCUS_END"
private const val NOTICE_ID = 4100

/** The stored timer: state, alarm, notification and the history of focus sessions. */
object Focus {
    private fun prefs(context: Context) = context.getSharedPreferences(FOCUS_PREFS, Context.MODE_PRIVATE)

    fun clock(context: Context) = Clock(
        System.currentTimeMillis(),
        SystemClock.elapsedRealtime(),
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
    )

    private fun today() = LocalDate.now().toEpochDay()

    fun settings(context: Context): FocusSettings {
        val p = prefs(context)
        val read = FocusSettings(
            p.getInt("focus", 25), p.getInt("short", 5), p.getInt("long", 15), p.getBoolean("sound", true)
        )
        return if (read.valid) read else FocusSettings()
    }

    fun saveSettings(context: Context, value: FocusSettings) {
        if (!value.valid) return
        prefs(context).edit().putInt("focus", value.focus).putInt("short", value.short)
            .putInt("long", value.long).putBoolean("sound", value.sound).apply()
    }

    fun session(context: Context): Session {
        val text = prefs(context).getString("session", null) ?: return Session()
        return try {
            val o = JSONObject(text)
            Session(
                Phase.valueOf(o.getString("phase")), Run.valueOf(o.getString("run")),
                o.getLong("total"), o.getLong("left"), o.getLong("endElapsed"), o.getLong("endWall"),
                o.getInt("boot"), o.getLong("id"), o.getLong("taskId"), o.getInt("cycle"), o.getLong("cycleDay")
            )
        } catch (e: JSONException) {
            Session()
        } catch (e: IllegalArgumentException) {
            Session()
        }
    }

    private fun save(context: Context, s: Session) {
        val o = JSONObject().put("phase", s.phase.name).put("run", s.run.name).put("total", s.total)
            .put("left", s.left).put("endElapsed", s.endElapsed).put("endWall", s.endWall).put("boot", s.boot)
            .put("id", s.id).put("taskId", s.taskId).put("cycle", s.cycle).put("cycleDay", s.cycleDay)
        prefs(context).edit().putString("session", o.toString()).commit()
    }

    /**
     * Ends the running phase if its time is over. The finished state is saved first, so the screen
     * and the alarm cannot both record or announce it. True when this call ended it.
     */
    @Synchronized
    fun settle(context: Context): Boolean {
        val before = session(context)
        val step = Pomodoro.finish(before, clock(context), today())
        if (step.session == before) return false
        save(context, step.session)
        record(context, step.outcome)
        cancelAlarm(context)
        notifyEnd(context, step.session)
        return true
    }

    @Synchronized
    private fun change(context: Context, action: (Session, Clock) -> Step) {
        settle(context)
        val step = action(session(context), clock(context))
        save(context, step.session)
        record(context, step.outcome)
        context.getSystemService(NotificationManager::class.java).cancel(NOTICE_ID)
        schedule(context)
    }

    fun start(context: Context) =
        change(context) { s, now -> Step(Pomodoro.start(s, settings(context), now, today())) }

    fun pause(context: Context) = change(context) { s, now -> Step(Pomodoro.pause(s, now)) }

    fun resume(context: Context) = change(context) { s, now -> Step(Pomodoro.resume(s, now)) }

    fun skip(context: Context) = change(context) { s, now -> Pomodoro.skip(s, now) }

    fun end(context: Context) = change(context) { s, now -> Pomodoro.end(s, now) }

    /** The task of a running or paused session is not replaced. */
    fun choose(context: Context, taskId: Long) = change(context) { s, _ ->
        Step(if (s.active) s else s.copy(taskId = taskId))
    }

    private fun record(context: Context, outcome: Outcome?) {
        if (outcome == null) return
        val day = Instant.ofEpochMilli(outcome.endWall).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        val data = JSONObject().put("day", day).put("millis", outcome.millis)
            .put("completed", outcome.completed).put("taskId", outcome.taskId)
        val store = TaskStore(context)
        try {
            store.saveRecord(Record(0, KIND_FOCUS, data.toString()))
        } finally {
            store.close()
        }
    }

    private fun alarm(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, FocusReceiver::class.java).setAction(ACTION_PHASE_END),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun cancelAlarm(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(alarm(context))
    }

    /** One alarm at most. It runs on the start-up clock, so changing the time does not move it. */
    fun schedule(context: Context) {
        cancelAlarm(context)
        val s = session(context)
        if (s.run != Run.RUNNING) return
        val at = SystemClock.elapsedRealtime() + Pomodoro.remaining(s, clock(context))
        val manager = context.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
            manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, alarm(context))
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, alarm(context))
        }
    }

    private fun notifyEnd(context: Context, s: Session) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val local = Prefs.localized(context)
        val sound = settings(context).sound
        val channel = if (sound) "focus_sound" else "focus_silent"
        val manager = context.getSystemService(NotificationManager::class.java)
        val made = NotificationChannel(
            channel,
            local.getString(if (sound) R.string.focus_channel else R.string.focus_channel_silent),
            NotificationManager.IMPORTANCE_HIGH
        )
        if (!sound) {
            made.setSound(null, null)
            made.enableVibration(false)
        }
        manager.createNotificationChannel(made)
        val open = Intent(context, MainActivity::class.java)
            .setData(Uri.parse("qutbi://focus"))
            .putExtra("open", "focus")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val focus = s.phase == Phase.FOCUS
        val title = local.getString(if (focus) R.string.focus_done_title else R.string.break_done_title)
        val text = local.getString(if (focus) R.string.focus_done_body else R.string.break_done_body)
        val notification = Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notify_study)
            .setLargeIcon(bearAvatar(PandaSkin))
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(
                PendingIntent.getActivity(context, 1, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            )
            .setAutoCancel(true)
            .build()
        manager.notify(NOTICE_ID, notification)
    }
}

/** The end of a phase, and putting the alarm back after a restart or an update. */
class FocusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!Focus.settle(context)) Focus.schedule(context)
    }
}
