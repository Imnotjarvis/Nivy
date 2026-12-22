package com.nivy.simulator

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.simulator.item.ItemDraft
import com.nivy.simulator.item.EveryModal
import com.nivy.simulator.item.ItemType
import com.nivy.simulator.item.MonthModal
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.pure.simulator.SimulatedMonth
import org.junit.Test
import org.junit.runner.RunWith
import java.time.YearMonth
import java.util.UUID

/**
 * The first car a year ahead, part by part; five years ahead; the add sheet; the empty pages; and
 * two years month by month, months past the cap side by side.
 */
@RunWith(TestParameterInjector::class)
class SimulatorPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    /** How far down, in dp, the page is scrolled for each part: a screenful less a little each. */
    enum class Part(val scrolled: Int) {
        Top(0),
        Second(780),
        Third(1_560),

        // As far as it goes.
        Bottom(100_000),
    }

    /** The sheet as it adds each kind of item, filled in. */
    enum class Adding { Once, Repeating, Financing, Payment }

    @Test
    fun `snapshot the first car a year ahead`(@TestParameter part: Part) {
        page(part.scrolled) { SimulatorUi(state = SimulatorSample.state(), onEvent = {}, scrollState = it) }
    }

    @Test
    fun `snapshot five years ahead, the savings`() {
        page(PageWithoutMonths) {
            SimulatorUi(state = SimulatorSample.state(range = SimulatorRange.FiveYears), onEvent = {}, scrollState = it)
        }
    }

    @Test
    fun `snapshot adding`(@TestParameter adding: Adding) {
        val draft = SimulatorSample.draft()
        val filled = when (adding) {
            Adding.Once -> draft.copy(title = "Winter tyres", amount = 420.0, month = YearMonth.of(2027, 11))
            Adding.Repeating ->
                draft.copy(type = ItemType.Repeating, title = "Car insurance", amount = 480.0, every = 12)
            Adding.Financing -> ItemDraft.of(SimulatorSample.Items.first()).copy(id = null)
            // Its payment typed instead of its rate, with a final payment.
            Adding.Payment -> ItemDraft.of(SimulatorSample.Items.first())
                .copy(id = null, payments = 35, finalPayment = 6_500.0)
                .typingPayment()
        }
        val state = SimulatorSample.state(sheet = SimulatorSample.sheet(filled))
        page(0) { SimulatorUi(state = state, onEvent = {}, scrollState = it) }
    }

    @Test
    fun `snapshot the simulations to choose from`() {
        val state = SimulatorSample.state(choosing = true)
        page(0) { SimulatorUi(state = state, onEvent = {}, scrollState = it) }
    }

    @Test
    fun `snapshot renaming the simulation`() {
        // Without the keyboard: asking for it can crash the test's renderer.
        val state = SimulatorSample.state(naming = Naming(SimulatorSample.Car, autoFocusKeyboard = false))
        page(0) { SimulatorUi(state = state, onEvent = {}, scrollState = it) }
    }

    @Test
    fun `snapshot adding as planned payments`() {
        val state = SimulatorSample.state(plan = SimulatorSample.plan())
        page(0) { SimulatorUi(state = state, onEvent = {}, scrollState = it) }
    }

    @Test
    fun `snapshot the months to pick from`() {
        page(0) {
            SimulatorUi(state = SimulatorSample.state(), onEvent = {}, scrollState = it)
            MonthModal(
                id = PickerId,
                visible = true,
                title = "When",
                selected = YearMonth.of(2027, 3),
                first = YearMonth.of(2026, 12),
                last = YearMonth.of(2031, 11),
                never = false,
                dismiss = {},
            ) {}
        }
    }

    @Test
    fun `snapshot how often`() {
        page(0) {
            SimulatorUi(state = SimulatorSample.state(), onEvent = {}, scrollState = it)
            EveryModal(id = PickerId, visible = true, selected = 12, dismiss = {}) {}
        }
    }

    @Test
    fun `snapshot no simulation yet`() {
        val state = SimulatorSample.state(items = emptyList(), simulation = null)
        page(0) { SimulatorUi(state = state, onEvent = {}, scrollState = it) }
    }

    @Test
    fun `snapshot too little of the past`() {
        // A month of the past, too few to know the months ahead.
        val ahead = SimulatorSample.Ahead.copy(months = null, past = SimulatorSample.Ahead.past.take(1))
        val state = SimulatorSample.state(ahead = ahead)
        page(0) { SimulatorUi(state = state, onEvent = {}, scrollState = it) }
    }

    @Test
    fun `snapshot two years month by month, months past the cap side by side`() {
        // A car bought in the first spring, another the spring after: runs of months past the cap.
        val months = checkNotNull(SimulatorSample.Ahead.months).take(24).mapIndexed { index, month ->
            val spent = when (index) {
                0 -> 1_400.0
                3, 4, 5 -> 3_400.0 + index * 150
                in 14..17 -> 3_300.0
                else -> 150.0
            }
            SimulatedMonth(month, spent = spent, received = 0.0)
        }
        page(0) { PressurePanel(months, selected = 4, items = emptyList(), currency = "EUR", onSelect = {}) }
    }

    private fun page(scrolled: Int, content: @Composable BoxWithConstraintsScope.(ScrollState) -> Unit) {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = SimulatorSample.November9,
            ) {
                val offset = with(LocalDensity.current) { scrolled.dp.roundToPx() }
                content(rememberScrollState(offset))
            }
        }
    }

    private companion object {
        // Down to the savings, which five years ahead come after the items.
        const val PageWithoutMonths = 780

        val PickerId: UUID = UUID(5L, 5L)
    }
}
