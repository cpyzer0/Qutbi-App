package com.qutbi.app.data

import android.content.Context
import android.graphics.Typeface
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class SurahInfo(val number: Int, val ayat: Int, val meccan: Boolean)

/** A place in the mushaf. */
class AyahRef(val surah: Int, val ayah: Int)

/**
 * The whole Quran (Hafs, Uthmani script), read from the app's assets.
 * Text: quran-json 3.1.2 (CC BY 4.0, from QuranEnc.com). Its letters were compared ayah by ayah
 * with the Tanzil Project text. Divisions: quran-meta (MIT).
 */
class Quran(
    val surahs: List<SurahInfo>,
    private val text: List<List<String>>,
    /** Start of each of the 240 quarters of a hizb. */
    val quarters: List<AyahRef>,
    /** Start of each of the 480 eighths of a hizb (Qalun division, in Hafs numbering). */
    val eighths: List<AyahRef>,
    /** First ayah of each of the 604 pages of the Madani mushaf. */
    val pages: List<AyahRef>,
    /** Plain spelling of every ayah, for searching. */
    private val plain: List<String>
) {
    fun ayat(surah: Int): List<String> = text[surah - 1]
    fun ayah(surah: Int, ayah: Int): String = text[surah - 1][ayah - 1]

    private fun after(a: AyahRef, b: AyahRef) = a.surah > b.surah || (a.surah == b.surah && a.ayah >= b.ayah)

    private fun lastNotAfter(starts: List<AyahRef>, ref: AyahRef): Int {
        var low = 0
        var high = starts.size - 1
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (after(ref, starts[middle])) low = middle else high = middle - 1
        }
        return low
    }

    /** The page (1 to 604) that holds an ayah. */
    fun pageOf(surah: Int, ayah: Int): Int = lastNotAfter(pages, AyahRef(surah, ayah)) + 1

    /** The hizb (1 to 60) that holds an ayah. */
    fun hizbOf(ref: AyahRef): Int = lastNotAfter(quarters, ref) / 4 + 1

    /** The ayat of a page, in order. */
    fun onPage(page: Int): List<AyahRef> {
        val first = pages[page - 1]
        val next = pages.getOrNull(page)
        val found = ArrayList<AyahRef>()
        var surah = first.surah
        var ayah = first.ayah
        while (surah <= 114 && !(next != null && surah == next.surah && ayah == next.ayah)) {
            found.add(AyahRef(surah, ayah))
            if (++ayah > surahs[surah - 1].ayat) {
                surah++
                ayah = 1
            }
        }
        return found
    }

    /** Ayat that begin with the typed words come first, then those that contain them. */
    fun search(query: String): List<AyahRef> {
        val wanted = plainArabic(query)
        if (wanted.length < 2) return emptyList()
        val starting = ArrayList<AyahRef>()
        val containing = ArrayList<AyahRef>()
        var index = 0
        for (surah in surahs) {
            for (ayah in 1..surah.ayat) {
                val line = plain[index++]
                if (line.startsWith(wanted)) starting.add(AyahRef(surah.number, ayah))
                else if (line.contains(wanted)) containing.add(AyahRef(surah.number, ayah))
            }
        }
        return starting + containing
    }

    companion object {
        @Volatile private var loaded: Quran? = null

        /** Reads the assets once. Call it off the main thread. */
        @Synchronized
        fun load(context: Context): Quran {
            loaded?.let { return it }
            fun lines(name: String) = context.assets.open("quran/$name").bufferedReader(Charsets.UTF_8)
                .use { it.readLines() }.filter { it.isNotEmpty() }

            val surahs = ArrayList<SurahInfo>()
            val quarters = ArrayList<AyahRef>()
            val eighths = ArrayList<AyahRef>()
            val pages = ArrayList<AyahRef>()
            for (line in lines("meta.txt")) {
                val part = line.split('|')
                when (part[0]) {
                    "S" -> surahs.add(SurahInfo(part[1].toInt(), part[2].toInt(), part[3] == "1"))
                    "Q" -> quarters.add(AyahRef(part[2].toInt(), part[3].toInt()))
                    "T" -> eighths.add(AyahRef(part[2].toInt(), part[3].toInt()))
                    "P" -> pages.add(AyahRef(part[2].toInt(), part[3].toInt()))
                }
            }
            val text = List(114) { ArrayList<String>() }
            for (file in 1..23) {
                for (line in lines("text%02d.txt".format(java.util.Locale.ROOT, file))) {
                    val part = line.split('|', limit = 3)
                    text[part[0].toInt() - 1].add(part[2])
                }
            }
            val plain = ArrayList<String>(6236)
            for (file in 1..12) plain.addAll(lines("search%02d.txt".format(java.util.Locale.ROOT, file)))

            // Never show an incomplete mushaf.
            check(surahs.size == 114 && surahs.all { text[it.number - 1].size == it.ayat })
            check(text.sumOf { it.size } == 6236 && plain.size == 6236)
            check(quarters.size == 240 && eighths.size == 480 && pages.size == 604)
            // The basmala that opens a surah is not part of its first ayah.
            val basmala = plain[0]
            var start = 0
            for (surah in surahs) {
                if (surah.number != 1) plain[start] = plain[start].removePrefix("$basmala ")
                start += surah.ayat
            }
            return Quran(surahs, text, quarters, eighths, pages, plain).also { loaded = it }
        }
    }
}

/** Removes vowel marks and unifies letter forms, so typing is forgiving. */
fun plainArabic(value: String): String {
    val out = StringBuilder()
    for (c in value) {
        val letter = when (c) {
            'ٱ', 'أ', 'إ', 'آ' -> 'ا'
            'ى', 'ئ' -> 'ي'
            'ة' -> 'ه'
            'ؤ' -> 'و'
            else -> c
        }
        if (letter in 'ء'..'غ' || letter in 'ف'..'ي') out.append(letter)
        else if (letter == ' ' && out.isNotEmpty() && out.last() != ' ') out.append(' ')
    }
    return out.toString().trim()
}

private const val FONT_URL =
    "https://raw.githubusercontent.com/google/fonts/main/ofl/amiriquran/AmiriQuran-Regular.ttf"
private const val FONT_SHA = "e2a47644762d16bdfb6d33e0d8db8c6ff30beae84150ef5a705316bbd829455c"

/**
 * The Amiri Quran typeface (OFL). Uses a copy in the assets if there is one, otherwise downloads
 * it once and checks it. Returns null while offline. Call it off the main thread.
 */
fun quranTypeface(context: Context): Typeface? {
    runCatching { return Typeface.createFromAsset(context.assets, "quran/AmiriQuran.ttf") }
    val file = File(context.filesDir, "AmiriQuran.ttf")
    if (!file.exists()) {
        runCatching {
            val connection = URL(FONT_URL).openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            val bytes = connection.inputStream.use { it.readBytes() }
            val sha = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(java.util.Locale.ROOT, it.toInt() and 0xFF) }
            if (sha == FONT_SHA) file.writeBytes(bytes)
        }
    }
    return if (file.exists()) runCatching { Typeface.createFromFile(file) }.getOrNull() else null
}
