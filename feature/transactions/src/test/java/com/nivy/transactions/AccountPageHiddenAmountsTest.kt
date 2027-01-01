package com.nivy.transactions

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.AccountType
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
import com.nivy.base.model.TransactionType
import com.nivy.data.model.AccountValue
import com.nivy.data.model.AccountValueId
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.design.system.colors.Palette
import com.nivy.transactions.PageSample.nov
import com.nivy.transactions.insights.AccountValueShown
import com.nivy.transactions.insights.LentAccountValue
import com.nivy.transactions.insights.LentNextDays
import com.nivy.transactions.insights.LentSample
import com.nivy.transactions.insights.LentSample.ahead
import com.nivy.transactions.insights.NextDaysShown
import com.nivy.transactions.investment.HistorySample.Utc
import com.nivy.transactions.investment.HistorySample.history
import com.nivy.transactions.investment.HistorySample.move
import com.nivy.transactions.investment.entriesOf
import com.nivy.transactions.investment.toUpdate
import com.nivy.transactions.investment.yearReturns
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * While the app hides its amounts, none reads on an account's or a category's page, on the panels it
 * lends an answer or in its dialogs, except the one typed in a dialog. While it hides only some, the others
 * read, and nothing that would tell those hidden.
 */
@RunWith(TestParameterInjector::class)
class AccountPageHiddenAmountsTest : HiddenAmountsTest() {
    /** The page as its pictures show it, its chart open. */
    enum class Page(internal val state: TransactionsState) {
        Bank(PageSample.State.copy(periodChartExpanded = true)),
        BankAhead(
            PageSample.State.copy(
                content = PageSample.Content.copy(
                    upcoming = Due(transactions = persistentListOf(Rent), expenses = 550.0),
                    overdue = Due(transactions = persistentListOf(Refund), income = 60.0),
                    nextDays = BelowTomorrow,
                ),
            )
        ),
        InAnotherCurrency(
            PageSample.State.copy(
                content = PageSample.Content.copy(
                    currency = "USD",
                    accounts = persistentListOf(Abroad),
                    account = Abroad,
                    balance = 1_200.0,
                    balanceBaseCurrency = 1_104.6,
                ),
            )
        ),
        Investments(
            PageSample.State.copy(
                content = PageSample.Content.copy(
                    account = Broker,
                    accounts = persistentListOf(Broker),
                    investment = InvestmentData(
                        invested = 7_000.0,
                        gain = 820.0,
                        cash = 150.0,
                        transfersIn = 3,
                        values = Invested.entriesOf(listOf(LastYear, Worth)).asReversed().toImmutableList(),
                        history = Invested,
                        years = Invested.yearReturns(Utc),
                    ),
                ),
            )
        ),
        InACategory(
            PageSample.State.copy(
                content = PageSample.Content.copy(account = null, category = previewCategory("Restaurants")),
            )
        ),
    }

    @Test
    fun `no amount reads on the page`(@TestParameter page: Page) {
        amountsLeftOn { Sheet { SamplePage(page.state) } } shouldBe emptySet()

        said shouldContain "Hidden"
        words shouldContain "-**** EUR"
    }

    @Test
    fun `on an account's page, what isn't hidden reads, and what both come to only with both`() {
        val more = "654.41 EUR more in than out by Nov 24"
        mapOf(
            setOf(BALANCES) to setOf("1,910.00 EUR", "1,255.59 EUR", more, "-3.80 EUR"),
            setOf(INCOME) to setOf("2,419.50 EUR", "1,255.59 EUR", "-3.80 EUR"),
            setOf(SPENDING) to setOf("2,419.50 EUR", "1,910.00 EUR"),
            setOf(BALANCES, INCOME) to setOf("1,255.59 EUR", "-3.80 EUR"),
            setOf(INCOME, SPENDING) to setOf("2,419.50 EUR"),
        ).forEach { (hiding, left) ->
            withClue(hiding) {
                amountsLeftOn(hiding = hiding, shares = true) { Sheet { SamplePage(Page.Bank.state) } } shouldBe left
                words.any { "more in than out" in it } shouldBe (more in left)
            }
        }
    }

    @Test
    fun `an account with only what it was added with hides its income with its balance`() {
        // given
        val state = PageSample.State.copy(
            content = PageSample.Content.copy(
                income = 2_419.5,
                expenses = 0.0,
                history = persistentListOf(
                    TransactionHistoryDateDivider(nov(24), income = 2_419.5, expenses = 0.0, kind = AmountKind.Mixed),
                    TransactionHistoryEntry(Added),
                ),
                chart = null,
            ),
        )

        // then
        amountsLeftOn(hiding = setOf(BALANCES)) { Sheet { SamplePage(state) } } shouldBe setOf("0.00 EUR")
    }

    @Test
    fun `a line that's left out of the chart is left out of its legend too`() {
        // On the tiles, and in the legend while its line is drawn.
        mapOf(
            setOf(BALANCES) to (2 to 2),
            setOf(INCOME) to (1 to 2),
            setOf(SPENDING) to (2 to 1),
            // Neither line can be measured against one that shows.
            setOf(INCOME, SPENDING) to (2 to 2),
        ).forEach { (hiding, times) ->
            amountsLeftOn(hiding = hiding) { Sheet { SamplePage(Page.Bank.state) } }

            withClue(hiding) { words.count { it == "Income" } to words.count { it == "Expenses" } shouldBe times }
        }
    }

    @Test
    fun `over all time, an account's income and expenses hide with its balance, and each with the other`() {
        // given
        val allTime = TimePeriod.allTime(PageSample.Today24)
        val state = Page.Bank.state.copy(period = allTime, content = Page.Bank.state.content.copy(period = allTime))

        // then
        mapOf(
            setOf(BALANCES) to setOf("-3.80 EUR"),
            setOf(INCOME) to setOf("2,419.50 EUR", "-3.80 EUR"),
            setOf(SPENDING) to setOf("2,419.50 EUR"),
        ).forEach { (hiding, left) ->
            withClue(hiding) {
                amountsLeftOn(hiding = hiding) { Sheet { SamplePage(state) } } shouldBe left
                words.filter { "than" in it } shouldBe emptyList()
            }
        }
    }

    @Test
    fun `an account's balance hides in both its currencies`() {
        amountsLeftOn(hiding = setOf(BALANCES)) { Sheet { SamplePage(Page.InAnotherCurrency.state) } }
            .filter { "USD" !in it } shouldBe listOf("-3.80 EUR")
        said.count { it == "Hidden" } shouldBe 2

        amountsLeftOn(hiding = setOf(INCOME)) { Sheet { SamplePage(Page.InAnotherCurrency.state) } } shouldBe
            setOf("1,200.00 USD", "1,104.60 EUR", "1,255.59 USD", "-3.80 EUR")
    }

    @Test
    fun `a category's figure goes by what's in it, and its chart by its line`() {
        // given: Restaurants only spends, less than in October
        val spends = Page.InACategory.state.copy(
            content = Page.InACategory.state.content.copy(
                balance = -450.0,
                income = 0.0,
                expenses = 450.0,
                chart = categoryChart(
                    days = nov(1)..nov(30),
                    today = nov(24),
                    flows = listOf(Flow(nov(2), expense = 450.0)),
                    before = October to listOf(Flow(October.start, expense = 500.0)),
                ),
            ),
            periodChartExpanded = true,
        )
        val spending = setOf("-450.00 EUR", "450.00 EUR", "50.00 EUR less than by Oct 24", "-3.80 EUR")

        // then
        mapOf(
            setOf(BALANCES) to spending + "0.00 EUR",
            setOf(INCOME) to spending,
            setOf(SPENDING) to setOf("0.00 EUR"),
        ).forEach { (hiding, left) ->
            withClue(hiding) { amountsLeftOn(hiding = hiding) { Sheet { SamplePage(spends) } } shouldBe left }
        }
    }

    @Test
    fun `where all that came in says a balance, a category's figure and its chart's note hide with it`() {
        // given: an account was added with 2,419.50 EUR, and 3.80 EUR spent
        val state = Page.InACategory.state.copy(
            content = Page.InACategory.state.content.copy(
                balance = 2_415.7,
                income = 2_419.5,
                expenses = 3.8,
                history = persistentListOf(
                    TransactionHistoryDateDivider(nov(24), income = 2_419.5, expenses = 3.8, kind = AmountKind.Mixed),
                    TransactionHistoryEntry(Added),
                    TransactionHistoryEntry(PageSample.Coffee),
                ),
                chart = categoryChart(
                    days = nov(1)..nov(30),
                    today = nov(24),
                    flows = listOf(Flow(nov(24), income = 2_419.5, expense = 3.8)),
                    before = October to listOf(Flow(October.start, income = 20.0)),
                )?.copy(incomeKind = AmountKind.Mixed),
            ),
            periodChartExpanded = true,
        )

        // then
        amountsLeftOn(hiding = setOf(BALANCES)) { Sheet { SamplePage(state) } } shouldBe setOf("3.80 EUR", "-3.80 EUR")
        words.none { "than by" in it } shouldBe true
        amountsLeftOn { Sheet { SamplePage(state) } } shouldBe emptySet()
        words.any { "**** EUR more than by" in it } shouldBe true
    }

    @Test
    fun `a category's figure of both hides with either, also over all time`() {
        // given
        val allTime = TimePeriod.allTime(PageSample.Today24)
        val content = Page.InACategory.state.content
            .copy(period = allTime, balance = -350.0, income = 100.0, expenses = 450.0)
        val state = Page.InACategory.state.copy(period = allTime, content = content)

        // then
        mapOf(
            setOf(BALANCES) to setOf("-350.00 EUR", "100.00 EUR", "450.00 EUR", "-3.80 EUR"),
            setOf(INCOME) to setOf("450.00 EUR", "-3.80 EUR"),
            setOf(SPENDING) to setOf("100.00 EUR"),
        ).forEach { (hiding, left) ->
            withClue(hiding) { amountsLeftOn(hiding = hiding) { Sheet { SamplePage(state) } } shouldBe left }
        }
    }

    @Test
    fun `the page of the transfers between accounts is spending, what came in too`() {
        // given
        val state = PageSample.State.copy(
            content = PageSample.Content.copy(
                account = null,
                category = previewCategory("Account transfers"),
                balance = 100.0,
                income = 300.0,
                expenses = 200.0,
                history = persistentListOf(),
                chart = null,
            ),
        )
        fun left(hidden: AmountGroup) = amountsLeftOn(hiding = setOf(hidden)) {
            Sheet { SamplePage(state, transactions = listOf(ToSavings)) }
        }

        // then
        left(SPENDING) shouldBe emptySet()
        left(INCOME) shouldBe setOf("+100.00 EUR", "300.00 EUR", "200.00 EUR")
    }

    @Test
    fun `on an investment's page, what was put in goes with its balance and its transfers, as its gain does`() {
        val now = setOf("2,419.50 EUR", "150.00 EUR not invested")
        val putIn = setOf("7,000.00 EUR", "+820.00 EUR", "+11.7% return", "Invested 6,650.00 EUR")
        mapOf(
            setOf(BALANCES) to setOf("-3.80 EUR"),
            // The value entered is another day's: what moved since, what it gained, or its year returned, tells it.
            setOf(INCOME) to now + putIn + "-3.80 EUR",
            setOf(SPENDING) to now,
            setOf(BALANCES, INCOME) to setOf("-3.80 EUR"),
        ).forEach { (hiding, left) ->
            withClue(hiding) {
                amountsLeftOn(hiding = hiding, shares = true) {
                    Sheet { SamplePage(Page.Investments.state) }
                } shouldBe left
                // The tiles': the graph's line of the one and shade of the other, and their names, are left out.
                words.count { it == "Invested" } to words.count { it == "Gain" } shouldBe (1 to 1)
                words shouldNotContain "Return by year"
                words shouldContain "Since Dec\u00A029,\u00A02025"
            }
        }
    }

    @Test
    fun `with all amounts hidden, an investment's years keep their returns, and its values their signs`() {
        amountsLeftOn { Sheet { SamplePage(Page.Investments.state) } } shouldBe emptySet()

        words shouldContainAll listOf("Return by year", "2026\u00A0so\u00A0far", "2025", "****\u00A0EUR gained")
        words.count { Regex("""\+\d+\.\d%""").matches(it) } shouldBe 2
        words shouldContain "Since Dec\u00A029,\u00A02025, ****\u00A0EUR\u00A0in"
        words.count { it == "+**** EUR" } shouldBe 3
    }

    @Test
    fun `the next days keep each payment that isn't hidden, and say nothing of the balance they come to`(
        @TestParameter held: Boolean,
    ) {
        val payments = setOf("-80.00 EUR", "-340.00 EUR", "-25.00 EUR", "-650.00 EUR", "-40.00 EUR")
        val income = setOf("+1,800.00 EUR", "+60.00 EUR", "Refund, +60.00 EUR, is overdue: not counted")
        mapOf(
            setOf(BALANCES) to payments + income,
            setOf(INCOME) to payments,
            setOf(SPENDING) to income,
            setOf(BALANCES, INCOME) to payments,
        ).forEach { (hiding, left) ->
            withClue(hiding) {
                amountsLeftOn(hiding = hiding) {
                    NivyPreview(timeProvider = LentSample.Asked) {
                        NextDaysPanel(
                            nextDays = BelowTomorrow,
                            held = 1.takeIf { held },
                            onHold = {},
                            open = true,
                            onOpenChange = {},
                        )
                    }
                } shouldBe left
                words shouldContain "Lowest point: **** EUR on ****"
                words.filter { text -> TellsBelowZero.any { it in text } } shouldBe emptyList()
            }
        }
    }

    @Test
    fun `the next days hide theirs, open, and with a day held`(@TestParameter held: Boolean) {
        amountsLeftOn {
            NivyPreview(timeProvider = LentSample.Asked) {
                NextDaysPanel(
                    nextDays = LentSample.BelowToday,
                    held = 1.takeIf { held },
                    onHold = {},
                    open = true,
                    onOpenChange = {},
                )
            }
        } shouldBe emptySet()

        words shouldContain "Electricity"
    }

    @Test
    fun `the panels lent to an answer hide theirs`() {
        amountsLeftOn {
            NivyPreview(timeProvider = LentSample.Later) {
                Column {
                    LentNextDays(NextDaysShown("Main Bank", daysAhead(LentSample.BelowToday)))
                    LentNextDays(NextDaysShown("Main Bank", daysAhead(LentSample.KeptAbove)))
                    LentAccountValue(Lent)
                }
            }
        } shouldBe emptySet()

        words shouldContain "Worth ****\u00A0EUR more than the money invested"
    }

    @Test
    fun `the panels lent to an answer hide all theirs once any amount is hidden, and what would tell them`() {
        listOf(setOf(BALANCES), setOf(INCOME), setOf(SPENDING), setOf(BALANCES, INCOME)).forEach { hiding ->
            withClue(hiding) {
                amountsLeftOn(hiding = hiding, shares = true) {
                    NivyPreview(timeProvider = LentSample.Later) {
                        Column {
                            LentNextDays(NextDaysShown("Main Bank", daysAhead(BelowTomorrow)))
                            LentAccountValue(Lent)
                        }
                    }
                } shouldBe emptySet()

                words shouldContain "Lowest point: ****\u00A0EUR on ****"
                words shouldContain "Refund, +****\u00A0EUR, is overdue: not counted"
                words shouldContain "****\u00A0EUR now, ****\u00A0EUR put in"
                words.filter { text -> (TellsBelowZero + "Worth").any { it in text } } shouldBe emptyList()
                words shouldNotContain "Invested"
            }
        }
    }

    @Test
    fun `an account's dialog, opened from its page, hides its balance`() {
        amountsLeftOn(tap("Edit")) { Sheet { PageOpeningDialog() } } shouldBe emptySet()

        words shouldContain "Edit account"
    }

    @Test
    fun `a balance typed in the dialog the page opens shows`() {
        AmountPrivacy.hidden = true

        // The last that's hidden is the dialog's, over the page's own.
        tapThrough(tap("Edit"), tapNamed("Hidden"), tap("7"), tap("7"), tap("Enter")) {
            Sheet { PageOpeningDialog() }
        }

        words shouldContain "77.00 EUR"
    }

    @Test
    fun `an investment's saved value and its cash are hidden in their dialog`() {
        amountsLeftOn { Sheet { ValueDialog(Worth) } } shouldBe emptySet()

        words.count { it == "**** EUR" } shouldBe 2
    }

    @Test
    fun `an investment's saved value, of another day, hides in its dialog with any amount`() {
        AmountGroup.entries.forEach { group ->
            withClue(group) {
                amountsLeftOn(hiding = setOf(group)) { Sheet { ValueDialog(Worth) } } shouldBe emptySet()
            }
        }
    }

    @Test
    fun `a value typed in the dialog shows, and its cash stays hidden, and the other way round`() {
        AmountPrivacy.hidden = true

        // when
        tapThrough(tap("Investments"), tap("7"), tap("7"), tap("Enter")) { Sheet { ValueDialog(Worth) } }

        // then
        words shouldContain "77.00 EUR"
        words shouldContain "**** EUR"

        // when
        tapThrough(tap("Cash"), tap("5"), tap("Enter")) { Sheet { ValueDialog(Worth) } }

        // then
        words shouldContain "5.00 EUR"
        words shouldContain "**** EUR"
    }

    @Test
    fun `a new value shows as it's typed, with no cash set`() {
        AmountPrivacy.hidden = true

        // The keypad opens over it by itself.
        tapThrough(tap("7"), tap("7"), tap("Enter")) { Sheet { ValueDialog(value = null) } }

        words shouldContain "77.00 EUR"
        words shouldNotContain "**** EUR"
    }

    /** The account's page, which opens its dialog as its view model does. */
    @Composable
    private fun BoxWithConstraintsScope.PageOpeningDialog() {
        var state by remember { mutableStateOf(PageSample.State) }
        SamplePage(state) { event ->
            if (event is TransactionsEvent.OnEditAccountClick) {
                state = state.copy(
                    accountModalData = AccountModalData(
                        account = state.content.account,
                        baseCurrency = state.content.currency,
                        balance = state.content.balance,
                        adjustBalanceMode = event.adjustBalance,
                        autoFocusKeyboard = false,
                    )
                )
            }
        }
    }

    @Composable
    private fun BoxWithConstraintsScope.ValueDialog(value: AccountValue?) = AccountValueModal(
        modal = AccountValueModalData(value = value, account = Broker.id, currency = "EUR", id = UUID(0, 1)),
        onSave = {},
        onDelete = {},
        dismiss = {},
    )

    @Composable
    private fun Sheet(content: @Composable BoxWithConstraintsScope.() -> Unit) =
        NivyPreview(timeProvider = PageSample.Today24) {
            // The keypad asks the app for a setting of its own, which a preview doesn't have.
            CompositionLocalProvider(LocalInspectionMode provides true) { content() }
        }

    private companion object {
        val Abroad = previewAccount("Savings abroad", color = Palette.Green, currency = "USD", id = UUID(0, 30))
        val Broker = previewAccount("Broker", color = Palette.Purple1, currency = "EUR", id = UUID(0, 40))
            .copy(type = AccountType.INVESTMENT)

        // 7,820 on November 20th, 150 of it not invested.
        val Added = previewTransaction(
            type = TransactionType.INCOME,
            account = PageSample.Bank,
            amount = 2_419.5,
            time = Instant.parse("2026-11-24T08:00:00Z"),
            title = "Adjust balance",
        )
        val Worth = AccountValue(
            id = AccountValueId(UUID(0, 41)),
            account = Broker.id,
            time = Instant.parse("2026-11-20T12:00:00Z"),
            value = NonNegativeDouble.unsafe(7_820.0),
            cash = NonNegativeDouble.unsafe(150.0),
        )

        // As the year before ended, before 500 more went in.
        val LastYear = Worth.copy(
            id = AccountValueId(UUID(0, 42)),
            time = Instant.parse("2025-12-29T12:00:00Z"),
            value = NonNegativeDouble.unsafe(7_010.0),
            cash = null,
        )
        val Invested = history(
            moves = listOf(move("2025-03-02", 6_650.0), move("2026-10-30", 500.0)),
            updates = listOf(LastYear, Worth).map(AccountValue::toUpdate),
        )

        val Lent = AccountValueShown("Broker", "EUR", LentSample.BrokerMonths, now = 7_820.0, putIn = 7_000.0)

        // Main Bank, taken below zero tomorrow, with a refund that's overdue and not counted.
        val BelowTomorrow = ahead(50.0, LentSample.Scheduled, overdue = listOf(LentSample.Refund))

        // What's only said of a day below zero, or of the one that's lowest.
        val TellsBelowZero = listOf("elow zero", "Needs", "falls to", "is due")

        val October = LocalDate.of(2026, 10, 1)..LocalDate.of(2026, 10, 31)

        val ToSavings = previewTransaction(
            type = TransactionType.TRANSFER,
            account = PageSample.Bank,
            amount = 200.0,
            time = Instant.parse("2026-11-20T08:00:00Z"),
            toAccount = Abroad,
            id = UUID(0, 4),
        )
        val Rent = previewTransaction(
            type = TransactionType.EXPENSE,
            account = PageSample.Bank,
            amount = 550.0,
            time = Instant.parse("2026-11-30T08:00:00Z"),
            settled = false,
            title = "Rent",
            id = UUID(0, 2),
        )
        val Refund = previewTransaction(
            type = TransactionType.INCOME,
            account = PageSample.Bank,
            amount = 60.0,
            time = Instant.parse("2026-11-20T08:00:00Z"),
            settled = false,
            title = "Refund",
            id = UUID(0, 3),
        )
    }
}
