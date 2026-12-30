package com.qutbi.app.data

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import java.io.File

sealed class BookState {
    object Remote : BookState()
    /** [part] is between 0 and 1, or negative while the size is unknown. */
    data class Loading(val part: Float, val waiting: Boolean) : BookState()
    object Ready : BookState()
    object Failed : BookState()
}

/** Where a file was left. */
class Place(val page: Int, val pages: Int, val opened: Long)

class Mark(val page: Int, val note: String)

private class LibraryDb(context: Context) : SQLiteOpenHelper(context, "library.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE place (part TEXT PRIMARY KEY, page INTEGER, pages INTEGER, opened INTEGER)")
        db.execSQL("CREATE TABLE favourite (book TEXT PRIMARY KEY)")
        db.execSQL("CREATE TABLE mark (part TEXT, page INTEGER, note TEXT, PRIMARY KEY (part, page))")
        db.execSQL("CREATE TABLE mine (id TEXT PRIMARY KEY, title TEXT, author TEXT, category TEXT)")
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) = Unit
}

private fun <T> Cursor.all(read: (Cursor) -> T): List<T> = use {
    val list = ArrayList<T>()
    while (moveToNext()) list.add(read(this))
    list
}

/** Cover pictures kept in memory, a quarter of a megabyte or so each. */
private val COVERS = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.byteCount
}

/** Downloads, files, the local database and the cover cache. */
class Library(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("library", Context.MODE_PRIVATE)
    private val manager = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val helper = LibraryDb(app)
    private val db: SQLiteDatabase get() = helper.writableDatabase

    init {
        moveOldPlaces()
    }

    /** The first version kept the reading places in the preferences. */
    private fun moveOldPlaces() {
        val last = prefs.getString("last", null)
        val old = prefs.all.keys.filter { it.startsWith("page_") }
        if (old.isEmpty()) return
        val edit = prefs.edit()
        old.forEach { name ->
            val key = name.removePrefix("page_")
            put(key, prefs.getInt(name, 0), prefs.getInt("pages_$key", 0), if (key == last) 2L else 1L)
            edit.remove(name).remove("pages_$key")
        }
        edit.remove("last").apply()
    }

    fun books(): List<Book> = CATALOG + db.rawQuery("SELECT id, title, author, category FROM mine", null).all {
        val id = it.getString(0)
        Book(id, it.getString(1), it.getString(2), it.getString(3), "كتاب أضفته من هاتفك.",
            listOf(Part(id, "", "", "")))
    }

    private fun folder() = File(app.getExternalFilesDir(null), "books").apply { mkdirs() }
    fun file(part: Part) = File(folder(), part.key + ".pdf")
    private fun temp(part: Part) = File(folder(), part.key + ".part")
    private fun cover(part: Part) = File(app.cacheDir, "cover_" + part.key + ".jpg")

    fun places(): Map<String, Place> = db.rawQuery("SELECT part, page, pages, opened FROM place", null)
        .all { it.getString(0) to Place(it.getInt(1), it.getInt(2), it.getLong(3)) }.toMap()

    fun page(part: Part) = places()[part.key]?.page ?: 0

    fun keep(part: Part, page: Int, pages: Int) = put(part.key, page, pages, System.currentTimeMillis())

    private fun put(key: String, page: Int, pages: Int, opened: Long) {
        val row = ContentValues()
        row.put("part", key)
        row.put("page", page)
        row.put("pages", pages)
        row.put("opened", opened)
        db.replace("place", null, row)
    }

    fun favourites(): Set<String> =
        db.rawQuery("SELECT book FROM favourite", null).all { it.getString(0) }.toSet()

    fun favourite(book: Book, on: Boolean) {
        if (on) {
            val row = ContentValues()
            row.put("book", book.id)
            db.replace("favourite", null, row)
        } else {
            db.delete("favourite", "book = ?", arrayOf(book.id))
        }
    }

    fun marks(part: Part): List<Mark> = db.rawQuery(
        "SELECT page, note FROM mark WHERE part = ? ORDER BY page", arrayOf(part.key)
    ).all { Mark(it.getInt(0), it.getString(1)) }

    fun mark(part: Part, page: Int, note: String) {
        val row = ContentValues()
        row.put("part", part.key)
        row.put("page", page)
        row.put("note", note)
        db.replace("mark", null, row)
    }

    fun unmark(part: Part, page: Int) {
        db.delete("mark", "part = ? AND page = ?", arrayOf(part.key, page.toString()))
    }

    var night: Int
        get() = prefs.getInt("paper", 0)
        set(value) = prefs.edit().putInt("paper", value).apply()

    var scrolling: Boolean
        get() = prefs.getBoolean("scrolling", false)
        set(value) = prefs.edit().putBoolean("scrolling", value).apply()

    /** Copies a PDF chosen on the phone into the library. Returns false if it is not one. */
    fun add(source: Uri, title: String, author: String, category: String): Boolean {
        val id = "mine_" + System.currentTimeMillis()
        val target = File(folder(), "$id.pdf")
        try {
            app.contentResolver.openInputStream(source)?.use { input ->
                target.outputStream().use { input.copyTo(it) }
            }
        } catch (e: Exception) {
            target.delete()
            return false
        }
        if (!isPdf(target)) {
            target.delete()
            return false
        }
        val row = ContentValues()
        row.put("id", id)
        row.put("title", title)
        row.put("author", author)
        row.put("category", category)
        db.insert("mine", null, row)
        return true
    }

    /** False when the system refuses to start the download. */
    fun download(part: Part): Boolean = try {
        // The system adds a suffix instead of replacing, so clear the old attempt.
        cancel(part)
        folder()
        val request = DownloadManager.Request(Uri.parse(part.url))
            .setTitle(part.key)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationInExternalFilesDir(app, null, "books/" + part.key + ".part")
        prefs.edit().putLong("dl_" + part.key, manager.enqueue(request)).apply()
        true
    } catch (e: Exception) {
        false
    }

    fun cancel(part: Part) {
        val id = prefs.getLong("dl_" + part.key, -1)
        if (id >= 0) manager.remove(id)
        temp(part).delete()
        prefs.edit().remove("dl_" + part.key).apply()
    }

    fun delete(part: Part) {
        cancel(part)
        file(part).delete()
        cover(part).delete()
        COVERS.remove(part.key)
    }

    /** Removes a book added from the phone, with everything saved about it. */
    fun forget(book: Book) {
        book.parts.forEach {
            delete(it)
            db.delete("place", "part = ?", arrayOf(it.key))
            db.delete("mark", "part = ?", arrayOf(it.key))
        }
        favourite(book, false)
        db.delete("mine", "id = ?", arrayOf(book.id))
    }

    /** Also moves a finished download into its final place. */
    fun state(part: Part): BookState {
        if (file(part).exists()) return BookState.Ready
        val id = prefs.getLong("dl_" + part.key, -1)
        if (id < 0) return BookState.Remote
        manager.query(DownloadManager.Query().setFilterById(id)).use { row ->
            if (!row.moveToFirst()) {
                cancel(part)
                return BookState.Remote
            }
            val status = row.getInt(row.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            if (status == DownloadManager.STATUS_SUCCESSFUL) {
                val done = temp(part)
                if (isPdf(done) && done.renameTo(file(part))) {
                    prefs.edit().remove("dl_" + part.key).apply()
                    return BookState.Ready
                }
                cancel(part)
                return BookState.Failed
            }
            if (status == DownloadManager.STATUS_FAILED) {
                cancel(part)
                return BookState.Failed
            }
            val got = row.getLong(row.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val all = row.getLong(row.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            return BookState.Loading(
                if (all > 0) got.toFloat() / all else -1f,
                status == DownloadManager.STATUS_PAUSED
            )
        }
    }

    /** The first page of a downloaded file, from memory, then disk, then drawn once. */
    fun coverOf(part: Part): Bitmap? {
        COVERS.get(part.key)?.let { return it }
        if (!file(part).exists()) return null
        val saved = cover(part)
        val picture = (if (saved.exists()) BitmapFactory.decodeFile(saved.path) else null)
            ?: draw(file(part))?.also { bitmap ->
                saved.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            }
        if (picture != null) COVERS.put(part.key, picture)
        return picture
    }

    private fun draw(file: File): Bitmap? = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { source ->
            val renderer = PdfRenderer(source)
            try {
                val page = renderer.openPage(0)
                try {
                    val width = 300
                    val height = (width.toLong() * page.height / page.width).toInt().coerceIn(1, 600)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                } finally {
                    page.close()
                }
            } finally {
                renderer.close()
            }
        }
    } catch (e: Exception) {
        null
    }

    private fun isPdf(file: File): Boolean = try {
        file.inputStream().use { input ->
            val head = ByteArray(4)
            input.read(head) == 4 && String(head, Charsets.US_ASCII) == "%PDF"
        }
    } catch (e: Exception) {
        false
    }
}
