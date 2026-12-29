package com.qutbi.app.data

import android.content.Context
import com.qutbi.app.prayer.PrayerRepo
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val AI_PREFS = "qutbi_ai"
private const val AI_LIMIT = 100
private const val AI_MAX_REPLY = 200_000

/** The server address and key are typed by the user; nothing secret is built into the app. */
class AiSettings(context: Context) {
    private val prefs = context.getSharedPreferences(AI_PREFS, Context.MODE_PRIVATE)

    var url: String
        get() = prefs.getString("url", "") ?: ""
        set(value) { prefs.edit().putString("url", value.trim().trimEnd('/')).apply() }

    var key: String
        get() = prefs.getString("key", "") ?: ""
        set(value) { prefs.edit().putString("key", value.trim()).apply() }

    val ready: Boolean get() = url.startsWith("https://") && key.length >= 16
}

class AiReply(val text: String, val actions: List<JSONObject>, val state: JSONObject?, val open: String?)

/** code is the HTTP status, or 0 when the server could not be reached. */
class AiError(val code: Int) : IOException()

/**
 * What the assistant may know: tasks, bills, study items, note titles with a short start,
 * and today's prayer times. Vault records are never read here.
 */
fun aiContext(context: Context, tasks: List<Task>, records: List<Record>): JSONObject {
    val today = LocalDate.now()
    fun iso(day: Long) = LocalDate.ofEpochDay(day).toString()

    val taskList = JSONArray()
    tasks.filter { !it.done }.take(AI_LIMIT).forEach {
        val row = JSONObject().put("id", it.id).put("title", it.title).put("done", false)
        val due = it.dueDay
        if (due != null) row.put("due", iso(due))
        taskList.put(row)
    }
    val billList = JSONArray()
    records.bills().filter { !it.paid }.take(AI_LIMIT).forEach {
        billList.put(
            JSONObject().put("id", it.id).put("name", it.name).put("billType", it.type.name)
                .put("amount", it.amount).put("currency", it.currency).put("due", iso(it.due)).put("paid", false)
        )
    }
    val studyList = JSONArray()
    records.studyItems().filter { !it.done }.take(AI_LIMIT).forEach {
        studyList.put(
            JSONObject().put("id", it.id).put("title", it.title).put("subject", it.subject)
                .put("type", it.type.name).put("due", iso(it.due)).put("done", false)
        )
    }
    val noteList = JSONArray()
    records.filter { it.kind == "note" }.take(AI_LIMIT).forEach {
        try {
            val note = JSONObject(it.data)
            noteList.put(
                JSONObject().put("id", it.id).put("title", note.optString("title"))
                    .put("snippet", note.optString("body").take(80))
            )
        } catch (e: JSONException) {
            // A damaged note is left out.
        }
    }
    val prayers = JSONObject()
    val clock = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    PrayerRepo(context.applicationContext).day(today)?.times?.forEach { (name, time) ->
        prayers.put(name, time.format(clock))
    }
    return JSONObject().put("today", today.toString()).put("tasks", taskList).put("bills", billList)
        .put("study", studyList).put("notes", noteList).put("prayers", prayers)
}

/** Blocking call; run it off the main thread. */
fun askServer(settings: AiSettings, message: String, context: JSONObject, state: JSONObject?): AiReply {
    val body = JSONObject().put("message", message.take(500)).put("context", context)
        .put("state", state ?: JSONObject.NULL).toString().toByteArray()
    var connection: HttpURLConnection? = null
    try {
        val open = URL(settings.url + "/chat").openConnection() as HttpURLConnection
        connection = open
        open.requestMethod = "POST"
        open.connectTimeout = 15_000
        open.readTimeout = 20_000
        // The key must not follow a redirect to another host.
        open.instanceFollowRedirects = false
        open.doOutput = true
        open.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        open.setRequestProperty("X-Qutbi-Key", settings.key)
        open.outputStream.use { it.write(body) }
        val code = open.responseCode
        if (code != 200) throw AiError(code)
        val text = open.inputStream.bufferedReader().use { reader ->
            val out = StringBuilder()
            val chunk = CharArray(4096)
            while (true) {
                val read = reader.read(chunk)
                if (read < 0) break
                out.append(chunk, 0, read)
                if (out.length > AI_MAX_REPLY) throw AiError(413)
            }
            out.toString()
        }
        val json = JSONObject(text)
        val list = json.optJSONArray("actions") ?: JSONArray()
        val actions = ArrayList<JSONObject>()
        for (index in 0 until minOf(list.length(), 10)) {
            val action = list.optJSONObject(index)
            if (action != null) actions.add(action)
        }
        val page = if (json.isNull("open")) null else json.optString("open")
        return AiReply(json.getString("reply").take(4000), actions, json.optJSONObject("state"), page)
    } catch (e: AiError) {
        throw e
    } catch (e: IOException) {
        throw AiError(0)
    } catch (e: JSONException) {
        throw AiError(502)
    } catch (e: IllegalArgumentException) {
        throw AiError(0)
    } finally {
        connection?.disconnect()
    }
}

/** A change proposed by the server, checked on the phone before it can be shown or applied. */
sealed class AiChange {
    class AddTask(val title: String, val due: Long, val priority: Int) : AiChange()
    class AddNote(val title: String, val body: String) : AiChange()
    class AddBill(val name: String, val type: BillType, val amount: Double, val currency: String, val due: Long) : AiChange()
    class AddStudy(val title: String, val subject: String, val type: StudyType, val due: Long) : AiChange()
    class CompleteTask(val id: Long, val title: String) : AiChange()
    class CompleteStudy(val id: Long, val title: String) : AiChange()
    class PayBill(val id: Long, val name: String) : AiChange()
}

/** null for anything unknown or malformed, so it is never applied. */
fun aiChange(json: JSONObject): AiChange? {
    fun text(name: String, limit: Int) = json.optString(name).trim().take(limit)
    val due: Long? = try {
        LocalDate.parse(json.optString("due")).toEpochDay()
    } catch (e: java.time.format.DateTimeParseException) {
        null
    }
    val id = json.optLong("id", 0L)
    return when (json.optString("type")) {
        "add_task" -> {
            val title = text("title", 120)
            if (title.isEmpty() || due == null) null
            else AiChange.AddTask(title, due, json.optInt("priority", 1).coerceIn(0, 2))
        }
        "add_note" -> {
            val body = text("body", 500)
            if (body.isEmpty()) null else AiChange.AddNote(text("title", 120), body)
        }
        "add_bill" -> {
            val name = text("name", 80)
            val amount = json.optDouble("amount", -1.0)
            if (name.isEmpty() || due == null || !(amount > 0.0 && amount < 1e9)) null
            else AiChange.AddBill(
                name,
                BillType.values().firstOrNull { it.name == json.optString("billType") } ?: BillType.OTHER,
                amount,
                if (json.optString("currency") == "MAD") "MAD" else "DZD",
                due
            )
        }
        "add_study" -> {
            val title = text("title", 120)
            if (title.isEmpty() || due == null) null
            else AiChange.AddStudy(
                title,
                text("subject", 80),
                StudyType.values().firstOrNull { it.name == json.optString("studyType") } ?: StudyType.TASK,
                due
            )
        }
        "complete_task" -> if (id > 0) AiChange.CompleteTask(id, text("title", 120)) else null
        "complete_study" -> if (id > 0) AiChange.CompleteStudy(id, text("title", 120)) else null
        "pay_bill" -> if (id > 0) AiChange.PayBill(id, text("name", 80)) else null
        else -> null
    }
}
