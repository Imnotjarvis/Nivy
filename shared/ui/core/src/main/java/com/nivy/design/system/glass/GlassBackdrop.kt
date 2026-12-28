package com.nivy.design.system.glass

import android.os.Build
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.findNearestAncestor
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil

// What floats over the page is glass that blurs what's behind it. There's no reading back what was
// drawn, so what's behind is recorded as it's drawn, in a layer, and the glass draws that layer
// again, blurred, where it is:
//  - a bar blurs the page under it, which [glassPage] marks;
//  - a dialog, or a menu's panel, blurs the whole screen, which [glassScreen] marks at its root. It
//    is drawn inside that screen, and would be in what it blurs: so its layers ([glassOverlay])
//    aren't drawn where they sit, but recorded, and the screen draws them over what it recorded.
// Blurring takes Android 12. Before it, and with glass off, nothing is recorded: everything is
// drawn where it sits, and what floats stays solid.

/** On a screen's root: what's drawn in it is what its dialogs' glass blurs. */
fun Modifier.glassScreen(): Modifier = this then GlassScreenElement

/** On the page under a bar, inside a [glassScreen]: what the bar's glass blurs. */
fun Modifier.glassPage(): Modifier = this then GlassPageElement

/**
 * On each layer of what opens over a screen (a dialog's dim and its sheet, a menu's panel), inside
 * a [glassScreen]: its glass blurs the screen under it. The screen draws these layers over
 * everything else it holds, the higher [z] over the lower, as [zIndex] stacks what's drawn in place.
 */
fun Modifier.glassOverlay(z: Float = 0f): Modifier = this then GlassOverlayElement(z)

/**
 * [color] filling [shape] as glass floating over the page: what's behind it, blurred, under
 * [color], the clearer the higher [AppGlass]'s level; solid when it's off. Inside a
 * [glassOverlay] that's the screen, otherwise the [glassPage]; with neither, or where Android can't
 * blur, the fill stays solid.
 *
 * @param fadeAbove how far above its top it fades in, for a bar with a soft top edge.
 * @param rim whether it has a rim, lit from above.
 * @param edge its edge when solid, which the rim grows from; none by default.
 * @param alpha its opacity, read while drawing.
 * @param moving read while drawing: what moves it in a layer above it (a slide, a swipe), so that
 * its glass is drawn again where that takes it. Layout moving it needs nothing.
 */
fun Modifier.glassPane(
    color: Color,
    shape: Shape = RectangleShape,
    fadeAbove: Dp = 0.dp,
    rim: Boolean = true,
    edge: Color = Color.Unspecified,
    alpha: () -> Float = Opaque,
    moving: () -> Unit = Still,
): Modifier = this then GlassPaneElement(color, shape, fadeAbove, rim, edge, alpha, moving)

private val Opaque: () -> Float = { 1f }
private val Still: () -> Unit = {}

/** Whether what's behind glass can be blurred: Android 12 and later. */
internal val CanBlur: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * Whether what opens over a screen is drawn as glass: over all it holds, its status bar's shade
 * too, instead of where it sits ([glassOverlay]).
 */
val GlassOverlaid: Boolean get() = AppGlass.on && CanBlur

private val BlurRadius = 16.dp

private object GlassScreenKey
private object GlassOverlayKey

/** What a glass blurs: a layer, and where it sits. */
internal interface GlassSource {
    val layer: GraphicsLayer?
    val coordinates: LayoutCoordinates
}

private object GlassScreenElement : ModifierNodeElement<GlassScreenNode>() {
    override fun create() = GlassScreenNode()
    override fun update(node: GlassScreenNode) = Unit
    override fun hashCode() = "glassScreen".hashCode()
    override fun equals(other: Any?) = other === this
    override fun InspectorInfo.inspectableProperties() {
        name = "glassScreen"
    }
}

internal class GlassScreenNode : Modifier.Node(), DrawModifierNode, TraversableNode, GlassSource {
    override val traverseKey: Any = GlassScreenKey
    override var layer: GraphicsLayer? = null
    override val coordinates: LayoutCoordinates get() = requireLayoutCoordinates()

    /** The pages under bars, and what's open over the screen, lowest first: drawing reads them. */
    val pages = mutableStateListOf<GlassPageNode>()
    val overlays = mutableStateListOf<GlassOverlayNode>()

    /** Adds [overlay] over those no higher than it: among equals, the last to come is on top. */
    fun stack(overlay: GlassOverlayNode) {
        val above = overlays.indexOfFirst { it.z > overlay.z }
        overlays.add(if (above < 0) overlays.size else above, overlay)
    }

    override fun ContentDrawScope.draw() {
        if (!AppGlass.on || !CanBlur || overlays.isEmpty()) {
            drawContent()
            return
        }
        val layer = layer ?: requireGraphicsContext().createGraphicsLayer().also { layer = it }
        layer.record { this@draw.drawContent() }
        drawLayer(layer)
        for (overlay in overlays) overlay.drawOver(this, coordinates)
    }

    override fun onDetach() {
        layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        layer = null
    }
}

private object GlassPageElement : ModifierNodeElement<GlassPageNode>() {
    override fun create() = GlassPageNode()
    override fun update(node: GlassPageNode) = Unit
    override fun hashCode() = "glassPage".hashCode()
    override fun equals(other: Any?) = other === this
    override fun InspectorInfo.inspectableProperties() {
        name = "glassPage"
    }
}

internal class GlassPageNode : Modifier.Node(), DrawModifierNode, GlassSource {
    override var layer: GraphicsLayer? = null
    override val coordinates: LayoutCoordinates get() = requireLayoutCoordinates()
    private var screen: GlassScreenNode? = null

    override fun onAttach() {
        screen = (findNearestAncestor(GlassScreenKey) as? GlassScreenNode)?.also { it.pages += this }
    }

    override fun ContentDrawScope.draw() {
        if (!AppGlass.on || !CanBlur || screen == null) {
            drawContent()
            return
        }
        val layer = layer ?: requireGraphicsContext().createGraphicsLayer().also { layer = it }
        layer.record { this@draw.drawContent() }
        drawLayer(layer)
    }

    override fun onDetach() {
        screen?.let { it.pages -= this }
        screen = null
        layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        layer = null
    }
}

private data class GlassOverlayElement(val z: Float) : ModifierNodeElement<GlassOverlayNode>() {
    override fun create() = GlassOverlayNode(z)

    override fun update(node: GlassOverlayNode) {
        node.restack(z)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassOverlay"
        properties["z"] = z
    }
}

internal class GlassOverlayNode(var z: Float) : Modifier.Node(), DrawModifierNode, TraversableNode {
    override val traverseKey: Any = GlassOverlayKey
    private var layer: GraphicsLayer? = null
    private var screen: GlassScreenNode? = null

    override fun onAttach() {
        screen = (findNearestAncestor(GlassScreenKey) as? GlassScreenNode)?.also { it.stack(this) }
    }

    fun restack(z: Float) {
        if (z == this.z) return
        this.z = z
        screen?.let {
            it.overlays -= this
            it.stack(this)
        }
    }

    override fun ContentDrawScope.draw() {
        if (!AppGlass.on || !CanBlur || screen == null) {
            drawContent()
            return
        }
        // Not drawn here: the screen draws it, over what it recorded.
        val layer = layer ?: requireGraphicsContext().createGraphicsLayer().also { layer = it }
        layer.record { this@draw.drawContent() }
    }

    /** Draws what was recorded, where it sits in the screen at [screen]. */
    fun drawOver(scope: DrawScope, screen: LayoutCoordinates) {
        val layer = layer ?: return
        if (!isAttached) return
        val origin = screen.localPositionOf(requireLayoutCoordinates(), Offset.Zero)
        scope.translate(origin.x, origin.y) { drawLayer(layer) }
    }

    override fun onDetach() {
        screen?.let { it.overlays -= this }
        screen = null
        layer?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        layer = null
    }
}

private data class GlassPaneElement(
    val color: Color,
    val shape: Shape,
    val fadeAbove: Dp,
    val rim: Boolean,
    val edge: Color,
    val alpha: () -> Float,
    val moving: () -> Unit,
) : ModifierNodeElement<GlassPaneNode>() {
    override fun create() = GlassPaneNode(this)

    override fun update(node: GlassPaneNode) {
        node.spec = this
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "glassPane"
        properties["color"] = color
        properties["shape"] = shape
    }
}

private class GlassPaneNode(var spec: GlassPaneElement) :
    Modifier.Node(),
    DrawModifierNode,
    GlobalPositionAwareModifierNode {
    private var blurred: GraphicsLayer? = null
    private var screen: GlassScreenNode? = null
    private var overlaid = false
    private val outline = OutlineCache()
    private val rim = RimCache()
    private val path = Path()
    private val layerPaint = Paint()

    override fun onAttach() {
        screen = findNearestAncestor(GlassScreenKey) as? GlassScreenNode
        overlaid = findNearestAncestor(GlassOverlayKey) != null
    }

    override fun onDetach() {
        screen = null
        blurred?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        blurred = null
    }

    // Moved by layout: what's behind it is elsewhere.
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (AppGlass.on) invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        val level = AppGlass.level
        val theme = AppGlass.theme
        val shown = spec.alpha()
        spec.moving()
        val shape = outline.of(spec.shape, this)
        val sources = if (level > 0f && CanBlur) sources() else emptyList()
        val fill = spec.color.copy(alpha = spec.color.alpha * paneAlpha(level, blurred = sources.isNotEmpty()))
        if (sources.isEmpty()) {
            drawOutline(shape, fill, alpha = shown)
        } else {
            drawBlurred(sources, shape, fill, shown, glassPage(theme))
        }
        drawContent()
        if (level > 0f && spec.rim) {
            val (top, bottom) = rimColors(theme, level)
            with(rim) { drawRim(shape, top.copy(alpha = top.alpha * shown), bottom.copy(alpha = bottom.alpha * shown)) }
        }
    }

    // A bar's is the pages under it; a dialog's, the screen it's drawn over.
    private fun sources(): List<GlassSource> {
        val screen = screen ?: return emptyList()
        return if (overlaid) listOf(screen) else screen.pages
    }

    // The rim grows from the solid edge, where there's one; otherwise it comes with the level.
    private fun rimColors(theme: GlassTheme, level: Float): Pair<Color, Color> {
        val edge = spec.edge
        if (!edge.isSpecified) return floatingRim(theme, level)
        val (top, bottom) = floatingRim(theme, level = 1f)
        return lerp(edge, top, level) to lerp(edge, bottom, level)
    }

    private fun ContentDrawScope.drawBlurred(
        sources: List<GlassSource>,
        shape: Outline,
        fill: Color,
        shown: Float,
        page: Color,
    ) {
        val fade = spec.fadeAbove.toPx()
        val radius = BlurRadius.toPx()
        val grow = ceil(radius)
        val layer = blurred ?: requireGraphicsContext().createGraphicsLayer().also { blurred = it }
        layer.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
        val here = requireLayoutCoordinates()
        // What's behind, over the page's own tone, in a layer wider than the glass by the blur's
        // reach, so that its edges blur with what's really beside them.
        val layerSize = IntSize(ceil(size.width + 2 * grow).toInt(), ceil(size.height + fade + 2 * grow).toInt())
        layer.record(size = layerSize) {
            drawRect(page)
            for (source in sources) {
                val sourceLayer = source.layer ?: continue
                val origin = here.localPositionOf(source.coordinates, Offset.Zero)
                translate(origin.x + grow, origin.y + grow + fade) { drawLayer(sourceLayer) }
            }
        }
        val bounds = Rect(0f, -fade, size.width, size.height)
        path.rewind()
        path.addOutline(shape)
        if (fade > 0f) path.addRect(Rect(0f, -fade, size.width, 0f))
        val layered = shown < 1f || fade > 0f
        drawIntoCanvas { canvas ->
            if (layered) canvas.saveLayer(bounds, layerPaint.apply { alpha = shown })
            clipPath(path) {
                translate(-grow, -grow - fade) { drawLayer(layer) }
                drawRect(fill, topLeft = bounds.topLeft, size = bounds.size)
            }
            if (fade > 0f) {
                // The soft top edge: over [fade], the glass comes in, blur and fill together.
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        fade / bounds.height to Color.Black,
                        1f to Color.Black,
                        startY = bounds.top,
                        endY = bounds.bottom,
                    ),
                    topLeft = bounds.topLeft,
                    size = Size(bounds.width, bounds.height),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (layered) canvas.restore()
        }
    }
}
