package com.nivy.budgets.page

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.nivy.base.model.IntervalType
import com.nivy.budgets.BudgetModalData
import com.nivy.navigation.BudgetPage
import com.nivy.navigation.Navigation
import com.nivy.navigation.TransactionsScreen
import com.nivy.navigation.navigation
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.Breakdown
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * What a tap on a budget's page does: on its pencil, its month's ×, and what the budget splits into; and
 * what the page reads as its month changes.
 */
class OneBudgetTapTest : PageTapTest() {
    private lateinit var nav: Navigation
    private lateinit var root: RootForTest
    private var shown by mutableStateOf(BudgetPageState(period = month(11)))
    private val events = mutableListOf<BudgetPageEvent>()

    @Test
    fun `the pencil opens the budget's dialog, which saves it`() {
        // when
        show(loadedPage(), tapNamed("Edit budget"), tap("Save"))

        // then
        read.any { "Edit budget" in it } shouldBe true
        events shouldBe
            listOf(BudgetPageEvent.OnEdit, BudgetPageEvent.OnSave(foodBudget()), BudgetPageEvent.OnDismissDialog)
    }

    @Test
    fun `off this month, its × asks for it again`() {
        // when
        show(loadedPage(period = month(9)), tapNamed("This month"))

        // then
        events shouldBe listOf(BudgetPageEvent.OnSetPeriod(month(11)))
    }

    @Test
    fun `a category opens its expenses of the budget in the period`() {
        // given
        val state = loadedPage()

        // when: on its row, read whole, not on its expenses'
        show(state, tap("67.3%"))

        // then
        val groceries = Food.filter { it.category == Groceries.id && it.time >= startOf("2026-11-01") }
        nav.currentScreen shouldBe TransactionsScreen(
            categoryId = Groceries.id.value,
            unspecifiedCategory = false,
            // The budget counts every account, and so does the month before, which that page compares it with.
            accountIdFilterList = emptyList(),
            transactions = groceries,
            budgetPage = BudgetPage(foodBudget(), state.content.shouldNotBeNull().range),
        )
    }

    @Test
    fun `a category of a budget with accounts of its own counts those, whichever paid in the period`() {
        // given: groceries paid with the card alone this month
        val state = loadedPage(budget = foodBudget().copy(accounts = listOf(Card.id, Cash.id)))

        // when
        show(state, tap("67.3%"))

        // then
        val opened = nav.currentScreen as TransactionsScreen
        opened.accountIdFilterList shouldBe listOf(Card.id.value, Cash.id.value)
    }

    @Test
    fun `what has no category opens as such`() {
        // given: a budget for all spending
        val gift = spent("2026-11-04", 45.0, category = null, title = "Gift")
        val state = loadedPage(Food + gift, budget = foodBudget().copy(categories = emptyList()))

        // when
        show(state, tap("Unspecified"))

        // then
        val opened = nav.currentScreen as TransactionsScreen
        opened.categoryId shouldBe null
        opened.unspecifiedCategory shouldBe true
        opened.transactions shouldBe listOf(gift)
    }

    @Test
    fun `an account opens what it paid of the budget`() {
        // given
        val state = loadedPage(PaidFromTwo, breakdown = Breakdown.Accounts)

        // when: on its row, read whole, not on its expenses'
        show(state, tap("30.5%"))

        // then
        nav.currentScreen shouldBe TransactionsScreen(
            accountId = Cash.id.value,
            budgetPage = BudgetPage(foodBudget(), state.content.shouldNotBeNull().range),
        )
    }

    @Test
    fun `the toggle splits it by account`() {
        // when
        show(loadedPage(PaidFromTwo), tap("Accounts"))

        // then
        events shouldBe listOf(BudgetPageEvent.OnBreakdown(Breakdown.Accounts))
        words shouldContain "Paid from"
    }

    @Test
    fun `another month's name shows at once, over what the page shows until its own content is there`() {
        // given
        val october = loadedPage(period = month(10))
        val atEachStep = mutableListOf<List<String>>()

        // when: October is picked, and then its content comes
        show(
            loadedPage(),
            { shown = october.copy(content = null) },
            { atEachStep += words },
            { shown = october },
        )

        // then
        atEachStep.single().let {
            it shouldContain "October"
            it shouldContain "81.60 EUR left"
        }
        words shouldContain "44.40 EUR left"
        words shouldNotContain "81.60 EUR left"
        // October's own figures are never beside November's.
        read.none { "44.40 EUR left" in it && "81.60 EUR left" in it } shouldBe true
    }

    @Test
    fun `all time goes by its name, on the bar and where nothing was spent, and the last N by their dates`() {
        // when: with rent alone, no food
        show(loadedPage(listOf(spent("2026-09-03", 700.0, Rent, "Rent")), TimePeriod.allTime(November12)))

        // then
        words shouldContain "All time"
        words.any { "Nothing spent in this budget in all time" in it } shouldBe true

        // when
        val months = LastNTimeRange(periodN = 2, periodType = IntervalType.MONTH)
        show(loadedPage(listOf(spent("2026-09-03", 700.0, Rent, "Rent")), TimePeriod(lastNRange = months)))

        // then
        words.any { "Nothing spent in this budget in Sep 12 - Nov 30" in it } shouldBe true
    }

    @Test
    fun `TalkBack stays on the toggle as another month's content comes`() {
        // given: both months paid from two accounts
        val expenses = PaidFromTwo + spent("2026-10-17", 130.0, EatingOut, "Dinner", account = Cash)
        val october = loadedPage(expenses, period = month(10))
        val atEachStep = mutableListOf<Int>()

        // when
        show(
            loadedPage(expenses),
            { atEachStep += idOf("Accounts") },
            { shown = october },
            { atEachStep += idOf("Accounts") },
        )

        // then: it keeps to what it's on by its id
        words shouldContain "85.60 EUR over"
        atEachStep.toSet() shouldHaveSize 1
    }

    // What TalkBack knows the one that reads [text] by.
    private fun idOf(text: String): Int = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
        .single { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } }.id

    // The page as [state], all of it in view, its events done as the view model does them.
    private fun show(state: BudgetPageState, vararg steps: () -> Unit) {
        shown = state
        tapThrough(*steps, phone = phoneAt2x(height = 3600)) {
            OnNovember12 {
                nav = navigation()
                root = LocalView.current as RootForTest
                UI(
                    state = shown,
                    onEvent = { event ->
                        events += event
                        shown = shown.after(event)
                    },
                )
            }
        }
    }

    private fun BudgetPageState.after(event: BudgetPageEvent): BudgetPageState = when (event) {
        is BudgetPageEvent.OnEdit -> copy(
            budgetModalData = BudgetModalData(
                budget = budget,
                baseCurrency = "EUR",
                categories = listOf(Groceries, EatingOut),
                accounts = listOf(Card, Cash),
                autoFocusKeyboard = false,
            )
        )
        is BudgetPageEvent.OnDismissDialog -> copy(budgetModalData = null)
        is BudgetPageEvent.OnBreakdown -> copy(breakdown = event.breakdown)
        else -> this
    }
}
