package com.qutbi.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

// Qutbi exactly as drawn in the design: same shapes, same flat colours, same outlines.
// Design units have the body centre at (0, 0) and the soles at y = 252.

/** Design units to rig units. */
private const val S = 0.37f
private const val SOLE = 252f
private const val TAU = (2 * PI).toFloat()
private const val DEGREES = 180f / PI.toFloat()

private val Fur = Color(0xFFFBFCFE)
private val Edge = Color(0xFFAAB7CA)
private val Belly = Color(0xFFEEF2F8)
private val Inner = Color(0xFFD5DDEB)
private val Pad = Color(0xFFA9D2F7)
private val Eye = Color(0xFF1B1F27)
private val Shine = Color(0xFF7A808C)
private val Lip = Color(0xFF8A3B4A)
private val Tongue = Color(0xFFE98C98)
private val Cheek = Color(0xFFF6C3CB)
private val CapFill = Color(0xFF9CCBF5)
private val CapEdge = Color(0xFF5E95CF)
private val Scarf = Color(0xFFE2574C)
private val ScarfEdge = Color(0xFFA8392F)

private fun path(d: String): Path = PathParser().parsePathString(d).toPath()

private object Shapes {
    val body = path("M-80 -75 C-150 -20 -165 120 -90 165 C-40 190 40 190 90 165 C165 120 150 -20 80 -75Z")
    val mouth = path("M-24 26 Q0 52 24 26 Q0 34 -24 26Z")
    val calm = path("M-16 28 Q0 40 16 28")
    val dome = path("M-108 0 C-108 -105 108 -105 108 0 C50 -26 -50 -26 -108 0Z")
    val brim = path("M-55 -10 C10 -44 120 -34 162 6 C130 26 60 -4 -55 -10Z")
    val scarf = path("M-95 -72 Q0 -20 95 -72 L102 -40 Q0 22 -102 -40Z")
    val tail = path("M40 -28 L88 52 L52 66 L12 -14Z")
}

/** The moving state of the rig, in rig units and radians. */
class QutbiFrame(
    val x: Float, val base: Float, val bob: Float, val late: Float,
    val lean: Float, val press: Float, val breath: Float,
    val phase: Float, val walk: Float, val yaw: Float, val lift: Float, val dangle: Float,
    val jiggleX: Float, val jiggleY: Float, val eyeX: Float, val eyeY: Float, val shake: Float,
    val hands: FloatArray, val shown: Pose, val time: Float, val stride: Float
)

private fun DrawTransform.toDesign(f: QutbiFrame) {
    translate(f.x, f.base)
    scale(S, S, Offset.Zero)
    translate(0f, -SOLE)
}

private fun DrawTransform.toBody(f: QutbiFrame) {
    toDesign(f)
    rotate(f.lean * DEGREES, Offset(0f, SOLE - 30f / S))
    scale(1f + f.press * 0.6f, 1f - f.press + f.breath, Offset(0f, SOLE))
}

private fun DrawScope.disc(cx: Float, cy: Float, rx: Float, ry: Float, fill: Color, edge: Color? = null) {
    val at = Offset(cx - rx, cy - ry)
    val size = Size(rx * 2f, ry * 2f)
    drawOval(fill, at, size)
    if (edge != null) drawOval(edge, at, size, style = Stroke(4f))
}

private fun DrawScope.shape(path: Path, fill: Color, edge: Color) {
    drawPath(path, fill)
    drawPath(path, edge, style = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** A thick rounded arm or leg with an outline. */
private fun DrawScope.thick(a: Offset, c: Offset, b: Offset, width: Float) {
    val path = Path()
    path.moveTo(a.x, a.y)
    path.quadraticTo(c.x, c.y, b.x, b.y)
    drawPath(path, Edge, style = Stroke(width + 8f, cap = StrokeCap.Round))
    drawPath(path, Fur, style = Stroke(width, cap = StrokeCap.Round))
}

/** Draws the design with the rig's motion; [props] draws what he holds, between body and arms. */
fun DrawScope.drawQutbiArt(f: QutbiFrame, props: DrawScope.() -> Unit) {
    val bob = f.bob / S
    withTransform({ toDesign(f) }) { legs(f, bob) }
    withTransform({ toBody(f) }) {
        withTransform({ translate(0f, bob) }) {
            shape(Shapes.body, Fur, Edge)
            val wobble = f.jiggleY / S * 0.3f
            disc(f.jiggleX / S * 0.4f, 80f, 82f, 75f - wobble, Belly)
        }
    }
    props()
    withTransform({ toBody(f) }) {
        arms(f, bob)
        head(f, bob + f.late / S)
        withTransform({ translate(0f, bob) }) {
            shape(Shapes.scarf, Scarf, ScarfEdge)
            withTransform({ rotate(f.jiggleX * 1.5f, Offset(26f, -20f)) }) { shape(Shapes.tail, Scarf, ScarfEdge) }
        }
    }
}

private fun DrawScope.legs(f: QutbiFrame, bob: Float) {
    val facing = if (f.yaw >= -0.05f) 1f else -1f
    val lean = f.lean
    for (side in listOf(-1f, 1f)) {
        val u = (f.phase + if (side < 0f) 0f else 0.5f) % 1f
        var fx: Float
        var fy = 0f
        var roll = 0f
        if (u < 0.6f) {
            fx = f.stride * 0.6f * (0.5f - u / 0.6f)
        } else {
            val k = (u - 0.6f) / 0.4f
            fx = f.stride * 0.6f * (-0.5f + k * k * (3f - 2f * k))
            fy = sin(PI.toFloat() * k) * 15f
            roll = sin(PI.toFloat() * k) * -0.35f + sin(TAU * k) * -0.15f
        }
        fx *= f.walk * facing / S
        fy *= f.walk / S
        roll *= f.walk * facing
        // The hip follows the body; the foot stays on the ground.
        val px = side * 62f * (1f + f.press * 0.6f)
        val py = SOLE + (120f + bob - SOLE) * (1f - f.press + f.breath)
        val pivot = SOLE - 30f / S
        val hip = Offset(px * cos(lean) - (py - pivot) * sin(lean), pivot + px * sin(lean) + (py - pivot) * cos(lean))
        var ax = (if (side < 0f) -70f else 72f) + fx
        var ay = 205f - fy
        var footX = (if (side < 0f) -80f else 84f) + fx
        var footY = 222f - fy
        if (f.lift > 2f) {
            ax += f.dangle * 38f
            footX += f.dangle * 38f
            ay -= 5f
            footY -= 5f
        }
        val knee = Offset((hip.x + ax) / 2f + facing * f.walk * (fy * S / 15f + 0.2f) * 13f, (hip.y + ay) / 2f)
        thick(hip, knee, Offset(ax, ay), 78f)
        withTransform({ rotate(roll * DEGREES, Offset(footX, footY)) }) { disc(footX, footY, 58f, 30f, Fur, Edge) }
    }
}

private fun DrawScope.arms(f: QutbiFrame, bob: Float) {
    val swing = sin(TAU * f.phase) * 10f * f.walk
    for (i in 0..1) {
        val side = if (i == 0) -1f else 1f
        val dx = (f.hands[i * 3] + swing * -side) / S
        val dy = (f.hands[i * 3 + 1] - abs(swing) * 0.15f) / S
        val a = Offset(side * 100f, -35f + bob)
        val b = Offset(a.x + dx, a.y + dy)
        val length = max(1f, hypot(b.x - a.x, b.y - a.y))
        var nx = -(b.y - a.y) / length
        var ny = (b.x - a.x) / length
        if (nx * side < 0f) {
            nx = -nx
            ny = -ny
        }
        val bend = f.hands[i * 3 + 2] * 2f / S
        thick(a, Offset((a.x + b.x) / 2f + nx * bend, (a.y + b.y) / 2f + ny * bend), b, 56f)
        if (f.hands[i * 3 + 1] < -4f) {
            // The open paw of a raised hand.
            val px = b.x + side * 2f
            val py = b.y - 8f
            disc(px, py + 5f, 17f, 14f, Pad)
            for (k in -1..1) disc(px + k * 16f, py - 15f + abs(k) * 6f, 6f, 7f, Pad)
        }
    }
}

private fun DrawScope.head(f: QutbiFrame, bob: Float) {
    // Measured from the resting turn (0.25) so that standing still matches the design.
    val turn = f.yaw - 0.25f
    val hx = turn * 14f + sin(f.time * 11f) * 11f * f.shake
    val jx = f.jiggleX / S
    val jy = f.jiggleY / S
    withTransform({
        rotate(-f.lean * 0.6f * DEGREES, Offset(hx, -77f + bob))
        translate(hx, bob)
    }) {
        for (s in listOf(-1f, 1f)) {
            val ex = s * 105f + jx * 0.5f
            disc(ex, -225f - jy * 0.5f, 40f, 42f, Fur, Edge)
            disc(ex, -222f - jy * 0.5f, 20f, 22f, Inner)
        }
        disc(0f, -158f, 132f, 112f, Fur, Edge)

        val face = turn * 22f
        val look = if (f.shown == Pose.READ || f.shown == Pose.TASKS) 8f else 0f
        val closed = f.shown == Pose.PRAY || f.shown == Pose.CELEBRATE || f.time % 3.6f > 3.45f
        for (s in listOf(-1f, 1f)) {
            val x = face + s * 48f
            val y = -160f + look
            if (closed) {
                val arc = Path()
                arc.moveTo(x - 14f, y)
                arc.quadraticTo(x, y + if (f.shown == Pose.CELEBRATE) -18f else 18f, x + 14f, y)
                drawPath(arc, Eye, style = Stroke(7f, cap = StrokeCap.Round))
            } else {
                val px = x + f.eyeX / S * 0.6f
                val py = y + f.eyeY / S * 0.6f
                disc(px, py + 1f, 12f, 15f, Eye)
                disc(px - 4f, py - 5f, 4.5f, 5f, Color.White)
                disc(px + 4f, py + 7f, 2.2f, 2.2f, Color.White)
            }
        }
        withTransform({ translate(face, -118f + look * 0.5f) }) {
            disc(0f, 0f, 21f, 14f, Eye)
            disc(-7f, -5f, 7f, 3f, Shine)
            if (f.shown == Pose.PRAY) {
                drawPath(Shapes.calm, Eye, style = Stroke(6f, cap = StrokeCap.Round))
            } else {
                shape(Shapes.mouth, Lip, Eye)
                disc(0f, 37f, 10f, 5f, Tongue)
            }
        }
        for (s in listOf(-1f, 1f)) disc(face + s * 86f, -115f, 20f, 11f, Cheek)

        // The cap turns its brim the way he walks.
        val way = if (f.yaw >= -0.05f) 1f else -1f
        withTransform({
            translate(jx * 0.25f, -212f - jy * 0.3f)
            scale(way, 1f, Offset.Zero)
        }) {
            shape(Shapes.dome, CapFill, CapEdge)
            shape(Shapes.brim, CapFill, CapEdge)
            disc(0f, -78f, 13f, 8f, CapEdge)
        }
    }
}
