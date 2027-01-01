package com.nivy.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.MediumWhite
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.transactions.insights.LentSample
import com.nivy.transactions.investment.GraphDates
import com.nivy.transactions.investment.GraphSample
import com.nivy.transactions.investment.GraphSample.entries
import com.nivy.transactions.investment.HistorySample.history
import com.nivy.transactions.investment.HistorySample.move
import com.nivy.transactions.investment.ValueGraphPanel
import com.nivy.transactions.investment.ValueGraphPlot
import com.nivy.transactions.investment.ValueHistory
import com.nivy.transactions.investment.ValueRange.ThreeMonths
import com.nivy.transactions.investment.YearsSample
import com.nivy.transactions.investment.over
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.component.ShadeAlpha
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.assertions.withClue
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.util.UUID

/**
 * What an account's and a category's page draw while amounts are hidden, their charts and their signs: with all of
 * them, what they always do, and with only some, nothing that tells a hidden one from those that show.
 */
class HiddenHintsTest {
    private lateinit var frame: BufferedImage

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
    }

    @Test
    fun `the days below zero are red, on the strip and along the list, but while only some amounts are hidden`() {
        val panel: @Composable () -> Unit = {
            NextDaysPanel(LentSample.BelowToday, held = null, onHold = {}, open = true, onOpenChange = {})
        }
        val red = expenseRed(Color.White)
        val shown = count(red, hiding = null, content = panel)

        shown shouldBeGreaterThan 0
        eachSome { hiding -> count(red, hiding, content = panel) shouldBe 0 }
        // The amounts in red are asterisks then.
        count(red, AmountGroup.All) { DayStrip(daysAhead(LentSample.BelowToday)) } shouldBe
            count(red, hiding = null) { DayStrip(daysAhead(LentSample.BelowToday)) }
    }

    @Test
    fun `an investment's value is over the money invested, but while only some amounts are hidden`() {
        val lines: @Composable () -> Unit = {
            ValueLines(
                values = LentSample.BrokerMonths.map { it.value },
                invested = LentSample.BrokerMonths.map { it.invested },
                months = {},
            )
        }
        val shown = count(Gray, hiding = null, OnTheLines, lines)

        shown shouldBeGreaterThan 0
        count(Gray, AmountGroup.All, OnTheLines, lines) shouldBe shown
        eachSome { hiding -> count(Gray, hiding, content = lines) shouldBe 0 }

        // Beside them are the names of the amounts they're at, hidden with the rest.
        count(Gray, hiding = null, BesideThem, lines) shouldBeGreaterThan 0
        count(Gray, AmountGroup.All, BesideThem, lines) shouldBe 0
    }

    @Test
    fun `an investment's graph is over the money invested, and shaded, but for its names while all is hidden`() {
        listOf(incomeGreen(MediumWhite), expenseRed(MediumWhite))
            // As light as over the panel.
            .map { it.copy(alpha = ShadeAlpha).compositeOver(MediumWhite) }
            .plus(Gray)
            .forEach { color ->
                val shown = count(color, hiding = null, OnTheLines, GraphAlone)

                shown shouldBeGreaterThan 0
                count(color, AmountGroup.All, OnTheLines, GraphAlone) shouldBe shown
            }
        count(Gray, hiding = null, BesideThem, GraphAlone) shouldBeGreaterThan 0
        count(Gray, AmountGroup.All, BesideThem, GraphAlone) shouldBe 0
    }

    @Test
    fun `whatever was put in, and whatever moved, an investment's graph is the same while only some is hidden`() {
        // given: at a loss; at a gain, with 4,000 less put in; and with a large transfer, and one since the last update
        val losing = GraphSample.Losing
        val gaining = losing.higher(by = -4_000.0).copy(updates = losing.updates)
        val moving = losing.run { history(moves + move("2026-10-25", 3_000.0) + move("2026-11-23", -500.0), updates) }

        listOf(gaining, moving).forEach { other ->
            // then
            eachSome { hiding ->
                (drawn(hiding) { Graph(losing) } == drawn(hiding) { Graph(other) }) shouldBe true
            }
            (drawn(hiding = null) { Graph(losing) } == drawn(hiding = null) { Graph(other) }) shouldBe false
        }
    }

    @Test
    fun `whatever an update gained, and whatever moved, its row looks the same while only some amounts are hidden`() {
        // given: 73.15 more gained and 450 moved in, or both the other way
        val gained = YearsSample.FiveUpdates.entries()[3]
        val lost = gained.copy(change = -gained.change, moved = -gained.moved)
        fun row(entry: ValueEntry, hiding: Set<AmountGroup>?) = drawn(hiding) { ValueEntryRow(entry, "EUR") {} }

        // then
        eachSome { hiding -> (row(gained, hiding) == row(lost, hiding)) shouldBe true }
        (row(gained, hiding = null) == row(lost, hiding = null)) shouldBe false
    }

    @Test
    fun `an investment's value is drawn the same 400 higher, but where the lines it's over may be seen`() {
        // given: on its page, and in an answer
        val months = LentSample.BrokerMonths
        val onItsPage: @Composable (Double) -> Unit = { higher -> Graph(GraphSample.Losing.higher(by = higher)) }
        val inAnAnswer: @Composable (Double) -> Unit = { higher ->
            ValueLines(months.map { it.value + higher }, months.map { it.invested + higher }, months = {})
        }

        listOf(onItsPage, inAnAnswer).forEach { chart ->
            fun chart(higher: Double, hiding: Set<AmountGroup>?) = drawn(hiding) { chart(higher) }

            // then: beside a balance that shows, the round amounts would tell the others
            eachSome { hiding -> (chart(higher = 0.0, hiding) == chart(higher = 400.0, hiding)) shouldBe true }
            (chart(higher = 0.0, hiding = null) == chart(higher = 400.0, hiding = null)) shouldBe false
        }
    }

    @Test
    fun `of an account's income and expenses, the one hidden isn't drawn beside the other`() {
        val green = incomeGreen(Color.White)
        val chart: @Composable () -> Unit = {
            PeriodChartPanel(
                chart = PageSample.AccountChart,
                period = PageSample.November,
                currency = "EUR",
                expanded = true,
                onExpandedChange = {},
            )
        }

        count(green, setOf(INCOME), content = chart) shouldBe 0
        listOf(null, AmountGroup.All, setOf(BALANCES), setOf(SPENDING), setOf(INCOME, SPENDING)).forEach { hiding ->
            withClue(hiding) { count(green, hiding, content = chart) shouldBeGreaterThan 0 }
        }
    }

    @Test
    fun `a category's page looks the same whether more came in or went out, once either is hidden`() {
        // given
        val category = previewCategory("Freelance", id = UUID(0, 50))
        fun page(income: Double, hiding: Set<AmountGroup>): List<Int> {
            val state = PageSample.State.copy(
                content = PageSample.Content.copy(
                    account = null,
                    category = category,
                    balance = income - 450.0,
                    income = income,
                    expenses = 450.0,
                    chart = null,
                ),
            )
            draw(hiding) { SamplePage(state) }
            return pixels()
        }

        // then
        (page(income = 100.0, setOf(INCOME)) == page(income = 900.0, setOf(INCOME))) shouldBe true
        // The figure's minus and plus.
        (page(income = 100.0, AmountGroup.All) == page(income = 900.0, AmountGroup.All)) shouldBe false
    }

    // As if as much more had been put in with the first of its moves.
    private fun ValueHistory.higher(by: Double) = history(
        moves = listOf(moves.first().run { copy(amount = amount + by) }) + moves.drop(1),
        updates = updates.map { it.copy(value = it.value + by) },
    )

    // Three months of it, as its page has them.
    @Composable
    private fun Graph(account: ValueHistory) =
        ValueGraphPanel(account, yearly = null, "EUR", picked = ThreeMonths, onPick = {}, onPickDates = {})

    private fun eachSome(check: (Set<AmountGroup>) -> Unit) =
        listOf(setOf(BALANCES), setOf(INCOME), setOf(SPENDING), setOf(BALANCES, INCOME)).forEach { hiding ->
            withClue(hiding) { check(hiding) }
        }

    // How many pixels of [color] the [content] has with these amounts hidden, none of them without any: in all
    // of the frame, or in the part [across] it.
    private fun count(
        color: Color,
        hiding: Set<AmountGroup>?,
        across: ClosedFloatingPointRange<Float> = 0f..1f,
        content: @Composable () -> Unit,
    ): Int {
        draw(hiding) { Column { content() } }
        return pixels().withIndex().count { (index, pixel) ->
            (index % frame.width).toFloat() / frame.width in across && colorDistance(pixel, color.toArgb()) < Same
        }
    }

    private fun draw(hiding: Set<AmountGroup>?, content: @Composable BoxWithConstraintsScope.() -> Unit) {
        AmountPrivacy.hidden = hiding != null
        AmountPrivacy.groups = hiding ?: AmountGroup.All
        paparazzi.snapshot { NivyPreview(timeProvider = LentSample.Asked, content = content) }
    }

    private fun drawn(hiding: Set<AmountGroup>?, content: @Composable () -> Unit): List<Int> {
        draw(hiding) { content() }
        return pixels()
    }

    private fun pixels(): List<Int> = frame.getRGB(0, 0, frame.width, frame.height, null, 0, frame.width).asList()

    private companion object {
        const val Same = 30

        // Three months that gained, then lost, on the panel's color.
        val GraphAlone: @Composable () -> Unit = {
            Box(Modifier.background(MediumWhite)) {
                ValueGraphPlot(
                    graph = GraphSample.Losing.over(ThreeMonths).graph,
                    dates = GraphDates(persistentListOf(), ends = false),
                    held = null,
                    onHold = {},
                )
            }
        }

        // Where the value's lines are in a frame, and the names on their right, "8,000" or "12,000" the longest.
        val OnTheLines = 0f..0.85f
        val BesideThem = 0.9f..1f
    }
}
