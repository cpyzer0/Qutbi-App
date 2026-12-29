package com.qutbi.app.data

import org.json.JSONException
import org.json.JSONObject

/** Bills, study items and study resources are stored as records of these kinds. */
const val KIND_BILL = "bill"
const val KIND_STUDY = "study"
const val KIND_RESOURCE = "resource"

/** Days before the due date at which a bill counts as due soon. */
const val BILL_SOON_DAYS = 5L
const val EXAM_SOON_DAYS = 3L

enum class BillType { ELECTRICITY, WATER, INTERNET, PHONE, RENT, SUBSCRIPTION, GAS, OTHER }

data class Bill(
    val id: Long = 0,
    val name: String,
    val type: BillType,
    val amount: Double,
    val currency: String = "DZD",
    /** Due date as an epoch day. */
    val due: Long,
    val paid: Boolean = false,
    val paidDay: Long? = null,
    val notes: String = "",
    val reminder: Boolean = true,
    val created: Long = System.currentTimeMillis()
) {
    fun overdue(today: Long) = !paid && due < today
    fun soon(today: Long) = !paid && due - today in 0L..BILL_SOON_DAYS

    fun json(): JSONObject = JSONObject()
        .put("name", name).put("type", type.name).put("amount", amount).put("currency", currency)
        .put("due", due).put("paid", paid).put("paidDay", paidDay ?: JSONObject.NULL)
        .put("notes", notes).put("reminder", reminder).put("created", created)

    companion object {
        fun from(record: Record): Bill? = try {
            val o = JSONObject(record.data)
            Bill(
                id = record.id,
                name = o.getString("name"),
                type = BillType.values().firstOrNull { it.name == o.optString("type") } ?: BillType.OTHER,
                amount = o.getDouble("amount"),
                currency = o.optString("currency", "DZD"),
                due = o.getLong("due"),
                paid = o.optBoolean("paid"),
                paidDay = if (o.isNull("paidDay")) null else o.getLong("paidDay"),
                notes = o.optString("notes"),
                reminder = o.optBoolean("reminder", true),
                created = o.optLong("created")
            )
        } catch (e: JSONException) {
            null
        }
    }
}

enum class StudyType { HOMEWORK, MEMORIZATION, EXAM, TASK }

data class StudyItem(
    val id: Long = 0,
    val title: String,
    val subject: String,
    val type: StudyType,
    val due: Long,
    /** Minute of the day, or -1 when no time was chosen. */
    val minute: Int = -1,
    val done: Boolean = false,
    val notes: String = "",
    val reminder: Boolean = true
) {
    fun overdue(today: Long) = !done && due < today

    /** Worth a worried panda: forgotten work, or an exam that is close. */
    fun pressing(today: Long) = !done && (due < today || type == StudyType.EXAM && due - today <= EXAM_SOON_DAYS)

    fun json(): JSONObject = JSONObject()
        .put("title", title).put("subject", subject).put("type", type.name).put("due", due)
        .put("minute", minute).put("done", done).put("notes", notes).put("reminder", reminder)

    companion object {
        fun from(record: Record): StudyItem? = try {
            val o = JSONObject(record.data)
            StudyItem(
                id = record.id,
                title = o.getString("title"),
                subject = o.optString("subject"),
                type = StudyType.values().firstOrNull { it.name == o.optString("type") } ?: StudyType.TASK,
                due = o.getLong("due"),
                minute = o.optInt("minute", -1),
                done = o.optBoolean("done"),
                notes = o.optString("notes"),
                reminder = o.optBoolean("reminder", true)
            )
        } catch (e: JSONException) {
            null
        }
    }
}

data class Resource(
    val id: Long = 0,
    val title: String,
    val url: String,
    val subject: String = "",
    val notes: String = ""
) {
    val videoId: String? get() = youtubeId(url)

    fun json(): JSONObject = JSONObject()
        .put("title", title).put("url", url).put("subject", subject).put("notes", notes)

    companion object {
        fun from(record: Record): Resource? = try {
            val o = JSONObject(record.data)
            Resource(record.id, o.getString("title"), o.getString("url"), o.optString("subject"), o.optString("notes"))
        } catch (e: JSONException) {
            null
        }
    }
}

private val YOUTUBE = Regex(
    "^https?://(?:www\\.|m\\.)?(?:youtube\\.com/(?:watch\\?(?:.*&)?v=|shorts/|live/|embed/)|youtu\\.be/)([A-Za-z0-9_-]{11})",
    RegexOption.IGNORE_CASE
)

fun youtubeId(url: String): String? = YOUTUBE.find(url.trim())?.groupValues?.get(1)

/** A web address with http or https and a host; "https://" is added when missing. */
fun webAddress(text: String): String? {
    val typed = text.trim()
    if (typed.isEmpty() || typed.any { it.isWhitespace() }) return null
    val url = if (typed.contains("://")) typed else "https://$typed"
    val scheme = url.substringBefore("://").lowercase()
    val host = url.substringAfter("://").substringBefore('/').substringBefore('?')
    return if ((scheme == "http" || scheme == "https") && host.contains('.')) url else null
}

fun List<Record>.bills(): List<Bill> = filter { it.kind == KIND_BILL }.mapNotNull { Bill.from(it) }
fun List<Record>.studyItems(): List<StudyItem> = filter { it.kind == KIND_STUDY }.mapNotNull { StudyItem.from(it) }
fun List<Record>.resources(): List<Resource> = filter { it.kind == KIND_RESOURCE }.mapNotNull { Resource.from(it) }
