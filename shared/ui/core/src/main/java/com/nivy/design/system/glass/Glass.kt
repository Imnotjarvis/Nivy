package com.nivy.design.system.glass

import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSimple
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * [color] filling [shape] behind the content, as [background] draws it, and as glass when
 * [AppGlass] is on: the theme's color for blocks (cards, chips, inputs) is frosted glass with a
 * lit rim, and its surface color, on a block, a window in it. Any other color stays as it is and
 * takes a rim. The rim follows [rim]: [shape], or where the fill is a rectangle that a clip
 * shapes, that clip's shape.
 */
fun Modifier.glass(color: Color, shape: Shape = RectangleShape, rim: Shape = shape): Modifier =
    this then GlassElement(color, shape, rim, tinted = false)

/**
 * [color] filling [shape] as a colored control's glass when [AppGlass] is on: see-through, with a
 * rim along [rim]. What's on it is picked on [glassShown] of [color], which is what it shows as.
 */
fun Modifier.glassTint(color: Color, shape: Shape = RectangleShape, rim: Shape = shape): Modifier =
    this then GlassElement(color, shape, rim, tinted = true)

private data class GlassElement(
    val color: Color,
    val shape: Shape,
    val rim: Shape,
    val tinted: Boolean,
) : ModifierNodeElement<GlassNode>() {
    override fun create() = GlassNode(this)

    override fun update(node: GlassNode) {
        node.spec = this
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glass"
        properties["color"] = color
        properties["shape"] = shape
        properties["tinted"] = tinted
    }
}

private class GlassNode(var spec: GlassElement) : Modifier.Node(), DrawModifierNode {
    private val outline = OutlineCache()
    private val rimOutline = OutlineCache()
    private val rim = RimCache()

    override fun ContentDrawScope.draw() {
        // Read here, so a new level or theme draws this again.
        val fill = glassFill(spec.color, AppGlass.level, AppGlass.theme, spec.tinted)
        if (!fill.color.isSpecified) {
            drawContent()
            return
        }
        if (spec.shape === RectangleShape) {
            drawRect(fill.color)
        } else {
            drawOutline(outline.of(spec.shape, this), fill.color)
        }
        drawContent()
        if (fill.rimmed) with(rim) { drawRim(rimOutline.of(spec.rim, this@draw), fill.rimTop, fill.rimBottom) }
    }
}

/** A shape's outline at the size being drawn, kept until the shape or the size changes. */
internal class OutlineCache {
    private var outline: Outline? = null
    private var shape: Shape? = null
    private var size = Size.Unspecified
    private var direction: LayoutDirection? = null

    fun of(shape: Shape, scope: DrawScope): Outline {
        val kept = outline
        val same = this.shape == shape && size == scope.size && direction == scope.layoutDirection
        if (kept != null && same) return kept
        return shape.createOutline(scope.size, scope.layoutDirection, scope).also {
            outline = it
            this.shape = shape
            size = scope.size
            direction = scope.layoutDirection
        }
    }
}

/**
 * Draws a rim: a line [RimWidth] wide just inside an outline, lit from above, from one color at
 * its top to another at its bottom. Its brush and path are kept until what they're made from
 * changes: blocks in a list draw again on every frame of a scroll.
 */
internal class RimCache {
    private var brush: Brush? = null
    private var top = Color.Unspecified
    private var bottom = Color.Unspecified
    private var height = Float.NaN
    private var path: Path? = null
    private var pathOutline: Outline? = null

    fun DrawScope.drawRim(outline: Outline, top: Color, bottom: Color) {
        val width = RimWidth.toPx()
        val half = width / 2f
        val brush = brush(top, bottom)
        when {
            outline is Outline.Rectangle -> drawRect(
                brush = brush,
                topLeft = Offset(half, half),
                size = Size(size.width - width, size.height - width),
                style = Stroke(width),
            )
            outline is Outline.Rounded && outline.roundRect.isSimple -> drawRoundRect(
                brush = brush,
                topLeft = Offset(half, half),
                size = Size(size.width - width, size.height - width),
                cornerRadius = CornerRadius((outline.roundRect.topLeftCornerRadius.x - half).coerceAtLeast(0f)),
                style = Stroke(width),
            )
            outline is Outline.Rounded -> drawPath(inside(outline, half), brush, style = Stroke(width))
            // Any other shape: its own line, twice as wide, of which the half inside it shows.
            outline is Outline.Generic -> clipPath(outline.path) {
                drawPath(outline.path, brush, style = Stroke(width * 2f))
            }
        }
    }

    private fun DrawScope.brush(top: Color, bottom: Color): Brush {
        val kept = brush
        val same = this@RimCache.top == top && this@RimCache.bottom == bottom && height == size.height
        if (kept != null && same) return kept
        return Brush.verticalGradient(listOf(top, bottom), startY = 0f, endY = size.height).also {
            brush = it
            this@RimCache.top = top
            this@RimCache.bottom = bottom
            height = size.height
        }
    }

    // A rounded outline with corners of several radii, drawn in by [inset]: each corner's radius less it.
    private fun inside(outline: Outline.Rounded, inset: Float): Path {
        val kept = path
        if (kept != null && pathOutline == outline) return kept
        val rect = outline.roundRect
        val inner = RoundRect(
            left = rect.left + inset,
            top = rect.top + inset,
            right = rect.right - inset,
            bottom = rect.bottom - inset,
            topLeftCornerRadius = rect.topLeftCornerRadius.less(inset),
            topRightCornerRadius = rect.topRightCornerRadius.less(inset),
            bottomRightCornerRadius = rect.bottomRightCornerRadius.less(inset),
            bottomLeftCornerRadius = rect.bottomLeftCornerRadius.less(inset),
        )
        return Path().apply { addRoundRect(inner) }.also {
            path = it
            pathOutline = outline
        }
    }

    private fun CornerRadius.less(inset: Float) =
        CornerRadius((x - inset).coerceAtLeast(0f), (y - inset).coerceAtLeast(0f))
}

private val RimWidth = 1.dp
