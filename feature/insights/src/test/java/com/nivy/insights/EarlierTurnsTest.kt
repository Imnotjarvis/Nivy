package com.nivy.insights

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.insights.scene.SampleQuestions
import com.nivy.insights.scene.sampleChat
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.ranges.shouldBeIn
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.junit.Test

/** The turns of a long chat that are left off Insights' page until it's scrolled to the top of those on it. */
class EarlierTurnsTest : PageTapTest() {
    private val sample = runBlocking { sampleChat(4) }

    // 24 questions, each with the sample's first answer.
    private val long = List(24) { i -> sample[0].copy(question = "Question ${'a' + i}", askedAt = i + 1L) }
        .map { turn -> turn.copy(scenes = turn.scenes.map { it.copy(answers = turn.askedAt) }) }
        .today()

    private val seen = SeenOnFrames()
    private val scroll = ScrollState(AtLastQuestion)
    private var state by mutableStateOf(pageState())

    @Test
    fun `a long chat opens at its last question, only its last ten turns on the page`() {
        // when
        play(chatState(long).copy(earlier = 14))

        // then
        questions() shouldContainExactly long.takeLast(10).map { it.question }
        placeInPage("Question x") shouldBeIn UnderHeader
    }

    @Test
    fun `at the top of those ten more come over them, and ten more at the top of these, to the first question`() {
        play(
            chatState(long).copy(earlier = 14),
            *staysAtTheTop("Question o"),
            { questions() shouldContainExactly long.drop(4).map { it.question } },
            *staysAtTheTop("Question e"),
            {
                questions() shouldContainExactly long.map { it.question }
                scrollTo(0)
            },
        )

        // then: the first of all is right under the header
        questions().size shouldBe long.size
        placeInPage("Question a") shouldBeIn UnderHeader
    }

    // Scrolls to the top of those on the page, the first of which is a [question]: it only moves by as much as
    // it's scrolled, whatever comes over it, and nothing does until the very top.
    private fun staysAtTheTop(question: String): Array<() -> Unit> {
        var was = 0f
        return arrayOf(
            { scrollTo(NearTop) },
            {
                questions().first() shouldBe question
                was = seen.placesOf(question).last()
                seen.startAnew()
                scrollTo(0)
            },
            { (seen.placesOf(question) - was) shouldBe setOf(was + NearTop) },
        )
    }

    @Test
    fun `an answer is the same whether those it goes on from are on the page or not`() {
        // given: the fourth, with the third's panel changed in it, and that one's slider
        play(chatState(sample))
        val whole = fromQuestion(SampleQuestions[3])

        // when
        play(chatState(sample).copy(earlier = 3))

        // then
        words shouldNotContain SampleQuestions[2]
        fromQuestion(SampleQuestions[3]) shouldContainExactly whole
    }

    @Test
    fun `a question sent under a long chat comes to its top, and those left off the page stay off it`() {
        // given
        val asked = InsightsSample.asked("And in May?").run { copy(askedAt = askedAt + 60_000) }

        // when: sent from further up
        play(
            chatState(long).copy(earlier = 14),
            { scrollTo(NearTop) },
            tapNamed("Get insights"),
            { state = chatState(long + asked, AnswerProgress.Waiting).copy(earlier = 14) },
            // then
            {
                questions() shouldContainExactly long.takeLast(10).map { it.question }
                placeInPage("And in May?") shouldBeIn UnderHeader
                seen.startAnew()
                scrollTo(0)
            },
        )

        // and those that come later don't move in, as what's sent from the page does
        questions() shouldContainExactly long.drop(4).map { it.question }
        seen.placesOf("Question f").size shouldBe 1
    }

    // What the page reads from a [question] on.
    private fun fromQuestion(question: String): List<String> = words.dropWhile { it != question }

    // The questions of the long chat that are on the page, in turn.
    private fun questions(): List<String> = words.filter { it.startsWith("Question ") }

    // How far under the header a [question] is on the last frame, in dp.
    private fun placeInPage(question: String): Float = seen.placesOf(question).last() / PxPerDp - HeaderHeight

    private fun scrollTo(value: Int) {
        scroll.dispatchRawDelta((value - scroll.value).toFloat())
    }

    // Draws the page as it's [from], then does [steps] in turn on it.
    private fun play(from: InsightsState, vararg steps: () -> Unit) {
        state = from
        tapThrough(*steps) {
            seen.Watch()
            NivyPreview(timeProvider = Time) {
                InsightsUi(
                    state = state,
                    lent = lentBy(),
                    // As the view model brings them.
                    onEvent = { event ->
                        if (event == InsightsEvent.ShowEarlier) {
                            state = state.copy(earlier = maxOf(state.earlier - 10, 0))
                        }
                    },
                    scroll = scroll,
                )
            }
        }
    }

    private companion object {
        const val PxPerDp = 2f
        const val HeaderHeight = 68f
        const val NearTop = 50
        val UnderHeader = 24f..80f
        val Time = FixedTimeProvider(InsightsSample.Now)
    }
}
