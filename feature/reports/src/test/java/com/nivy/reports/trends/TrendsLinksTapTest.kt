package com.nivy.reports.trends

import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.nivy.navigation.FigureScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.NavigationRoot
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.PeriodState
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.spending.Figure
import com.nivy.wallet.domain.pure.spending.FigureCategories
import com.nivy.wallet.domain.pure.spending.FigureKind
import com.nivy.wallet.utils.amountAndCode
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.Instant

/** What a tap on Trends' underlined amounts opens, on the sample: a year seen on November 9th, July picked. */
class TrendsLinksTapTest : PageTapTest() {
    private val nav = Navigation().apply { navigateTo(MainScreen) }
    private val detail = TrendsSample.Detail
    private val july = detail.months[TrendsSample.State.selectedIndex]

    // Whose view models the page opened has its own beside: nothing here asks for any.
    private val activity = object : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    @Test
    fun `the month's money in and out open theirs`() {
        tapped("${amountAndCode(july.income, "EUR")} in")
        nav.currentScreen shouldBe inJuly(FigureKind.Income, title = "Income")

        tapped("${amountAndCode(july.expense, "EUR")} out")
        nav.currentScreen shouldBe inJuly(FigureKind.Expenses, title = "Expenses")
    }

    @Test
    fun `a category opens its purchases in the month`() {
        // Only Where it goes has it: it isn't one of the biggest changes.
        val quiet = detail.categories.mapNotNull { it.category }
            .first { category -> detail.changes.none { it.category == category } }
        tapped(quiet.name.value)
        nav.currentScreen shouldBe
            inJuly(FigureKind.Purchases, quiet.name.value, FigureCategories.Only(quiet.id))
    }

    @Test
    fun `the others open every category but those the chart draws on their own`() {
        // given the smallest category drawn with the others
        val last = detail.categories.last()
        val merged = detail.categories.dropLast(1) + last.copy(category = null, other = true)
        val state = TrendsSample.State.copy(detail = detail.copy(categories = merged.toImmutableList()))

        // when
        tapped("Others", state)

        // then
        val drawn = merged.dropLast(1).map { it.category?.id }.toSet()
        nav.currentScreen shouldBe
            inJuly(FigureKind.Purchases, "Others", FigureCategories.AllBut(drawn))
    }

    @Test
    fun `a change opens the last three full months, whichever month is picked`() {
        val shift = detail.changes.first()
        val name = checkNotNull(shift.category).name.value
        // The last that reads it: Biggest changes comes after Where it goes.
        tapped(name)
        nav.currentScreen shouldBe FigureScreen(
            figure = Figure(
                kind = FigureKind.Purchases,
                range = ClosedTimeRange(
                    from = Instant.parse("2026-08-01T00:00:00Z"),
                    to = Instant.parse("2026-10-31T23:59:59.999999999Z"),
                ),
                categories = FigureCategories.Only(shift.category?.id),
            ),
            title = name,
            period = "Aug 1 - Oct 31",
            months = 3,
        )
    }

    @Test
    fun `a month of another year says which, on the chart and on the page it opens`() {
        // when
        val december = detail.months.first()
        tapped("${amountAndCode(december.expense, "EUR")} out", TrendsSample.State.copy(selectedIndex = 0))

        // then: over the money in and out, and over Where it goes
        words.count { it == "In December 2025" } shouldBe 2
        (nav.currentScreen as FigureScreen).period shouldBe "December 2025"
    }

    @Test
    fun `with months from the 25th, the month opened runs from its 25th too`() {
        // when
        tapped("${amountAndCode(july.expense, "EUR")} out", startDay = 25)

        // then
        nav.currentScreen shouldBe FigureScreen(
            figure = Figure(
                kind = FigureKind.Expenses,
                range = ClosedTimeRange(
                    from = Instant.parse("2026-07-25T00:00:00Z"),
                    to = Instant.parse("2026-08-24T23:59:59.999999999Z"),
                ),
            ),
            title = "Expenses",
            period = "Jul 25 - Aug 24",
        )
    }

    private fun inJuly(kind: FigureKind, title: String, categories: FigureCategories = FigureCategories.All) =
        FigureScreen(
            figure = Figure(
                kind = kind,
                range = ClosedTimeRange(
                    from = Instant.parse("2026-07-01T00:00:00Z"),
                    to = Instant.parse("2026-07-31T23:59:59.999999999Z"),
                ),
                categories = categories,
            ),
            title = title,
            period = "July 2026",
        )

    private fun tapped(row: String, state: TrendsState = TrendsSample.State, startDay: Int = 1) {
        val periods = PeriodState(TrendsSample.November9).apply { setStartDayOfMonth(startDay) }
        tapThrough(tap(row), phone = WholePage) {
            NivyPreview(timeProvider = TrendsSample.November9) {
                CompositionLocalProvider(
                    LocalViewModelStoreOwner provides activity,
                    LocalPeriodState provides periods,
                ) {
                    NavigationRoot(nav) {
                        TrendsUi(state = state, onEvent = {})
                    }
                }
            }
        }
    }
}
