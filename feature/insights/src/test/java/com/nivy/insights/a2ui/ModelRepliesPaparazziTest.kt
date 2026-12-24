package com.nivy.insights.a2ui

import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.insights.InsightsSettings
import com.nivy.insights.InsightsSample
import com.nivy.insights.lentBy
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The replies a model gave to the chat's prompt alone, drawn as they came: nothing in them was changed by hand.
 */
@RunWith(TestParameterInjector::class)
class ModelRepliesPaparazziTest : PaparazziScreenshotTest(useDeviceResolution = true) {
    enum class Chat(val files: String, val model: String, vararg val questions: String) {
        Sample("a", InsightsSettings.DefaultModel, *SampleQuestions.toTypedArray()),
        Year("b", InsightsSettings.DefaultModel, *YearQuestions),
        Laptop("c", InsightsSettings.DefaultModel, *LaptopQuestions),
        SmallModel("h", InsightsSettings.DefaultModel, "Where did November's money go?", "What if I keep shopping at 200 a month?"),

        // Asked through OpenRouter, as the app asks.
        CheapSample("openrouter/a", CheapModel, *SampleQuestions.toTypedArray()),
        CheapYear("openrouter/b", CheapModel, *YearQuestions),
        CheapLaptop("openrouter/c", CheapModel, *LaptopQuestions),
        CheapFood("openrouter/d", CheapModel, *FoodQuestions),
        StrongYear("openrouter-strong/b", StrongModel, YearQuestions.first()),
        StrongLaptop("openrouter-strong/c", StrongModel, LaptopQuestions.first()),

        // The cheap model without a limit on its thinking, and the stronger one at its least.
        UnlimitedYear("openrouter-unlimited/b", CheapModel, YearQuestions.first()),
        UnlimitedLaptop("openrouter-unlimited/c", CheapModel, *LaptopQuestions),
        UnlimitedFood("openrouter-unlimited/d", CheapModel, FoodQuestions.first()),
        LeastYear("openrouter-least/b", StrongModel, YearQuestions.first()),
        LeastLaptop("openrouter-least/c", StrongModel, *LaptopQuestions),
        LeastFood("openrouter-least/d", StrongModel, FoodQuestions.first()),

        // The cheap model again, with what to count towards something being saved for in the guidelines.
        FixedYear("openrouter-fixed/b", CheapModel, YearQuestions.first()),
        FixedLaptop("openrouter-fixed/c", CheapModel, *LaptopQuestions),
        FixedFood("openrouter-fixed/d", CheapModel, FoodQuestions.first()),
        FixedBike("openrouter-fixed/e", CheapModel, "I want a 2,400 bike, how long if I put away 200 a month?"),

        // Another cheap model at its four thinking levels, beside the first, all with the guidelines as they are
        // now. The answer on food without thinking can't be read: it closes one brace too many.
        DeepNoneYear("openrouter-deepseek/none/b", DeepModel, YearQuestions.first()),
        DeepNoneLaptop("openrouter-deepseek/none/c", DeepModel, *LaptopQuestions),
        DeepLowYear("openrouter-deepseek/low/b", DeepModel, YearQuestions.first()),
        DeepLowLaptop("openrouter-deepseek/low/c", DeepModel, *LaptopQuestions),
        DeepLowFood("openrouter-deepseek/low/d", DeepModel, FoodQuestions.first()),
        DeepHighYear("openrouter-deepseek/high/b", DeepModel, YearQuestions.first()),
        DeepHighLaptop("openrouter-deepseek/high/c", DeepModel, *LaptopQuestions),
        DeepHighFood("openrouter-deepseek/high/d", DeepModel, FoodQuestions.first()),
        DeepMaxYear("openrouter-deepseek/max/b", DeepModel, YearQuestions.first()),
        DeepMaxLaptop("openrouter-deepseek/max/c", DeepModel, *LaptopQuestions),
        DeepMaxFood("openrouter-deepseek/max/d", DeepModel, FoodQuestions.first()),
        FinalYear("openrouter-final/b", CheapModel, YearQuestions.first()),
        FinalLaptop("openrouter-final/c", CheapModel, *LaptopQuestions),
        FinalFood("openrouter-final/d", CheapModel, FoodQuestions.first()),
    }

    @Test
    fun replies(@TestParameter chat: Chat) {
        val session = session(chat)
        assertEquals(emptyList<String>(), session.errors)
        draw(session, session.turns, height = maxOf(2_400 * chat.questions.size, Heights[chat.model] ?: 0))
    }

    /** Each turn on a page of its own, for a board of them side by side. */
    @Test
    fun turn(@TestParameter chat: Chat, @TestParameter("1", "2", "3", "4") turn: Int) {
        assumeTrue(turn <= chat.questions.size)
        val session = session(chat)
        draw(session, listOf(session.turns[turn - 1]), height = Heights[chat.model] ?: 2_960)
    }

    private fun session(chat: Chat) = ChatSession(InsightsSample.Payload, chat.model).apply {
        chat.questions.forEachIndexed { i, question -> reply(question, sceneFile("replies/${chat.files}-${i + 1}")) }
    }

    private fun draw(session: ChatSession, turns: List<Turn>, height: Int) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(height = height))
        snapshot(PaparazziTheme.Light) {
            WithNavigationBar(height = 48.dp) {
                NivyPreview(theme = Theme.LIGHT, timeProvider = FixedTimeProvider(InsightsSample.Now)) {
                    FullChatPage(session, FullChatState(turns.map { TurnShown(it) }), lentBy(), bottomInset = 48.dp)
                }
            }
        }
    }
}

private const val CheapModel = "mistralai/mistral-5-flash"
private const val StrongModel = "google/gemini-helium"
private const val DeepModel = "deepseek/deepseek-flash-latest"

private val Heights = mapOf(CheapModel to 2_680, StrongModel to 3_900, DeepModel to 3_400)

private val YearQuestions = arrayOf("How did this year go?", "Which of my spending changed the most since October?")

private val FoodQuestions = arrayOf("Is my food spending getting out of hand?", "What if I cut it by 50 a month?", "Make it 100")

private val LaptopQuestions = arrayOf("Can I afford a 1,500 laptop?", "What if I put 150 more aside every month for it?")
