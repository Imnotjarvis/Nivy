package com.nivy.simulator

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.AmountGroup
import com.nivy.simulator.insights.LentPressure
import com.nivy.simulator.insights.LentRoom
import com.nivy.simulator.insights.LentWhatIfSavings
import com.nivy.simulator.insights.pressureShown
import com.nivy.simulator.insights.roomShown
import com.nivy.simulator.insights.whatIfSavingsShown
import com.nivy.simulator.item.ItemDraft
import com.nivy.simulator.item.ItemSheetModal
import com.nivy.simulator.item.ItemType
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import kotlin.random.Random

/**
 * What if with its amounts hidden: none can be read on the page, over any range, nor in the sheet that
 * adds it as planned payments, nor in the panels it lends an answer. The sheet that changes an item shows
 * what's typed in it, and hides what's still as it was saved, and what would tell it. While only some of the
 * app's amounts are hidden all of these are, and the shares of them too.
 */
class SimulatorHiddenAmountsTest : HiddenAmountsTest() {
    private val loan = ItemDraft.of(SimulatorSample.Items.first())
    private var sheet by mutableStateOf(SimulatorSample.sheet(loan))

    @Test
    fun `no amount can be read on What if, over any range`() {
        SimulatorRange.entries.forEach { range ->
            // given
            val simulator = SimulatorSample.state(range = range, floor = 3_000.0)

            // when
            val left = amountsLeftOn { Page(simulator) }

            // then: the axis under the prices has no row of asterisks
            left shouldBe emptySet()
            said shouldContain "**** EUR"
            said shouldNotContain "****"
        }
    }

    @Test
    fun `what a month leaves is still told apart from what it would without the simulation`() {
        // when
        amountsLeftOn { Page(SimulatorSample.state()) }

        // then
        said shouldContain "**** without it"
    }

    @Test
    fun `no amount can be read in the sheet that adds the planned payments`() {
        // when
        val left = amountsLeftOn { Page(SimulatorSample.state(plan = SimulatorSample.plan())) }

        // then
        left shouldBe emptySet()
    }

    @Test
    fun `an item's sheet hides each amount as it was saved`() {
        SimulatorSample.Items.forEach { item ->
            // given
            sheet = SimulatorSample.sheet(ItemDraft.of(item))

            // when
            val left = amountsLeftOn { Sheet() }

            // then
            left shouldBe emptySet()
        }
    }

    @Test
    fun `an amount typed in it shows with what comes from it, and what a month leaves stays hidden`() {
        // given the tyres, saved at 420 EUR
        val tyres = ItemDraft.of(SimulatorSample.Items.last())
        sheet = SimulatorSample.sheet(tyres)
        val bigger = { sheet = SimulatorSample.sheet(tyres.copy(amount = 510.0)) }

        // when
        val left = amountsLeftOn(bigger) { Sheet() }

        // then
        left shouldBe setOf("510.00 EUR")
        said shouldContain "**** EUR"
    }

    @Test
    fun `a loan's price typed shows alone, and what's borrowed with the down payment typed too`() {
        // given
        val dearer = loan.copy(price = 16_500.0)

        // then
        amountsLeftOn({ sheet = SimulatorSample.sheet(dearer) }) { Sheet() } shouldBe setOf("16,500.00 EUR")

        // when
        val left = amountsLeftOn({ sheet = SimulatorSample.sheet(dearer.copy(downPayment = 4_000.0)) }) { Sheet() }

        // then
        left shouldContainAll listOf("4,000.00 EUR", "12,500.00 EUR", "For 12,500.00 EUR borrowed")
        listOf("316.00 EUR", "3.50 EUR", "526.00 EUR").forEach { left shouldNotContain it }
    }

    @Test
    fun `a loan's rate typed shows no amount, nor does asking for its payment instead`() {
        // given
        val cheaper = loan.copy(rate = 0.05)

        // then
        amountsLeftOn({ sheet = SimulatorSample.sheet(cheaper) }) { Sheet() } shouldBe emptySet()
        amountsLeftOn({ sheet = SimulatorSample.sheet(cheaper.typingPayment()) }) { Sheet() } shouldBe emptySet()
    }

    @Test
    fun `an amount typed on the keypad shows, and hides again as it's typed back`() {
        // given the tyres, saved at 420 EUR
        sheet = SimulatorSample.sheet(ItemDraft.of(SimulatorSample.Items.last()))

        // when
        amountsLeftOn(tap("Amount"), tap("5"), tap("1"), tap("0"), tap("Enter")) { Sheet() }

        // then
        said shouldContain "510.00 EUR"

        // when
        amountsLeftOn(tap("Amount"), tap("4"), tap("2"), tap("0"), tap("Enter")) { Sheet() }

        // then: what the month leaves is hidden too
        said shouldNotContain "420.00 EUR"
        said.count { it == "**** EUR" } shouldBe 2
    }

    @Test
    fun `a keypad with nothing typed shows 0, a field's and the floor's`() {
        // when
        amountsLeftOn(tap("Final payment")) { Sheet() }

        // then
        said shouldContain "0.00"

        // when
        amountsLeftOn { Page(SimulatorSample.state(floor = 0.0).copy(settingFloor = true)) }

        // then
        said shouldContain "0.00"
    }

    @Test
    fun `a new item's sheet shows every amount typed in it`() {
        // given
        val insurance = SimulatorSample.draft()
            .copy(type = ItemType.Repeating, title = "Car insurance", amount = 480.0, every = 12)
        sheet = SimulatorSample.sheet(insurance)

        // when
        val left = amountsLeftOn { Sheet() }

        // then
        left shouldBe setOf("480.00 EUR", "40.00 EUR a month")
    }

    @Test
    fun `no amount can be read in the panels lent to an answer`() {
        // when
        val left = amountsLeftOn { LentPanels() }

        // then
        left shouldBe emptySet()
        said shouldNotContain "****"

        SomeHidden.forEach { hiding ->
            // when
            val some = amountsLeftOn(hiding = hiding, shares = true) { LentPanels() }

            // then
            withClue("hiding $hiding") {
                some shouldBe setOf(
                    "Up to **** EUR keeps the risk of dipping below **** EUR under 10%",
                    "At **** EUR, the risk is under 1%",
                )
                said.filter { "of your income" in it || "of spending" in it } shouldBe
                    listOf("Most months, **** of your income would go out, down from ****")
            }
        }
    }

    @Test
    fun `the share of the income going out hides beside an amount typed, which with it would tell the income`() {
        // given the tyres, saved at 420 EUR
        val tyres = ItemDraft.of(SimulatorSample.Items.last())
        sheet = SimulatorSample.sheet(tyres)

        // when
        val asSaved = amountsLeftOn(shares = true) { Sheet() }

        // then: with none of its amounts showing, it stays
        asSaved shouldBe setOf("110% of your income would go out that month, from 89%")

        // when
        val bigger = { sheet = SimulatorSample.sheet(tyres.copy(amount = 510.0)) }
        val typed = amountsLeftOn(bigger, shares = true) { Sheet() }

        // then
        said shouldContainAll listOf("510.00 EUR", "**** of your income would go out that month, from ****")
        typed shouldContain "510.00 EUR"

        // when: a new one, all typed, that repeats
        sheet = SimulatorSample.sheet(
            SimulatorSample.draft().copy(type = ItemType.Repeating, title = "Fuel", amount = 480.0),
        )
        val new = amountsLeftOn(shares = true) { Sheet() }

        // then
        new shouldBe setOf("480.00 EUR", "480.00 EUR a month")
        said shouldContain "**** of your income"
    }

    @Test
    fun `while only some amounts are hidden, What if hides all of its own, and their shares`() {
        SomeHidden.forEach { hiding ->
            SimulatorRange.entries.forEach { range ->
                // given
                val simulator = SimulatorSample.state(range = range, floor = 3_000.0)

                // when
                val left = amountsLeftOn(hiding = hiding, shares = true) { Page(simulator) }

                // then: a risk, a rate and what the levels mean are no shares of an amount
                withClue("hiding $hiding over $range") {
                    left shouldBe setOf(
                        "Up to **** EUR keeps the risk of dipping below **** EUR under 10%",
                        "At **** EUR, the risk is under 1%",
                        "8.69% TAEG",
                        "from a 6.45% TAN",
                        "Banks allow 33%",
                        "Pressure is the share of income going out: low up to 80%, moderate up to 100%, high above",
                    )
                    said.filter { "of your income" in it || "of spending" in it } shouldBe
                        listOf("Most months, **** of your income would go out, up from ****")
                }
            }
        }
    }

    @Test
    fun `that nothing comes in isn't said while only some amounts are hidden`() {
        // given
        val nothing = Double.POSITIVE_INFINITY

        // when
        amountsLeftOn { Preview { Text(mostMonthsText(nothing, nothing, planned = false)) } }

        // then
        said shouldBe listOf("Most months, nothing comes in to set the spending against")

        // when
        amountsLeftOn(hiding = setOf(AmountGroup.INCOME)) {
            Preview { Text(mostMonthsText(nothing, nothing, planned = false)) }
        }

        // then
        said shouldBe listOf("Most months, **** of your income goes out")
    }

    @Test
    fun `while only some are hidden, an item's sheet hides its amounts as they were saved, and its shares`() {
        SomeHidden.forEach { hiding ->
            SimulatorSample.Items.drop(1).forEach { item ->
                // given
                sheet = SimulatorSample.sheet(ItemDraft.of(item))

                // when
                val left = amountsLeftOn(hiding = hiding, shares = true) { Sheet() }

                // then
                withClue("hiding $hiding, ${item.title.value}") { left shouldBe emptySet() }
            }
        }
    }

    @Composable
    private fun Page(state: SimulatorState) = Preview { SimulatorUi(state = state, onEvent = {}) }

    // The savings, the pressure and the prices as an answer has them.
    @Composable
    private fun LentPanels() = NivyPreview(timeProvider = SimulatorSample.November9) {
        val ahead = SimulatorSample.Ahead
        fun draws() = Random(SimulatorSample.November9.localDateNow().toEpochDay())
        Column {
            LentWhatIfSavings(checkNotNull(whatIfSavingsShown(ahead, 250.0, "EUR", draws())))
            LentPressure(checkNotNull(pressureShown(ahead, -250.0, "EUR", draws())))
            LentRoom(checkNotNull(roomShown(ahead, price = 1_400.0, floor = 3_000.0, "EUR", draws())))
        }
    }

    // The sheet, changed by what's typed in it as the view model changes it.
    @Composable
    private fun Sheet() = Preview {
        ItemSheetModal(sheet, currency = "EUR", baseCurrency = "EUR") { event ->
            if (event is SimulatorEvent.ChangeDraft) sheet = SimulatorSample.sheet(event.draft)
        }
    }

    @Composable
    private fun Preview(content: @Composable BoxWithConstraintsScope.() -> Unit) {
        NivyPreview(timeProvider = SimulatorSample.November9) {
            // The keypad asks the app for a setting of its own, which a preview doesn't have.
            CompositionLocalProvider(LocalInspectionMode provides true) { content() }
        }
    }

    private companion object {
        val SomeHidden = listOf(
            setOf(AmountGroup.BALANCES),
            setOf(AmountGroup.INCOME),
            setOf(AmountGroup.SPENDING),
            setOf(AmountGroup.BALANCES, AmountGroup.INCOME),
        )
    }
}
