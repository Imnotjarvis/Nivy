package com.nivy.transactions

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.nivy.base.model.TransactionType
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.navigation.TransactionsScreen
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewCategory
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/**
 * What a tap on the tiles of totals opens: an account's income and expenses its pie charts, a category's
 * nothing, nor do an investment's.
 */
class TotalsTilesTapTest : PageTapTest() {
    private val restaurants = previewCategory("Restaurants")
    private val anAccount = PageSample.State
    private val aCategory =
        PageSample.State.copy(content = PageSample.Content.copy(account = null, category = restaurants))
    private val unspecified = PageSample.State.copy(content = PageSample.Content.copy(account = null, category = null))
    private val anInvestment = PageSample.State.copy(
        content = PageSample.Content.copy(
            investment = InvestmentData(
                invested = 2_100.0,
                gain = 245.5,
                cash = 150.0,
                transfersIn = 3,
                values = persistentListOf(),
            ),
        ),
    )

    private val page = TransactionsScreen()
    private val nav = Navigation().apply { navigateTo(page) }
    private val activity = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    @Test
    fun `an account's tiles open its pie charts`() {
        on(anAccount, tap("Income"))
        nav.currentScreen shouldBe pieChart(TransactionType.INCOME)

        on(anAccount, tap("Expenses"))
        nav.currentScreen shouldBe pieChart(TransactionType.EXPENSE)
    }

    @Test
    fun `a category's tiles take no tap`() {
        listOf(aCategory, unspecified).forEach { state ->
            on(state, takesNoTap("Income"), takesNoTap("Expenses"))

            // The tiles are there, only to be read.
            words shouldContain "Income"
            words shouldContain "Expenses"
            nav.currentScreen shouldBe page
        }
    }

    @Test
    fun `a category's buttons still add to it`() {
        on(aCategory, tap("Add expense"))
        nav.currentScreen shouldBe EditTransactionScreen(
            initialTransactionId = null,
            type = TransactionType.EXPENSE,
            categoryId = restaurants.id.value,
        )
    }

    @Test
    fun `an investment's tiles take no tap`() {
        on(anInvestment, takesNoTap("Invested"), takesNoTap("Gain"))

        words shouldContain "Invested"
        words shouldContain "Gain"
        nav.currentScreen shouldBe page
    }

    @Test
    fun `an investment's button still transfers more to it`() {
        on(anInvestment, tap("Add transfer"))
        nav.currentScreen shouldBe EditTransactionScreen(
            initialTransactionId = null,
            type = TransactionType.TRANSFER,
            toAccountId = PageSample.Bank.id.value,
        )
    }

    private fun takesNoTap(text: String): () -> Unit = { shouldThrow<NoSuchElementException> { tap(text)() } }

    private fun pieChart(type: TransactionType) = PieChartStatisticScreen(
        type = type,
        accountList = persistentListOf(PageSample.Bank.id.value),
        treatTransfersAsIncomeExpense = false,
    )

    private fun on(state: TransactionsState, vararg steps: () -> Unit) = tapThrough(*steps) {
        NivyPreview(timeProvider = PageSample.Today24) {
            CompositionLocalProvider(LocalViewModelStoreOwner provides activity) {
                NavigationRoot(nav) { BoxWithConstraints { SamplePage(state) } }
            }
        }
    }
}
