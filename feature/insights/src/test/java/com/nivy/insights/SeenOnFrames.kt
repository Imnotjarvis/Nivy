package com.nivy.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull

/** What's on the screen frame by frame, for a test that something on it stays where it is, or comes in. */
internal class SeenOnFrames {
    private val frames = mutableListOf<List<Part>>()

    /** Forgets the frames so far. */
    fun startAnew() = frames.clear()

    /** Where the top of a [text] was on the frames it was on, in pixels. */
    fun placesOf(text: String): Set<Float> =
        frames.flatten().filter { text in it.words }.map { it.top }.toSet()

    /** What TalkBack reads by itself as it changes, on the last frame. */
    fun readOut(): List<String> = frames.last().filter { it.readOut }.flatMap { it.words }

    /** Looks at each frame, from beside the page that's drawn. */
    @Composable
    fun Watch() {
        val root = LocalView.current as RootForTest
        LaunchedEffect(root) {
            while (true) {
                withFrameNanos {}
                frames += root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).map { node ->
                    Part(
                        words = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text },
                        top = node.positionInRoot.y,
                        readOut = SemanticsProperties.LiveRegion in node.config,
                    )
                }
            }
        }
    }

    private class Part(val words: List<String>, val top: Float, val readOut: Boolean)
}
