package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.Palette
import com.nivy.ui.R
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.DueSection
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.ui.component.quickadd.QuickAddMenuRow
import com.nivy.wallet.ui.component.quickadd.QuickAddRow
import com.nivy.wallet.ui.component.transaction.transactions
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewQuickAdd
import com.nivy.wallet.ui.previewTransaction
import com.nivy.wallet.ui.theme.components.TwoAmountsRow
import com.nivy.wallet.ui.theme.wallet.AmountCurrencyB1Row
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/** The parts the pages share, with every amount in them hidden at once: signs, codes, shares and counts stay. */
class HiddenAmountPartsTest : HiddenAmountsTest() {
    @Test
    fun `the totals tiles hide their figures`() {
        amountsLeftOn { page { Tiles() } } shouldBe emptySet()

        said shouldContainAll listOf("**** EUR", "**** EUR not\u00A0invested", "+**** EUR", "+11.7% return")
    }

    @Test
    fun `the budgets, the accounts' figures and what's left out hide theirs`() {
        amountsLeftOn {
            page {
                BudgetRow(name = "Food", spent = 312.4, limit = 400.0, currency = "EUR")
                BudgetRow(name = "Fun", spent = 120.0, limit = 100.0, currency = "EUR")
                LeftOutNote(persistentListOf(LeftOutLine(R.string.left_out_amount, 10_000.0)), currency = "EUR")
                AmountCurrencyB1Row(amount = 85.5, currency = "EUR")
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
            page {
                QuickAddMenuRow(coffee, Data, onClick = {}, onLongClick = {})
                QuickAddRow(coffee, Data, onClick = {})
            }
        } shouldBe emptySet()

        said.count { it == "-**** EUR" } shouldBe 2
    }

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
        InvestmentCards(
            currency = "EUR",
            invested = 10_000.0,
            gain = 1_170.0,
            cash = 250.0,
            transfersIn = 4,
            tileColor = tile,
            onAddTransfer = {},
            onUpdateValue = {},
        )
        TotalsTiles(listOf(TotalTile("You owe", 5_400.0, "EUR", "2 loans")), tileColor = tile)
        AddedUpLines(count = 30, lines = listOf(listOf(10.0, 250.0) to Green), currency = "EUR")
    }

    @Composable
    private fun page(content: @Composable () -> Unit) = NivyPreview { Column { content() } }

    private companion object {
        val Now: Instant = Instant.parse("2026-11-05T12:00:00Z")
        val Today: LocalDateTime = LocalDateTime.of(2026, 11, 5, 12, 0)
        val Bank = previewAccount("Bank", color = Palette.Blue, currency = "EUR", id = UUID(0, 10))
        val Savings = previewAccount("Savings", color = Palette.Green, currency = "EUR", id = UUID(0, 11))
        val Data = AppBaseData("EUR", persistentListOf(Bank, Savings), persistentListOf())

        fun paid(type: TransactionType, amount: Double) = previewTransaction(
            type = type,
            account = Bank,
            amount = amount,
            time = Now,
            toAccount = Savings.takeIf { type == TransactionType.TRANSFER },
        )

        fun due(type: TransactionType, amount: Double) =
            previewTransaction(type = type, account = Bank, amount = amount, time = Now, settled = false)
    }
}
