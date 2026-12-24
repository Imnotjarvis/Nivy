package com.nivy.insights.a2ui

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
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The full chat's mock-up: four turns, each answer a scene the model wrote, on one long page. */
@RunWith(TestParameterInjector::class)
class FullChatPaparazziTest(
    @TestParameter private val theme: PaparazziTheme,
    @TestParameter private val colors: Colors,
) : PaparazziScreenshotTest(useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun chat() {
        val session = sampleChat()
        assertEquals(emptyList<String>(), session.errors)
        page(session, FullChatState(session.turns.map { TurnShown(it) }), height = 7_600)
    }

    /** Each turn on a page of its own, as the app scrolls to it, for a board of them side by side. */
    @Test
    fun turn(@TestParameter("1", "2", "3", "4") turn: Int) {
        val session = sampleChat()
        page(session, FullChatState(listOf(TurnShown(session.turns[turn - 1]))), height = 2_160)
    }

    /** The parts the chat's four answers don't use: a hundred squares, and two views of the same figures. */
    @Test
    fun otherParts() {
        val scene = sceneFile("parts")
        val session = ChatSession(InsightsSample.Payload)
        session.reply("What did November go on?", scene)
        session.reply("And since October?", scene.replace("\"a1\"", "\"a2\"").replace("{\"what\":0}", "{\"what\":1}"))
        assertEquals(emptyList<String>(), session.errors)
        page(session, FullChatState(session.turns.map { TurnShown(it) }), height = 3_100)
    }

    @Test
    fun largerText() {
        assumeTrue(theme == PaparazziTheme.Light && colors == Colors.Default)
        val session = sampleChat()
        val turns = session.turns.map { TurnShown(it) }
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(height = 9_800).copy(fontScale = 1.5f))
        drawn(session, FullChatState(turns))
    }

    private fun page(session: ChatSession, state: FullChatState, height: Int = phoneAt2x().screenHeight) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(height = height))
        drawn(session, state)
    }

    private fun drawn(session: ChatSession, state: FullChatState) {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            WithNavigationBar(height = 48.dp) {
                NivyPreview(
                    theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                    timeProvider = FixedTimeProvider(InsightsSample.Now),
                ) {
                    FullChatPage(session, state, lentBy(), bottomInset = 48.dp)
                }
            }
        }
    }
}
