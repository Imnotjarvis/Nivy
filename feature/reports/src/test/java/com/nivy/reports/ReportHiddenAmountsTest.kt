package com.nivy.reports

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Palette
import com.nivy.domain.usecase.account.AdjustAccountBalanceUseCase.Companion.AdjustTitle
import com.nivy.report.ReportSample
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.transaction.expenses
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test

/**
 * Reports with its amounts hidden: none can be read on the page, the scope's bounds among them, nor in its
 * filter's sheet, except one just typed there; or, with only some of them hidden, just the others can.
 */
class ReportHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `no amount can be read on a report, with transfers or without`() {
        listOf(ReportSample.Results, ReportSample.WithTransfer, ReportSample.TransfersCounted).forEach { state ->
            // when
            val left = amountsLeftOn { Page(state) }

            // then
            left shouldBe emptySet()
        }
    }

    @Test
    fun `with only the balances hidden, all of a month's report can be read`() {
        // when
        val left = amountsLeftOn(hiding = setOf(AmountGroup.BALANCES)) { Page(ReportSample.WithTransfer) }

        // then
        left shouldBe Income + Spending + "+854.74 EUR" + Flow
    }

    @Test
    fun `with the income hidden, what's left of it hides too, and only the spending can be read`() {
        listOf(setOf(AmountGroup.INCOME), setOf(AmountGroup.BALANCES, AmountGroup.INCOME)).forEach { hiding ->
            // when
            val left = amountsLeftOn(hiding = hiding) { Page(ReportSample.WithTransfer) }

            // then
            left shouldBe Spending + SplitExpenses
            said shouldContain "Hidden"
        }
    }

    @Test
    fun `with the spending hidden, only the income can be read`() {
        // when
        val left = amountsLeftOn(hiding = setOf(AmountGroup.SPENDING)) { Page(ReportSample.WithTransfer) }

        // then
        left shouldBe Income + "0.00 EUR in"
        said shouldContainAll listOf("Hidden", "Including **** EUR transferred out")
    }

    @Test
    fun `with the income hidden, by month only the spending can be read`() {
        amountsLeftOn(tap("By month"), hiding = setOf(AmountGroup.INCOME)) { Page(ReportSample.WithTransfer) } shouldBe
            Spending + SplitExpenses + "1,200.00 EUR out"
    }

    @Test
    fun `a month whose income was what an account held hides it with the balances`() {
        // given: 500.00 EUR of it in December, the month that's picked
        val (october, november, december) = ReportSample.OneCategory.charts.months
        val added = december.copy(
            sums = december.sums.copy(income = 500.0.toBigDecimal()),
            incomeKind = AmountKind.Mixed,
        )
        val charts = ReportSample.OneCategory.charts.copy(months = persistentListOf(october, november, added))

        // when
        amountsLeftOn(hiding = setOf(AmountGroup.BALANCES)) { Page(ReportSample.OneCategory.copy(charts = charts)) }

        // then
        said shouldContainAll listOf("In December", "**** EUR in", "86.40 EUR out")
    }

    @Test
    fun `an adjusted balance hides with the balances in the charts too`() {
        // given: 300.00 EUR less in an account, without a category, or all that came in
        val quarter = ReportSample.WithTransfer
        val less = quarter.copy(
            transactions = (quarter.transactions + adjustment(TransactionType.EXPENSE, 300.0)).toImmutableList(),
        )
        val one = ReportSample.OneCategory
        val held = one.copy(
            transactions = (expenses(one.transactions) + adjustment(TransactionType.INCOME, 18.2)).toImmutableList(),
        )

        // then: where it went isn't drawn, as what the others took would tell it
        amountsLeftOn(hiding = setOf(AmountGroup.BALANCES)) { Page(less) }.none { "splits into" in it } shouldBe true
        // and the income has no bars, nor a key to them: only its total is named
        amountsLeftOn(hiding = setOf(AmountGroup.BALANCES)) { Page(held) }
        said.count { it == "Income" } shouldBe 1
    }

    @Test
    fun `with nothing on one side, the cash flow hides as the other does`() {
        // given: only money out, or only money in
        val spent = ReportSample.Narrowed
        val received = spent.copy(balance = 2_500.0, income = 2_500.0, expenses = 0.0)

        // then
        cashFlow(spent, hiding = AmountGroup.INCOME) shouldBe "-1,200.00 EUR"
        cashFlow(spent, hiding = AmountGroup.SPENDING) shouldBe "Hidden"
        cashFlow(received, hiding = AmountGroup.SPENDING) shouldBe "+2,500.00 EUR"
        cashFlow(received, hiding = AmountGroup.INCOME) shouldBe "Hidden"
    }

    @Test
    fun `with transfers in it, or nothing but a balance adjusted, it hides with any that's in it`() {
        // given: the rent alone, with 300.00 EUR transferred out, or as an adjustment
        val withTransfer = ReportSample.Narrowed.copy(balance = -1_500.0, transfersOut = 300.0)
        val adjusted = ReportSample.Narrowed.copy(
            transactions = persistentListOf(adjustment(TransactionType.EXPENSE, 1_200.0)),
        )
        // An account added with 5,000.00 EUR, and the rent.
        val added = ReportSample.Narrowed.copy(
            transactions = (ReportSample.Narrowed.transactions + adjustment(TransactionType.INCOME, 5_000.0))
                .toImmutableList(),
            income = 5_000.0,
            balance = 3_800.0,
        )

        // then
        cashFlow(withTransfer, hiding = AmountGroup.INCOME) shouldBe "Hidden"
        cashFlow(withTransfer, hiding = AmountGroup.BALANCES) shouldBe "-1,500.00 EUR"
        AmountGroup.entries.forEach {
            cashFlow(adjusted, hiding = it) shouldBe "Hidden"
            cashFlow(added, hiding = it) shouldBe "Hidden"
        }
    }

    @Test
    fun `over all time, the totals of all that an account took in and spent hide with its balance`() {
        // given: an account's balance is what came in less what went out
        val quarter = ReportSample.WithTransfer
        val allTime = quarter.copy(filter = quarter.filter?.copy(period = TimePeriod.allTime(ReportSample.December14)))
        val expenses = allTime.copy(filter = allTime.filter?.copy(trnTypes = listOf(TransactionType.EXPENSE)))

        // then: the days' totals and the rows stay, as do the totals of a report of the expenses alone
        amountsLeftOn(hiding = setOf(AmountGroup.BALANCES)) { Page(allTime) } shouldBe Income + Spending - Totals
        amountsLeftOn(hiding = setOf(AmountGroup.BALANCES)) { Page(expenses) } shouldContainAll Totals
    }

    @Test
    fun `the bounds of a report hide with the income or the spending, and not with the balances`() {
        listOf(setOf(AmountGroup.INCOME), setOf(AmountGroup.SPENDING)).forEach { hiding ->
            amountsLeftOn(hiding = hiding) { Page(ReportSample.Narrowed) }.none { "deposit" in it } shouldBe true
            amountsLeftOn(hiding = hiding) { Sheet(Bounded) } shouldBe emptySet()
        }

        amountsLeftOn(hiding = setOf(AmountGroup.BALANCES)) { Page(ReportSample.Narrowed) }
            .single { "deposit" in it } shouldContain "50.00 to 2,000.00 EUR"
        amountsLeftOn(hiding = setOf(AmountGroup.BALANCES)) { Sheet(Bounded) } shouldBe
            setOf("At least 50.00 EUR", "At most 2,000.00 EUR")
    }

    @Test
    fun `the bounds in a report's scope are hidden, and the rest of it stays`() {
        // when
        val left = amountsLeftOn { Page(ReportSample.Narrowed) }

        // then
        left shouldBe emptySet()
        said.first { "deposit" in it } shouldContain "****\u00A0to\u00A0****\u00A0EUR"
    }

    @Test
    fun `the filter's sheet hides the bounds it opened with`() {
        amountsLeftOn { Sheet(Bounded) } shouldBe emptySet()

        said shouldContainAll listOf("At least **** EUR", "At most **** EUR")
    }

    @Test
    fun `another bound typed in the filter's sheet shows, and the other stays hidden`() {
        AmountPrivacy.hidden = true

        tapThrough(tap("At least **** EUR"), tap("7"), tap("5"), tap("Enter")) { Sheet(Bounded) }

        words shouldContainAll listOf("At least 75.00 EUR", "At most **** EUR")
    }

    private fun adjustment(type: TransactionType, amount: Double) = previewTransaction(
        type = type,
        account = previewAccount("DSK", color = Palette.Blue3, currency = "EUR"),
        amount = amount,
        title = AdjustTitle,
    )

    // What the report's cash flow reads with these amounts hidden.
    private fun cashFlow(state: ReportScreenState, hiding: AmountGroup): String {
        amountsLeftOn(hiding = setOf(hiding)) { Page(state) }
        return said[said.indexOf("Cash flow") + 1]
    }

    @Composable
    private fun Sheet(filter: ReportFilter) = NivyPreview {
        // The keypad asks the app for a setting of its own, which a preview doesn't have.
        CompositionLocalProvider(LocalInspectionMode provides true) {
            FilterSheet(
                visible = true,
                baseCurrency = "EUR",
                accounts = listOf(previewAccount("Bank", color = Palette.Blue, currency = "EUR")),
                categories = listOf(previewCategory("Food")),
                allTags = persistentListOf(),
                filter = filter,
                onClose = {},
                onSetFilter = {},
                onTagSearch = {},
            )
        }
    }

    @Composable
    private fun Page(state: ReportScreenState) {
        NivyPreview(timeProvider = ReportSample.December14) { UI(state = state) }
    }

    private companion object {
        val Bounded = ReportFilter.emptyFilter().copy(minAmount = 50.0, maxAmount = 2_000.0)

        // What a report on DSK alone says of each group, in its totals, its days and its rows.
        val Income = setOf("2,500.00 EUR", "+2,500.00 EUR")
        val Spending = setOf(
            "1,345.26 EUR",
            "Including 300.00 EUR transferred out",
            "300.00 EUR",
            "-1,200.00 EUR",
            "-145.26 EUR",
        )

        // Where it went, as TalkBack reads it, beside nothing that hides.
        const val Flow = "Income 2,500.00 EUR splits into Home 1,200.00 EUR, Pets 145.26 EUR, " +
            "Account transfers 300.00 EUR, Cash flow 854.74 EUR"
        const val SplitExpenses = "Expenses 1,345.26 EUR splits into Home 1,200.00 EUR, Pets 145.26 EUR"

        // Those that are totals.
        val Totals = setOf("2,500.00 EUR", "1,345.26 EUR", "Including 300.00 EUR transferred out")
    }
}
