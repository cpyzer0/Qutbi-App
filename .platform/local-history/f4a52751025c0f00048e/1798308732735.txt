package com.qutbi.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalView
import kotlin.math.hypot
import kotlin.math.max

/** Call with the centre of the pressed button and the change to reveal from there. */
val LocalThemeReveal = staticCompositionLocalOf<(Offset, () -> Unit) -> Unit> {
    { _, change -> change() }
}

private fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Keeps a picture of the old theme on top and opens a growing circle in it. */
@Composable
fun ThemeReveal(content: @Composable () -> Unit) {
    val view = LocalView.current
    var old by remember { mutableStateOf<Bitmap?>(null) }
    var centre by remember { mutableStateOf(Offset.Zero) }
    val progress = remember { Animatable(0f) }

    val reveal: (Offset, () -> Unit) -> Unit = reveal@{ from, change ->
        if (old != null) return@reveal
        val window = view.context.findActivity()?.window
        if (Build.VERSION.SDK_INT < 26 || window == null || view.width == 0 || view.height == 0) {
            change()
            return@reveal
        }
        val shot = Bitmap.createBitmap(
            window.decorView.width, window.decorView.height, Bitmap.Config.ARGB_8888
        )
        PixelCopy.request(window, shot, { result ->
            if (result == PixelCopy.SUCCESS) {
                centre = from
                old = shot
            }
            change()
        }, Handler(Looper.getMainLooper()))
    }

    LaunchedEffect(old) {
        if (old != null) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
            old = null
        }
    }

    CompositionLocalProvider(LocalThemeReveal provides reveal) {
        Box(Modifier.fillMaxSize()) {
            content()
            old?.let { shot ->
                val image = remember(shot) { shot.asImageBitmap() }
                Canvas(Modifier.fillMaxSize()) {
                    val radius = progress.value * hypot(
                        max(centre.x, size.width - centre.x),
                        max(centre.y, size.height - centre.y)
                    )
                    val circle = Path().apply { addOval(Rect(centre, radius)) }
                    clipPath(circle, ClipOp.Difference) { drawImage(image) }
                }
            }
        }
    }
}
