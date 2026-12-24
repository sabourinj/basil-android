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
import com.basil.grocyscanner.ui.theme.BasilSheet
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import com.basil.grocyscanner.ui.theme.BasilInk

/**
 * While Gemini thinks: a salad bowl tossing its leaves, tomato, cucumber, crouton,
 * onion and olive, and catching them again. All in [color], with the details cut
 * out in [cutout], the colour of what it sits on.
 */
@Composable
fun SaladToss(
    modifier: Modifier = Modifier,
    color: Color = BasilInk,
    cutout: Color = BasilSheet,
) {
    val transition = rememberInfiniteTransition(label = "salad_toss")
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(TOSS_MS, easing = LinearEasing)),
        label = "toss",
    )
    Canvas(modifier.size(width = 180.dp, height = 150.dp)) { drawSalad(t, color, cutout) }
}

private const val TOSS_MS = 1800

// Of one toss: how long a piece is in the air
private const val FLIGHT = 0.66f

/** A piece of salad, as the toss and the juggling chef draw it. */
internal enum class SaladBit { LEAF, TOMATO, CUCUMBER, CROUTON, ONION, OLIVE }

/** One piece of salad: where it leaves the bowl and lands, as a share of the width, how high it goes and how it spins. */
private class Piece(
    val bit: SaladBit,
    val from: Float,
    val to: Float,
    val height: Float,
    val spin: Float,
    val delay: Float,
    val size: Float,
)

private val pieces = listOf(
    Piece(SaladBit.LEAF, -0.16f, -0.24f, 0.50f, -260f, 0.03f, 1.15f),
    Piece(SaladBit.TOMATO, 0.04f, 0.20f, 0.56f, 300f, 0.05f, 0.95f),
    Piece(SaladBit.CUCUMBER, -0.06f, -0.12f, 0.40f, 200f, 0.09f, 0.90f),
    Piece(SaladBit.LEAF, 0.14f, 0.26f, 0.44f, 220f, 0.06f, 1.05f),
    Piece(SaladBit.CROUTON, 0.00f, 0.08f, 0.33f, -320f, 0.12f, 0.70f),
    Piece(SaladBit.ONION, -0.22f, -0.05f, 0.36f, 180f, 0.14f, 0.85f),
    Piece(SaladBit.OLIVE, 0.20f, 0.02f, 0.30f, -200f, 0.15f, 0.65f),
    Piece(SaladBit.LEAF, -0.02f, 0.14f, 0.60f, 160f, 0.10f, 0.95f),
)

private fun DrawScope.drawSalad(t: Float, color: Color, cutout: Color) {
    val w = size.width
    val h = size.height
    val cx = w / 2
    val rimY = h * 0.62f
    val bowlHalf = w * 0.36f
    val depth = h * 0.30f
    val unit = h * 0.06f

    // The bowl flicks up and tips to throw, then gives a little as it catches
    val lift = when {
        t < 0.25f -> sin(PI * t / 0.25f).toFloat() * h * 0.05f
        t > 0.82f -> -sin(PI * (t - 0.82f) / 0.18f).toFloat() * h * 0.015f
        else -> 0f
    }
    val tilt = if (t < 0.25f) -sin(PI * t / 0.25f).toFloat() * 6f else 0f

    // Its shadow, smaller while it's up
    val shadow = 1f - lift / (h * 0.1f)
    drawOval(
        color.copy(alpha = 0.14f),
        topLeft = Offset(cx - bowlHalf * 0.55f * shadow, rimY + depth + h * 0.045f),
        size = Size(bowlHalf * 1.1f * shadow, h * 0.04f),
    )

    // Pieces in the air, drawn first so the bowl hides them once they're back in
    val inBowl = rimY + h * 0.1f
    pieces.forEach { piece ->
        val p = ((t - piece.delay) / FLIGHT).coerceIn(0f, 1f)
        val x = cx + (piece.from + (piece.to - piece.from) * p) * w
        val y = inBowl - piece.height * h * 4 * p * (1 - p)
        withTransform({
            translate(x, y)
            rotate(piece.spin * p, Offset.Zero)
        }) { drawSaladBit(piece.bit, unit * piece.size, color, cutout) }
    }

    withTransform({
        translate(0f, -lift)
        rotate(tilt, Offset(cx, rimY + depth))
    }) {
        // Leaves heaped over the rim
        listOf(-0.5f to -25f, -0.1f to 15f, 0.35f to -10f, 0.65f to 30f).forEach { (dx, angle) ->
            withTransform({
                translate(cx + dx * bowlHalf, rimY - unit * 0.35f)
                rotate(angle, Offset.Zero)
            }) { drawSaladBit(SaladBit.LEAF, unit * 1.1f, color, cutout) }
        }
        val bowl = Path().apply {
            moveTo(cx - bowlHalf, rimY)
            lineTo(cx + bowlHalf, rimY)
            cubicTo(cx + bowlHalf, rimY + depth * 1.33f, cx - bowlHalf, rimY + depth * 1.33f, cx - bowlHalf, rimY)
            close()
        }
        drawPath(bowl, color)
        // The rim, a touch wider than the bowl
        drawLine(
            color,
            Offset(cx - bowlHalf * 1.05f, rimY),
            Offset(cx + bowlHalf * 1.05f, rimY),
            strokeWidth = h * 0.035f,
            cap = StrokeCap.Round,
        )
        // A band below it
        drawLine(
            cutout,
            Offset(cx - bowlHalf * 0.9f, rimY + h * 0.055f),
            Offset(cx + bowlHalf * 0.9f, rimY + h * 0.055f),
            strokeWidth = h * 0.014f,
            cap = StrokeCap.Round,
        )
        // Its foot
        drawRoundRect(
            color,
            topLeft = Offset(cx - bowlHalf * 0.3f, rimY + depth - h * 0.01f),
            size = Size(bowlHalf * 0.6f, h * 0.05f),
            cornerRadius = CornerRadius(h * 0.02f),
        )
    }
}

/** One piece of salad, centred on the origin, about [r] across its middle. */
internal fun DrawScope.drawSaladBit(bit: SaladBit, r: Float, color: Color, cutout: Color) {
    when (bit) {
        SaladBit.LEAF -> {
            val leaf = Path().apply {
                moveTo(-r, 0f)
                cubicTo(-r * 0.4f, -r * 0.95f, r * 0.55f, -r * 0.75f, r, 0f)
                cubicTo(r * 0.55f, r * 0.75f, -r * 0.4f, r * 0.95f, -r, 0f)
                close()
            }
            drawPath(leaf, color)
            drawLine(color, Offset(-r, 0f), Offset(-r * 1.35f, r * 0.12f), strokeWidth = r * 0.14f, cap = StrokeCap.Round)
            drawLine(cutout, Offset(-r * 0.7f, 0f), Offset(r * 0.7f, 0f), strokeWidth = r * 0.1f, cap = StrokeCap.Round)
            listOf(-0.35f, 0.05f, 0.4f).forEach { at ->
                drawLine(cutout, Offset(r * at, 0f), Offset(r * (at + 0.22f), -r * 0.28f), strokeWidth = r * 0.07f, cap = StrokeCap.Round)
                drawLine(cutout, Offset(r * at, 0f), Offset(r * (at + 0.22f), r * 0.28f), strokeWidth = r * 0.07f, cap = StrokeCap.Round)
            }
        }
        SaladBit.TOMATO -> {
            // A slice: skin, three chambers of seeds
            drawCircle(color, r * 0.85f, Offset.Zero)
            drawCircle(cutout, r * 0.62f, Offset.Zero)
            drawCircle(color, r * 0.18f, Offset.Zero)
            for (i in 0 until 3) {
                val a = (PI / 2 + i * 2 * PI / 3).toFloat()
                drawLine(color, Offset.Zero, Offset(cos(a) * r * 0.62f, sin(a) * r * 0.62f), strokeWidth = r * 0.14f)
                val s = a + (PI / 3).toFloat()
                drawCircle(color, r * 0.1f, Offset(cos(s) * r * 0.38f, sin(s) * r * 0.38f))
            }
        }
        SaladBit.CUCUMBER -> {
            drawCircle(color, r * 0.8f, Offset.Zero)
            drawCircle(cutout, r * 0.68f, Offset.Zero, style = Stroke(width = r * 0.06f))
            for (i in 0 until 6) {
                val a = (i * PI / 3).toFloat()
                drawCircle(cutout, r * 0.07f, Offset(cos(a) * r * 0.3f, sin(a) * r * 0.3f))
            }
        }
        SaladBit.CROUTON -> {
            drawRoundRect(
                color,
                topLeft = Offset(-r * 0.7f, -r * 0.7f),
                size = Size(r * 1.4f, r * 1.4f),
                cornerRadius = CornerRadius(r * 0.25f),
            )
            listOf(-0.3f to -0.25f, 0.25f to -0.05f, -0.1f to 0.3f).forEach { (dx, dy) ->
                drawCircle(cutout, r * 0.09f, Offset(r * dx, r * dy))
            }
        }
        SaladBit.ONION -> {
            drawCircle(color, r * 0.8f, Offset.Zero, style = Stroke(width = r * 0.2f))
            drawCircle(color, r * 0.45f, Offset.Zero, style = Stroke(width = r * 0.14f))
        }
        SaladBit.OLIVE -> {
            drawOval(color, topLeft = Offset(-r * 0.75f, -r * 0.55f), size = Size(r * 1.5f, r * 1.1f))
            drawCircle(cutout, r * 0.22f, Offset.Zero)
        }
    }
}
