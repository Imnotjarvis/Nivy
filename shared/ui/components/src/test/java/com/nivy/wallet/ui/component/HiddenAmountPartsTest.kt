package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.Transaction
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.Palette
import com.nivy.design.system.motion.rememberChangeInPlace
import com.nivy.ui.R
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.DueSection
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.ui.component.quickadd.QuickAddMenuRow
import com.nivy.wallet.ui.component.quickadd.QuickAddRow
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.transactions
import com.nivy.wallet.ui.edit.core.AccountChoice
import com.nivy.wallet.ui.edit.core.AccountSheet
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewQuickAdd
import com.nivy.wallet.ui.previewTransaction
import com.nivy.wallet.ui.theme.components.TotalPageHeader
import com.nivy.wallet.ui.theme.components.TwoAmountsRow
import com.nivy.wallet.utils.AmountKind
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/**
 * The parts the pages share, with every amount in them hidden at once: signs, codes, shares and counts stay.
 * With only some hidden, the others show, and what would tell a hidden one goes with it.
 */
class HiddenAmountPartsTest : HiddenAmountsTest() {
    @Test
    fun `the totals tiles hide their figures`() {
        amountsLeftOn { Page { Tiles() } } shouldBe emptySet()

        said shouldContainAll listOf("**** EUR", "**** EUR not\u00A0invested", "+**** EUR", "+11.7% return")
    }

    @Test
    fun `the budgets, the accounts' figures and what's left out hide theirs`() {
        amountsLeftOn {
            Page {
                BudgetRow(name = "Food", spent = 312.4, limit = 400.0, currency = "EUR")
                BudgetRow(name = "Fun", spent = 120.0, limit = 100.0, currency = "EUR")
                LeftOutNote(persistentListOf(LeftOutLine(R.string.left_out_amount, 10_000.0)), currency = "EUR")
                TwoAmountsRow(
                    startLabel = "Income this month",
                    startAmount = 3_045.0,
                    endLabel = "Expenses this month",
                    endAmount = 1_255.59,
                    currency = "EUR",
                    startIcon = R.drawable.ic_income,
                    endIcon = R.drawable.ic_expense,
                )
            }
        } shouldBe emptySet()

        said shouldContain "Income this month, **** EUR"
    }

    @Test
    fun `a transaction list hides its rows', its days' and its sections' amounts`() {
        // given
        val salary = due(TransactionType.INCOME, 1_800.0)
        val gym = due(TransactionType.EXPENSE, 45.0)
        val days = persistentListOf(
            TransactionHistoryDateDivider(date = Today.toLocalDate(), income = 100.0, expenses = 32.5),
            TransactionHistoryEntry(paid(TransactionType.INCOME, 100.0)),
            TransactionHistoryEntry(paid(TransactionType.EXPENSE, 32.5)),
            TransactionHistoryEntry(paid(TransactionType.TRANSFER, 250.0)),
        )

        // when
        val left = amountsLeftOn {
            NivyPreview(timeProvider = FixedTimeProvider(Today)) {
                LazyColumn(Modifier.fillMaxSize()) {
                    transactions(
                        baseData = Data,
                        upcoming = DueSection(
                            trns = persistentListOf(salary, gym),
                            expanded = true,
                            stats = IncomeExpensePair(income = BigDecimal("1800"), expense = BigDecimal("45")),
                        ),
                        overdue = null,
                        history = days,
                        emptyStateTitle = "",
                        emptyStateText = "",
                        shouldShowAccountSpecificColorInTransactions = false,
                        onPayOrGet = {},
                        setUpcomingExpanded = {},
                        setOverdueExpanded = {},
                    )
                }
            }
        }

        // then
        left shouldBe emptySet()
        said shouldContainAll listOf("+**** EUR", "-**** EUR", "**** EUR")
    }

    @Test
    fun `a quick add hides its amount, in the add menu and in the list`() {
        val coffee = previewQuickAdd("Coffee", TransactionType.EXPENSE, Bank, amount = 4.5, category = null)

        amountsLeftOn {
            Page {
                QuickAddMenuRow(coffee, Data, onClick = {}, onLongClick = {})
                QuickAddRow(coffee, Data, PanelPiece(first = true, last = true), onClick = {})
            }
        } shouldBe emptySet()

        said.count { it == "-**** EUR" } shouldBe 2
    }

    @Test
    fun `the income and expenses tiles hide each by its own kind`() {
        // given: Home's, then an account's
        val income = setOf("123.46k EUR", "1,910.00 EUR")
        val expenses = setOf("1,255.59 EUR", "1,300.00 EUR")
        val tiles = @Composable {
            Page {
                IncomeExpensesTotals(
                    currency = "EUR",
                    income = 123_456.0,
                    expenses = 1_255.59,
                    onIncomeClick = {},
                    onExpensesClick = {},
                    incomeKind = AmountKind.Income,
                    expensesKind = AmountKind.Spending,
                )
                IncomeExpensesCards(
                    history = emptyList(),
                    currency = "EUR",
                    income = 1_910.0,
                    expenses = 1_300.0,
                    hasAddButtons = true,
                    tileColor = MaterialTheme.colorScheme.surfaceVariant,
                    incomeKind = AmountKind.Income,
                    expensesKind = AmountKind.Spending,
                )
            }
        }

        // then
        leftHiding(tiles) shouldBe mapOf(
            setOf(BALANCES) to income + expenses,
            setOf(INCOME) to expenses,
            setOf(SPENDING) to income,
            setOf(BALANCES, INCOME) to expenses,
            AmountGroup.All to emptySet(),
        )
    }

    @Test
    fun `a tile hides with any group while all it counts says a balance`() {
        // given: what an account was added with, then with a salary too
        val added = previewTransaction(TransactionType.INCOME, Bank, amount = 1_500.0, title = "Adjust balance")
        val salary = paid(TransactionType.INCOME, 410.0)
        fun tiles(vararg counted: Transaction) = @Composable {
            Page {
                IncomeExpensesCards(
                    history = counted.map(::TransactionHistoryEntry),
                    currency = "EUR",
                    income = 1_910.0,
                    expenses = 0.0,
                    hasAddButtons = false,
                    tileColor = MaterialTheme.colorScheme.surfaceVariant,
                    incomeKind = AmountKind.Income,
                    expensesKind = AmountKind.Spending,
                )
            }
        }

        // then
        amountsLeftOn(hiding = setOf(BALANCES), page = tiles(added)) shouldBe emptySet()
        amountsLeftOn(hiding = setOf(BALANCES), page = tiles(added, salary)) shouldBe setOf("1,910.00 EUR")
    }

    @Test
    fun `tiles whose kinds aren't said hide with any group, and an investment's by what they're worked out from`() {
        // given
        val invested = setOf("10,000.00 EUR", "250.00 EUR not invested", "+1,170.00 EUR", "+11.7% return")

        // then: what was put in and the gain, with the balances or the transfers into it
        leftHiding { Page { Tiles() } } shouldBe mapOf(
            setOf(BALANCES) to emptySet(),
            setOf(INCOME) to invested,
            setOf(SPENDING) to setOf("250.00 EUR not invested"),
            setOf(BALANCES, INCOME) to emptySet(),
            AmountGroup.All to setOf("+11.7% return"),
        )
    }

    @Test
    fun `a gain hidden while others show has neither its sign nor its return, one before a value was entered none`() {
        // when
        amountsLeftOn(hiding = setOf(BALANCES), shares = true) { Page { Investment(gain = -1_170.0) } } shouldBe
            emptySet()

        // then
        said shouldContainAll listOf("**** EUR", "**** return")
        said shouldNotContain "-**** EUR"

        // when: without a gain there's nothing to hide
        amountsLeftOn(hiding = setOf(BALANCES)) { Page { Investment(gain = null) } }

        // then
        said shouldContainAll listOf("\u2013", "\u2013 return")
    }

    @Test
    fun `the budgets hide with the spending, the loans' tiles with the balances and what's left out by its line`() {
        // given
        val spent = setOf(
            "400.00 EUR",
            "312.40 EUR spent",
            "87.60 EUR left",
            "100.00 EUR",
            "120.00 EUR spent",
            "20.00 EUR over",
            "10,000.00 EUR left out",
        )
        val income = setOf("2,000.00 EUR of income left out")
        val owed = setOf("5,400.00 EUR")

        // then
        leftHiding {
            Page {
                BudgetRow(name = "Food", spent = 312.4, limit = 400.0, currency = "EUR")
                BudgetRow(name = "Fun", spent = 120.0, limit = 100.0, currency = "EUR")
                LeftOutNote(
                    persistentListOf(
                        LeftOutLine(R.string.left_out_amount, 10_000.0),
                        LeftOutLine(R.string.left_out_income_amount, 2_000.0),
                    ),
                    currency = "EUR",
                )
                TotalsTiles(
                    listOf(TotalTile("You owe", 5_400.0, "EUR", "2 loans", AmountKind.Balance)),
                    tileColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
        } shouldBe mapOf(
            setOf(BALANCES) to spent + income,
            setOf(INCOME) to spent + owed,
            setOf(SPENDING) to income + owed,
            setOf(BALANCES, INCOME) to spent,
            AmountGroup.All to emptySet(),
        )
    }

    @Test
    fun `an account's two figures hide each by its own kind, also where they're only said`() {
        // given: under their glyphs, with the label said before the amount
        val income = setOf("3,045.00 EUR", "Income this month, 3,045.00 EUR")
        val expenses = setOf("1,255.59 EUR", "Expenses this month, 1,255.59 EUR")

        // then
        leftHiding {
            Page {
                TwoAmountsRow(
                    startLabel = "Income this month",
                    startAmount = 3_045.0,
                    endLabel = "Expenses this month",
                    endAmount = 1_255.59,
                    currency = "EUR",
                    startIcon = R.drawable.ic_income,
                    endIcon = R.drawable.ic_expense,
                    startKind = AmountKind.Income,
                    endKind = AmountKind.Spending,
                )
            }
        } shouldBe mapOf(
            setOf(BALANCES) to income + expenses,
            setOf(INCOME) to expenses,
            setOf(SPENDING) to income,
            setOf(BALANCES, INCOME) to expenses,
            AmountGroup.All to emptySet(),
        )
    }

    @Test
    fun `a list's rows hide by what each is, as cards and compact, and a day by what's in it`() {
        // given: a day of income and expenses, one of expenses alone, and one a balance was adjusted on
        val day = Today.toLocalDate()
        val days = persistentListOf(
            TransactionHistoryDateDivider(date = day, income = 100.0, expenses = 30.0),
            TransactionHistoryEntry(paid(TransactionType.INCOME, 100.0)),
            TransactionHistoryEntry(paid(TransactionType.EXPENSE, 30.0)),
            TransactionHistoryEntry(paid(TransactionType.TRANSFER, 250.0)),
            TransactionHistoryDateDivider(date = day.minusDays(1), income = 0.0, expenses = 9.0),
            TransactionHistoryEntry(paid(TransactionType.EXPENSE, 9.0)),
            TransactionHistoryDateDivider(day.minusDays(2), income = 1_200.0, expenses = 0.0, AmountKind.Mixed),
            TransactionHistoryEntry(paid(TransactionType.INCOME, 1_200.0, title = "Adjust balance")),
        )
        val income = setOf("+100.00 EUR")
        val spending = setOf("-30.00 EUR", "250.00 EUR", "-9.00 EUR")
        val both = setOf("+70.00 EUR")

        listOf(false, true).forEach { compact ->
            withClue("compact $compact") {
                // then
                leftHiding { History(days, compact) } shouldBe mapOf(
                    setOf(BALANCES) to income + spending + both,
                    setOf(INCOME) to spending,
                    setOf(SPENDING) to income,
                    setOf(BALANCES, INCOME) to spending,
                    AmountGroup.All to emptySet(),
                )
            }
        }
    }

    @Test
    fun `a day hidden while others show doesn't say whether more came in, and a row keeps its sign`() {
        // given
        val days = persistentListOf(
            TransactionHistoryDateDivider(date = Today.toLocalDate(), income = 100.0, expenses = 130.0),
            TransactionHistoryEntry(paid(TransactionType.INCOME, 100.0)),
            TransactionHistoryEntry(paid(TransactionType.EXPENSE, 130.0)),
        )

        // when
        amountsLeftOn(hiding = setOf(INCOME)) { History(days) } shouldBe setOf("-130.00 EUR")

        // then
        said.filter { "****" in it } shouldBe listOf("**** EUR", "+**** EUR")

        // when: all of them
        amountsLeftOn { History(days) } shouldBe emptySet()

        // then
        said.filter { "****" in it } shouldBe listOf("-**** EUR", "+**** EUR", "-**** EUR")
    }

    @Test
    fun `what's due hides by its rows, its section's income and its expenses apart`() {
        // given
        val upcoming = DueSection(
            trns = persistentListOf(due(TransactionType.INCOME, 1_800.0), due(TransactionType.EXPENSE, 45.0)),
            expanded = true,
            stats = IncomeExpensePair(income = BigDecimal("1801"), expense = BigDecimal("46")),
        )
        val income = setOf("+1,800.00 EUR", "1,801.00 EUR")
        val spending = setOf("-45.00 EUR", "46.00 EUR")

        // then
        leftHiding { History(persistentListOf(), upcoming = upcoming) } shouldBe mapOf(
            setOf(BALANCES) to income + spending,
            setOf(INCOME) to spending,
            setOf(SPENDING) to income,
            setOf(BALANCES, INCOME) to spending,
            AmountGroup.All to emptySet(),
        )
    }

    @Test
    fun `a transfer into another currency hides both its amounts with the spending`() {
        // given
        val dollars = previewAccount("Dollars", color = Palette.Green, currency = "USD", id = UUID(0, 12))
        val moved = previewTransaction(
            type = TransactionType.TRANSFER,
            account = Bank,
            amount = 100.0,
            time = Now,
            toAccount = dollars,
            toAmount = 108.0,
        )
        val shown = setOf("100.00 EUR", "108.00 USD")

        // then
        leftHiding { History(persistentListOf(TransactionHistoryEntry(moved))) } shouldBe mapOf(
            setOf(BALANCES) to shown,
            setOf(INCOME) to shown,
            setOf(SPENDING) to emptySet(),
            setOf(BALANCES, INCOME) to shown,
            AmountGroup.All to emptySet(),
        )
    }

    @Test
    fun `a quick add hides by its type`() {
        // given
        val coffee = previewQuickAdd("Coffee", TransactionType.EXPENSE, Bank, amount = 4.5, category = null)
        val tips = previewQuickAdd("Tips", TransactionType.INCOME, Bank, amount = 20.0, category = null)

        // then
        leftHiding {
            Page {
                QuickAddMenuRow(coffee, Data, onClick = {}, onLongClick = {})
                QuickAddRow(tips, Data, PanelPiece(first = true, last = true), onClick = {})
            }
        } shouldBe mapOf(
            setOf(BALANCES) to setOf("-4.50 EUR", "+20.00 EUR"),
            setOf(INCOME) to setOf("-4.50 EUR"),
            setOf(SPENDING) to setOf("+20.00 EUR"),
            setOf(BALANCES, INCOME) to setOf("-4.50 EUR"),
            AmountGroup.All to emptySet(),
        )
    }

    @Test
    fun `the account sheet hides what each account holds with the balances alone`() {
        // given
        val held = setOf("2,500.00 EUR", "-40.00 EUR")

        // then
        leftHiding {
            NivyPreview {
                AccountSheet(
                    visible = true,
                    title = "Pay with",
                    accounts = persistentListOf(
                        AccountChoice(Bank, balance = 2_500.0),
                        AccountChoice(Savings, balance = -40.0),
                    ),
                    account = Bank,
                    onChoose = { _, _ -> },
                    onAddAccount = {},
                    dismiss = {},
                )
            }
        } shouldBe mapOf(
            setOf(BALANCES) to emptySet(),
            setOf(INCOME) to held,
            setOf(SPENDING) to held,
            setOf(BALANCES, INCOME) to emptySet(),
            AmountGroup.All to emptySet(),
        )
        said shouldContainAll listOf("**** EUR", "-**** EUR")
    }

    @Test
    fun `a total's parts hide their amounts with their kind, and keep their shares, each of the same total`() {
        // given
        val amounts = setOf("300.00 EUR", "100.00 EUR")
        val shares = setOf("75.0%", "25.0%", "Rent took the most, 75.0%")

        // then
        leftHiding {
            Page {
                SharesPanel(
                    title = "Where it went",
                    legend = "2 categories",
                    parts = persistentListOf(
                        SharePart(UUID(0, 1), "Rent", Green, 300.0),
                        SharePart(UUID(0, 2), "Food", Green, 100.0),
                    ),
                    total = 400.0,
                    currency = "EUR",
                    most = R.string.shares_took_the_most,
                    picked = null,
                    onPick = {},
                    onOpen = {},
                    kind = AmountKind.Spending,
                )
            }
        } shouldBe mapOf(
            setOf(BALANCES) to amounts + shares,
            setOf(INCOME) to amounts + shares,
            setOf(SPENDING) to shares,
            setOf(BALANCES, INCOME) to amounts + shares,
            AmountGroup.All to shares,
        )
    }

    @Test
    fun `a page's folded header hides its total by its kind, whole or shortened`() {
        // given: one that fits after its label, and one that doesn't, measured whole before it's shortened
        val totals = mapOf(
            1_230.0 to setOf("1,230.00 EUR"),
            123_456_789.0 to setOf("123,456,789.00 EUR", "123.46m EUR"),
        )

        totals.forEach { (total, shown) ->
            withClue(shown) {
                // then
                leftHiding {
                    NivyPreview {
                        TotalPageHeader(
                            title = "Food",
                            folded = true,
                            label = "Expenses",
                            currency = "EUR",
                            amount = total,
                            change = rememberChangeInPlace(target = Unit),
                            onBack = {},
                            kind = AmountKind.Spending,
                        )
                    }
                } shouldBe mapOf(
                    setOf(BALANCES) to shown,
                    setOf(INCOME) to shown,
                    setOf(SPENDING) to emptySet(),
                    setOf(BALANCES, INCOME) to shown,
                    AmountGroup.All to emptySet(),
                )
            }
        }
    }

    // What can still be read of [page], percentages too, while each of these is hidden.
    private fun leftHiding(page: @Composable () -> Unit): Map<Set<AmountGroup>, Set<String>> =
        listOf(setOf(BALANCES), setOf(INCOME), setOf(SPENDING), setOf(BALANCES, INCOME), AmountGroup.All)
            .associateWith { amountsLeftOn(hiding = it, shares = true, page = page) }

    @Composable
    private fun History(
        days: ImmutableList<TransactionHistoryItem>,
        compact: Boolean = false,
        upcoming: DueSection? = null,
    ) = NivyPreview(timeProvider = FixedTimeProvider(Today)) {
        LazyColumn(Modifier.fillMaxSize()) {
            transactions(
                baseData = Data,
                upcoming = upcoming,
                overdue = null,
                history = days,
                emptyStateTitle = "",
                emptyStateText = "",
                shouldShowAccountSpecificColorInTransactions = false,
                onPayOrGet = {},
                setUpcomingExpanded = {},
                setOverdueExpanded = {},
                compact = compact,
            )
        }
    }

    @Composable
    private fun Investment(gain: Double?) = InvestmentCards(
        currency = "EUR",
        invested = 10_000.0,
        gain = gain,
        cash = 250.0,
        transfersIn = 4,
        tileColor = MaterialTheme.colorScheme.surfaceVariant,
        onAddTransfer = {},
        onUpdateValue = {},
    )

    @Composable
    private fun Tiles() {
        val tile = MaterialTheme.colorScheme.surfaceVariant
        IncomeExpensesTotals(
            currency = "EUR",
            income = 123_456.0,
            expenses = 1_255.59,
            onIncomeClick = {},
            onExpensesClick = {},
        )
        IncomeExpensesCards(
            history = emptyList(),
            currency = "EUR",
            income = 1_910.0,
            expenses = 1_255.59,
            hasAddButtons = true,
            tileColor = tile,
        )
        Investment(gain = 1_170.0)
        TotalsTiles(listOf(TotalTile("You owe", 5_400.0, "EUR", "2 loans")), tileColor = tile)
        AddedUpLines(count = 30, lines = listOf(AddedUpLine(listOf(10.0, 250.0), Green)), currency = "EUR")
    }

    @Composable
    private fun Page(content: @Composable () -> Unit) = NivyPreview { Column { content() } }

    private companion object {
        val Now: Instant = Instant.parse("2026-11-05T12:00:00Z")
        val Today: LocalDateTime = LocalDateTime.of(2026, 11, 5, 12, 0)
        val Bank = previewAccount("Bank", color = Palette.Blue, currency = "EUR", id = UUID(0, 10))
        val Savings = previewAccount("Savings", color = Palette.Green, currency = "EUR", id = UUID(0, 11))
        val Data = AppBaseData("EUR", persistentListOf(Bank, Savings), persistentListOf())

        fun paid(type: TransactionType, amount: Double, title: String? = null) = previewTransaction(
            type = type,
            account = Bank,
            amount = amount,
            time = Now,
            title = title,
            toAccount = Savings.takeIf { type == TransactionType.TRANSFER },
        )

        fun due(type: TransactionType, amount: Double) =
            previewTransaction(type = type, account = Bank, amount = amount, time = Now, settled = false)
    }
}
