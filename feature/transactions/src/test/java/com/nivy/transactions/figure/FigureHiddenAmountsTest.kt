package com.nivy.transactions.figure

import androidx.compose.runtime.Composable
import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
import com.nivy.navigation.FigureScreen
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/**
 * A figure's transactions with the amounts hidden: none can be read in its total, what's under it or a row, and
 * with only some hidden, a figure of the others reads as it was.
 */
class FigureHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `no amount can be read on a figure's page`() {
        listOf(
            FigureSample.Expenses to FigureSample.ExpensesState,
            FigureSample.Average to FigureSample.AverageState,
            FigureSample.Fixed to FigureSample.FixedState,
        ).forEach { (screen, state) ->
            // when
            val left = amountsLeftOn {
                NivyPreview(timeProvider = FigureSample.November9) { FigureUi(screen = screen, state = state) }
            }

            // then
            left shouldBe emptySet()
            said shouldContain "Hidden"
        }
        // the last, with some still planned
        said shouldContainAll listOf("****\u00A0EUR of it is still planned", "**** EUR")
    }

    @Test
    fun `a figure of spending reads whole until spending is hidden`() {
        listOf(
            Triple(FigureSample.Expenses, FigureSample.ExpensesState, "Biggest: Laptop, 1,240.00 EUR"),
            Triple(FigureSample.Average, FigureSample.AverageState, "19.57 EUR a month on average"),
            Triple(FigureSample.Fixed, FigureSample.FixedState, "160.55 EUR of it is still planned"),
        ).forEach { (screen, state, fact) ->
            // when
            val left = amountsLeftOn(hiding = setOf(BALANCES, INCOME)) { Page(screen, state) }

            // then
            left shouldContain fact
            said.filter { "****" in it } shouldBe emptyList()

            amountsLeftOn(hiding = setOf(SPENDING)) { Page(screen, state) } shouldBe emptySet()
        }
    }

    @Test
    fun `a figure of income reads whole until income is hidden`() {
        // when
        val left = amountsLeftOn(hiding = setOf(BALANCES, SPENDING)) { Page(FigureSample.Income, received("Salary")) }

        // then
        left shouldBe setOf("1,710.00 EUR", "Biggest: Salary, 1,650.00 EUR")
        amountsLeftOn(hiding = setOf(INCOME)) { Page(FigureSample.Income, received("Salary")) } shouldBe emptySet()
    }

    @Test
    fun `the biggest hides with balances when it says one`() {
        // given
        val opened = received("Adjust balance", AmountKind.Mixed)

        // then
        amountsLeftOn(hiding = setOf(BALANCES)) { Page(FigureSample.Income, opened) } shouldBe setOf("1,710.00 EUR")
        said shouldContain "Biggest: Adjust balance, ****\u00A0EUR"
    }

    @Composable
    private fun Page(screen: FigureScreen, state: FigureState) =
        NivyPreview(timeProvider = FigureSample.November9) { FigureUi(screen = screen, state = state) }

    // Two payments in, the biggest by this [title].
    private fun received(title: String, kind: AmountKind = AmountKind.Income): FigureState {
        val sample = checkNotNull(FigureSample.ExpensesState.content)
        return FigureSample.ExpensesState.copy(
            content = sample.copy(
                total = 1_710.0,
                count = 2,
                biggest = sample.biggest?.copy(amount = 1_650.0, income = true, title = title),
                biggestKind = kind,
                history = persistentListOf(),
            )
        )
    }
}
