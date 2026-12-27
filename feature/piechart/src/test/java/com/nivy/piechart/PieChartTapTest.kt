package com.nivy.piechart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.nivy.base.model.TransactionType
import com.nivy.navigation.Navigation
import com.nivy.navigation.Screen
import com.nivy.navigation.TransactionsScreen
import com.nivy.navigation.navigation
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.Breakdown
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import io.kotest.matchers.floats.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test

/** What a tap on Expenses does: on a part's row, all across it, on the donut, and on the toggle. */
class PieChartTapTest : FingerTest() {
    private lateinit var nav: Navigation
    private val events = mutableListOf<PieChartStatisticEvent>()

    @Test
    fun `a tap on a category opens its transactions, from the room over its name to that under it`() {
        // given: in the middle of each of the row's sides, 1 dp in, and in its own
        val places = listOf(Rect::topCenter, Rect::centerLeft, Rect::center, Rect::centerRight, Rect::bottomCenter)

        places.forEach { place ->
            // when
            var row = Rect.Zero
            val opened = open(PieChartSample.State) {
                row = row("Eating out", share = "30.4%", next = "Transport")
                place.get(row.deflate(PxPerDp))
            }

            // then
            opened shouldBe TransactionsScreen(categoryId = PieChartSample.EatingOut.id.value)
            row.height shouldBeGreaterThanOrEqual 48 * PxPerDp
        }
    }

    @Test
    fun `each category opens its own`() {
        listOf(PieChartSample.Bills, PieChartSample.Groceries, PieChartSample.Transport).forEach { category ->
            // when
            val opened = open(PieChartSample.State) { part(category.name.value).center }

            // then
            opened shouldBe TransactionsScreen(categoryId = category.id.value)
        }
    }

    @Test
    fun `Unspecified opens those without a category the page was given, in its accounts`() {
        // given: a page of a report's transactions
        val gift = previewTransaction(TransactionType.EXPENSE, PieChartSample.Cash, 45.0)
        val accounts = persistentListOf(PieChartSample.Cash.id.value)
        val state = PieChartSample.State.copy(
            categoryAmounts = persistentListOf(
                CategoryAmount(category = PieChartSample.Groceries, amount = 520.0),
                CategoryAmount(
                    category = null,
                    amount = 45.0,
                    associatedTransactions = listOf(gift),
                    isCategoryUnspecified = true,
                ),
            ),
            accountIdFilterList = accounts,
            showCloseButtonOnly = true,
        )

        // when
        val opened = open(state) { part("Unspecified").center }

        // then
        opened shouldBe TransactionsScreen(
            unspecifiedCategory = true,
            accountIdFilterList = accounts,
            transactions = listOf(gift),
            withoutPeriod = true,
        )
    }

    @Test
    fun `an account's transfers open without a period from a report, and in the month from its own expenses`() {
        // given
        val toCard = previewTransaction(
            type = TransactionType.TRANSFER,
            account = PieChartSample.Cash,
            amount = 45.0,
            toAccount = PieChartSample.CreditCard,
        )
        val transfers = previewCategory("Account transfers")
        val month = PieChartSample.State.copy(
            categoryAmounts = persistentListOf(
                CategoryAmount(category = PieChartSample.Groceries, amount = 520.0),
                CategoryAmount(transfers, 45.0, listOf(toCard), isCategoryUnspecified = true),
            ),
        )

        listOf(month, month.copy(showCloseButtonOnly = true)).forEach { state ->
            // when
            val opened = open(state) { part("Account transfers").center }

            // then
            opened shouldBe TransactionsScreen(
                categoryId = transfers.id.value,
                unspecifiedCategory = true,
                transactions = listOf(toCard),
                withoutPeriod = state.showCloseButtonOnly,
            )
        }
    }

    @Test
    fun `a tap on an account opens its page`() {
        // when
        val opened = open(PieChartSample.State.copy(breakdown = Breakdown.Accounts)) { part("Credit Card").center }

        // then
        opened shouldBe TransactionsScreen(accountId = PieChartSample.CreditCard.id.value)
    }

    @Test
    fun `a tap on Accounts splits the total by account`() {
        // when
        open(PieChartSample.State) { part("Accounts").center }

        // then
        events shouldBe listOf(PieChartStatisticEvent.OnBreakdownSelected(Breakdown.Accounts))
    }

    @Test
    fun `a slice picked shows until another month's donut comes`() {
        // when
        val picked = pickThenShow(PieChartSample.State.copy(period = October, contentPeriod = October))

        // then
        picked shouldBe listOf(true, false)
        nav.currentScreen shouldBe null
    }

    @Test
    fun `a slice picked is let go of as the total splits by account`() {
        // when: on the last of the four categories, and there are three accounts
        val picked = pickThenShow(PieChartSample.State.copy(breakdown = Breakdown.Accounts))

        // then
        picked shouldBe listOf(true, false)
    }

    @Test
    fun `a slice picked stays as what the month has changes, as with Undo`() {
        // given: the groceries paid back, so that Bills is the third of three
        val withoutGroceries = PieChartSample.State.categoryAmounts.drop(1).toImmutableList()

        // when: on Bills
        var selected = false
        val picked = pickThenShow(PieChartSample.State.copy(categoryAmounts = withoutGroceries)) {
            selected = isSelected("Bills")
        }

        // then
        picked shouldBe listOf(true, true)
        selected shouldBe true
    }

    @Test
    fun `an account picked is let go of once it paid nothing`() {
        // given
        val byAccount = PieChartSample.State.copy(breakdown = Breakdown.Accounts)

        // when: on the last of the three accounts, and its only expense is moved to the first
        val movedToAnother = byAccount.accountAmounts.dropLast(1).toImmutableList()
        val picked = pickThenShow(byAccount.copy(accountAmounts = movedToAnother), from = byAccount)

        // then
        picked shouldBe listOf(true, false)
    }

    // Whether a slice is picked, after a tap on the last one of [from], left of the top, and then as
    // [next] takes its place, and what else the test looks at [after] that.
    private fun pickThenShow(
        next: PieChartStatisticState,
        from: PieChartStatisticState = PieChartSample.State,
        after: () -> Unit = {},
    ): List<Boolean> {
        var shown by mutableStateOf(from)
        val picked = mutableListOf<Boolean>()
        touches({ Page(shown) }) {
            touch(listOf(part("pie_chart").at(across = 0.39f, down = 0.16f)))
            rest()
            picked += showsAll()
            shown = next
            rest()
            picked += showsAll()
            after()
        }
        return picked
    }

    // Whether "Show all" is on the page, as it is while a slice is picked.
    private fun showsAll(): Boolean = runCatching { part("Show all") }.isSuccess

    // The screen a tap at [point] opens from the page, once that's at rest.
    private fun open(state: PieChartStatisticState, point: () -> Offset): Screen? {
        touch({ Page(state) }) { listOf(point()) }
        return nav.currentScreen
    }

    // All of the row of [name], down to the one of [next], as tall: what answers a tap reaches 8 dp off
    // its dot, 18 dp before the name, and its share.
    private fun row(name: String, share: String, next: String): Rect {
        val start = part(name)
        val half = (part(next).center.y - start.center.y) / 2
        return Rect(
            left = start.left - 26 * PxPerDp,
            top = start.center.y - half,
            right = part(share).right + 8 * PxPerDp,
            bottom = start.center.y + half,
        )
    }

    @Composable
    private fun Page(state: PieChartStatisticState) {
        NivyPreview(timeProvider = PieChartSample.November9) {
            nav = navigation()
            UI(state = state, onEvent = { events += it })
        }
    }

    private companion object {
        // The phone's the finger touches.
        const val PxPerDp = 2f

        val October = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
    }
}
