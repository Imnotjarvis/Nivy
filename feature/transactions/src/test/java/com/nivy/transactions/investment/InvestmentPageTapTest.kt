package com.nivy.transactions.investment

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import com.nivy.transactions.SamplePage
import com.nivy.transactions.TransactionsEvent
import com.nivy.transactions.TransactionsEvent.SetValueRange
import com.nivy.transactions.TransactionsEvent.ShowAllValues
import com.nivy.transactions.TransactionsState
import com.nivy.transactions.investment.GraphSample.pageOf
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.transactions.investment.HistorySample.history
import com.nivy.transactions.investment.HistorySample.move
import com.nivy.transactions.investment.HistorySample.update
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * An investment's page on November 24, 2026: the ranges under the graph of its value, the sheet its "Dates" opens, and
 * the list of its twelve updates.
 */
class InvestmentPageTapTest : PageTapTest() {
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
    fun `Dates is a button, which opens the sheet each time, and a range is one of several`() {
        var roles = emptyList<Role?>()
        onThePage({ roles = listOf("3M", "Dates").map(::roleOf) })

        roles shouldBe listOf(Role.RadioButton, Role.Button)
    }

    @Test
    fun `valued once there's no graph, and in a single year no return by year`() {
        val once = history(listOf(move("2026-01-05", 1_000.0)), listOf(update("2026-02-05", 1_010.0)))
        onThePage(page = pageOf(once))
        listOf("All", "Dates", "Return by year").filter { it in words }.shouldBeEmpty()

        onThePage(page = pageOf(history(once.moves, once.updates + update("2026-05-05", 1_020.0))))
        listOf("All", "Dates", "Return by year").filter { it in words } shouldBe listOf("All", "Dates")
    }

    @Test
    fun `the list has the latest four updates, and a tap on its chip shows them all`() {
        // when
        onThePage()

        // then
        words shouldContainAll listOf("Sun, Nov 22", "Sat, Nov 14", "Sun, Nov 1", "Sun, Oct 18")
        words shouldNotContain "Sun, Oct 4"

        // when
        onThePage(tap(ShowAll))

        // then
        sent shouldBe listOf(ShowAllValues)
        words shouldContainAll listOf("Sun, Nov 22", "Sun, Oct 18", "Sun, Oct 4", First)
        words shouldNotContain ShowAll
    }

    @Test
    fun `an update opens from either list`() {
        onThePage(tap("Sun, Oct 18"))
        words shouldContain "Edit value"

        onThePage(tap(ShowAll), tap(First))
        words shouldContain "Edit value"
    }

    // On a phone as tall as the whole of it, which keeps what it's sent as its view model does.
    private fun onThePage(vararg steps: () -> Unit, page: TransactionsState = GraphSample.GainingPage) =
        tapThrough(*steps, { chosen = chosen() }, phone = phoneAt2x(height = 6_000)) {
            NivyPreview(timeProvider = Now) {
                var state by remember { mutableStateOf(page) }
                SamplePage(state) { event ->
                    sent += event
                    if (event is ShowAllValues) state = state.copy(allValuesShown = true)
                    if (event is SetValueRange) {
                        val period = (event.range as? ValueRange.Own)?.period ?: state.valuePeriod
                        state = state.copy(valueRange = event.range, valuePeriod = period)
                    }
                }
            }
        }

    private companion object {
        const val Done = "Done"
        const val ShowAll = "Show all 12"
        const val First = "Mon, Feb 10, 2025"

        // The sheet's title.
        const val Sheet = "Choose month"
        val October = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
    }
}
