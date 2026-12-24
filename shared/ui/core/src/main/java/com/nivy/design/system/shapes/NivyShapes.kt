package com.nivy.design.system.shapes

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.Shapes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nivy.base.DefaultCornerRadiusDp
import com.nivy.base.model.BottomBarStyle
import kotlin.math.abs

/**
 * The one corner radius every block and pill in the app uses: the user's choice, or by default
 * one that matches the phone's screen corners. Shapes read it while composing, so changing it
 * redraws the app.
 */
object AppCornerRadius {
    /** The radius the user picked in the settings, or null to match the phone. */
    var setting: Dp? by mutableStateOf(null)

    /** The screen's corner radius; 16 dp on phones that don't report it. */
    var matchPhone: Dp by mutableStateOf(DefaultCornerRadiusDp.dp)

    val value: Dp get() = setting ?: matchPhone
}

/**
 * The bottom bar's look, as chosen in the settings: its tabs and its + button in one pill, centered
 * over the page, or classic, along a bar from edge to edge under a line. The bar reads it while
 * composing, so changing it redraws the bar.
 */
object AppBottomBar {
    var style: BottomBarStyle by mutableStateOf(BottomBarStyle.PILL)
}

/** Material's shapes, all with the app's corner radius. */
fun nivyShapes(radius: Dp): Shapes {
    val shape = smoothCorners(radius)
    return Shapes(
        extraSmall = shape,
        small = shape,
        medium = shape,
        large = shape,
        extraLarge = shape,
    )
}

/** Bottom sheets, modals and card headers round only their top corners. */
val ShapeTop: Shape
    get() = smoothCorners(topStart = AppCornerRadius.value, topEnd = AppCornerRadius.value)

/** A panel from the top, or the last piece of a panel drawn in pieces, rounds only its bottom corners. */
val ShapeBottom: Shape
    get() = smoothCorners(bottomStart = AppCornerRadius.value, bottomEnd = AppCornerRadius.value)

/**
 * For a block set [inset] close inside another one, 8 dp in like the selected half of a two-option
 * switch or the + in the pill bar: corners concentric with the outer block's, the app's
 * radius less the inset, never under 4 dp. Further in, like a card's chips and buttons, a block
 * keeps the app's radius: less a wider inset, its corners would come out nearly square.
 */
fun nestedShape(inset: Dp): Shape = smoothCorners((AppCornerRadius.value - inset).coerceAtLeast(4.dp))

/** Pills follow the app's corner radius; square elements (round icon buttons) stay circles. */
val PillShape: Shape get() = Pill(AppCornerRadius.value)

private data class Pill(val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        at(size).createOutline(size, layoutDirection, density)

    // What it is on an element of [size].
    fun at(size: Size): CornerBasedShape {
        val square = abs(size.width - size.height) <= size.minDimension * SquareTolerance
        return if (square) CircleShape else smoothCorners(radius)
    }
}

// Within this much of square counts as square: a round button whose padding isn't quite even
// stays a circle.
private const val SquareTolerance = 0.1f

/**
 * The line [inset] pixels inside this shape's edge on a block of [size], from the line's own top left:
 * its corners are concentric with the edge's.
 */
internal fun Shape.outlineInside(
    inset: Float,
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
): Outline {
    val shape = if (this is Pill) at(size) else this
    val inside = Size((size.width - 2 * inset).coerceAtLeast(0f), (size.height - 2 * inset).coerceAtLeast(0f))
    if (shape !is CornerBasedShape) return shape.createOutline(inside, layoutDirection, density)

    fun CornerSize.lessInset() = CornerSize((toPx(size, density) - inset).coerceAtLeast(0f))
    return shape.copy(
        topStart = shape.topStart.lessInset(),
        topEnd = shape.topEnd.lessInset(),
        bottomEnd = shape.bottomEnd.lessInset(),
        bottomStart = shape.bottomStart.lessInset(),
    ).createOutline(inside, layoutDirection, density)
}
