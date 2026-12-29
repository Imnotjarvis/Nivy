package com.nivy.transactions.investment

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nivy.transactions.SamplePage
import com.nivy.transactions.TransactionsEvent
import com.nivy.transactions.TransactionsEvent.SetValueRange
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The ranges under the graph of an investment's value, and the sheet its "Dates" opens, on November 24, 2026. */
class ValueDatesTapTest : PageTapTest() {
    private val sent = mutableListOf<TransactionsEvent>()

    /** What's chosen at last, of the ranges and then of the sheet over them. */
    private var chosen = emptyList<String>()

    @Test
    fun `a tap on a range draws it, and says what it comes to`() {
        onThePage(tap("3M"))

        sent shouldBe listOf(SetValueRange(ValueRange.ThreeMonths))
        chosen shouldBe listOf("3M")
        words shouldContain "520.00\u00A0EUR gained since Aug\u00A030"

        onThePage(tap("1Y"), tap("All"))
        sent.drop(1) shouldBe listOf(SetValueRange(ValueRange.Year), SetValueRange(ValueRange.All))
        chosen shouldBe listOf("All")
    }

    @Test
    fun `Dates opens the sheet with nothing picked, and Done waits for a period`() {
        // when
        onThePage(tap("Dates"), tap(Done))

        // then: it's still open
        words shouldContain Sheet
        chosen shouldBe listOf("All")
        sent.shouldBeEmpty()
    }

    @Test
    fun `a period picked is the graph's`() {
        // when
        onThePage(tap("Dates"), tap("October"), tap(Done))

        // then
        words shouldNotContain Sheet
        sent shouldBe listOf(SetValueRange(ValueRange.Own(October)))
        chosen shouldBe listOf("Dates")
        words shouldContain "670.00\u00A0EUR lost from Oct\u00A04 to\u00A0Oct\u00A018"
    }

    @Test
    fun `tapped again, Dates opens it with the last one picked, after another range too`() {
        onThePage(tap("Dates"), tap("October"), tap(Done), tap("Dates"))
        words shouldContain Sheet
        chosen shouldBe listOf("Dates", "October")

        onThePage(tap("Dates"), tap("October"), tap(Done), tap("All"), tap("Dates"))
        words shouldContain Sheet
        chosen shouldBe listOf("All", "October")
    }

    @Test
    fun `closed without Done, the sheet changes nothing`() {
        // when
        onThePage(tap("Dates"), tap("October"), closeSheet())

        // then
        words shouldNotContain Sheet
        sent.shouldBeEmpty()
        chosen shouldBe listOf("All")
    }

    @Test
    fun `all time is All`() {
        // when
        onThePage(tap("Dates"), tap("All time"), tap(Done))

        // then
        chosen shouldBe listOf("All")
    }

    // On a phone as tall as the whole sheet, the page keeping what it's sent as its view model does.
    private fun onThePage(vararg steps: () -> Unit) =
        tapThrough(*steps, { chosen = chosen() }, phone = phoneAt2x(height = 2_400)) {
            NivyPreview(timeProvider = Now) {
                var state by remember { mutableStateOf(GraphSample.GainingPage) }
                SamplePage(state) { event ->
                    sent += event
                    if (event is SetValueRange) {
                        val period = (event.range as? ValueRange.Own)?.period ?: state.valuePeriod
                        state = state.copy(valueRange = event.range, valuePeriod = period)
                    }
                }
            }
        }

    private companion object {
        const val Done = "Done"

        // The sheet's title.
        const val Sheet = "Choose month"
        val October = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
    }
}
