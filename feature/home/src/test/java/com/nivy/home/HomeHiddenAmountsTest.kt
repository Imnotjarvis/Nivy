package com.nivy.home

import androidx.compose.runtime.Composable
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.TransactionType
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.navigation.Screen
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Home with its amounts hidden: none can be read, the eye beside the balance hides and shows them,
 * and what a tap on the balance or on a total opens is the same as while they show.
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
        events shouldBe listOf(HomeEvent.HideAmountsClick, HomeEvent.HideAmountsClick)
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
                    if (it == HomeEvent.HideAmountsClick) AmountPrivacy.hidden = !AmountPrivacy.hidden
                },
            )
        }
    }

    private fun List<String>.amounts() = filter { Amount in it }

    private companion object {
        // What keeps an amount and its code on one line.
        const val NoBreakSpace = '\u00A0'

        val Amount = Regex("""\d[ $NoBreakSpace]EUR""")
    }
}
