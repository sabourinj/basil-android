package com.basil.grocyscanner.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * The three four-point stars of the AutoAwesome "intelligence" sparkle, laid around [content]
 * (a 24dp icon) and twinkling one after another. Used to say "the AI has something for you".
 * The stars draw outside the icon's bounds, so leave a little room around it.
 */
@Composable
fun AiSparkle(
    color: Color,
    modifier: Modifier = Modifier,
    iconSize: Dp = 24.dp,
    content: @Composable () -> Unit,
) {
    val phase by rememberInfiniteTransition(label = "aiSparkle").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "aiSparklePhase",
    )
    Box(modifier = modifier.size(iconSize), contentAlignment = Alignment.Center) {
        content()
        Canvas(modifier = Modifier.size(iconSize)) {
            val unit = size.minDimension / 24f
            // Big star off the top-right corner, the two small ones up-left and down-right of
            // it: the AutoAwesome layout, spread around the icon
            star(Offset(23f, 1f) * unit, 7f * unit, twinkle(phase, 0f), color)
            star(Offset(-3f, 3f) * unit, 3.5f * unit, twinkle(phase, 1f / 3f), color)
            star(Offset(28f, 15f) * unit, 3.5f * unit, twinkle(phase, 2f / 3f), color)
        }
    }
}

/** 0.35..1 and back once per cycle, starting [offset] of the way through it. */
private fun twinkle(phase: Float, offset: Float): Float {
    val t = (phase + offset) % 1f
    return 0.35f + 0.65f * ((sin(2 * PI * t - PI / 2).toFloat() + 1f) / 2f)
}

/** A four-point star, its waist at 0.3125 of its radius like the AutoAwesome glyph's. */
private fun DrawScope.star(center: Offset, radius: Float, scale: Float, color: Color) {
    val r = radius * scale
    val k = r * 0.3125f
    val path = Path().apply {
        moveTo(center.x, center.y - r)
        lineTo(center.x + k, center.y - k)
        lineTo(center.x + r, center.y)
        lineTo(center.x + k, center.y + k)
        lineTo(center.x, center.y + r)
        lineTo(center.x - k, center.y + k)
        lineTo(center.x - r, center.y)
        lineTo(center.x - k, center.y - k)
        close()
    }
    drawPath(path, color.copy(alpha = color.alpha * (0.5f + 0.5f * scale)))
}
