package com.nivy.insights

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import com.nivy.design.system.colors.Nivy
import kotlinx.coroutines.currentCoroutineContext

/**
 * Nivy's mark, [size] across, beside what Nivy says in Insights: a chart line that ends on a dot. While
 * the model is [working] it draws itself, the dot at the line's end, there and back along the whole line,
 * which shows faint under it; then it rests, whole. With the phone's animations off it's always whole.
 */
@Composable
internal fun AnswerMark(size: Dp, modifier: Modifier = Modifier, working: Boolean = false, color: Color = Nivy) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    // How much of the line is drawn. Partway from the first frame, so a wait shows at once.
    val drawn = remember { Animatable(if (working) DrawnAtFirst else 1f) }
    LaunchedEffect(working) {
        val still = currentCoroutineContext()[MotionDurationScale]?.scaleFactor == 0f
        while (working && !still) {
            drawn.animateTo(1f, tween(DrawMillis, easing = FastOutSlowInEasing))
            drawn.animateTo(0f, tween(DrawMillis, easing = FastOutSlowInEasing))
        }
        drawn.animateTo(1f, tween(DrawMillis, easing = FastOutSlowInEasing))
    }
    // Read as it's drawn: drawing itself, it doesn't recompose.
    Spacer(modifier.size(size).drawWithCache { mark(color, track) { drawn.value } })
}

// The mark's line in [color] as far as [drawn], from 0 to 1, with the dot there, over all of it in [track].
private fun CacheDrawScope.mark(color: Color, track: Color, drawn: () -> Float): DrawResult {
    val unit = size.width / MarkAcross
    val line = Path().apply {
        MarkLine.forEachIndexed { i, (x, y) ->
            if (i == 0) moveTo(x * unit, y * unit) else lineTo(x * unit, y * unit)
        }
    }
    val measure = PathMeasure().apply { setPath(line, forceClosed = false) }
    val stroke = Stroke(width = LineWidth * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val part = Path()
    return onDrawBehind {
        val end = measure.length * drawn()
        part.rewind()
        measure.getSegment(0f, end, part)
        if (end < measure.length) drawPath(line, track, style = stroke)
        drawPath(part, color, style = stroke)
        drawCircle(color, radius = DotRadius * unit, center = measure.getPosition(end))
    }
}

// The points of ic_nivy_mark, moved so that its ink starts at the drawing's edges, as a text's does, the
// line a little thinner than the icon's, which Android shows far smaller.
private const val MarkAcross = 19.531f
private const val LineWidth = 3.2f
private const val DotRadius = 2.956f
private val MarkLine = listOf(1.6f to 17.537f, 4.753f to 4.926f, 13.029f to 16.355f, 16.575f to 2.956f)

// How much of the line is there on a wait's first frame, and how long it takes to draw all of it.
private const val DrawnAtFirst = 0.7f
private const val DrawMillis = 800
