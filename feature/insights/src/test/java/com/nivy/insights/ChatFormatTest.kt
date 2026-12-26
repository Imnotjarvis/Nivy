package com.nivy.insights

import androidx.compose.runtime.Composable
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.insights.SavedChat
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.scene.SampleQuestions
import com.nivy.insights.scene.andAsked
import com.nivy.insights.scene.draw.DrawnPanels
import com.nivy.insights.scene.draw.bike
import com.nivy.insights.scene.draw.boughtNow
import com.nivy.insights.scene.draw.longAndLarge
import com.nivy.insights.scene.draw.twoViews
import com.nivy.insights.scene.moved
import com.nivy.insights.scene.replyAt
import com.nivy.insights.scene.sampleChat
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldContainExactly
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Test

/**
 * A chat kept, read in one number format and looked at in the other: every number the phone writes in it is in that
 * one, as TalkBack reads its charts too. What the person typed stays as they typed it.
 */
class ChatFormatTest : HiddenAmountsTest() {
    @After
    fun restoreFormat() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    @Test
    fun `a chat's sentences, panels, sliders and the line under a question go by the format chosen now`() {
        // given: a cap of 200 moved to 120, then a trip asked about
        val chat = suspend {
            sampleChat(3).moved("shopping", 120.0).andAsked(SampleQuestions[3], replyAt("chat/4-a-trip-at-120"))
        }

        // when
        val left = show(read = NumberDisplayFormat.POINT, shown = NumberDisplayFormat.COMMA, chat)

        // then: only what the person typed, 1,200
        left shouldContainExactly listOf(SampleQuestions[3])
        said shouldContainAll listOf(
            "Rent and shopping took 49,0% of November's income",
            "The cap pays for the trip in a year and leaves 605,28\u00A0EUR",
            "14,20\u00A0EUR in October",
            "Shopping at 120,00\u00A0EUR",
            "Last 12 months, shopping a month at 120,00\u00A0EUR",
            "With the cap and the trip: 8.233,92\u00A0EUR by December 2027. As now: 7.628,64\u00A0EUR by December " +
                "2027. Trip: -1.200,00\u00A0EUR in March 2027",
        )

        // and the other way round
        show(read = NumberDisplayFormat.COMMA, shown = NumberDisplayFormat.POINT, chat).shouldBeEmpty()
        said shouldContainAll listOf(
            "Rent and shopping took 49.0% of November's income",
            "Last 12 months, shopping a month at 120.00\u00A0EUR",
        )
    }

    @Test
    fun `the parts the sample chat doesn't have go by it too`() {
        val (point, comma) = NumberDisplayFormat.POINT to NumberDisplayFormat.COMMA
        listOf(point to comma, comma to point).forEach { (read, shown) ->
            // given
            AppNumberFormat.chosen = read
            val kept = (twoViews() + listOf(bike(), boughtNow(), longAndLarge())).map { it.keptAndReadBack() }

            // when
            AppNumberFormat.chosen = shown
            draw { DrawnPanels(kept) }

            // then
            withClue("read in $read, shown in $shown") { leftIn(shown).shouldBeEmpty() }
        }
    }

    // Draws the page with a [chat] that was [read] in one format, in the one it's [shown] in: what still has a number
    // in the other's separators.
    private fun show(
        read: NumberDisplayFormat,
        shown: NumberDisplayFormat,
        chat: suspend () -> List<SavedTurn>,
    ): List<String> {
        AppNumberFormat.chosen = read
        val kept = runBlocking { chat() }.keptAndReadBack()
        AppNumberFormat.chosen = shown
        draw {
            NivyPreview(timeProvider = FixedTimeProvider(InsightsSample.Now)) {
                InsightsUi(chatState(kept, cost = 0.12), lent = lentBy(), onEvent = {})
            }
        }
        return leftIn(shown)
    }

    private fun List<SavedTurn>.keptAndReadBack(): List<SavedTurn> =
        Json.decodeFromString<SavedChat>(Json.encodeToString(SavedChat(this))).turns

    private fun draw(page: @Composable () -> Unit) = tapThrough(phone = phoneAt2x(height = AllOfIt), page = page)

    private fun leftIn(shown: NumberDisplayFormat): List<String> =
        said.filter((if (shown == NumberDisplayFormat.COMMA) WithPoint else WithComma)::containsMatchIn)

    private companion object {
        // 5,000 dp, at 2 pixels a dp.
        const val AllOfIt = 10_000

        // A number with one or two decimals after a point, or thousands set apart by a comma; and the other way
        // round.
        val WithPoint = Regex("""\d\.\d{1,2}(?!\d)|\d,\d{3}(?!\d)""")
        val WithComma = Regex("""\d,\d{1,2}(?!\d)|\d\.\d{3}(?!\d)""")
    }
}
