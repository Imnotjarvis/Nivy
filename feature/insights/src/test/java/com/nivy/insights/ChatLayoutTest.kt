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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import app.cash.paparazzi.DeviceConfig
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.SavedTurn
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.insights.answer.sentences
import com.nivy.insights.scene.SampleQuestions
import com.nivy.insights.scene.moved
import com.nivy.insights.scene.sampleChat
import com.nivy.ui.testing.LargeTextPhone
import com.nivy.ui.testing.NarrowPhone
import com.nivy.ui.testing.PhoneWindow
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.theme.components.PageFoot
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeGreaterThanOrEqual
import io.kotest.matchers.floats.shouldBeLessThanOrEqual
import io.kotest.matchers.ranges.shouldBeIn
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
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

    // TalkBack's parts, a frame after the other, and what else is looked at on each.
    private val frames = mutableListOf<List<Part>>()
    private var onFrame: () -> Unit = {}

    @After
    fun matchPhoneAgain() {
        AppCornerRadius.setting = null
    }

    @get:Rule
    val paparazzi = measuringPaparazzi {
        parts = nodes(merged = true).map(::Part)
        bare = nodes(merged = false).map(::Part)
        frames += parts
        onFrame()
    }

    @Test
    fun `a long question in large text leaves the arrow over the keyboard`() {
        // when
        draw(pageState(question = LongQuestion), phone = LargeTextPhone, keyboard = Keyboard)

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
            draw(pageState(question = LongQuestion))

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
            draw(pageState(shows = InsightsShows.Failed(InsightsFailure.Unreachable)), phone = phoneAt2x(width = width))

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
        draw(pageState(), phone = NarrowPhone)
        val empty = field().place

        // when
        draw(pageState(question = "W"), phone = NarrowPhone)

        // then
        field().place shouldBe empty
    }

    @Test
    fun `a question put in the box has the cursor at its end`() {
        // when
        play { question ->
            question(pageState(question = "Where"))
            question(pageState(question = InsightsSample.Question))
        }

        // then
        field().config[SemanticsProperties.TextSelectionRange] shouldBe TextRange(InsightsSample.Question.length)
    }

    @Test
    fun `each question is a heading after the page's name`() {
        // when
        draw(pageState(before = listOf(InsightsSample.SpendingAnswer), shows = InsightsShows.Answer(FirstLines)))

        // then
        val headings = parts.filter { SemanticsProperties.Heading in it.config }.flatMap { it.words }
        headings shouldContainExactly
            listOf("Insights", InsightsSample.SpendingQuestion, InsightsSample.Question)
    }

    @Test
    fun `a chat the page opens with is at its last question from its first frame, those before it over it`() {
        // when
        draw(chatState(chat(4)))

        // then: the last question is at the top of what's under the header, which ends 108 dp down
        val last = parts.reading(SampleQuestions[3]).place
        (last.top - 108f) shouldBeIn 24f..80f
        parts.reading(SampleQuestions[2]).place.bottom shouldBeLessThanOrEqual 108f

        // and it stays there
        frames.clear()
        play(from = chatState(chat(4))) {}
        frames.map { it.reading(SampleQuestions[3]).place.top }.toSet() shouldBe setOf(last.top)
    }

    @Test
    fun `a question sent from the page comes to its top, whatever's over it`() {
        // given: an earlier chat, taller than the page
        val asked = InsightsSample.asked("And in May?").run { copy(askedAt = askedAt + 60_000) }

        // when
        play(from = chatState(chat(4))) { show ->
            send()
            repeat(3) { show(chatState(chat(4) + asked, AnswerProgress.Waiting)) }
        }

        // then
        (parts.reading("And in May?").place.top - 108f) shouldBeIn 24f..80f
    }

    @Test
    fun `only under the last answer of several does it say that it goes on from them`() {
        // when
        draw(chatState(chat(1)))

        // then
        parts.saying(GoesOn).shouldBeEmpty()

        // when
        draw(chatState(chat(3)))

        // then
        val goesOn = parts.saying(GoesOn).single().place
        goesOn.top shouldBeGreaterThan parts.reading(SampleQuestions[2]).place.bottom
    }

    @Test
    fun `under each question is what went with it, the sliders' amounts in the place of how the totals go`() {
        // when: the fourth was asked with the third's cap at 200
        draw(chatState(chat(4)))

        // then
        parts.saying("Last 12 months, a\u00A0total\u00A0a\u00A0month").size shouldBe 3
        parts.saying("Last 12 months, shopping a month at 200.00\u00A0EUR").size shouldBe 1
    }

    @Test
    fun `the box asks for a follow-up once there's an answer, and what it says is one line`() {
        mapOf(
            pageState() to "Ask, or send for an overview",
            pageState(shows = InsightsShows.Failed(InsightsFailure.TimedOut)) to "Ask, or send for an overview",
            chatState(chat(1)) to "Ask a follow-up",
            pageState(InsightsShows.Failed(InsightsFailure.TimedOut), before = chat(1)) to "Ask a follow-up",
        ).forEach { (state, hint) ->
            // when
            draw(state, phone = NarrowPhone)

            // then
            bare.saying(hint).single().lines shouldBe 1
        }
    }

    @Test
    fun `what the chat cost is by the arrow, read as one, and nothing of it until it's known`() {
        // when
        draw(chatState(chat(1), cost = 0.003))

        // then
        val cost = parts.saying(Cost).single().place
        val arrow = parts.named("Get insights").place
        cost.center.y shouldBe arrow.center.y.plusOrMinus(1f)
        (arrow.left - cost.right) shouldBe 12f.plusOrMinus(1f)

        // when
        draw(chatState(chat(1)))

        // then
        parts.flatMap { it.words }.none { "This chat" in it } shouldBe true
    }

    @Test
    fun `with large text on a narrow phone nothing in the box is cut or out of it`() {
        listOf(chatState(chat(1), cost = 0.003), broken()).forEach { state ->
            // when
            draw(state, phone = NarrowLargeTextPhone)

            // then
            isWhole(sendPart(), periodPart(), bare.saying(Cost).single(), foot = 711f - 24f - 8f)
            field().place.height shouldBeGreaterThanOrEqual LargeTextField
        }
    }

    @Test
    fun `where the keyboard leaves no room for the question and the cost, the cost goes`() {
        listOf(chatState(chat(1), cost = 0.003), broken()).forEach { state ->
            // when
            draw(state, phone = NarrowLargeTextPhone, keyboard = Keyboard)

            // then
            bare.saying(Cost).shouldBeEmpty()
            isWhole(sendPart(), periodPart(), foot = 711f - Keyboard.value - 8f)
            field().place.height shouldBeGreaterThanOrEqual LargeTextField
        }
    }

    // None of [inTheBox] is cut or out of the box, whose foot is at [foot] on a [NarrowLargeTextPhone].
    private fun isWhole(vararg inTheBox: Part, foot: Float) = inTheBox.forEach { part ->
        part.isCut shouldBe false
        part.place.left shouldBeGreaterThanOrEqual 16f
        part.place.right shouldBeLessThanOrEqual 304f
        part.place.bottom shouldBeLessThanOrEqual foot
        part.place.height shouldBeGreaterThanOrEqual 28f
    }

    @Test
    fun `Clear and the question mark are at the header's end once something was asked, whole in large text too`() {
        // when
        draw(pageState())

        // then
        parts.saying("Clear").shouldBeEmpty()

        listOf(NarrowPhone, LargeTextPhone, phoneAt2x(width = 640).copy(fontScale = 2f)).forEach { phone ->
            // when
            draw(chatState(chat(1)), phone = phone)

            // then
            val clear = parts.saying("Clear").single()
            val mark = parts.named("What's sent").place
            clear.config[SemanticsProperties.Role] shouldBe Role.Button
            bare.saying("Clear").single().run { isCut shouldBe false }
            clear.place.height shouldBeGreaterThanOrEqual 48f
            clear.place.center.y shouldBe mark.center.y.plusOrMinus(0.5f)
            (mark.left - clear.place.right) shouldBe 8f.plusOrMinus(0.5f)
            mark.right shouldBe phone.screenWidth / PxPerDp - 24f
            // the title is whole beside them, or under them
            bare.saying("Insights").first().run {
                isCut shouldBe false
                lines shouldBe 1
                (place.right <= clear.place.left || place.top >= clear.place.bottom) shouldBe true
            }
        }
    }

    @Test
    fun `the message over the page is told where the box is, with the keyboard open too`() {
        listOf(0.dp to 24f, Keyboard to Keyboard.value).forEach { (keyboard, under) ->
            // given
            val foot = PageFoot()
            var height = 0f

            // when
            draw(chatState(chat(1), cost = 0.003), keyboard = keyboard, foot = foot) {
                height = checkNotNull(foot.height).value
            }

            // then: the field is at the box's top
            (891f - under - height) shouldBe field().place.top.plusOrMinus(0.5f)
        }
    }

    @Test
    fun `a slider moved in an answer tells which one, and to where`() {
        // given
        val events = mutableListOf<InsightsEvent>()
        val chat = chat(4)

        // when: the third answer's, and its copy in the fourth
        play(from = chatState(chat), onEvent = { events += it }) {
            listOf(0, 1).forEach { which ->
                val slider = nodes(merged = true).filter { SemanticsActions.SetProgress in it.config }[which]
                checkNotNull(slider.config[SemanticsActions.SetProgress].action)(0f)
            }
        }

        // then
        events shouldContainExactly listOf(
            InsightsEvent.SetInAnswer(chat[2].askedAt, scene = 0, path = "set/shopping", value = 0.0),
            InsightsEvent.SetInAnswer(chat[3].askedAt, scene = 1, path = "set/shopping", value = 0.0),
        )
    }

    @Test
    fun `a slider moved where its answer shows changes that, and what follows it`() {
        // when
        draw(chatState(chat(3).moved("shopping", 120.0)))

        // then
        parts.flatMap { it.words }.any { it.startsWith("Shopping at 120.00\u00A0EUR") } shouldBe true
    }

    @Test
    fun `an answer kept from before isn't read out as the page opens`() {
        // when
        draw(pageState(shows = InsightsShows.Answer(FirstLines)))

        // then
        readOut().shouldBeEmpty()
    }

    @Test
    fun `the answer to a question sent is read out as it comes, and that it broke off`() {
        // when
        play { show ->
            send()
            show(pageState(shows = InsightsShows.Answer(FirstLines, AnswerProgress.Stopped)))
        }

        // then
        readOut() shouldContainExactly listOf(
            FirstLines.sentences.first(),
            "The answer stopped partway",
            "${InsightsSettings.shortName(FirstLines.model)} on OpenRouter",
        )
    }

    // Draws the page; [drawn] runs while it's still there.
    private fun draw(
        state: InsightsState,
        phone: DeviceConfig = phoneAt2x(),
        keyboard: Dp = 0.dp,
        foot: PageFoot = PageFoot(),
        drawn: () -> Unit = {},
    ) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            onFrame = drawn
            PhoneWindow(keyboard = keyboard) {
                NivyPreview(timeProvider = Time) {
                    InsightsUi(state = state, lent = lentBy(), onEvent = {}, foot = foot)
                }
            }
        }
    }

    // Draws the page as it's [from], then what [steps] show on it, each for a few frames.
    private fun play(
        from: InsightsState = pageState(),
        onEvent: (InsightsEvent) -> Unit = {},
        steps: suspend (show: suspend (InsightsState) -> Unit) -> Unit,
    ) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x())
        paparazzi.gif(start = 0, end = 1_000, fps = 20) {
            root = LocalView.current as RootForTest
            onFrame = {}
            var state by remember { mutableStateOf(from) }
            LaunchedEffect(Unit) {
                repeat(2) { withFrameNanos {} }
                steps { next ->
                    state = next
                    repeat(4) { withFrameNanos {} }
                }
            }
            PhoneWindow {
                NivyPreview(timeProvider = Time) { InsightsUi(state = state, lent = lentBy(), onEvent = onEvent) }
            }
        }
    }

    // Taps the arrow.
    private fun send() {
        val arrow = nodes(merged = true).map(::Part).named("Get insights")
        checkNotNull(arrow.config[SemanticsActions.OnClick].action)()
    }

    private fun chat(turns: Int): List<SavedTurn> = runBlocking { sampleChat(turns) }.today()

    // A second question whose answer broke off, once the chat has cost something.
    private fun broken() = pageState(
        shows = InsightsShows.Answer(FirstLines, AnswerProgress.Stopped),
        before = chat(1),
        question = LongQuestion,
        cost = 0.003,
    )

    private fun nodes(merged: Boolean): List<SemanticsNode> =
        root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = merged).filter { it.layoutInfo.isPlaced }

    private fun List<Part>.named(name: String): Part =
        single { name in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }

    // What sends the question: the arrow, or Try again.
    private fun sendPart(): Part = parts.singleOrNull { "Try again" in it.words } ?: parts.named("Get insights")

    // The period of the next question, a tap that opens the choice of another.
    private fun periodPart(): Part =
        parts.saying("Last 12 months").single { it.config.getOrNull(SemanticsProperties.Role) == Role.Button }

    private fun List<Part>.saying(words: String): List<Part> = filter { words in it.words }

    private fun List<Part>.reading(question: String): Part =
        saying(question).single { SemanticsProperties.Heading in it.config }

    private fun field(): Part = parts.single { SemanticsActions.SetText in it.config }

    // What TalkBack reads by itself as it changes.
    private fun readOut(): List<String> =
        parts.filter { SemanticsProperties.LiveRegion in it.config }.flatMap { it.words }

    // A part of the page as a frame had it, as nothing is left of it after: what it says, and where, in dp.
    private class Part(node: SemanticsNode) {
        val config = node.config
        val words = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        private val text = mutableListOf<TextLayoutResult>()
            .also { config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.firstOrNull()
        val lines = text?.lineCount
        val isCut = text?.didOverflowHeight == true
        val place = Rect(node.positionInRoot / PxPerDp, node.size.toSize() / PxPerDp)
    }

    private companion object {
        // As the phones here are drawn.
        const val PxPerDp = 2f

        // Five lines or more in large text.
        const val LongQuestion = "What if I set aside 40% of my salary from January, and how much would I have left?"
        const val GoesOn = "Goes on from what's asked above"
        const val Cost = "This chat\n0.003\u00A0USD"
        val Keyboard = 300.dp

        // 320 by 711 dp: a phone at the largest display size, and the largest text.
        val NarrowLargeTextPhone = phoneAt2x(width = 640, height = 1_422).copy(fontScale = 2f)

        // How tall the field is at least with a line of that text in it.
        const val LargeTextField = 66f
        val Time = FixedTimeProvider(InsightsSample.Now)
        val FirstLines = InsightsSample.answerSoFar(sentences = 2)
    }
}
