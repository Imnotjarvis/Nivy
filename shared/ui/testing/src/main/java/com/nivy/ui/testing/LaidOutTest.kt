package com.nivy.ui.testing

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Rule

/** A test of where a page's texts are and whether they're whole, on a phone of any width and at any text size. */
abstract class LaidOutTest {
    private lateinit var root: RootForTest
    private var texts = emptyList<LaidText>()

    @get:Rule
    val paparazzi = measuringPaparazzi {
        texts = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false).mapNotNull(::laidText)
    }

    /** Draws [page] on a phone [width] dp wide, taller than any page, with its text [textSize] times as large. */
    protected fun draw(width: Int, textSize: Float = 1f, page: @Composable () -> Unit) {
        paparazzi.unsafeUpdateConfig(phoneAt2x(width = width * 2, height = Tall).copy(fontScale = textSize))
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            page()
        }
    }

    /** How far down the page the first line of the text that reads [words] is, by its middle, in dp. */
    protected fun level(words: String): Float = texts.single { it.words == words }.level

    /** The texts that lose some of what they say. */
    protected fun cut(): List<String> = texts.filter { it.isCut }.map { it.words }

    /** The texts drawn, without one that's only measured, as a date left out under a chart. */
    protected fun drawn(): List<String> = drawnTexts().map { it.words }

    /** The texts that are over one another, two by two, of those [drawn]. */
    protected fun overlapping(): List<Pair<String, String>> {
        val drawn = drawnTexts()
        return drawn.flatMapIndexed { index, text ->
            drawn.drop(index + 1).filter { it.box.overlaps(text.box) }.map { text.words to it.words }
        }
    }

    private fun drawnTexts() = texts.filter { it.isDrawn && it.words.isNotBlank() }

    private fun laidText(node: SemanticsNode): LaidText? {
        val laid = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(laid)
        val middle = node.positionInRoot.y + node.size.height / 2f
        return laid.firstOrNull()?.let { LaidText(it, middle, node.boundsInRoot, node.layoutInfo.isPlaced) }
    }

    // A text [laid] out, its [middle], in pixels: a field's too, with as much room over it as under; and what it
    // takes up on the page, once [isDrawn].
    private class LaidText(laid: TextLayoutResult, middle: Float, val box: Rect, val isDrawn: Boolean) {
        val words = laid.layoutInput.text.text

        val level = (middle - laid.size.height / 2f + laid.getLineBottom(0) / 2) / PxAt2x

        // Its last line ends before its last word, or a line is wider than what it's in.
        val isCut = laid.didOverflowHeight || laid.getLineEnd(laid.lineCount - 1) < words.length ||
            (0 until laid.lineCount).any { laid.getLineRight(it) - laid.getLineLeft(it) > laid.size.width + 1f }
    }

    private companion object {
        // phoneAt2x's pixels a dp.
        const val PxAt2x = 2f

        // 6,000 dp, in pixels.
        const val Tall = 12_000
    }
}
