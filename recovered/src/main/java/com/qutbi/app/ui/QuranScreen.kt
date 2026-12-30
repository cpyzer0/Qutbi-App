package com.qutbi.app.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qutbi.app.R
import com.qutbi.app.RecordsViewModel
import com.qutbi.app.data.AyahRef
import com.qutbi.app.data.Quran
import com.qutbi.app.data.quranTypeface
import com.qutbi.app.ui.theme.LocaleNumberFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal const val FAVOURITE = "quranfav"
internal const val PREFS = "quran_reader"

/** The Quran section: the mushaf, search, favourites and the memorisation journal. */
@Composable
fun QuranScreen(model: RecordsViewModel) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var failed by remember { mutableStateOf(false) }
    val quran by produceState<Quran?>(null) {
        value = withContext(Dispatchers.IO) { runCatching { Quran.load(context.applicationContext) }.getOrNull() }
        failed = value == null
    }
    val font by produceState<FontFamily>(FontFamily.Serif) {
        val face = withContext(Dispatchers.IO) { quranTypeface(context.applicationContext) }
        if (face != null) value = FontFamily(androidx.compose.ui.text.font.Typeface(face))
    }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var openSurah by rememberSaveable { mutableIntStateOf(0) }
    var openAyah by rememberSaveable { mutableIntStateOf(1) }
    val open: (Int, Int) -> Unit = { surah, ayah -> openAyah = ayah; openSurah = surah }

    val data = quran
    if (data == null) {
        Text(stringResource(if (failed) R.string.quran_load_error else R.string.quran_loading), Modifier.padding(24.dp))
        return
    }
    if (openSurah != 0) {
        BackHandler { openSurah = 0 }
        MushafReader(data, model, font, openSurah, openAyah, { openSurah = 0 }) {
            tab = 1
            openSurah = 0
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Segmented(
                listOf(
                    stringResource(R.string.quran_tab_surahs), stringResource(R.string.quran_tab_search),
                    stringResource(R.string.quran_tab_favourites), stringResource(R.string.quran_tab_hifz)
                ),
                tab
            ) { tab = it }
        }
        when (tab) {
            0 -> SurahIndex(data, prefs.getInt("surah", 0), prefs.getInt("ayah", 1), open)
            1 -> SearchTab(data, font, open)
            2 -> FavouritesTab(data, model, font, open)
            else -> HifzTab(data, model, open)
        }
    }
}

/** Arabic text laid out right to left, whatever the language of the app. */
@Composable
internal fun ArabicText(value: String, font: FontFamily, size: Int, modifier: Modifier = Modifier) {
    Text(
        value,
        modifier.fillMaxWidth(),
        style = TextStyle(
            color = MaterialTheme.colorScheme.onSurface,
            fontFamily = font,
            fontSize = size.sp,
            lineHeight = (size * 2.1f).sp,
            textAlign = TextAlign.Right,
            textDirection = TextDirection.Rtl
        )
    )
}

internal fun digits(number: Int) = LocaleNumberFormatter.number(number)

@Composable
internal fun surahTitle(surah: Int) = stringResource(R.string.surah_name, SURAHS[surah - 1])

@Composable
private fun refText(ref: AyahRef) =
    stringResource(R.string.ayah_ref, SURAHS[ref.surah - 1], digits(ref.ayah))

@Composable
private fun SurahIndex(quran: Quran, lastSurah: Int, lastAyah: Int, open: (Int, Int) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    // "2:255" jumps to an ayah.
    val jump = query.trim().split(':').takeIf { it.size == 2 }?.let {
        val s = it[0].trim().toIntOrNull()
        val a = it[1].trim().toIntOrNull()
        if (s != null && a != null && s in 1..114 && a in 1..quran.surahs[s - 1].ayat) AyahRef(s, a) else null
    }
    val wanted = com.qutbi.app.data.plainArabic(query)
    val number = query.trim().toIntOrNull()
    val shown = quran.surahs.filter {
        query.isBlank() || it.number == number || it.number == jump?.surah ||
            (wanted.isNotEmpty() && com.qutbi.app.data.plainArabic(SURAHS[it.number - 1]).contains(wanted))
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            QField(query, { query = it }, stringResource(R.string.quran_goto_hint), icon = QIcons.Search)
        }
        if (jump != null) item {
            PrimaryButton(refText(jump), icon = QIcons.Quran) { open(jump.surah, jump.ayah) }
        }
        if (lastSurah != 0 && query.isBlank()) item {
            QCard(Modifier.fillMaxWidth()) {
                SettingRow(
                    stringResource(R.string.quran_continue) + " · " + refText(AyahRef(lastSurah, lastAyah)),
                    QIcons.Quran,
                    onClick = { open(lastSurah, lastAyah) }
                ) { Icon(QIcons.Chevron, null, Modifier.size(20.dp)) }
            }
        }
        items(shown, key = { it.number }) { surah ->
            QCard(Modifier.fillMaxWidth().clickable { open(surah.number, 1) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pill(digits(surah.number))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(surahTitle(surah.number), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(if (surah.meccan) R.string.meccan else R.string.medinan) + " · " +
                                stringResource(R.string.ayah_count, digits(surah.ayat)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(QIcons.Chevron, null, Modifier.size(20.dp))
                }
            }
        }
        item {
            Text(
                stringResource(R.string.quran_source),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Favourite ayat: surah * 1000 + ayah to the id of its record. */
internal fun favouriteRecords(model: RecordsViewModel): Map<Int, Long> =
    model.all.filter { it.kind == FAVOURITE }.associate {
        val data = JSONObject(it.data)
        data.optInt("surah") * 1000 + data.optInt("ayah") to it.id
    }

@Composable
private fun AyahCard(quran: Quran, ref: AyahRef, font: FontFamily, open: (Int, Int) -> Unit) {
    QCard(Modifier.fillMaxWidth().clickable { open(ref.surah, ref.ayah) }) {
        Text(refText(ref) + " · " + stringResource(R.string.quran_page, digits(quran.pageOf(ref.surah, ref.ayah))), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        ArabicText(quran.ayah(ref.surah, ref.ayah), font, 22)
    }
}

@Composable
private fun SearchTab(quran: Quran, font: FontFamily, open: (Int, Int) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val found by produceState<List<AyahRef>>(emptyList(), query) {
        value = withContext(Dispatchers.Default) { quran.search(query) }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { QField(query, { query = it }, stringResource(R.string.quran_search_hint), icon = QIcons.Search) }
        if (query.trim().length >= 2) item { Pill(stringResource(R.string.quran_results, digits(found.size))) }
        items(found.take(200)) { AyahCard(quran, it, font, open) }
    }
}

@Composable
private fun FavouritesTab(quran: Quran, model: RecordsViewModel, font: FontFamily, open: (Int, Int) -> Unit) {
    val keys = favouriteRecords(model).keys.sorted()
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (keys.isEmpty()) item { Text(stringResource(R.string.quran_no_favourites)) }
        items(keys) { AyahCard(quran, AyahRef(it / 1000, it % 1000), font, open) }
    }
}
