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
import com.qutbi.app.MainActivity
import com.qutbi.app.R
import com.qutbi.app.data.BILL_SOON_DAYS
import com.qutbi.app.data.Bill
import com.qutbi.app.data.Prefs
import com.qutbi.app.data.Record
import com.qutbi.app.data.StudyItem
import com.qutbi.app.data.StudyType
import com.qutbi.app.data.TaskStore
import com.qutbi.app.data.bills
import com.qutbi.app.data.studyItems
import com.qutbi.app.ui.PandaSkin
import com.qutbi.app.ui.ShihabSkin
import com.qutbi.app.ui.bearAvatar
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private const val ACTION_REMIND = "com.qutbi.app.REMIND"
private const val MAX_REMINDERS = 80
private const val BILL = "bill"
private const val EXAM = "exam"
private const val DAILY = "daily"

private class Event(val at: Long, val type: String, val id: Long, val key: String)

/** 1234.5 as "1234.50", 1200.0 as "1200". */
fun amountText(amount: Double): String =
    if (amount == Math.floor(amount)) String.format(Locale.US, "%.0f", amount)
    else String.format(Locale.US, "%.2f", amount)

private fun millis(day: Long, time: LocalTime): Long =
    LocalDate.ofEpochDay(day).atTime(time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** Bill, exam and homework reminders, rebuilt from the stored records. */
object Reminders {
    private fun fired(context: Context) = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)

    private fun load(context: Context): List<Record> {
        val store = TaskStore(context)
        return try {
            store.records()
        } finally {
            store.close()
        }
    }

    private fun pending(context: Context, code: Int, event: Event?): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).setAction(ACTION_REMIND)
        if (event != null) {
            intent.putExtra("type", event.type).putExtra("id", event.id).putExtra("key", event.key)
        }
        return PendingIntent.getBroadcast(
            context, code, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun schedule(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java)
        for (code in 0 until MAX_REMINDERS) manager.cancel(pending(context, code, null))
        val records = load(context)
        val done = fired(context)
        val now = System.currentTimeMillis()
        val today = LocalDate.now().toEpochDay()
        val morning = LocalTime.of(9, 0)
        val events = ArrayList<Event>()

        /** A reminder whose time has passed is shown at once, but only one time. */
        fun add(at: Long, type: String, id: Long, key: String) {
            if (at > now) events.add(Event(at, type, id, key))
            else if (!done.getBoolean(key, false)) events.add(Event(now + 3000, type, id, key))
        }

        for (bill in records.bills()) {
            if (bill.paid || !bill.reminder || bill.due < today) continue
            add(millis(bill.due - BILL_SOON_DAYS, morning), BILL, bill.id, "bill:${bill.id}:${bill.due}")
        }
        val study = records.studyItems().filter { !it.done && it.reminder }
        for (exam in study.filter { it.type == StudyType.EXAM && it.due >= today }) {
            val three = millis(exam.due - 3, morning)
            val one = millis(exam.due - 1, morning)
            // When both moments have passed, one notification is enough.
            if (one > now || three > now) add(three, EXAM, exam.id, "exam:${exam.id}:${exam.due}:3")
            add(one, EXAM, exam.id, "exam:${exam.id}:${exam.due}:1")
        }
        if (study.any { it.type != StudyType.EXAM }) {
            val evening = LocalDateTime.of(LocalDate.now(), LocalTime.of(18, 0))
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val at = if (evening > now) evening else millis(today + 1, LocalTime.of(18, 0))
            events.add(Event(at, DAILY, 0, DAILY))
        }
        events.sortBy { it.at }
        events.take(MAX_REMINDERS).forEachIndexed { code, event ->
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, event.at, pending(context, code, event))
        }
    }

    internal fun notify(context: Context, intent: Intent) {
        val type = intent.getStringExtra("type") ?: return
        val key = intent.getStringExtra("key") ?: return
        // Marked even without permission, so a past reminder is never retried in a loop.
        if (type != DAILY) fired(context).edit().putBoolean(key, true).apply()
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val id = intent.getLongExtra("id", 0)
        val records = load(context)
        val local = Prefs.localized(context)
        val today = LocalDate.now().toEpochDay()
        val dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            .withLocale(Locale.forLanguageTag(local.getString(R.string.locale_tag)))
        fun date(day: Long) = LocalDate.ofEpochDay(day).format(dates)

        when (type) {
            BILL -> {
                val bill: Bill = records.bills().firstOrNull { it.id == id && !it.paid } ?: return
                post(
                    context, local, true, id,
                    local.getString(R.string.bill_notify_title, bill.name),
                    local.getString(R.string.bill_notify_body, date(bill.due), amountText(bill.amount), bill.currency)
                )
            }
            EXAM -> {
                val exam: StudyItem = records.studyItems().firstOrNull { it.id == id && !it.done } ?: return
                post(
                    context, local, false, id,
                    local.getString(R.string.exam_notify_title, exam.title),
                    local.getString(R.string.exam_notify_body, date(exam.due))
                )
            }
            else -> {
                val waiting = records.studyItems().filter {
                    !it.done && it.reminder && it.type != StudyType.EXAM && it.due <= today + 1
                }
                if (waiting.isEmpty()) return
                post(
                    context, local, false, 0,
                    local.getString(R.string.homework_notify_title),
                    waiting.joinToString(local.getString(R.string.list_separator)) { it.title }
                )
            }
        }
    }

    private fun post(context: Context, local: Context, bills: Boolean, id: Long, title: String, text: String) {
        val channel = if (bills) "bills_reminders" else "study_reminders"
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                channel,
                local.getString(if (bills) R.string.bills_channel else R.string.study_channel),
                NotificationManager.IMPORTANCE_HIGH
            )
        )
        val section = if (bills) "bills" else "study"
        val open = Intent(context, MainActivity::class.java)
            .setData(Uri.parse("qutbi://$section/$id"))
            .putExtra("open", section)
            .putExtra("item", id)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val notification = Notification.Builder(context, channel)
            .setSmallIcon(if (bills) R.drawable.ic_notify_bill else R.drawable.ic_notify_study)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setLargeIcon(bearAvatar(if (bills) ShihabSkin else PandaSkin))
            .setContentIntent(
                PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            )
            .setAutoCancel(true)
            .build()
        manager.notify(section, id.toInt(), notification)
    }
}

/** Shows study and bill reminders and sets them again after a reboot or a clock change. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REMIND) Reminders.notify(context, intent)
        Reminders.schedule(context)
    }
}
