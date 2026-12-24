package com.nivy.design.system.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.launch
import kotlin.math.round

// How what a page shows becomes something else where it is: another month, another range, the same
// money split another way.

/**
 * [target], and how it changes: when it becomes other content, what draws it in [InPlace] turns into
 * the new one where it is, in 200 ms, one picture into the other. What's the same in both doesn't
 * move, dim or blink, so what differs is all that's seen to change.
 *
 * The new content is composed and laid out before anything moves, so a page that takes long to build
 * starts a little later rather than losing the frames it took.
 *
 * Targets with the same [contentKey] are the same content: it follows them, without the change. A
 * target whose key is null isn't content yet, as a page's before its first load: the first with a key
 * takes its place at once.
 */
@Composable
fun <T> rememberChangeInPlace(target: T, contentKey: (T) -> Any? = { it }): ChangingContent<T> {
    val turns = remember { Turns(contentKey(target)) }
    val turn = turns.of(contentKey(target))
    // Before the new content is laid out: where each part was.
    SideEffect { turns.holdParts(turn) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(turn) {
        if (turn == turns.atRest) return@LaunchedEffect
        // Each comes in to its end, whatever comes after it.
        scope.launch {
            Animatable(0f).animateTo(1f, appearTween()) { turns.come[turn] = value }
            turns.arrived(turn)
        }
    }
    val changing = turn != turns.atRest
    return remember(target, turn, changing) { ChangingContent(target, changing, turn, turns) }
}

/**
 * The last [state] that was whole: [isWhole] says whether this one is, given the one returned until
 * now. What a page shows while the content of another month or range is on its way.
 */
@Composable
fun <T> rememberLastWhole(state: T, isWhole: (last: T) -> Boolean): T {
    // Not a snapshot state: written as the page composes, it would have each change compose it twice.
    val last = remember { Holder(state) }
    if (isWhole(last.value)) last.value = state
    return last.value
}

private class Holder<T>(var value: T)

/**
 * What a page has to show, [shown], while it changes in place. [changing] from the moment other content
 * takes the place of what was shown until it's at rest: for what would move on its own as the content
 * changes, as a list's rows, to hold still. It changes only then, so reading it doesn't recompose on
 * every frame.
 */
class ChangingContent<T> internal constructor(
    val shown: T,
    val changing: Boolean,
    internal val turn: Int,
    internal val turns: Turns,
)

/**
 * A part of a page that draws [change], [content] in a column: other content takes its place where it
 * was on the screen, however tall it is and wherever what's over it moves it to. [content] is composed
 * anew for each, so what it remembers is that content's: what outlives it, as a panel left open, is
 * remembered outside. A page has as many parts as it has blocks that change, each alike.
 *
 * A selector that glides stays out of them: a part's old picture keeps it where it was. Don't move a
 * Material switch from one content to the next (`movableContentOf`): moved halfway, it stops there.
 */
@Composable
fun InPlace(
    change: ChangingContent<*>,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    // In a layer of its own: what moves around the part doesn't draw it again.
    Column(modifier.graphicsLayer {}.then(InPlaceElement(change.turns))) {
        key(change.turn) {
            // A layer for each content: the part's picture of it is this layer, drawn as it was once the
            // content is gone.
            Column(Modifier.graphicsLayer {}, content = content)
        }
    }
}

// The contents a page has shown, by their turn, and how far each that isn't at rest yet has come in.
internal class Turns(private var key: Any?) {
    // Not a snapshot state: written as the page composes, it would have each change compose it twice.
    var last = 0
        private set
    var atRest by mutableIntStateOf(0)
        private set
    val come = mutableStateMapOf<Int, Float>()
    val parts = mutableSetOf<InPlaceNode>()
    private var held = 0

    // The turn of the content with [key]: a new one when it isn't the last's.
    fun of(key: Any?): Int {
        if (key != this.key) {
            if (this.key != null) last++
            this.key = key
        }
        return last
    }

    fun holdParts(turn: Int) {
        if (held == turn) return
        held = turn
        parts.forEach { it.hold() }
    }

    // One overtaken stays as it came, until the last is at rest.
    fun arrived(turn: Int) {
        if (turn != last) return
        atRest = turn
        come.clear()
    }

    // How much of the content of [turn] covers those before it.
    fun share(turn: Int): Float = if (turn <= atRest) 1f else come[turn] ?: 0f
}

private data class InPlaceElement(val turns: Turns) : ModifierNodeElement<InPlaceNode>() {
    override fun create() = InPlaceNode(turns)

    override fun update(node: InPlaceNode) = node.follow(turns)

    override fun InspectorInfo.inspectableProperties() {
        name = "inPlace"
    }
}

// One content's picture: [layer], drawn as it was once the content is gone. One in a part that came as the
// page was changing took no other's place there, and comes in on its own ([alone]).
private class Picture(val turn: Int, val layer: GraphicsLayer, val alone: Boolean) {
    // Where it was on the screen as other content took its place, until the part is next drawn, and how
    // far from the part that is.
    var heldAt: Offset? = null
    var shift = Offset.Zero
}

/**
 * Draws a part's contents one into the other: each one's picture by its share, the shares adding up to one,
 * so that a pixel the same in all of them stays as it is.
 */
internal class InPlaceNode(private var turns: Turns) : Modifier.Node(), DrawModifierNode {
    // The oldest first, that of the content shown last.
    private val pictures = ArrayDeque<Picture>()
    private val paint = Paint()

    override fun onAttach() {
        turns.parts += this
    }

    override fun onDetach() {
        turns.parts -= this
        release(pictures.size)
    }

    // Given to another item of a list, which has nothing of this one's.
    override fun onReset() = release(pictures.size)

    fun follow(other: Turns) {
        if (other === turns) return
        turns.parts -= this
        turns = other
        turns.parts += this
        release(pictures.size)
        invalidateDraw()
    }

    /** Has the pictures stay where they are on the screen, before what takes their place is laid out. */
    fun hold() {
        if (pictures.isEmpty()) return
        val place = requireLayoutCoordinates().positionInRoot()
        pictures.forEach { it.heldAt = place + it.shift }
    }

    override fun ContentDrawScope.draw() {
        val shown = pictures.lastOrNull()?.takeIf { it.turn == turns.last } ?: next()
        shown.layer.record { this@draw.drawContent() }
        // One that has come in all the way hides those before it.
        release(pictures.indexOfLast { turns.share(it.turn) == 1f }.coerceAtLeast(0))
        if (turns.share(shown.turn) == 1f) drawLayer(shown.layer) else drawShares()
    }

    private fun next() = Picture(
        turn = turns.last,
        layer = requireGraphicsContext().createGraphicsLayer(),
        alone = pictures.isEmpty() && turns.last != turns.atRest,
    ).also { pictures += it }

    private fun ContentDrawScope.drawShares() {
        val place = requireLayoutCoordinates().positionInRoot()
        pictures.forEach { picture ->
            picture.heldAt?.let { picture.shift = it - place }
            picture.heldAt = null
        }
        val whole = pictures.map { Rect(it.shift, it.layer.size.toSize()) }.reduce(Rect::and)
        val canvas = drawContext.canvas
        // Added up on their own, then laid as one over what's under the part.
        canvas.saveLayer(whole, paint.with(alpha = 1f, BlendMode.SrcOver))
        var left = 1f
        pictures.asReversed().forEach { picture ->
            val underAll = picture === pictures.first() && !picture.alone
            val share = if (underAll) left else inLevels(left * turns.share(picture.turn))
            left -= share
            canvas.saveLayer(whole, paint.with(alpha = share, BlendMode.Plus))
            translate(picture.shift.x, picture.shift.y) { drawLayer(picture.layer) }
            canvas.restore()
        }
        canvas.restore()
    }

    // The [count] oldest.
    private fun release(count: Int) = repeat(count) {
        requireGraphicsContext().releaseGraphicsLayer(pictures.removeFirst().layer)
    }
}

// As a layer's alpha is kept, in 255 levels: rounded there, the shares would add up to a level more or less.
private fun inLevels(share: Float) = round(share * AlphaLevels) / AlphaLevels

private const val AlphaLevels = 255f

private fun Paint.with(alpha: Float, blendMode: BlendMode) = apply {
    this.alpha = alpha
    this.blendMode = blendMode
}

private infix fun Rect.and(other: Rect) = Rect(
    left = minOf(left, other.left),
    top = minOf(top, other.top),
    right = maxOf(right, other.right),
    bottom = maxOf(bottom, other.bottom),
)
