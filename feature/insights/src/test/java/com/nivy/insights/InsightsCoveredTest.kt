package com.nivy.insights

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.nivy.data.insights.OpenRouterAnswer
import com.nivy.data.insights.OpenRouterEnd
import com.nivy.data.insights.SavedChat
import com.nivy.insights.answer.sentences
import com.nivy.insights.scene.SampleQuestions
import com.nivy.insights.scene.replyAt
import com.nivy.insights.scene.sampleChat
import com.nivy.navigation.FigureScreen
import com.nivy.navigation.InsightsScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.NavigationRoot
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.theme.components.PageFoot
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coVerify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test

/**
 * Insights under the page a link in an answer opens, and once it's left for good: the app's own navigation, and
 * the page as it's opened in it, with a view model of its own each time it starts anew.
 */
class InsightsCoveredTest : InsightsTapTest() {
    private val chat = runBlocking { sampleChat(2) }

    // The page's view models, one each time it started anew, and what OpenRouter was asked, in turn.
    private val made = mutableListOf<InsightsViewModel>()
    private val questions = mutableListOf<Question>()

    private val seen = SeenOnFrames()

    private val activity = object : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
        override val viewModelStore = ViewModelStore()
        override val defaultViewModelProviderFactory = viewModelFactory {
            initializer { viewModelWith { Question().also { questions += it }.answer }.also { made += it } }
        }
    }

    @After
    fun leave() = activity.viewModelStore.clear()

    @Test
    fun `an answer awaited as a link is tapped is there on coming back, whole, still, and kept once`() {
        // given
        kept.value = SavedChat(chat.take(1), cost = 0.25)

        // when: the link is the first answer's
        play(
            *ask(SampleQuestions[1]),
            tap(Link),
            { covered() },
            { questions.single().comes(replyAt("chat/2-why-more"), OpenRouterEnd.Done, cost = 0.5) },
            seen::startAnew,
            { navigation.back() },
        )

        // then
        words shouldContainAll listOf(SampleQuestions[1], "This chat\n0.75\u00A0USD", FollowUp)
        words shouldContainAll chat[1].sentences
        made.size shouldBe 1
        questions.size shouldBe 1
        saves.map { chat -> chat.turns.map { it.question } } shouldBe listOf(SampleQuestions.take(2))
        // nothing of it comes in again, and TalkBack doesn't read it out
        seen.placesOf(chat[1].sentences.first()).size shouldBe 1
        seen.readOut().shouldBeEmpty()
    }

    @Test
    fun `an answer being written as its own link is tapped goes on, under the other page and on coming back`() {
        // given: all of it but the end of its second sentence
        val reply = replyAt("chat/1-where-it-went")
        val second = reply.substringAfter("""{"id":"s2"""").substringBefore("},{").let { """{"id":"s2"$it}""" }
        val shown = reply.replace(",$second", "").removeSuffix("]}}")
        val (answer, reason) = chat[0].sentences

        // when
        play(
            *ask(SampleQuestions[0]),
            { questions.single().comes(shown) },
            tap(Link),
            { covered() },
            seen::startAnew,
            { navigation.back() },
            {
                words shouldContainAll listOf(SampleQuestions[0], answer, "fast-model is still writing")
                words shouldNotContain reason
                seen.placesOf(answer).size shouldBe 1
                seen.startAnew()
                questions.single().comes("$shown,$second]}}", OpenRouterEnd.Done)
            },
        )

        // then
        words shouldContainAll listOf(answer, reason, "fast-model on OpenRouter", FollowUp)
        made.size shouldBe 1
        saves.map { it.turns.single().sentences } shouldBe listOf(listOf(answer, reason))
        // what comes now comes in, and TalkBack hears that it's whole, not what was there
        seen.placesOf(reason).size shouldNotBe 1
        seen.readOut() shouldBe listOf("fast-model on OpenRouter")
    }

    @Test
    fun `the period chosen, the question typed and where it's scrolled are there on coming back`() {
        // given
        kept.value = SavedChat(chat)

        // when
        play(
            tapNamed("This month"),
            type("And in October?", field = 0),
            // Up to the first question, which the last one is under.
            { made.single().scroll.dispatchRawDelta(-UpToTheFirst) },
            seen::startAnew,
            tap(Link),
            { covered() },
            { navigation.back() },
        )

        // then
        words shouldContainAll listOf("December", "And in October?")
        words shouldNotContain "Last 12 months"
        made.size shouldBe 1
        seen.placesOf(SampleQuestions[0]).size shouldBe 1
        // the totals are put together again, as what's behind them may have changed: the 12 months, December twice
        coVerify(exactly = 3) { payloadUseCase.payload(any(), any(), any(), any()) }
    }

    @Test
    fun `a salary split's slider is where it was left on coming back, and that of the same split asked before too`() {
        // given: the same question twice, each split on the 40% it asked
        val splits = listOf(2L, 3L).map { at ->
            InsightsSample.Answer.run { copy(askedAt = at, scenes = scenes.map { it.copy(answers = at) }) }
        }
        kept.value = SavedChat(chat.take(1) + splits)

        // when: the last one's is moved to its second stop
        play(
            { shares() shouldBe listOf("40%", "40%") },
            slide("Share of the salary set aside", 1f),
            { shares() shouldBe listOf("40%", "5%") },
            tap(Link),
            { covered() },
            { navigation.back() },
        )

        // then: it's the page's alone, not kept with the chat
        shares() shouldBe listOf("40%", "5%")
        saves.shouldBeEmpty()
    }

    @Test
    fun `an answer that broke off, or never came, is there on coming back with its question to try again`() {
        mapOf(
            replyAt("chat/2-why-more").substringBefore("""{"id":"s2"""") to
                listOf("The answer stopped partway", chat[1].sentences.first()),
            "" to listOf("No answer in time"),
        ).forEach { (written, says) ->
            // given
            kept.value = SavedChat(chat.take(1))

            // when
            play(
                *ask(SampleQuestions[1]),
                { questions.last().comes(written, OpenRouterEnd.TimedOut) },
                tap(Link),
                { covered() },
                { navigation.back() },
            )

            // then
            words shouldContainAll says + SampleQuestions[1] + "Try again"
            words shouldNotContain FollowUp

            // and the next page starts anew
            play({ navigation.back() }, { navigation.navigateTo(InsightsScreen) })
            startsAnew()
        }
    }

    @Test
    fun `gone back from, the page cancels its question once it's off the screen, and starts anew the next time`() {
        // given
        kept.value = SavedChat(chat.take(1))

        // when
        play(
            tapNamed("This month"),
            *ask(SampleQuestions[1]),
            type("And in October?", field = 0),
            {
                navigation.back()
                questions.single().cancelled shouldBe false
            },
            {
                questions.single().cancelled shouldBe true
                navigation.navigateTo(InsightsScreen)
            },
        )

        // then
        made.size shouldBe 2
        startsAnew()
    }

    @Test
    fun `left for home from under another page, it cancels its question and starts anew the next time`() {
        // given
        kept.value = SavedChat(chat.take(1))

        // when
        play(
            tapNamed("This month"),
            *ask(SampleQuestions[1]),
            type("And in October?", field = 0),
            tap(Link),
            {
                covered()
                questions.single().cancelled shouldBe false
                // As what leads home from anywhere does.
                navigation.resetBackStack()
                navigation.navigateTo(MainScreen)
            },
            {
                questions.single().cancelled shouldBe true
                navigation.navigateTo(InsightsScreen)
            },
        )

        // then
        made.size shouldBe 2
        startsAnew()
    }

    // The page has the chat kept, and nothing of what was on it as it was left: its box is empty.
    private fun startsAnew() {
        words shouldContainAll listOf(SampleQuestions[0], "Last 12 months", FollowUp)
        words shouldNotContain SampleQuestions[1]
        saves.shouldBeEmpty()
    }

    // The shares the salary splits on the page are at, in turn.
    private fun shares(): List<String> =
        words.filter { it.endsWith(" set aside") }.map { it.removeSuffix(" set aside") }

    // The link's page is over Insights, which isn't there under it.
    private fun covered() {
        navigation.currentScreen.shouldBeInstanceOf<FigureScreen>()
        words shouldContain Transactions
        words shouldNotContain Link
    }

    private fun ask(question: String): Array<() -> Unit> =
        arrayOf(type(question, field = 0), tapNamed("Get insights"))

    // Does [steps] in turn, from the page as it was last left.
    private fun play(vararg steps: () -> Unit) {
        var done = 0
        tapThrough(*steps.map { step -> { step().also { done++ } } }.toTypedArray()) {
            seen.Watch()
            NivyPreview(timeProvider = Time) {
                CompositionLocalProvider(LocalViewModelStoreOwner provides activity) {
                    NavigationRoot(navigation) { screen ->
                        BoxWithConstraints(Modifier.fillMaxSize()) {
                            when (screen) {
                                is InsightsScreen -> InsightsScreen(foot = remember { PageFoot() })
                                is FigureScreen -> Text(Transactions)
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
        done shouldBe steps.size
    }

    // A question OpenRouter is at, or was until it was cancelled.
    private class Question {
        private val written = Channel<OpenRouterAnswer>(Channel.UNLIMITED)
        var cancelled = false
            private set

        val answer: Flow<OpenRouterAnswer> =
            written.consumeAsFlow().onCompletion { why -> cancelled = why is CancellationException }

        fun comes(reply: String, ended: OpenRouterEnd? = null, cost: Double? = null) {
            written.trySend(OpenRouterAnswer(reply, ended, cost))
            if (ended != null) written.close()
        }
    }

    private companion object {
        const val Link = "November's shopping"
        const val Transactions = "What's behind it"

        // What the box says while there's nothing typed in it.
        const val FollowUp = "Ask a follow-up"

        // More than the first answer is tall, in pixels.
        const val UpToTheFirst = 3_000f
    }
}
