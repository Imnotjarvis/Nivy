package com.nivy.insights.a2ui

import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.insights.InsightsSample
import com.nivy.insights.lentBy
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The replies a model gave to the chat's prompt alone, drawn as they came: nothing in them was changed by hand.
 */
@RunWith(TestParameterInjector::class)
class ModelRepliesPaparazziTest : PaparazziScreenshotTest(useDeviceResolution = true) {
    enum class Chat(val file: String, vararg val questions: String) {
        Sample("a", *SampleQuestions.toTypedArray()),
        Year("b", "How did this year go?", "Which of my spending changed the most since October?"),
        Laptop("c", "Can I afford a 1,500 laptop?", "What if I put 150 more aside every month for it?"),
        SmallModel("h", "Where did November's money go?", "What if I keep shopping at 200 a month?"),
    }

    @Test
    fun replies(@TestParameter chat: Chat) {
        val session = ChatSession(InsightsSample.Payload)
        chat.questions.forEachIndexed { i, question ->
            session.reply(question, sceneFile("replies/${chat.file}-${i + 1}"))
        }
        assertEquals(emptyList<String>(), session.errors)
        draw(session, session.turns, height = 2_400 * chat.questions.size)
    }

    /** The first two turns of each chat, each on a page of its own, for a board of them side by side. */
    @Test
    fun turn(@TestParameter chat: Chat, @TestParameter("1", "2") turn: Int) {
        val session = ChatSession(InsightsSample.Payload)
        chat.questions.forEachIndexed { i, question -> session.reply(question, sceneFile("replies/${chat.file}-${i + 1}")) }
        draw(session, listOf(session.turns[turn - 1]), height = 2_960)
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
