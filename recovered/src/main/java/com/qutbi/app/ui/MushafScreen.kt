package com.qutbi.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qutbi.app.R
import com.qutbi.app.RecordsViewModel
import com.qutbi.app.data.AyahRef
import com.qutbi.app.data.Quran
import org.json.JSONObject

/** The ayat of one surah that fall on a page. */
private class Part(val surah: Int, val refs: List<AyahRef>) {
    val opens get() = refs.first().ayah == 1
    val basmala get() = opens && surah != 1 && surah != 9
}

/**
 * The mushaf, page by page: the 604 pages of the Madani mushaf, turned by swiping.
 * Line breaks inside a page follow the width of the phone.
 */
@Composable
fun MushafReader(
    quran: Quran, model: RecordsViewModel, font: FontFamily, surah: Int, ayah: Int,
    close: () -> Unit, search: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var zoom by remember { mutableIntStateOf(prefs.getInt("zoom", 0)) }
    var selected by rememberSaveable(surah, ayah) {
        mutableStateOf(if (ayah > 1) "$surah:$ayah" else "")
    }
    val start = quran.pageOf(surah, ayah) - 1
    val pager = rememberPagerState(start) { 604 }

    LaunchedEffect(pager.currentPage) {
        val first = quran.pages[pager.currentPage]
        // On the page that was asked for, keep the ayah itself.
        val here = if (pager.currentPage == start) AyahRef(surah, ayah) else first
        prefs.edit().putInt("surah", here.surah).putInt("ayah", here.ayah).apply()
    }

    Column(Modifier.fillMaxSize()) {
        // An Arabic book turns from left to right.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            HorizontalPager(pager, Modifier.weight(1f)) { index ->
                MushafPage(quran, font, index + 1, zoom, selected) { selected = if (selected == it) "" else it }
            }
        }

        val chosen = selected.split(':').takeIf { it.size == 2 }?.let { AyahRef(it[0].toInt(), it[1].toInt()) }
        if (chosen != null) {
            AyahActions(quran, model, chosen)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = close) { Text(stringResource(R.string.quran_index)) }
            TextButton(onClick = search) { Text(stringResource(R.string.quran_search)) }
            Text(
                stringResource(R.string.quran_page, digits(pager.currentPage + 1)),
                Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge
            )
            TextButton(onClick = {
                zoom = (zoom - 2).coerceAtLeast(-4)
                prefs.edit().putInt("zoom", zoom).apply()
            }) { Text("A−") }
            TextButton(onClick = {
                zoom = (zoom + 2).coerceAtMost(20)
                prefs.edit().putInt("zoom", zoom).apply()
            }) { Text("A+") }
        }
    }
}

@Composable
private fun MushafPage(
    quran: Quran, font: FontFamily, page: Int, zoom: Int, selected: String, select: (String) -> Unit
) {
    val refs = remember(page) { quran.onPage(page) }
    val parts = remember(page) { refs.groupBy { it.surah }.map { Part(it.key, it.value) } }
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val mark = MaterialTheme.colorScheme.primaryContainer
    val hizb = quran.hizbOf(refs.first())

    Column(
        Modifier.fillMaxSize().padding(8.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
            .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .padding(4.dp)
            .border(1.dp, accent.copy(alpha = 0.3f), RoundedCornerShape(9.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    stringResource(R.string.quran_juz_hizb, digits((hizb + 1) / 2), digits(hizb)),
                    style = MaterialTheme.typography.labelSmall, color = accent
                )
                Text(surahTitle(parts.first().surah), style = MaterialTheme.typography.labelSmall, color = accent)
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            // The largest size at which the whole page fits on the screen.
            val fitted = remember(page, font, width, height, density) {
                val header = with(density) { 44.dp.toPx() }
                fun needed(size: Int): Float = parts.sumOf { part ->
                    var total = if (part.opens) header else 0f
                    val style = pageStyle(font, size, ink)
                    val room = Constraints(maxWidth = width)
                    if (part.basmala) {
                        total += measurer.measure(AnnotatedString(quran.ayah(1, 1)), style, constraints = room)
                            .size.height
                    }
                    total += measurer.measure(pageText(quran, part, "", Color.Unspecified), style, constraints = room)
                        .size.height
                    total.toDouble()
                }.toFloat()
                var low = 14
                var high = 34
                while (low < high) {
                    val middle = (low + high + 1) / 2
                    if (needed(middle) <= height) low = middle else high = middle - 1
                }
                low
            }
            val size = (fitted + zoom).coerceAtLeast(12)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center
            ) {
                parts.forEach { part ->
                    if (part.opens) {
                        Text(
                            surahTitle(part.surah),
                            Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                .border(1.dp, accent, RoundedCornerShape(8.dp))
                                .padding(vertical = 6.dp),
                            style = MaterialTheme.typography.titleMedium, color = accent,
                            textAlign = TextAlign.Center
                        )
                    }
                    if (part.basmala) {
                        Text(
                            quran.ayah(1, 1), Modifier.fillMaxWidth(),
                            style = pageStyle(font, size, ink).copy(textAlign = TextAlign.Center)
                        )
                    }
                    val text = remember(part, selected, mark) { pageText(quran, part, selected, mark) }
                    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
                    Text(
                        text,
                        Modifier.fillMaxWidth().pointerInput(text) {
                            detectTapGestures { position ->
                                val at = layout?.getOffsetForPosition(position) ?: return@detectTapGestures
                                text.getStringAnnotations("ayah", at, at).firstOrNull()?.let { select(it.item) }
                            }
                        },
                        style = pageStyle(font, size, ink),
                        onTextLayout = { layout = it }
                    )
                }
            }
        }
        Text(digits(page), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = accent)
    }
}

private fun pageStyle(font: FontFamily, size: Int, ink: Color) = TextStyle(
    color = ink,
    fontFamily = font,
    fontSize = size.sp,
    lineHeight = (size * 1.95f).sp,
    textAlign = TextAlign.Justify,
    textDirection = TextDirection.Rtl
)

/** The ayat of a part as one flowing text; each carries its reference for taps. */
private fun pageText(quran: Quran, part: Part, selected: String, mark: Color): AnnotatedString =
    buildAnnotatedString {
        for (ref in part.refs) {
            val key = "${ref.surah}:${ref.ayah}"
            pushStringAnnotation("ayah", key)
            withStyle(SpanStyle(background = if (key == selected) mark else Color.Unspecified)) {
                // The non-breaking space keeps the number with the last word.
                append(quran.ayah(ref.surah, ref.ayah) + "\u00A0" + endMark(ref.ayah))
            }
            pop()
            append(" ")
        }
    }

/** The ayah number inside the ornament of the Quran font. */
private fun endMark(ayah: Int) =
    "\u06DD" + ayah.toString().map { '\u0660' + (it - '0') }.joinToString("")

/** Favourite, copy and share for the tapped ayah. */
@Composable
private fun AyahActions(quran: Quran, model: RecordsViewModel, ref: AyahRef) {
    val context = LocalContext.current
    val favourite = favouriteRecords(model)[ref.surah * 1000 + ref.ayah]
    val shared = "﴿" + quran.ayah(ref.surah, ref.ayah) + "﴾ [" + SURAHS[ref.surah - 1] + ": " + ref.ayah + "]"
    val copied = stringResource(R.string.quran_copied)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Text(digits(ref.ayah), style = MaterialTheme.typography.labelLarge)
        TextButton(onClick = {
            if (favourite != null) model.delete(favourite)
            else model.save(0, FAVOURITE, JSONObject().put("surah", ref.surah).put("ayah", ref.ayah))
        }) { Text(stringResource(if (favourite != null) R.string.quran_unfavourite else R.string.quran_favourite)) }
        TextButton(onClick = {
            val board = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            board.setPrimaryClip(ClipData.newPlainText("ayah", shared))
            Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
        }) { Text(stringResource(R.string.quran_copy)) }
        TextButton(onClick = {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shared)
            context.startActivity(Intent.createChooser(send, null))
        }) { Text(stringResource(R.string.quran_share)) }
    }
}
