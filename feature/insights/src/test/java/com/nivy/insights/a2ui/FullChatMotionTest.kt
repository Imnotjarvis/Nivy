package com.nivy.insights.a2ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.insights.AnswerProgress
import com.nivy.insights.InsightsSample
import com.nivy.insights.lentBy
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The chat in motion, 20 frames a second, for a GIF: the third question typed and answered, its slider moved,
 * then the trip asked for, which changes the same panel. Only drawn when asked for: `FULL_CHAT_MOTION=1`.
 */
class FullChatMotionTest : PaparazziScreenshotTest(useDeviceResolution = true) {
    private val session = sampleChat(turns = 3)
    private var frame = 0
    private var lastTop = 0

    @Test
    fun motion() {
        assumeTrue(System.getenv("FULL_CHAT_MOTION") != null)
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x())
        val turns = session.turns
        val third = SampleQuestions[2]
        val fourth = SampleQuestions[3]

        val upToTwo = turns.take(2).map { TurnShown(it) }
        draw(FullChatState(upToTwo, scroll = 0), count = 0)
        val atSecond = lastTop
        repeat(6) { draw(FullChatState(upToTwo, scroll = atSecond)) }
        for (n in third.indices step 2) draw(FullChatState(upToTwo, typed = third.take(n + 1), scroll = atSecond))
        repeat(6) { draw(FullChatState(upToTwo, typed = third, scroll = atSecond)) }
        val atThird = answered(upToTwo, turns[2], from = atSecond)
        val upToThree = turns.take(3).map { TurnShown(it) }
        val slider = scrolled(upToThree, from = atThird)
        slide("a3", listOf(200.0, 0.0, 120.0)) { draw(FullChatState(upToThree, scroll = slider)) }
        repeat(14) { draw(FullChatState(upToThree, scroll = slider)) }
        for (n in fourth.indices step 2) draw(FullChatState(upToThree, typed = fourth.take(n + 1), scroll = slider))
        repeat(6) { draw(FullChatState(upToThree, typed = fourth, scroll = slider)) }

        session.reply(fourth, sceneFile("turn4-at-120"))
        // The model is told where the slider stands, so it answers for 120, not for the 200 first asked about.
        val atFourth = answered(upToThree, session.turns[3], from = slider)
        val all = upToThree + TurnShown(session.turns[3])
        val slid = scrolled(all, from = atFourth)
        slide("a3.4", listOf(120.0, 170.0)) { draw(FullChatState(all, scroll = slid)) }
        repeat(36) { draw(FullChatState(all, scroll = slid)) }
    }

    // The answer read, then the page scrolled until its slider shows.
    private fun scrolled(turns: List<TurnShown>, from: Int): Int {
        repeat(20) { draw(FullChatState(turns, scroll = from)) }
        repeat(9) { f ->
            val way = FastOutSlowInEasing.transform((f + 1f) / 9)
            draw(FullChatState(turns, scroll = from + (ToSlider * way).toInt()))
        }
        repeat(6) { draw(FullChatState(turns, scroll = from + ToSlider)) }
        return from + ToSlider
    }

    // A question sent: its bubble comes to the page's top, the model is waited for, then each part comes in.
    private fun answered(before: List<TurnShown>, turn: Turn, from: Int): Int {
        fun shown(progress: AnswerProgress, questionIn: Float = 1f, coming: (Int) -> Float = { 0f }) =
            before + TurnShown(turn, progress, questionIn, coming)
        draw(FullChatState(shown(AnswerProgress.Waiting), scroll = 0), count = 0)
        val to = lastTop
        repeat(22) { f ->
            val way = FastOutSlowInEasing.transform((f / 7f).coerceAtMost(1f))
            draw(FullChatState(shown(AnswerProgress.Waiting, questionIn = way), scroll = (from + (to - from) * way).toInt()))
        }
        // The two sentences, then the panel, a beat apart.
        repeat(38) { f ->
            val coming = { part: Int ->
                val place = if (part >= ScenePlaces) 2 else part
                FastOutSlowInEasing.transform(((f - place * 11) / 5f).coerceIn(0f, 1f))
            }
            draw(FullChatState(shown(AnswerProgress.Writing, coming = coming), scroll = to))
        }
        return to
    }

    // The slider under a finger, from one amount to the next, in the stops it has.
    private fun slide(scene: String, through: List<Double>, frame: () -> Unit) {
        through.zipWithNext { a, b ->
            val frames = 26
            repeat(frames) { f ->
                val at = a + (b - a) * FastOutSlowInEasing.transform((f + 1f) / frames)
                session.set(scene, "shopping", Math.round(at / 10.0) * 10.0)
                frame()
            }
            repeat(8) { frame() }
        }
    }

    private fun draw(state: FullChatState, count: Int = 1) {
        val seen = FullChatState(state.turns, state.typed, state.scroll) { lastTop = it }
        paparazzi.snapshot(name = if (count == 0) "measured" else "f%04d".format(frame++)) {
            NivyMaterial3Theme(dark = true) {
                WithNavigationBar(height = 48.dp) {
                    NivyPreview(theme = Theme.DARK, timeProvider = FixedTimeProvider(InsightsSample.Now)) {
                        FullChatPage(session, seen, lentBy(), bottomInset = 48.dp)
                    }
                }
            }
        }
    }

    private companion object {
        /** How far down an answer's slider is from its question at the page's top, in pixels. */
        const val ToSlider = 340
    }
}
