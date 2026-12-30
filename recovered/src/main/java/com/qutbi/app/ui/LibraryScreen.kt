package com.qutbi.app.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.qutbi.app.R
import com.qutbi.app.data.Book
import com.qutbi.app.data.BookState
import com.qutbi.app.data.CATEGORIES
import com.qutbi.app.data.Library
import com.qutbi.app.data.MINE
import com.qutbi.app.data.Part
import com.qutbi.app.data.Place
import com.qutbi.app.data.RECENT
import com.qutbi.app.data.plainArabic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ALL = ""
private const val SAVED = "*"
private const val LIKED = "+"

/** The Islamic library: browse, download once, read offline. */
@Composable
fun LibraryScreen() {
    val context = LocalContext.current
    val library = remember { Library(context) }
    val scope = rememberCoroutineScope()
    val states = remember { mutableStateMapOf<String, BookState>() }
    // Bumped whenever the database changes.
    var version by remember { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(ALL) }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    var shown by rememberSaveable { mutableStateOf("") }
    var reading by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf("") }

    val books = remember(version) { library.books() }
    val places = remember(version) { library.places() }
    val liked = remember(version) { library.favourites() }

    LaunchedEffect(books) {
        while (true) {
            val now = withContext(Dispatchers.IO) {
                books.flatMap { it.parts }.associate { it.key to library.state(it) }
            }
            now.forEach { (key, state) ->
                // Keep the failure on screen until the reader tries again.
                if (!(states[key] == BookState.Failed && state == BookState.Remote)) states[key] = state
            }
            delay(800)
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) picked = it.toString()
    }

    fun downloaded(book: Book) = book.parts.any { states[it.key] == BookState.Ready }
    fun opened(book: Book) = book.parts.maxOf { places[it.key]?.opened ?: 0L }

    val wanted = plainArabic(query)
    var found = books.filter { book ->
        val inside = when (filter) {
            ALL -> true
            SAVED -> downloaded(book)
            LIKED -> book.id in liked
            else -> book.category == filter
        }
        inside && (wanted.isEmpty() ||
            plainArabic(book.title).contains(wanted) || plainArabic(book.author).contains(wanted))
    }
    found = when (sort) {
        1 -> found.sortedBy { plainArabic(it.title) }
        2 -> found.sortedBy { plainArabic(it.author) }
        3 -> found.sortedByDescending { opened(it) }
        else -> found.sortedBy { CATEGORIES.indexOf(it.category) }
    }
    val home = wanted.isEmpty() && filter == ALL
    val last = places.entries.maxByOrNull { it.value.opened }?.key
    val lastBook = books.firstOrNull { book -> book.parts.any { it.key == last } }
    val lastPart = lastBook?.parts?.firstOrNull { it.key == last }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { QField(query, { query = it }, stringResource(R.string.lib_search), icon = QIcons.Search) }
        item {
            Chips(listOf(ALL, SAVED, LIKED) + CATEGORIES, filter, { key ->
                when (key) {
                    ALL -> stringResource(R.string.lib_all)
                    SAVED -> stringResource(R.string.lib_downloaded)
                    LIKED -> stringResource(R.string.lib_liked)
                    else -> key
                }
            }) { filter = it }
        }
        if (home) {
            if (lastBook != null && lastPart != null && states[lastPart.key] == BookState.Ready) {
                item {
                    val place = places.getValue(lastPart.key)
                    QCard(Modifier.fillMaxWidth(), onClick = { reading = lastPart.key }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Cover(library, lastBook, states, 56.dp, 80.dp)
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(stringResource(R.string.lib_continue), color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelMedium)
                                Text(lastBook.title, style = MaterialTheme.typography.titleMedium)
                                if (lastPart.label.isNotEmpty()) {
                                    Text(lastPart.label, style = MaterialTheme.typography.bodySmall)
                                }
                                Read(place)
                            }
                        }
                    }
                }
            }
            item { SectionLabel(stringResource(R.string.lib_featured)) }
            item { Shelf(library, books.filter { it.featured }, states) { shown = it.id } }
            item { SectionLabel(stringResource(R.string.lib_recent)) }
            item { Shelf(library, RECENT.mapNotNull { id -> books.firstOrNull { it.id == id } }, states) { shown = it.id } }
        }
        item {
            val names = listOf(R.string.lib_by_subject, R.string.lib_by_title, R.string.lib_by_author, R.string.lib_by_last)
            Chips(names.indices.map { it.toString() }, sort.toString(), { stringResource(names[it.toInt()]) }) {
                sort = it.toInt()
            }
        }
        if (found.isEmpty()) item { Text(stringResource(R.string.lib_no_results)) }
        var subject = ""
        found.forEach { book ->
            if (sort == 0 && book.category != subject) {
                subject = book.category
                val name = subject
                item(key = "h_$name") { SectionLabel(name + " · " + digits(found.count { it.category == name })) }
            }
            item(key = book.id) {
                BookRow(library, book, states, places, book.id in liked) { shown = book.id }
            }
        }
        item { SecondaryButton(stringResource(R.string.lib_add), icon = QIcons.Plus) { picker.launch(arrayOf("application/pdf")) } }
        item {
            Text(stringResource(R.string.lib_source), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    val book = books.firstOrNull { it.id == shown }
    if (book != null) {
        BookDialog(
            library, book, states, places, book.id in liked,
            like = { library.favourite(book, it); version++ },
            read = { shown = ""; reading = it.key },
            forget = { shown = ""; library.forget(book); version++ }
        ) { shown = "" }
    }

    val open = books.flatMap { it.parts }.firstOrNull { it.key == reading }
    if (open != null) {
        val owner = books.first { owner -> owner.parts.any { it.key == open.key } }
        val title = if (open.label.isEmpty()) owner.title else owner.title + " · " + open.label
        PdfReader(library, open, title) {
            reading = ""
            version++
        }
    }

    if (picked.isNotEmpty()) {
        val failed = stringResource(R.string.lib_broken)
        AddDialog({ picked = "" }) { title, author, category ->
            val source = Uri.parse(picked)
            picked = ""
            scope.launch {
                val added = withContext(Dispatchers.IO) { library.add(source, title, author, category) }
                if (added) version++ else Toast.makeText(context, failed, Toast.LENGTH_LONG).show()
            }
        }
    }
}

@Composable
private fun Chips(keys: List<String>, selected: String, label: @Composable (String) -> String, pick: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(keys) { key ->
            val text = label(key)
            FilterChip(selected = selected == key, onClick = { pick(key) }, label = { Text(text) })
        }
    }
}

@Composable
private fun Read(place: Place) {
    if (place.pages > 0) {
        LinearProgressIndicator(
            progress = { (place.page + 1f) / place.pages },
            modifier = Modifier.fillMaxWidth()
        )
        Text(stringResource(R.string.lib_page, digits(place.page + 1), digits(place.pages)),
            style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun Shelf(library: Library, books: List<Book>, states: Map<String, BookState>, pick: (Book) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(books, key = { it.id }) { book -> Cover(library, book, states, 112.dp, 160.dp) { pick(book) } }
    }
}

/** The first page of the file once downloaded, otherwise a drawn cover in the colour of the subject. */
@Composable
private fun Cover(
    library: Library, book: Book, states: Map<String, BookState>, width: Dp, height: Dp,
    onClick: (() -> Unit)? = null
) {
    val ready = book.parts.firstOrNull { states[it.key] == BookState.Ready }
    val picture by produceState<android.graphics.Bitmap?>(null, ready?.key) {
        value = if (ready == null) null else withContext(Dispatchers.IO) { library.coverOf(ready) }
    }
    var area = Modifier.width(width).height(height).clip(RoundedCornerShape(8.dp))
    if (onClick != null) area = area.clickable(onClick = onClick)
    val shown = picture
    if (shown != null) {
        Image(shown.asImageBitmap(), book.title, area.background(Color.White), contentScale = ContentScale.Crop)
        return
    }
    val base = when (book.category) {
        "الحديث" -> Color(0xFF1F5C46)
        "الأذكار" -> Color(0xFF1E4E6B)
        "العقيدة" -> Color(0xFF5A2E46)
        "السيرة والتاريخ" -> Color(0xFF6B3F1E)
        "العربية" -> Color(0xFF39406E)
        "الفقه" -> Color(0xFF6A2F3A)
        else -> Color(0xFF2F5D5F)
    }
    val gold = Color(0xFFE3C27A)
    val small = width < 90.dp
    Box(area.background(Brush.verticalGradient(listOf(base, base.copy(alpha = 0.78f))))) {
        Column(
            Modifier.fillMaxSize().padding(if (small) 3.dp else 6.dp)
                .border(1.dp, gold, RoundedCornerShape(6.dp)).padding(if (small) 2.dp else 6.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Small covers have room for the title only.
            Text(book.title, color = Color.White, textAlign = TextAlign.Center, maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                style = if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.titleSmall)
            if (!small) {
                Spacer(Modifier.height(8.dp))
                Text(book.author, color = gold, textAlign = TextAlign.Center, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun BookRow(
    library: Library, book: Book, states: Map<String, BookState>, places: Map<String, Place>,
    liked: Boolean, pick: () -> Unit
) {
    QCard(Modifier.fillMaxWidth(), onClick = pick, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(library, book, states, 72.dp, 100.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (liked) "★ " + book.title else book.title, style = MaterialTheme.typography.titleMedium)
                Text(book.author, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (book.parts.size > 1) {
                    Text(stringResource(R.string.lib_parts, digits(book.parts.size)),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                val loading = book.parts.mapNotNull { states[it.key] as? BookState.Loading }.firstOrNull()
                val place = book.parts.mapNotNull { places[it.key] }.maxByOrNull { it.opened }
                when {
                    loading != null -> Progress(loading)
                    place != null && book.parts.any { states[it.key] == BookState.Ready } -> Read(place)
                    book.parts.any { states[it.key] == BookState.Ready } -> Pill(stringResource(R.string.lib_downloaded))
                }
            }
        }
    }
}

@Composable
private fun Progress(state: BookState.Loading) {
    if (state.part < 0) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else {
        LinearProgressIndicator(progress = { state.part }, modifier = Modifier.fillMaxWidth())
    }
    val text = when {
        state.waiting -> stringResource(R.string.lib_waiting)
        state.part < 0 -> stringResource(R.string.lib_downloading)
        else -> digits((state.part * 100).toInt()) + "٪"
    }
    Text(text, style = MaterialTheme.typography.labelSmall)
}

@Composable
private fun BookDialog(
    library: Library, book: Book, states: MutableMap<String, BookState>, places: Map<String, Place>,
    liked: Boolean, like: (Boolean) -> Unit, read: (Part) -> Unit, forget: () -> Unit, close: () -> Unit
) {
    val context = LocalContext.current
    val refused = stringResource(R.string.lib_failed)
    fun start(part: Part) {
        if (library.download(part)) states[part.key] = BookState.Loading(-1f, false)
        else Toast.makeText(context, refused, Toast.LENGTH_LONG).show()
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(book.title) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                Text(book.author, color = MaterialTheme.colorScheme.primary)
                Text(book.about)
                TextButton(onClick = { like(!liked) }) {
                    Text(if (liked) "★ " + stringResource(R.string.lib_unlike) else "☆ " + stringResource(R.string.lib_like))
                }
                val missing = book.parts.filter { states[it.key] != BookState.Ready && it.url.isNotEmpty() }
                if (book.parts.size > 1 && missing.isNotEmpty()) {
                    TextButton(onClick = {
                        missing.filter { states[it.key] !is BookState.Loading }.forEach { start(it) }
                    }) { Text(stringResource(R.string.lib_download_all)) }
                }
                book.parts.forEach { part ->
                    val state = states[part.key] ?: BookState.Remote
                    val name = if (part.label.isEmpty()) "" else part.label
                    val size = if (part.size.isEmpty()) "" else stringResource(R.string.lib_size, part.size)
                    if (name.isNotEmpty()) Text(name, style = MaterialTheme.typography.titleSmall)
                    if (size.isNotEmpty()) Text(size, style = MaterialTheme.typography.labelSmall)
                    if (state is BookState.Loading) Progress(state)
                    if (state == BookState.Failed) Text(refused, color = MaterialTheme.colorScheme.error)
                    places[part.key]?.let { if (state == BookState.Ready) Read(it) }
                    Row {
                        when (state) {
                            BookState.Ready -> {
                                TextButton(onClick = { read(part) }) { Text(stringResource(R.string.lib_read)) }
                                if (part.url.isNotEmpty()) {
                                    TextButton(onClick = {
                                        library.delete(part)
                                        states[part.key] = BookState.Remote
                                    }) { Text(stringResource(R.string.lib_delete)) }
                                }
                            }
                            is BookState.Loading -> TextButton(onClick = {
                                library.cancel(part)
                                states[part.key] = BookState.Remote
                            }) { Text(stringResource(R.string.lib_cancel)) }
                            else -> if (part.url.isNotEmpty()) {
                                TextButton(onClick = { start(part) }) { Text(stringResource(R.string.lib_download)) }
                            }
                        }
                    }
                }
                if (book.category == MINE || book.id.startsWith("mine_")) {
                    TextButton(onClick = forget) { Text(stringResource(R.string.lib_remove)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.lib_close)) } }
    )
}

@Composable
private fun AddDialog(close: () -> Unit, save: (String, String, String) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var author by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(MINE) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(stringResource(R.string.lib_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QField(title, { title = it }, stringResource(R.string.lib_title))
                QField(author, { author = it }, stringResource(R.string.lib_author))
                Chips(CATEGORIES, category, { it }) { category = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { save(title.trim(), author.trim(), category) }, enabled = title.isNotBlank()) {
                Text(stringResource(R.string.lib_save))
            }
        },
        dismissButton = { TextButton(onClick = close) { Text(stringResource(R.string.lib_close)) } }
    )
}
