package com.qutbi.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.qutbi.app.R
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val OUTPUT = 720

private fun load(context: Context, uri: Uri): Bitmap? = try {
    if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val largest = max(info.size.width, info.size.height)
            if (largest > 2048) {
                decoder.setTargetSize(
                    max(1, info.size.width * 2048 / largest), max(1, info.size.height * 2048 / largest)
                )
            }
        }
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
        context.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }
} catch (e: IOException) {
    null
} catch (e: RuntimeException) {
    null
}

private class Crop(val zoom: Float, val angle: Float, val flip: Boolean, val offset: Offset) {
    private val radians = Math.toRadians(angle.toDouble())
    private val c = cos(radians).toFloat()
    private val s = sin(radians).toFloat()
    private val cover = abs(c) + abs(s)

    private fun scale(image: Bitmap, side: Float) = side / min(image.width, image.height) * zoom * cover

    /** Limits the offset (a fraction of the frame) so the frame never shows an empty corner. */
    fun clamp(image: Bitmap, wanted: Offset): Offset {
        val k = scale(image, 1f)
        val limitX = max(0f, (image.width * k - cover) / 2f)
        val limitY = max(0f, (image.height * k - cover) / 2f)
        val x = (wanted.x * c + wanted.y * s).coerceIn(-limitX, limitX)
        val y = (-wanted.x * s + wanted.y * c).coerceIn(-limitY, limitY)
        return Offset(x * c - y * s, x * s + y * c)
    }

    fun matrix(image: Bitmap, side: Float): Matrix {
        val at = clamp(image, offset)
        val k = scale(image, side)
        return Matrix().apply {
            postTranslate(-image.width / 2f, -image.height / 2f)
            postScale(if (flip) -k else k, k)
            postRotate(angle)
            postTranslate(side * (0.5f + at.x), side * (0.5f + at.y))
        }
    }
}

private fun save(context: Context, image: Bitmap, crop: Crop): Boolean = try {
    val result = Bitmap.createBitmap(OUTPUT, OUTPUT, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(result)
    canvas.drawColor(android.graphics.Color.WHITE)
    canvas.drawBitmap(image, crop.matrix(image, OUTPUT.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
    val temp = File(context.filesDir, "profile.tmp")
    temp.outputStream().use { result.compress(Bitmap.CompressFormat.JPEG, 92, it) }
    temp.renameTo(photoFile(context))
} catch (e: IOException) {
    false
}

/** Full screen editor: move, zoom, rotate and mirror, then save a square profile photo. */
@Composable
fun PhotoEditor(uri: Uri, onDone: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var image by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(uri) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(1f) }
    var quarter by remember { mutableStateOf(0) }
    var tilt by remember { mutableStateOf(0f) }
    var flip by remember { mutableStateOf(false) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var side by remember { mutableStateOf(1) }

    LaunchedEffect(uri) {
        image = withContext(Dispatchers.IO) { load(context, uri) }
        failed = image == null
    }
    fun crop() = Crop(zoom, quarter * 90f + tilt, flip, offset)

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(stringResource(R.string.edit_photo), style = MaterialTheme.typography.titleLarge)
                val shown = image
                if (shown == null) {
                    if (failed) Text(stringResource(R.string.file_error)) else CircularProgressIndicator()
                } else {
                    Canvas(
                        Modifier.fillMaxWidth().aspectRatio(1f).clipToBounds()
                            .onSizeChanged { side = max(1, it.width) }
                            .pointerInput(shown) {
                                detectTransformGestures { _, pan, factor, _ ->
                                    zoom = (zoom * factor).coerceIn(1f, 5f)
                                    offset = crop().clamp(shown, offset + pan / side.toFloat())
                                }
                            }
                    ) {
                        drawIntoCanvas {
                            it.nativeCanvas.drawBitmap(
                                shown, crop().matrix(shown, size.width), Paint(Paint.FILTER_BITMAP_FLAG)
                            )
                        }
                        val mask = Path().apply {
                            fillType = PathFillType.EvenOdd
                            val frame = Rect(Offset.Zero, size)
                            addRect(frame)
                            addOval(frame)
                        }
                        drawPath(mask, Color.Black.copy(alpha = 0.6f))
                    }
                    Text(stringResource(R.string.zoom))
                    Slider(zoom, { zoom = it }, valueRange = 1f..5f)
                    Text(stringResource(R.string.straighten))
                    Slider(tilt, { tilt = it }, valueRange = -45f..45f)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { quarter = (quarter + 1) % 4 }) {
                            Text(stringResource(R.string.rotate))
                        }
                        TextButton(onClick = { flip = !flip }) { Text(stringResource(R.string.flip)) }
                        TextButton(onClick = {
                            zoom = 1f
                            quarter = 0
                            tilt = 0f
                            flip = false
                            offset = Offset.Zero
                        }) { Text(stringResource(R.string.reset)) }
                    }
                    PrimaryButton(stringResource(R.string.save), enabled = !saving) {
                        saving = true
                        val result = crop()
                        scope.launch {
                            val saved = withContext(Dispatchers.IO) { save(context, shown, result) }
                            saving = false
                            if (saved) onDone() else failed = true
                        }
                    }
                    if (failed) Text(stringResource(R.string.file_error), color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) }
            }
        }
    }
}
