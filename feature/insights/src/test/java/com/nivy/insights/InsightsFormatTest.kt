package com.nivy.insights

import androidx.compose.runtime.Composable
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.scene.SampleQuestions
import com.nivy.insights.scene.andAsked
import com.nivy.insights.scene.answered
import com.nivy.insights.scene.children
import com.nivy.insights.scene.moved
import com.nivy.insights.scene.part
import com.nivy.insights.scene.replyAt
import com.nivy.insights.scene.sampleChat
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test

/** Insights' page and What's sent with a decimal comma chosen, for a chat asked while numbers had a point. */
class InsightsFormatTest : HiddenAmountsTest() {
    // A cap of 200 on shopping moved to 120, then a trip of 1,200 asked about, as the person typed them.
    private val chat = runBlocking {
        sampleChat(3).moved("shopping", 120.0).andAsked(SampleQuestions[3], replyAt("chat/4-a-trip-at-120"))
    }

    @After
    fun restoreFormat() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    @Test
    fun `every number the page writes follows the format, as another is chosen too, but not what was typed`() {
        // when: the page is there with a point, and the comma is chosen
        tapThrough({ AppNumberFormat.chosen = NumberDisplayFormat.COMMA }, phone = WholePage) {
            Chat(chat, cost = 0.003)
        }

        // then
        words shouldContainAll listOf(
            "This chat\n0,003\u00A0USD",
            "Last 12 months, shopping a month at 120,00\u00A0EUR",
            "Steps start from October, 1.729,56\u00A0EUR",
            SampleQuestions[3],
        )
        words.filter { it !in SampleQuestions && WithPoint.containsMatchIn(it) }.shouldBeEmpty()

        // and so does a cost too small to write
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA
        tapThrough { Chat(chat, cost = 0.0002) }
        words shouldContain "This chat\nunder\u00A00,001\u00A0USD"
    }

    @Test
    fun `a slider's name, its amount and its ends follow the format`() {
        // given: a slider from 0 to November's income
        val slider = """"label":"Saved a month","most":"{income.2026-11}","value":{"path":"/set/kept"}"""
        val reply = answered(
            held = listOf("p1"),
            part("p1", "Panel", """"title":"Saved",${children("k1")}"""),
            part("k1", "Slider", slider),
            set = """"kept":1200""",
        )
        val chat = runBlocking { emptyList<SavedTurn>().andAsked("What if I keep 1,200 a month?", reply) }
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA

        // when
        tapThrough(phone = WholePage) { Chat(chat) }

        // then
        words shouldContainAll listOf("Saved a month", "1.200,00 EUR", "0", "2.400")
    }

    @Test
    fun `What's sent follows the format, with the chat and the sliders that go along`() {
        // given
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA

        // when
        tapThrough(phone = WholePage) { Chat(chat, showingSent = true) }

        // then
        val sent = words.drop(words.indexOf("What's sent"))
        sent shouldContainAll listOf(
            "Shopping a month at 120,00\u00A0EUR",
            "120,00\u00A0EUR",
            "8.450,00\u00A0EUR",
            "Of 1.577,42\u00A0EUR, over in 3 of 4 finished months",
            "41,2%",
        )
        sent.filter { it !in SampleQuestions && WithPoint.containsMatchIn(it) }.shouldBeEmpty()
    }

    @Test
    fun `hidden amounts stay hidden with a decimal comma, on the page and on What's sent`() {
        // given
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA

        listOf(false, true).forEach { showingSent ->
            // when
            val left = amountsLeftOn { Chat(chat, cost = 0.003, showingSent = showingSent) }

            // then
            left shouldBe emptySet()
            said.filter(AmountWithComma::containsMatchIn).shouldBeEmpty()
            said shouldContainAll listOf(
                "This chat\n****\u00A0USD",
                "Last 12 months, shopping a month at ****\u00A0EUR",
                "Steps start from October, ****\u00A0EUR",
                "And with a **** trip in March?",
            )
            said shouldNotContain SampleQuestions[3]
        }
        said shouldContain "Shopping a month at ****\u00A0EUR"
    }

    @Composable
    private fun Chat(chat: List<SavedTurn>, cost: Double? = null, showingSent: Boolean = false) =
        NivyPreview(timeProvider = Time) {
            InsightsUi(chatState(chat, cost = cost, showingSent = showingSent), lent = lentBy(), onEvent = {})
        }

    private companion object {
        val WholePage = phoneAt2x(height = 8_000)
        val Time = FixedTimeProvider(InsightsSample.Now)

        // A number with one or two decimals after a point, or thousands set apart by a comma: not 0,003.
        val WithPoint = Regex("""\d\.\d{1,2}(?!\d)|(?<!\d)[1-9]\d{0,2},\d{3}(?!\d)""")

        // An amount as a comma has it: with two decimals, and no share.
        val AmountWithComma = Regex("""\d,\d{2}(?!\d| ?%)""")
    }
}
