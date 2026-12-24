package com.nivy.insights.a2ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.insights.Conversation
import com.nivy.insights.InsightsSample
import com.nivy.insights.InsightsShows
import com.nivy.insights.QuestionBox
import com.nivy.insights.lentBy
import com.nivy.ui.R
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.theme.components.BottomBarMessage
import com.nivy.wallet.ui.theme.components.CircleButtonFilled
import com.nivy.wallet.ui.theme.components.PageHeader
import org.junit.Test
import org.junit.runner.RunWith

/** Starting the chat over, and what it has cost so far, on a phone as tall as a Pixel 6 Pro. */
@RunWith(TestParameterInjector::class)
class ClearAndCostPaparazziTest(
    @TestParameter private val theme: PaparazziTheme,
    @TestParameter private val colors: Colors,
) : PaparazziScreenshotTest(useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    /** Clear by its word in the header, and the cost in the question's box, always in sight. */
    @Test
    fun inTheBox() = chat { FullChatState(it, scroll = 0, spent = Spent, clearInWords = true) }

    @Test
    fun inTheBoxWithLargerText() = chat(fontScale = 1.5f) { FullChatState(it, scroll = 0, spent = Spent, clearInWords = true) }

    /** The + in the header, and the cost under the last answer, seen once it's scrolled to. */
    @Test
    fun underTheAnswer() = chat { FullChatState(it, scroll = 10_000, spent = Spent, spentAt = SpentAt.Answer) }

    /** What Clear leaves: the page as it first opens, with Undo over the box. */
    @Test
    fun cleared() = page {
        Column(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .padding(bottom = 56.dp),
        ) {
            PageHeader(title = stringResource(R.string.insights), onBack = {}) {
                CircleButtonFilled(icon = R.drawable.ic_question_mark, onClick = {})
            }
            BoxWithConstraints(Modifier.weight(1f)) {
                Conversation(
                    modifier = Modifier.fillMaxSize(),
                    before = emptyList(),
                    shows = InsightsShows.NothingAsked,
                    sentHere = false,
                    hasSplit = true,
                    lent = lentBy(),
                    onSuggestion = {},
                )
                BottomBarMessage(
                    visible = true,
                    text = "Chat cleared",
                    action = stringResource(R.string.undo),
                    onAction = {},
                    // From over the bottom bar, where the app has it, to over the question's box.
                    modifier = Modifier.offset(y = FromBarToBox),
                )
            }
            QuestionBox(
                modifier = Modifier.padding(horizontal = 16.dp),
                question = "",
                periodWords = "Last 12 months",
                underway = false,
                again = false,
                onChange = {},
                onChoosePeriod = {},
                onThisMonth = {},
                onSend = {},
            )
        }
    }

    private fun chat(fontScale: Float = 1f, state: (List<TurnShown>) -> FullChatState) {
        val session = ChatSession(InsightsSample.Payload, "mistralai/mistral-5-flash")
        SampleQuestions.forEachIndexed { i, question -> session.reply(question, sceneFile("replies/openrouter/a-${i + 1}")) }
        page(fontScale) {
            FullChatPage(session, state(listOf(TurnShown(session.turns.last()))), lentBy(), bottomInset = 48.dp)
        }
    }

    private fun page(fontScale: Float = 1f, content: @Composable () -> Unit) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x().copy(fontScale = fontScale))
        snapshot(theme, minimal = colors == Colors.Minimal) {
            WithNavigationBar(height = 48.dp) {
                NivyPreview(
                    theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                    timeProvider = FixedTimeProvider(InsightsSample.Now),
                ) { content() }
            }
        }
    }
}

// What OpenRouter charged for the four answers drawn, 0.0028 USD.
private const val Spent = "0.003 USD"

private val FromBarToBox = 128.dp
