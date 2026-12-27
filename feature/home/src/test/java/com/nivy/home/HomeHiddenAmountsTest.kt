package com.nivy.home

import androidx.compose.runtime.Composable
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.TransactionType
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.navigation.Screen
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Home with its amounts hidden: none can be read, or, with only some of them hidden, just the others;
 * the eye beside the balance hides and shows them, and what a tap on the balance or on a total opens is
 * the same as while they show.
 */
@RunWith(TestParameterInjector::class)
class HomeHiddenAmountsTest : HiddenAmountsTest() {
    private val navigation = Navigation()
    private val events = mutableListOf<HomeEvent>()

    // Overdue's rows shown as Upcoming's are.
    private val home = FullHome.copy(overdue = FullHome.overdue.copy(expanded = true))

    @Test
    fun `no amount can be read on Home, its rows full or compact`(@TestParameter compact: Boolean) {
        // when
        val left = amountsLeftOn { Home(home.copy(compactTransactions = compact)) }

        // then: the signs, the codes and the titles stay
        left shouldBe emptySet()
        said shouldContainAll listOf(
            "Hidden",
            "**** EUR",
            "Cashflow: +****${NoBreakSpace}EUR",
            "Left a day: ****${NoBreakSpace}EUR",
            "-**** EUR",
            "+**** EUR",
            "January salary",
        )
    }

    @Test
    fun `with only the balances hidden, all that came in and went out can be read`() {
        // when
        val left = amountsLeftOn(hiding = setOf(AmountGroup.BALANCES)) { Home(home) }

        // then
        left shouldBe Income + Spending + setOf("Cashflow: +1,212.35 EUR", "Left a day: 34.72 EUR")
    }

    @Test
    fun `with the income hidden, what's left of it hides too, without the sign that would tell it`() {
        // when
        val left = amountsLeftOn(hiding = setOf(AmountGroup.INCOME)) { Home(home) }

        // then
        left shouldBe Spending + Balance
        said shouldContainAll FlowHidden + "+**** EUR"
    }

    @Test
    fun `with the spending hidden, the income and the balance can be read`() {
        // when
        val left = amountsLeftOn(hiding = setOf(AmountGroup.SPENDING)) { Home(home) }

        // then
        left shouldBe Income + Balance
        said shouldContainAll FlowHidden + "-**** EUR"
    }

    @Test
    fun `with the balances and the income hidden, only the spending can be read`() {
        // when
        val left = amountsLeftOn(hiding = setOf(AmountGroup.BALANCES, AmountGroup.INCOME)) { Home(home) }

        // then
        left shouldBe Spending
        said shouldContainAll FlowHidden + "Hidden"
    }

    @Test
    fun `over all time, the totals tell the balance and hide with it`() {
        // given: the balance is what came in less what went out
        val allTime = home.copy(period = TimePeriod.allTime(FullHomeDay), leftADay = null)

        // when
        val left = amountsLeftOn(hiding = setOf(AmountGroup.BALANCES)) { Home(allTime) }

        // then: the rows and the days' totals stay
        left shouldBe Income - "2,400.00 EUR" + Spending - "1,187.65 EUR"
        said shouldContain FlowHidden.first()
    }

    @Test
    fun `in the month an account was added, an income that's only its balance hides with it`() {
        // given
        val firstMonth = home.copy(stats = home.stats.copy(incomeKind = AmountKind.Mixed))

        // when
        val left = amountsLeftOn(hiding = setOf(AmountGroup.BALANCES)) { Home(firstMonth) }

        // then
        left shouldBe Income - "2,400.00 EUR" + Spending
        said shouldContainAll FlowHidden
    }

    @Test
    fun `the eye hides every amount, and shows them all again`() {
        // given
        val frames = mutableListOf<List<String>>()

        // when
        tapThrough(
            { frames += said },
            tapNamed("Hide amounts"),
            { frames += said },
            tapNamed("Show amounts"),
            phone = phoneAt2x(height = 8_000),
        ) {
            Home(home)
        }

        // then
        val (before, hidden) = frames
        before.amounts() shouldContainAll listOf("4,812.35 EUR", "2,400.00 EUR", "1,187.65 EUR", "-42.50 EUR")
        hidden.amounts().shouldBeEmpty()
        hidden shouldContain "Show amounts"
        said shouldBe before
        events shouldBe listOf(HomeEvent.HideAmounts(true), HomeEvent.HideAmounts(false))
    }

    @Test
    fun `a tap on the balance or a total opens its page, its amount hidden or not`(@TestParameter hidden: Boolean) {
        // given
        val opened = mutableListOf<Screen?>()

        // when
        tapThrough(
            { AmountPrivacy.hidden = hidden },
            if (hidden) tapNamed("Hidden") else tap("4,812.35 EUR"),
            tap("Income"),
            { opened += navigation.currentScreen },
            tap("Expenses"),
            { opened += navigation.currentScreen },
        ) {
            Home(home)
        }

        // then: the balance's page is the view model's to choose
        events shouldBe listOf(HomeEvent.BalanceClick)
        opened shouldBe listOf(
            PieChartStatisticScreen(type = TransactionType.INCOME),
            PieChartStatisticScreen(type = TransactionType.EXPENSE),
        )
        AmountPrivacy.hidden shouldBe hidden
    }

    // The eye hides and shows the amounts as the app's view models do with what it saves.
    @Composable
    private fun Home(state: HomeState) = NivyPreview(timeProvider = FullHomeDay) {
        val box = this
        NavigationRoot(navigation) {
            box.HomeUi(
                uiState = state,
                onEvent = {
                    events += it
                    if (it is HomeEvent.HideAmounts) AmountPrivacy.hidden = it.hide
                },
            )
        }
    }

    private fun List<String>.amounts() = filter { Amount in it }

    private companion object {
        // What keeps an amount and its code on one line.
        const val NoBreakSpace = '\u00A0'

        val Amount = Regex("""\d[ $NoBreakSpace]EUR""")

        // What Home says of each group, in its totals, its sections, its days and its rows.
        val Balance = setOf("4,812.35 EUR")
        val Income = setOf("2,400.00 EUR", "120.00 EUR", "+120.00 EUR", "+2,400.00 EUR")
        val Spending = setOf(
            "1,187.65 EUR",
            "45.00 EUR",
            "-45.00 EUR",
            "9.99 EUR",
            "-9.99 EUR",
            "-56.50 EUR",
            "-42.50 EUR",
            "-14.00 EUR",
            "300.00 EUR",
        )

        // What the month comes to while its income or its spending is hidden.
        val FlowHidden = listOf("Cashflow: ****${NoBreakSpace}EUR", "Left a day: ****${NoBreakSpace}EUR")
    }
}
