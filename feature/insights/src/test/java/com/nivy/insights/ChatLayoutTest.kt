package com.nivy.insights

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import app.cash.paparazzi.DeviceConfig
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.SavedAnswer
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.ui.testing.LargeTextPhone
import com.nivy.ui.testing.NarrowPhone
import com.nivy.ui.testing.PhoneWindow
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Rule
import org.junit.Test
import kotlin.math.sqrt

/** Where the parts of Insights' chat are on phones of several sizes, and what TalkBack finds in it. */
class ChatLayoutTest {
    private lateinit var root: RootForTest

    // What the last frame had: each part TalkBack finds, and each part by itself.
    private var parts = emptyList<Part>()
    private var bare = emptyList<Part>()

    @After
    fun matchPhoneAgain() {
        AppCornerRadius.setting = null
    }

    @get:Rule
    val paparazzi = measuringPaparazzi {
        parts = nodes(merged = true).map(::Part)
        bare = nodes(merged = false).map(::Part)
    }

    @Test
    fun `a long question in large text leaves the arrow over the keyboard`() {
        // when
        draw(state(question = LongQuestion), phone = LargeTextPhone, keyboard = Keyboard)

        // then
        val arrow = parts.named("Get insights").place
        arrow.bottom shouldBeLessThanOrEqual LargeTextPhone.screenHeight / PxPerDp - Keyboard.value
        arrow.height shouldBe 48f
    }

    @Test
    fun `the arrow is as far from the box's corner as from its sides, however round the corners`() {
        listOf(0, 16, 34, 48, 60).forEach { radius ->
            // given
            AppCornerRadius.setting = radius.dp

            // when
            draw(state(question = LongQuestion))

            // then
            val arrow = parts.named("Get insights").place
            // The box is 16 dp from the screen's end, and 8 dp over the navigation bar, 24 dp tall.
            val side = 411f - 16f - arrow.right
            val foot = 891f - 24f - 8f - arrow.bottom
            foot shouldBe side.plusOrMinus(0.5f)
            // From the corner's center to the round button's, then on to its edge.
            val toCurve = radius - (sqrt(2f) * (radius - side - 24f) + 24f)
            val gap = if (radius > 32) toCurve else side
            gap shouldBe 8f.plusOrMinus(0.75f)
        }
    }

    @Test
    fun `Try again is whole on one line, its words in the middle, however wide the phone`() {
        listOf(720, 768, 786, 822).forEach { width ->
            // when
            draw(state(shows = InsightsShows.Failed(InsightsFailure.Unreachable)), phone = phoneAt2x(width = width))

            // then
            val button = parts.single { "Try again" in it.words }.place
            val text = bare.single { "Try again" in it.words }.place
            button.height shouldBe 48f
            (text.left - button.left) shouldBe (button.right - text.right).plusOrMinus(1f)
            // At the box's end, 8 dp in, as the box is 16 dp from the screen's.
            button.right shouldBe width / PxPerDp - 24f
        }
    }

    @Test
    fun `the hint is on one line on a narrow phone, so the box stays as tall once a letter is typed`() {
        // given
        draw(state(), phone = NarrowPhone)
        val empty = field().place

        // when
        draw(state(question = "W"), phone = NarrowPhone)

        // then
        field().place shouldBe empty
    }

    @Test
    fun `a question put in the box has the cursor at its end`() {
        // when
        play { question ->
            question(state(question = "Where"))
            question(state(question = InsightsSample.Question))
        }

        // then
        field().config[SemanticsProperties.TextSelectionRange] shouldBe TextRange(InsightsSample.Question.length)
    }

    @Test
    fun `each question is a heading after the page's name`() {
        // when
        draw(state(before = listOf(InsightsSample.SpendingAnswer), shows = InsightsShows.Answer(FirstLines)))

        // then
        val headings = parts.filter { SemanticsProperties.Heading in it.config }.flatMap { it.words }
        headings shouldContainExactly
            listOf("Insights", checkNotNull(InsightsSample.SpendingAnswer.question), InsightsSample.Question)
    }

    @Test
    fun `an answer kept from before isn't read out as the page opens`() {
        // when
        draw(state(shows = InsightsShows.Answer(FirstLines)))

        // then
        readOut().shouldBeEmpty()
    }

    @Test
    fun `the answer to a question sent is read out as it comes, and that it broke off`() {
        // when
        play { show ->
            val send = nodes(merged = true).map(::Part).named("Get insights")
            checkNotNull(send.config[SemanticsActions.OnClick].action)()
            show(state(shows = InsightsShows.Answer(FirstLines, AnswerProgress.Stopped)))
        }

        // then
        readOut() shouldContainExactly listOf(
            FirstLines.lines.first(),
            "The answer stopped partway",
            "${InsightsSettings.shortName(FirstLines.model)} on OpenRouter",
        )
    }

    private fun draw(state: InsightsState, phone: DeviceConfig = phoneAt2x(), keyboard: Dp = 0.dp) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            PhoneWindow(keyboard = keyboard) {
                NivyPreview(timeProvider = Time) { InsightsUi(state = state, lent = lentBy(), onEvent = {}) }
            }
        }
    }

    // Draws the page with nothing asked, then what [steps] show on it, each for a few frames.
    private fun play(steps: suspend (show: suspend (InsightsState) -> Unit) -> Unit) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x())
        paparazzi.gif(start = 0, end = 1_000, fps = 20) {
            root = LocalView.current as RootForTest
            var state by remember { mutableStateOf(state()) }
            LaunchedEffect(Unit) {
                repeat(2) { withFrameNanos {} }
                steps { next ->
                    state = next
                    repeat(4) { withFrameNanos {} }
                }
            }
            PhoneWindow {
                NivyPreview(timeProvider = Time) { InsightsUi(state = state, lent = lentBy(), onEvent = {}) }
            }
        }
    }

    private fun state(
        question: String = "",
        before: List<SavedAnswer> = emptyList(),
        shows: InsightsShows = InsightsShows.NothingAsked,
    ) = InsightsState(
        period = InsightsViewModel.DefaultPeriod,
        payload = InsightsSample.Payload,
        question = question,
        before = before,
        shows = shows,
        model = InsightsSettings.DefaultModel,
        choosePeriod = null,
        showingSent = false,
    )

    private fun nodes(merged: Boolean): List<SemanticsNode> =
        root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = merged)

    private fun List<Part>.named(name: String): Part =
        single { name in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }

    private fun field(): Part = parts.single { SemanticsActions.SetText in it.config }

    // What TalkBack reads by itself as it changes.
    private fun readOut(): List<String> =
        parts.filter { SemanticsProperties.LiveRegion in it.config }.flatMap { it.words }

    // A part of the page as a frame had it, as nothing is left of it after: what it says, and where, in dp.
    private class Part(node: SemanticsNode) {
        val config = node.config
        val words = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        val place = Rect(node.positionInRoot / PxPerDp, node.size.toSize() / PxPerDp)
    }

    private companion object {
        // As the phones here are drawn.
        const val PxPerDp = 2f

        // Five lines or more in large text.
        const val LongQuestion = "What if I set aside 40% of my salary from January, and how much would I have left?"
        val Keyboard = 300.dp
        val Time = FixedTimeProvider(InsightsSample.Now)
        val FirstLines = InsightsSample.Answer.copy(lines = InsightsSample.Answer.lines.take(2), panels = emptyList())
    }
}
