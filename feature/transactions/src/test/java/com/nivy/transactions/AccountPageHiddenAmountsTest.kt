package com.nivy.transactions

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.data.model.AccountValue
import com.nivy.data.model.AccountValueId
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.design.system.colors.Palette
import com.nivy.transactions.insights.AccountValueShown
import com.nivy.transactions.insights.LentAccountValue
import com.nivy.transactions.insights.LentNextDays
import com.nivy.transactions.insights.LentSample
import com.nivy.transactions.insights.LentSample.ahead
import com.nivy.transactions.insights.NextDaysShown
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.util.UUID

/**
 * While the app hides its amounts, none reads on an account's or a category's page, on the panels it
 * lends an answer or in its dialogs, except the one typed in a dialog.
 */
@RunWith(TestParameterInjector::class)
class AccountPageHiddenAmountsTest : HiddenAmountsTest() {
    /** The page as its pictures show it, its chart open. */
    enum class Page(internal val state: TransactionsState) {
        Bank(PageSample.State.copy(periodChartExpanded = true)),
        BankAhead(
            PageSample.State.copy(
                upcoming = persistentListOf(Rent),
                upcomingExpenses = 550.0,
                overdue = persistentListOf(Refund),
                overdueIncome = 60.0,
                nextDays = ahead(50.0, LentSample.Scheduled, overdue = listOf(LentSample.Refund)),
            )
        ),
        InAnotherCurrency(
            PageSample.State.copy(
                currency = "USD",
                accounts = persistentListOf(Abroad),
                account = Abroad,
                balance = 1_200.0,
                balanceBaseCurrency = 1_104.6,
            )
        ),
        Investments(
            PageSample.State.copy(
                account = Broker,
                accounts = persistentListOf(Broker),
                investment = InvestmentData(
                    invested = 7_000.0,
                    gain = 820.0,
                    cash = 150.0,
                    transfersIn = 3,
                    values = persistentListOf(ValueEntry(Worth, invested = 7_000.0)),
                    valuesExpanded = true,
                    chart = persistentListOf(
                        ValuePoint(Month.monthsList()[9], value = 7_350.0, invested = 7_000.0),
                        ValuePoint(Month.monthsList()[10], value = 7_820.0, invested = 7_000.0),
                    ),
                ),
            )
        ),
        InACategory(PageSample.State.copy(account = null, category = previewCategory("Restaurants"))),
    }

    @Test
    fun `no amount reads on the page`(@TestParameter page: Page) {
        amountsLeftOn { Sheet { SamplePage(page.state) } } shouldBe emptySet()

        said shouldContain "Hidden"
        words shouldContain "-**** EUR"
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
                    LentAccountValue(
                        AccountValueShown("Broker", "EUR", LentSample.BrokerMonths, now = 7_820.0, putIn = 7_000.0)
                    )
                }
            }
        } shouldBe emptySet()

        words shouldContain "Worth ****\u00A0EUR more than the money invested"
    }

    @Test
    fun `an account's dialog, opened from its page, hides its balance`() {
        amountsLeftOn(tap("Edit")) { Sheet { SamplePage(PageSample.State) } } shouldBe emptySet()

        words shouldContain "Edit account"
    }

    @Test
    fun `a balance typed in the dialog the page opens shows`() {
        AmountPrivacy.hidden = true

        // The last that's hidden is the dialog's, over the page's own.
        tapThrough(tap("Edit"), tapNamed("Hidden"), tap("7"), tap("7"), tap("Enter")) {
            Sheet { SamplePage(PageSample.State) }
        }

        words shouldContain "77.00 EUR"
    }

    @Test
    fun `an investment's saved value and its cash are hidden in their dialog`() {
        amountsLeftOn { Sheet { ValueDialog(Worth) } } shouldBe emptySet()

        words.count { it == "**** EUR" } shouldBe 2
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
        val Worth = AccountValue(
            id = AccountValueId(UUID(0, 41)),
            account = Broker.id,
            time = Instant.parse("2026-11-20T12:00:00Z"),
            value = NonNegativeDouble.unsafe(7_820.0),
            cash = NonNegativeDouble.unsafe(150.0),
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
