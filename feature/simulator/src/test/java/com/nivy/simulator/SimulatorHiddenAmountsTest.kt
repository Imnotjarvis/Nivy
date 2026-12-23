package com.nivy.simulator

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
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
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import kotlin.random.Random

/**
 * What if with its amounts hidden: none can be read on the page, over any range, nor in the sheet that
 * adds it as planned payments, nor in the panels it lends an answer. The sheet that changes an item shows
 * what's typed in it, and hides what's still as it was saved, and what would tell it.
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
        // given
        val ahead = SimulatorSample.Ahead
        fun draws() = Random(SimulatorSample.November9.localDateNow().toEpochDay())
        val savings = checkNotNull(whatIfSavingsShown(ahead, 250.0, "EUR", draws()))
        val pressure = checkNotNull(pressureShown(ahead, -250.0, "EUR", draws()))
        val room = checkNotNull(roomShown(ahead, price = 1_400.0, floor = 3_000.0, "EUR", draws()))

        // when
        val left = amountsLeftOn {
            NivyPreview(timeProvider = SimulatorSample.November9) {
                Column {
                    LentWhatIfSavings(savings)
                    LentPressure(pressure)
                    LentRoom(room)
                }
            }
        }

        // then
        left shouldBe emptySet()
        said shouldNotContain "****"
    }

    @Composable
    private fun Page(state: SimulatorState) = Preview { SimulatorUi(state = state, onEvent = {}) }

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
}
