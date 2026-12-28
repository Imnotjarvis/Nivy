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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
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

/**
 * [glass] for a piece of a panel made of several, each clipped to [shape]: its rim runs down the
 * panel's sides and closes it only at its first piece, which [opens] it, and at its last, which
 * [closes] it, so that no line parts one row from the next.
 */
fun Modifier.glassPiece(color: Color, shape: Shape, opens: Boolean, closes: Boolean): Modifier =
    this then GlassElement(color, RectangleShape, shape, tinted = false, opens = opens, closes = closes)

private data class GlassElement(
    val color: Color,
    val shape: Shape,
    val rim: Shape,
    val tinted: Boolean,
    val opens: Boolean = true,
    val closes: Boolean = true,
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
        if (!fill.rimmed) return
        if (spec.opens && spec.closes) {
            with(rim) { drawRim(rimOutline.of(spec.rim, this@draw), fill.rimTop, fill.rimBottom) }
        } else {
            drawPieceRim(fill)
        }
    }

    // The rim of a piece of a panel: drawn past the ends where the panel goes on, which the clip cuts.
    // Its light goes from the panel's top to its foot over its first and last pieces; along those
    // between, it's half way.
    private fun ContentDrawScope.drawPieceRim(fill: GlassFill) {
        val between = lerp(fill.rimTop, fill.rimBottom, HalfWay)
        val past = PieceReach.toPx()
        val top = if (spec.opens) 0f else -past
        val bottom = size.height + if (spec.closes) 0f else past
        clipRect {
            inset(left = 0f, top = top, right = 0f, bottom = size.height - bottom) {
                with(rim) {
                    drawRim(
                        outline = rimOutline.of(spec.rim, this@inset),
                        top = if (spec.opens) fill.rimTop else between,
                        bottom = if (spec.closes) fill.rimBottom else between,
                    )
                }
            }
        }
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

// How far past a piece's open ends its rim is drawn: more than the rim's width.
private val PieceReach = 4.dp

// The light of a rim between a panel's first piece and its last.
private const val HalfWay = 0.5f
