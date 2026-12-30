package com.qutbi.app.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.qutbi.app.R
import com.qutbi.app.data.Library
import com.qutbi.app.data.Part
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** PdfRenderer allows one open page at a time, so every use is locked. */
private class Pdf(file: File) {
    private val source = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = PdfRenderer(source)
    private var closed = false
    val count = renderer.pageCount

    /** Drawn pages, so turning back does not draw them again. */
    private val cache = object : LruCache<Int, Bitmap>((Runtime.getRuntime().maxMemory() / 6).toInt()) {
        override fun sizeOf(key: Int, value: Bitmap) = value.byteCount
    }

    @Synchronized
    fun render(index: Int, width: Int): Bitmap? {
        if (closed) return null
        cache.get(index)?.let { return it }
        return try {
            val page = renderer.openPage(index)
            try {
                val height = (width.toLong() * page.height / page.width).toInt().coerceIn(1, width * 2)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(android.graphics.Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                cache.put(index, bitmap)
                bitmap
            } finally {
                page.close()
            }
        } catch (e: Exception) {
            null
        } catch (e: OutOfMemoryError) {
            null
        }
    }

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        cache.evictAll()
        renderer.close()
        source.close()
    }
}

/** The built-in reader, over the whole screen. The place, the marks and the settings are remembered. */
@Composable
fun PdfReader(library: Library, part: Part, title: String, close: () -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Reader(library, part, title, close)
        }
    }
}

@Composable
private fun Reader(library: Library, part: Part, title: String, close: () -> Unit) {
    val pdf = remember(part.key) {
        try {
            Pdf(library.file(part))
        } catch (e: Exception) {
            null
        }
    }
    DisposableEffect(pdf) {
        // Waits for a page being drawn, so not on the main thread.
        onDispose { Thread { pdf?.close() }.start() }
    }
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    if (pdf == null || pdf.count == 0) {
        Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.lib_broken))
            TextButton(onClick = {
                library.delete(part)
                close()
            }) { Text(stringResource(R.string.lib_delete)) }
            TextButton(onClick = close) { Text(stringResource(R.string.lib_close)) }
        }
        return
    }

    val count = pdf.count
    val first = remember(part.key) { library.page(part).coerceIn(0, count - 1) }
    var page by remember { mutableIntStateOf(first) }
    var scrolling by remember { mutableStateOf(library.scrolling) }
    var paper by remember { mutableIntStateOf(library.night) }
    var bars by remember { mutableStateOf(true) }
    var marks by remember { mutableStateOf(library.marks(part)) }
    var asking by remember { mutableStateOf(false) }
    var listing by remember { mutableStateOf(false) }
    // A page asked for by the slider, the number or a mark.
    var target by remember { mutableStateOf<Int?>(null) }
    var dragged by remember { mutableStateOf<Float?>(null) }
    val screen = LocalContext.current.resources.displayMetrics.widthPixels
    val width = (screen * 3 / 2).coerceAtMost(1800)

    LaunchedEffect(page) { library.keep(part, page, count) }

    val marked = marks.any { it.page == page }
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        if (bars) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = close) { Text(stringResource(R.string.lib_close)) }
                Text(title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center)
                TextButton(onClick = {
                    if (marked) library.unmark(part, page) else library.mark(part, page, "")
                    marks = library.marks(part)
                }) { Text(if (marked) "★" else "☆", style = MaterialTheme.typography.titleLarge) }
            }
        }
        // An Arabic book turns from left to right.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Box(Modifier.weight(1f)) {
                if (scrolling) {
                    val list = rememberLazyListState(page)
                    LaunchedEffect(list) {
                        snapshotFlow { list.firstVisibleItemIndex }.collect { page = it }
                    }
                    LaunchedEffect(target) {
                        target?.let {
                            list.scrollToItem(it)
                            target = null
                        }
                    }
                    LazyColumn(Modifier.fillMaxSize(), state = list) {
                        items(count) { index -> StripPage(pdf, index, width, paper) { bars = !bars } }
                    }
                } else {
                    val pager = rememberPagerState(page) { count }
                    var zoomed by remember { mutableStateOf(false) }
                    LaunchedEffect(pager) {
                        snapshotFlow { pager.currentPage }.collect {
                            if (it != page) zoomed = false
                            page = it
                        }
                    }
                    LaunchedEffect(target) {
                        target?.let {
                            pager.scrollToPage(it)
                            target = null
                        }
                    }
                    HorizontalPager(
                        pager, Modifier.fillMaxSize(),
                        userScrollEnabled = !zoomed, beyondViewportPageCount = 1
                    ) { index ->
                        PdfPage(pdf, index, width, paper, index == pager.currentPage, { bars = !bars }) { zoomed = it }
                    }
                }
            }
            if (bars && count > 1) {
                Slider(
                    value = dragged ?: page.toFloat(),
                    onValueChange = { dragged = it },
                    onValueChangeFinished = {
                        target = dragged?.toInt()
                        dragged = null
                    },
                    valueRange = 0f..(count - 1).toFloat(),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
        if (bars) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = { asking = true }) {
                    Text(stringResource(R.string.lib_page, digits((dragged?.toInt() ?: page) + 1), digits(count)))
                }
                TextButton(onClick = { listing = true }) {
                    Text(stringResource(R.string.lib_marks, digits(marks.size)))
                }
                TextButton(onClick = {
                    scrolling = !scrolling
                    library.scrolling = scrolling
                }) { Text(stringResource(if (scrolling) R.string.lib_turn else R.string.lib_scroll)) }
                IconButton(onClick = {
                    paper = (paper + 1) % 3
                    library.night = paper
                }) { Icon(if (paper == 2) QIcons.Sun else QIcons.Moon, stringResource(R.string.lib_night)) }
            }
        }
    }

    if (asking) {
        var number by remember { mutableStateOf("") }
        val wanted = number.toIntOrNull()
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.lib_goto)) },
            text = { QField(number, { number = it }, "1 – " + count, keyboard = KeyboardType.Number) },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (wanted != null) target = wanted - 1
                        asking = false
                    },
                    enabled = wanted != null && wanted in 1..count
                ) { Text(stringResource(R.string.lib_read)) }
            }
        )
    }
    if (listing) {
        AlertDialog(
            onDismissRequest = { listing = false },
            title = { Text(stringResource(R.string.lib_marks, digits(marks.size))) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    if (marks.isEmpty()) Text(stringResource(R.string.lib_no_marks))
                    marks.forEach { mark ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                target = mark.page
                                listing = false
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.lib_page, digits(mark.page + 1), digits(count)), Modifier.weight(1f))
                            TextButton(onClick = {
                                library.unmark(part, mark.page)
                                marks = library.marks(part)
                            }) { Text(stringResource(R.string.lib_delete)) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { listing = false }) { Text(stringResource(R.string.lib_close)) } }
        )
    }
}

/** A page in the continuous view. */
@Composable
private fun StripPage(pdf: Pdf, index: Int, width: Int, paper: Int, tap: () -> Unit) {
    val bitmap by produceState<Bitmap?>(null, pdf, index) {
        value = withContext(Dispatchers.IO) { pdf.render(index, width) }
    }
    val ready = bitmap
    val ratio = if (ready == null) 0.7f else ready.width.toFloat() / ready.height
    Box(Modifier.fillMaxWidth().aspectRatio(ratio).clickable(onClick = tap), contentAlignment = Alignment.Center) {
        if (ready == null) {
            CircularProgressIndicator()
        } else {
            Image(ready.asImageBitmap(), null, Modifier.fillMaxSize(), colorFilter = filter(paper))
        }
    }
}

/** 0 white paper, 1 warm paper, 2 night. */
private fun filter(paper: Int) = when (paper) {
    1 -> SEPIA
    2 -> INVERT
    else -> null
}

private val SEPIA = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0.97f, 0f, 0f, 0f, 0f,
            0f, 0.92f, 0f, 0f, 0f,
            0f, 0f, 0.80f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

private val INVERT = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

@Composable
private fun PdfPage(
    pdf: Pdf, index: Int, width: Int, paper: Int, current: Boolean, tap: () -> Unit, zoomed: (Boolean) -> Unit
) {
    val tapped by rememberUpdatedState(tap)
    val bitmap by produceState<Bitmap?>(null, pdf, index) {
        value = withContext(Dispatchers.IO) { pdf.render(index, width) }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var shift by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(current) {
        if (!current) {
            scale = 1f
            shift = Offset.Zero
        }
    }
    Box(
        Modifier.fillMaxSize().clipToBounds().pointerInput(Unit) {
            // A tap shows or hides the bars; two taps undo the zoom.
            detectTapGestures(
                onDoubleTap = {
                    scale = if (scale > 1f) 1f else 2f
                    shift = Offset.Zero
                    zoomed(scale > 1f)
                },
                onTap = { tapped() }
            )
        }.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val event = awaitPointerEvent()
                    if (event.changes.size > 1 || scale > 1f) {
                        scale = (scale * event.calculateZoom()).coerceIn(1f, 4f)
                        val moved = shift + event.calculatePan()
                        val x = size.width * (scale - 1f) / 2f
                        val y = size.height * (scale - 1f) / 2f
                        shift = Offset(moved.x.coerceIn(-x, x), moved.y.coerceIn(-y, y))
                        zoomed(scale > 1f)
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        },
        contentAlignment = Alignment.Center
    ) {
        val ready = bitmap
        if (ready == null) {
            CircularProgressIndicator()
        } else {
            Image(
                ready.asImageBitmap(), null,
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = shift.x
                    translationY = shift.y
                },
                contentScale = ContentScale.Fit,
                colorFilter = filter(paper)
            )
        }
    }
}
