package com.qutbi.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.qutbi.app.ui.components.QutbiPill
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

/** What the bear has to say about the section he looks after. */
enum class BearMood { CALM, ALERT, URGENT }

private const val STAGE = 260f
private const val STAGE_FLOOR = 246f

private class Stage(skin: BearSkin, val calm: Pose) {
    val rig = QutbiRig(calm, skin)
    var width = 0f
    var mood = BearMood.CALM
    var dragTilt = 0f
    var dragTiltTarget = 0f
    private var started = false
    private var idle = 0f
    private var alert = 0f
    private var secondHop = 0f

    val home get() = width / 2f

    fun hop() {
        rig.jump()
        secondHop = 0.75f
    }

    fun celebrate() {
        rig.target = null
        rig.play(Pose.CELEBRATE, 1.6f)
        hop()
    }

    fun update(dt: Float) {
        if (width <= 0f) return
        if (!started) {
            started = true
            rig.x = home
        }
        rig.pose = if (mood == BearMood.URGENT) Pose.IDLE else calm
        rig.shake = if (mood == BearMood.URGENT && !rig.held) 1f else 0f
        rig.sway = if (mood == BearMood.CALM) sin(rig.time * 1.4f) * 0.022f else 0f
        if (secondHop > 0f) {
            secondHop -= dt
            if (secondHop <= 0f) rig.jump()
        }
        if (mood == BearMood.ALERT && !rig.busy) {
            alert += dt
            if (alert > 3f) {
                alert = 0f
                hop()
            }
        }
        dragTilt += (dragTiltTarget - dragTilt) * min(1f, dt * 9f)
        rig.update(dt)
        // After a walk or a throw he strolls back to the middle.
        if (!rig.busy && abs(rig.x - home) > 12f) {
            idle += dt
            if (idle > 4f) rig.target = home
        } else {
            idle = 0f
        }
        if (rig.grounded) rig.x = rig.x.coerceIn(60f, (width - 60f).coerceAtLeast(60f))
    }
}

/**
 * A bear's own stage. Tap the floor and he walks there, tap him and he jumps, drag him to lift
 * him and let go to drop or throw him. [celebrate] makes him cheer each time it grows.
 */
@Composable
fun BearStage(
    skin: BearSkin,
    calmPose: Pose,
    mood: BearMood,
    bubble: String,
    modifier: Modifier = Modifier,
    celebrate: Int = 0,
    height: Dp = 188.dp
) {
    val stage = remember { Stage(skin, calmPose) }
    var frame by remember { mutableStateOf(0L) }
    val still = reducedMotion()
    val haptic by rememberUpdatedState(LocalHapticFeedback.current)
    val floor = MaterialTheme.colorScheme.surface
    val skyTop = MaterialTheme.colorScheme.primaryContainer
    val skyBottom = com.qutbi.app.ui.theme.LocalQutbiColors.current.countdownSurface
    stage.mood = mood
    var cheered by remember { mutableStateOf(celebrate) }
    LaunchedEffect(celebrate) {
        if (celebrate > cheered) {
            cheered = celebrate
            stage.celebrate()
        }
    }
    LaunchedEffect(still) {
        var last = 0L
        var airborne = false
        while (true) {
            withFrameNanos {
                if (last != 0L && !still) stage.update(((it - last) / 1_000_000_000f).coerceAtMost(0.033f))
                if (still) stage.rig.x = stage.home
                val inAir = !stage.rig.grounded && !stage.rig.held
                if (airborne && stage.rig.grounded) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                airborne = inAir
                last = it
                frame = it
            }
            if (still && stage.width > 0f) break
        }
    }
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Canvas(
            Modifier.fillMaxWidth().height(height).clipToBounds().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val unit = size.height / STAGE
                    val px = down.position.x / unit
                    val py = down.position.y / unit
                    val rig = stage.rig
                    val onBear = abs(px - rig.x) < 62f &&
                        py in (STAGE_FLOOR - 200f - rig.height)..(STAGE_FLOOR - rig.height + 8f)
                    if (!onBear) {
                        val up = waitForUpOrCancellation()
                        if (up != null) {
                            rig.target = px.coerceIn(60f, (stage.width - 60f).coerceAtLeast(60f))
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        return@awaitEachGesture
                    }
                    down.consume()
                    var moved = 0f
                    var lastTime = down.uptimeMillis
                    var throwX = 0f
                    var throwY = 0f
                    val grab = (STAGE_FLOOR - rig.height) - py
                    val completed = drag(down.id) { change ->
                        val delta = change.position - change.previousPosition
                        moved += abs(delta.x) + abs(delta.y)
                        if (moved > viewConfiguration.touchSlop) {
                            change.consume()
                            if (!rig.held) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            rig.held = true
                            rig.target = null
                            val dt = ((change.uptimeMillis - lastTime).coerceAtLeast(8L)) / 1000f
                            throwX = delta.x / unit / dt
                            throwY = -delta.y / unit / dt
                            // Up to 16 degrees, trailing behind the finger.
                            stage.dragTiltTarget = (-throwX / 25f).coerceIn(-16f, 16f)
                            rig.x = (change.position.x / unit).coerceIn(50f, (stage.width - 50f).coerceAtLeast(50f))
                            rig.height = (STAGE_FLOOR - change.position.y / unit - grab).coerceIn(0.01f, 60f)
                        }
                        lastTime = change.uptimeMillis
                    }
                    stage.dragTiltTarget = 0f
                    if (rig.held) {
                        rig.held = false
                        rig.vx = throwX.coerceIn(-220f, 220f)
                        rig.vy = throwY.coerceIn(-200f, 300f)
                    } else if (completed) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        stage.hop()
                    }
                }
            }
        ) {
            frame // Redraw on every frame.
            val unit = size.height / STAGE
            stage.width = size.width / unit
            val rig = stage.rig
            val x = if (still) size.width / 2f / unit else rig.x
            if (still) rig.x = x
            drawRect(Brush.verticalGradient(listOf(skyTop, skyBottom)))
            drawRect(floor, Offset(0f, (STAGE_FLOOR - 4f) * unit), Size(size.width, size.height))
            val lifted = (1f - rig.height / 120f).coerceAtLeast(0.45f)
            drawOval(
                Color.Black.copy(alpha = 0.09f * lifted),
                Offset((x - 46f * lifted) * unit, (STAGE_FLOOR - 6f) * unit),
                Size(92f * lifted * unit, 14f * lifted * unit)
            )
            rotate(stage.dragTilt, Offset(x * unit, (STAGE_FLOOR - 100f - rig.height) * unit)) {
                drawRig(rig, unit, Offset(0f, (STAGE_FLOOR - 226f) * unit))
            }
        }
        if (bubble.isNotEmpty()) {
            val colors = MaterialTheme.colorScheme
            QutbiPill(
                bubble,
                Modifier.padding(top = 6.dp, start = 12.dp, end = 12.dp),
                color = when (mood) {
                    BearMood.URGENT -> colors.errorContainer
                    BearMood.ALERT -> colors.tertiaryContainer
                    BearMood.CALM -> colors.surface.copy(alpha = 0.88f)
                },
                content = when (mood) {
                    BearMood.URGENT -> colors.onErrorContainer
                    BearMood.ALERT -> colors.onTertiaryContainer
                    BearMood.CALM -> colors.onSurface
                }
            )
        }
    }
}

/** The head and shoulders of a bear, as a still picture. */
@Composable
fun BearFace(skin: BearSkin, modifier: Modifier = Modifier) {
    val rig = remember { QutbiRig(Pose.IDLE, skin) }
    Canvas(modifier.clipToBounds()) {
        val unit = size.minDimension / 124f
        drawRig(rig, unit, Offset(size.width / 2f - 101f * unit, size.height / 2f - 76f * unit))
    }
}

/** A still picture of a bear for notifications. */
fun bearAvatar(skin: BearSkin): Bitmap {
    val image = ImageBitmap(240, 240)
    CanvasDrawScope().draw(
        Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(image), Size(240f, 240f)
    ) {
        drawRig(QutbiRig(Pose.IDLE, skin), 1f, Offset(20f, 0f))
    }
    return image.asAndroidBitmap()
}
