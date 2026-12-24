package com.basil.grocyscanner.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.ui.theme.BasilInk
import com.basil.grocyscanner.ui.theme.BasilSheet
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * While Gemini reads a recipe: a chef in a toque juggling a tomato, a slice of cucumber and a leaf, drawn like
 * [SaladToss], all in [color] with the details cut out in [cutout]. Basil Web's chefJuggle draws the same, with
 * the same numbers: change both together.
 */
@Composable
fun ChefJuggle(
    modifier: Modifier = Modifier,
    color: Color = BasilInk,
    cutout: Color = BasilSheet,
) {
    val transition = rememberInfiniteTransition(label = "chef_juggle")
    val beat by transition.animateFloat(
        initialValue = 0f,
        targetValue = BEATS,
        animationSpec = infiniteRepeatable(tween((BEAT_MS * BEATS).roundToInt(), easing = LinearEasing)),
        label = "beat",
    )
    Canvas(modifier.size(width = 180.dp, height = 150.dp)) { drawChef(beat, color, cutout) }
}

// A three-piece cascade, timed in beats, six to the loop: a throw every beat from alternate hands, each piece in
// the air for AIR beats and in a hand for the rest of three. Distances are shares of the height.
private const val BEAT_MS = 400f
private const val BEATS = 6f
private const val AIR = 2.4f
private const val INNER = 0.10f
private const val OUTER = 0.30f
private const val HAND_Y = 0.70f
private const val HIGH = 0.52f

private class Juggled(val bit: SaladBit, val size: Float, val spin: Float)

private val juggled = listOf(
    Juggled(SaladBit.TOMATO, 1f, 300f),
    Juggled(SaladBit.CUCUMBER, 0.95f, -240f),
    Juggled(SaladBit.LEAF, 0.85f, 200f),
)

private fun mod(a: Float, b: Float) = ((a % b) + b) % b

/**
 * Where a hand is, [side] -1 left or 1 right, as (x from the middle, y): it throws as its beat comes round,
 * swings out empty to catch the next piece, and scoops it back in to throw.
 */
private fun hand(side: Int, beat: Float, h: Float): Offset {
    val u = mod(beat - if (side < 0) 0f else 1f, 2f)
    val catchAt = AIR - 1f
    if (u < catchAt) {
        val e = (1 - cos(PI * u / catchAt).toFloat()) / 2
        return Offset(side * h * (INNER + (OUTER - INNER) * e), h * (HAND_Y - 0.03f * sin(PI * e).toFloat()))
    }
    val q = (u - catchAt) / (2f - catchAt)
    return Offset(side * h * (OUTER + (INNER - OUTER) * q), h * (HAND_Y + 0.04f * sin(PI * q).toFloat()))
}

/** Where piece [k] is, as (x from the middle, y), and how far through its flight (-1 in a hand). */
private fun piece(k: Int, beat: Float, h: Float): Pair<Offset, Float> {
    val s = mod(beat - k, 3f)
    val thrown = mod((beat - s).roundToInt().toFloat(), BEATS).roundToInt()
    val from = if (thrown % 2 == 1) 1 else -1
    if (s >= AIR) {
        val at = hand(-from, beat, h)
        return Offset(at.x, at.y - h * 0.035f) to -1f
    }
    val p = s / AIR
    val x = h * (from * INNER + (-from * OUTER - from * INNER) * p)
    val y = h * (HAND_Y - 0.035f) - h * HIGH * 4 * p * (1 - p)
    return Offset(x, y) to p
}

private fun DrawScope.drawChef(beat: Float, color: Color, cutout: Color) {
    val w = size.width
    val h = size.height
    val cx = w / 2
    val unit = h * 0.06f
    // A little dip of the knees with every throw
    val bob = h * 0.006f * (1 - cos(2 * PI * beat).toFloat()) / 2
    val pieces = juggled.indices.map { piece(it, beat, h) }

    drawOval(
        color.copy(alpha = 0.14f),
        topLeft = Offset(cx - h * 0.24f, h * 0.945f),
        size = Size(h * 0.48f, h * 0.04f),
    )
    withTransform({ translate(0f, bob) }) {
        // The jacket, double-breasted, with a neckerchief
        val jacket = Path().apply {
            moveTo(cx - h * 0.07f, h * 0.665f)
            lineTo(cx + h * 0.07f, h * 0.665f)
            quadraticTo(cx + h * 0.15f, h * 0.665f, cx + h * 0.15f, h * 0.73f)
            lineTo(cx + h * 0.18f, h * 0.95f)
            lineTo(cx - h * 0.18f, h * 0.95f)
            lineTo(cx - h * 0.15f, h * 0.73f)
            quadraticTo(cx - h * 0.15f, h * 0.665f, cx - h * 0.07f, h * 0.665f)
            close()
        }
        drawPath(jacket, color)
        polyline(listOf(Offset(cx - h * 0.06f, h * 0.67f), Offset(cx, h * 0.73f), Offset(cx + h * 0.06f, h * 0.67f)), h * 0.014f, cutout)
        listOf(0.78f, 0.845f, 0.91f).forEach { y ->
            listOf(-0.04f, 0.04f).forEach { x -> drawCircle(cutout, h * 0.012f, Offset(cx + h * x, h * y)) }
        }
        // The head, eyes on the highest piece, and a smile
        drawCircle(color, h * 0.075f, Offset(cx, h * 0.57f))
        val top = pieces.minBy { it.first.y }.first
        val look = (top.x / (h * 0.3f)).coerceIn(-1f, 1f) * h * 0.012f
        listOf(-0.028f, 0.028f).forEach { x -> drawCircle(cutout, h * 0.011f, Offset(cx + h * x + look, h * 0.552f)) }
        val smile = h * 0.026f
        drawArc(
            cutout,
            startAngle = 36f,
            sweepAngle = 108f,
            useCenter = false,
            topLeft = Offset(cx + look * 0.5f - smile, h * 0.585f - smile),
            size = Size(smile * 2, smile * 2),
            style = Stroke(width = h * 0.01f, cap = StrokeCap.Round),
        )
        // The toque: three puffs on a band, cut from the brow
        listOf(Triple(-0.05f, 0.43f, 0.045f), Triple(0.05f, 0.43f, 0.045f), Triple(0f, 0.40f, 0.06f)).forEach { (x, y, r) ->
            drawCircle(color, h * r, Offset(cx + h * x, h * y))
        }
        drawRoundRect(
            color,
            topLeft = Offset(cx - h * 0.065f, h * 0.445f),
            size = Size(h * 0.13f, h * 0.06f),
            cornerRadius = CornerRadius(h * 0.012f),
        )
        polyline(listOf(Offset(cx - h * 0.055f, h * 0.455f), Offset(cx + h * 0.055f, h * 0.455f)), h * 0.01f, cutout)
        polyline(listOf(Offset(cx - h * 0.06f, h * 0.508f), Offset(cx + h * 0.06f, h * 0.508f)), h * 0.012f, cutout)
        // The arms, from the shoulders out to the elbows and in to the hands, cut from the jacket they cross
        listOf(-1, 1).forEach { side ->
            val at = hand(side, beat, h)
            val arm = listOf(
                Offset(cx + side * h * 0.13f, h * 0.71f),
                Offset(cx + side * h * 0.25f, h * 0.81f),
                Offset(cx + at.x, at.y - bob),
            )
            polyline(arm, h * 0.08f, cutout)
            polyline(arm, h * 0.05f, color)
            drawCircle(color, h * 0.032f, Offset(cx + at.x, at.y - bob))
        }
    }
    // The pieces, each with a rim of the sheet's colour to stand clear of the chef
    pieces.forEachIndexed { k, (at, p) ->
        val j = juggled[k]
        drawCircle(cutout, unit * 1.2f * j.size, Offset(cx + at.x, at.y))
        withTransform({
            translate(cx + at.x, at.y)
            rotate(if (p < 0) 0f else j.spin * p, Offset.Zero)
        }) { drawSaladBit(j.bit, unit * j.size, color, cutout) }
    }
}

private fun DrawScope.polyline(points: List<Offset>, width: Float, color: Color) {
    points.zipWithNext().forEach { (a, b) -> drawLine(color, a, b, strokeWidth = width, cap = StrokeCap.Round) }
}
