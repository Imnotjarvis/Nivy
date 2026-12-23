package com.nivy.balance

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.nivy.balance.detail.MonthDetail
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Category
import com.nivy.navigation.BalanceScreen
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.FigureScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.spending.Figure
import com.nivy.wallet.domain.pure.spending.FigureCategories
import com.nivy.wallet.domain.pure.spending.FigureKind
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** What a tap on the Balance page's underlined amounts opens, on the sample: November 2026 seen on the 9th. */
class BalanceLinksTapTest : PageTapTest() {
    private val nav = Navigation().apply { navigateTo(BalanceScreen) }
    private val detail: MonthDetail = checkNotNull(BalanceSample.State.detail)

    // Whose view models the page opened has its own beside: nothing here asks for any.
    private val activity = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    @Test
    fun `the day picked on Spent each day opens what was spent on it`() {
        // when
        tapped("130.30 EUR spent", BalanceSample.State.copy(picked = LocalDate.of(2026, 11, 5)))

        // then
        words shouldContain "On Nov 5"
        nav.currentScreen shouldBe FigureScreen(
            figure = Figure(
                kind = FigureKind.Purchases,
                range = ClosedTimeRange(
                    from = Instant.parse("2026-11-05T00:00:00Z"),
                    to = Instant.parse("2026-11-05T23:59:59.999999999Z"),
                ),
            ),
            title = "Expenses",
            period = "Nov 5",
        )
    }

    @Test
    fun `the fixed and the flexible costs open theirs, over the month`() {
        tapped("Fixed")
        nav.currentScreen shouldBe month(FigureKind.Fixed, title = "Fixed")

        tapped("Flexible")
        nav.currentScreen shouldBe month(FigureKind.Chosen, title = "Flexible")
    }

    @Test
    fun `a category opens its purchases`() {
        val groceries = category("Groceries")
        tapped("Groceries")
        nav.currentScreen shouldBe
            month(FigureKind.Purchases, title = "Groceries", FigureCategories.Only(groceries.id))
    }

    @Test
    fun `a purchase out of the ordinary opens itself`() {
        val purchase = checkNotNull(detail.unusual).purchases.first()
        tapped(checkNotNull(purchase.title))
        nav.currentScreen shouldBe EditTransactionScreen(
            initialTransactionId = checkNotNull(purchase.id).value,
            type = TransactionType.EXPENSE,
        )
    }

    private fun month(kind: FigureKind, title: String, categories: FigureCategories = FigureCategories.All) =
        FigureScreen(Figure(kind, detail.range, categories), title = title, period = "November 2026")

    private fun category(name: String): Category =
        checkNotNull(detail.habits).categories.firstNotNullOf { change ->
            change.category?.takeIf { it.name.value == name }
        }

    private fun tapped(row: String, state: BalanceState = BalanceSample.State) {
        tapThrough(tap(row)) {
            NivyPreview(timeProvider = BalanceSample.November9) {
                CompositionLocalProvider(LocalViewModelStoreOwner provides activity) {
                    NavigationRoot(nav) {
                        BoxWithConstraints { UI(state = state) }
                    }
                }
            }
        }
    }
}
