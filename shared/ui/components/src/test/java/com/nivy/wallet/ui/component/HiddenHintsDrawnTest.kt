package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.nivy.base.model.AmountGroup
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.colors.incomeGreen
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.ui.component.transaction.transactions
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.assertions.withClue
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.time.LocalDateTime

/**
 * What's drawn and would tell a hidden amount from one that shows: bars beside others, and the color of what's
 * worked out from both. It goes while only some amounts are hidden, and stays with all of them hidden.
 */
class HiddenHintsDrawnTest {
    private lateinit var frame: BufferedImage

    // The colors on the part drawn, as its own surface has them.
    private var green = Color.Unspecified
    private var red = Color.Unspecified
    private var text = Color.Unspecified

    @get:Rule
    val paparazzi = measuringPaparazzi(screenHeight = 1_200) { frame = it }

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
    }

    @Test
    fun `income's bars hidden beside the expenses are left out, and the expenses' take their height and place`() {
        // given: income twice the expenses at most
        val bars = @Composable { Bars(income = listOf(2_000.0, 1_500.0), expenses = listOf(1_000.0, 800.0)) }
        val shown = draw(hiding = null, bars)
        val whole = draw(hiding = AmountGroup.All, bars)

        // when
        val drawn = draw(hiding = setOf(AmountGroup.INCOME), bars)

        // then
        shown.count(green) shouldBeGreaterThan 0
        whole.box(green) shouldBe shown.box(green)
        whole.box(text) shouldBe shown.box(text)
        drawn.count(green) shouldBe 0
        val (across, down) = drawn.box(text)
        down shouldBe shown.box(green).down.first..shown.box(text).down.last
        // In the middle of their slots, where the pairs were.
        across.first + across.last shouldBe shown.box(green).across.first + shown.box(text).across.last
    }

    @Test
    fun `the expenses' bars hidden beside income are left out, and both stay with the balances hidden`() {
        // given
        val bars = @Composable { Bars(income = listOf(1_000.0, 800.0), expenses = listOf(2_000.0, 1_500.0)) }
        val shown = draw(hiding = null, bars)

        // when
        val drawn = draw(hiding = setOf(AmountGroup.SPENDING), bars)
        val balancesHidden = draw(hiding = setOf(AmountGroup.BALANCES), bars)

        // then
        drawn.count(text) shouldBe 0
        drawn.box(green).down.first shouldBe shown.box(text).down.first
        listOf(green, text).forEach { balancesHidden.box(it) shouldBe shown.box(it) }
    }

    @Test
    fun `an investment's gain has its color, unless it's hidden while others show`() {
        listOf(1_170.0 to { green }, -1_170.0 to { red }).forEach { (gain, color) ->
            withClue(gain) {
                colored(color) { Investment(gain) } shouldBe
                    mapOf(null to true, Balances to false, Income to true, Spending to false, All to true)
            }
        }
    }

    @Test
    fun `a day that brought more than it took is green, unless it's hidden while others show`() {
        // given: a day of both, and one of income alone, whose green says only that
        val both = TransactionHistoryDateDivider(Today.toLocalDate(), income = 100.0, expenses = 30.0)
        val salary = TransactionHistoryDateDivider(Today.toLocalDate(), income = 100.0, expenses = 0.0)

        // then
        colored({ green }) { Day(both) } shouldBe
            mapOf(null to true, Balances to true, Income to false, Spending to false, All to true)
        colored({ green }) { Day(salary) } shouldBe
            mapOf(null to true, Balances to true, Income to true, Spending to true, All to true)
    }

    // Whether [part] has [color] in it, with nothing hidden and with each of these.
    private fun colored(color: () -> Color, part: @Composable () -> Unit): Map<Set<AmountGroup>?, Boolean> =
        listOf(null, Balances, Income, Spending, All).associateWith { draw(it, part).count(color()) > 0 }

    private fun draw(hiding: Set<AmountGroup>?, part: @Composable () -> Unit): BufferedImage {
        AmountPrivacy.groups = hiding ?: AmountGroup.All
        AmountPrivacy.hidden = hiding != null
        paparazzi.snapshot { NivyPreview(timeProvider = FixedTimeProvider(Today)) { Box { part() } } }
        return frame
    }

    @Composable
    private fun Bars(income: List<Double>, expenses: List<Double>) {
        ColorsOn(MaterialTheme.colorScheme.surfaceVariant)
        PairedBars(
            income = income,
            expenses = expenses,
            selected = null,
            incomeKind = AmountKind.Income,
            expensesKind = AmountKind.Spending,
        )
    }

    @Composable
    private fun Investment(gain: Double) {
        val tile = MaterialTheme.colorScheme.surfaceVariant
        ColorsOn(tile)
        InvestmentCards(
            currency = "EUR",
            invested = 10_000.0,
            gain = gain,
            cash = 250.0,
            transfersIn = 4,
            tileColor = tile,
            onAddTransfer = {},
            onUpdateValue = {},
        )
    }

    @Composable
    private fun Day(day: TransactionHistoryDateDivider) {
        ColorsOn(MaterialTheme.colorScheme.background)
        LazyColumn(Modifier.fillMaxSize()) {
            transactions(
                baseData = AppBaseData("EUR", persistentListOf(), persistentListOf()),
                upcoming = null,
                overdue = null,
                history = persistentListOf(day),
                emptyStateTitle = "",
                emptyStateText = "",
                shouldShowAccountSpecificColorInTransactions = false,
                onPayOrGet = {},
                setUpcomingExpanded = {},
                setOverdueExpanded = {},
            )
        }
    }

    @Composable
    @ReadOnlyComposable
    private fun ColorsOn(background: Color) {
        green = incomeGreen(background)
        red = expenseRed(background)
        text = MaterialTheme.colorScheme.onSurface
    }

    private companion object {
        val Today: LocalDateTime = LocalDateTime.of(2026, 11, 5, 12, 0)
        val Balances = setOf(AmountGroup.BALANCES)
        val Income = setOf(AmountGroup.INCOME)
        val Spending = setOf(AmountGroup.SPENDING)
        val All = AmountGroup.All
    }
}
