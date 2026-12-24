package com.nivy.wallet.ui.theme.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.White
import com.nivy.design.system.colors.contrastOf
import com.nivy.design.system.colors.readableTint
import com.nivy.design.system.motion.appearTween
import com.nivy.design.system.shapes.outline
import com.nivy.ui.R
import kotlin.math.roundToInt

// How a choice that lies alone, as a chip, is filled once it's chosen and emptied once another is: the
// fill, what's written on it and the tick's room come and go together, where the choice is.

/** How far a choice is filled: whole once [chosen], and not at all until then, in 200 ms. */
@Composable
fun chosenShare(chosen: Boolean): Float =
    animateFloatAsState(if (chosen) 1f else 0f, appearTween(), label = "chosen").value

/**
 * What's drawn on a choice filled by [share]: [off] on one that isn't, and [on] on one that is, what reads on
 * the accent. On the way it's the one that reads better on the fill so far: a mix of the two, on a mix of what
 * they're on, would be as good as gone halfway.
 */
@Composable
@ReadOnlyComposable
fun choiceColor(
    share: Float,
    off: Color = MaterialTheme.colorScheme.onSurface,
    // Readable on the fill, also where minimal colors turn it into the text color.
    on: Color = readableTint(Nivy, White),
): Color {
    if (share == 0f || share == 1f) return if (share == 0f) off else on
    val fill = lerp(MaterialTheme.colorScheme.surface, Nivy, share)
    return if (contrastOf(on, fill) > contrastOf(off, fill)) on else off
}

/** A choice's frame: the accent by [share], and [outline], if one that isn't chosen has it, by what's left. */
fun Modifier.choiceFrame(share: Float, outline: BorderStroke?, shape: Shape): Modifier {
    val filled = if (share > 0f) background(Nivy.copy(alpha = Nivy.alpha * share), shape) else this
    if (share == 1f || outline == null) return filled
    return filled.outline(BorderStroke(outline.width, outline.brush.by(1f - share)), shape)
}

private fun Brush.by(share: Float): Brush =
    if (share < 1f && this is SolidColor) SolidColor(value.copy(alpha = value.alpha * share)) else this

/**
 * The room at a chip's start, open by [share]: once it's chosen, its tick, [mark], from [start] in; until
 * then nothing but [bare]. The tick grows into it as it opens, so what's after it glides aside.
 */
@Composable
fun ChoiceRoom(share: Float, start: Dp, bare: Dp, modifier: Modifier = Modifier, mark: @Composable () -> Unit) {
    Box(
        modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            val closed = bare.roundToPx()
            val open = start.roundToPx() + placeable.width
            val width = (closed + (open - closed) * share).roundToInt()
            layout(width, placeable.height) { placeable.placeRelative(width - placeable.width, 0) }
        },
    ) {
        if (share > 0f) Box(Modifier.grown(share)) { mark() }
    }
}

/** [ChoiceRoom] with the tick most chips have. */
@Composable
internal fun ChoiceTick(share: Float, color: Color, start: Dp, bare: Dp) {
    ChoiceRoom(share, start, bare) { NivyIcon(icon = R.drawable.ic_check, tint = color) }
}

/** The tick of a choice filled by [share], in a place it has whether or not it's chosen. */
@Composable
fun ChoiceTick(share: Float, color: Color, modifier: Modifier = Modifier) {
    if (share > 0f) NivyIcon(icon = R.drawable.ic_check, tint = color, modifier = modifier.grown(share))
}

private fun Modifier.grown(share: Float) = graphicsLayer {
    alpha = share
    scaleX = share
    scaleY = share
}
