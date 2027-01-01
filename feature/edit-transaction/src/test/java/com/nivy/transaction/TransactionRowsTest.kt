package com.nivy.transaction

import androidx.compose.ui.semantics.Role
import com.nivy.base.model.TransactionType
import com.nivy.navigation.EditTransactionScreen
import com.nivy.transaction.EditTransactionViewEvent.OnAmountChanged
import com.nivy.transaction.EditTransactionViewEvent.OnDateTimeChanged
import com.nivy.transaction.EditTransactionViewEvent.OnDueDateChanged
import com.nivy.transaction.EditTransactionViewEvent.OnLeftOutChanged
import com.nivy.wallet.domain.data.CustomExchangeRateState
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime

/** What the editor's rows read, each its name and what the transaction has, in their order on the panel. */
class TransactionRowsTest : EditorTapTest() {
    @Test
    fun `an expense says what it's paid from, its category, when it was made and its tags`() {
        rowsOf(SampleExpense) shouldBe listOf(
            "Pay with: Bank",
            "Category: Groceries",
            "Date: Nov 3, 5:30 PM",
            "Tags: Holiday",
            "Leave out of statistics",
        )
    }

    @Test
    fun `a new expense offers what it doesn't have yet, and is made now`() {
        rowsOf(NewExpense, screen = New.copy(amount = 42.5)) shouldBe listOf(
            "Pay with: Bank",
            "Category: Add",
            "Date: Today, 12:00 PM",
            "Tags: Add",
            "Leave out of statistics",
        )
    }

    @Test
    fun `paid with a card, it names the card, the account that's charged, and the day`() {
        rowsOf(PaidByCard).first() shouldBe "Pay with: Visa, Charged to Bank on Dec\u00A05"
    }

    @Test
    fun `a payment to come has the day it's planned for instead, and no day its card charges yet`() {
        rowsOf(PlannedRent.copy(creditCard = SampleVisa)) shouldBe listOf(
            "Pay with: Visa, Charged to Bank",
            "Category: Rent",
            "Planned for: Nov 20",
            "Tags: Add",
            "Leave out of statistics",
        )
    }

    @Test
    fun `an income says where the money is added`() {
        rowsOf(Income) shouldBe listOf(
            "Add money to: Bank",
            "Category: Salary",
            "Date: Nov 3, 5:30 PM",
            "Tags: Add",
            "Leave out of statistics",
        )
    }

    @Test
    fun `a transfer says where from and where to, and at what rate between two currencies`() {
        rowsOf(HolidayMoney) shouldBe listOf(
            "From: Bank",
            "To: Travel card",
            "Rate: 1\u00A0EUR =\u00A01.08\u00A0USD",
            "Category: Add",
            "Date: Nov 3, 5:30 PM",
            "Tags: Add",
            "Leave out of statistics",
        )

        // One without the account it goes to yet has no rate either.
        val without = HolidayMoney.copy(toAccount = null, customExchangeRateState = CustomExchangeRateState())
        rowsOf(without).take(3) shouldBe listOf("From: Bank", "To: Choose", "Category: Add")
    }

    @Test
    fun `a loan's says whose loan it is, which is only read`() {
        rowsOf(LoanRecord).take(3) shouldBe listOf("Pay with: Bank", "Loan: Anna", "Category: Add")

        // when
        val names = listOf("Pay with", "Loan", "Category", "Tags")
        var roles = emptyList<Role?>()
        open(LoanRecord, { roles = names.map { roleOf(it) } })

        // then
        roles shouldBe listOf(Role.Button, null, Role.Button, Role.Button)
    }

    @Test
    fun `a day near is named, and so is one a payment is planned for`() {
        mapOf("2026-11-07" to "Today", "2026-11-06" to "Yesterday", "2026-11-05" to "Nov 5").forEach { (day, name) ->
            withClue(day) {
                rowsOf(SampleExpense.copy(dateTime = Instant.parse("${day}T09:05:00Z")))[2] shouldBe
                    "Date: $name, 9:05 AM"
            }
        }
        rowsOf(PlannedRent.copy(dueDate = Instant.parse("2026-11-08T12:00:00Z")))[2] shouldBe "Planned for: Tomorrow"
    }

    @Test
    fun `a tap on the day it's planned for picks another, at noon, once what's typed is taken`() {
        // when: the picker picks the day after the one it opens on, the 20th
        open(PlannedRent, tap("950.00 EUR"), *keys("9"), tap("Planned for"))

        // then
        events shouldBe listOf(OnAmountChanged(9.0), OnDueDateChanged(LocalDateTime.of(2026, 11, 21, 12, 0)))
        words shouldNotContain "Enter"
    }

    @Test
    fun `a day or a time picked for a new one, which has none until it's saved, goes with the other part of now`() {
        // when
        open(NewExpense, tap("Today"), tap("12:00 PM"), screen = New)

        // then
        events shouldBe listOf(
            OnDateTimeChanged(LocalDateTime.of(2026, 11, 8, 12, 0)),
            OnDateTimeChanged(LocalDateTime.of(2026, 11, 7, 18, 45)),
        )
    }

    @Test
    fun `every tag is named`() {
        rowsOf(PaidByCard)[3] shouldBe "Tags: Holiday, Work"
    }

    @Test
    fun `leaving it out of the statistics is a switch, turned from anywhere on its row`() {
        // when
        var role: Role? = null
        open(SampleExpense, { role = roleOf("Leave out of statistics") }, tap("Leave out of statistics"))

        // then
        role shouldBe Role.Switch
        events shouldBe listOf(OnLeftOutChanged(true))

        // when
        events.clear()
        open(PaidByCard, tap("Leave out of statistics"))

        // then
        events shouldBe listOf(OnLeftOutChanged(false))
    }

    // The panel's rows from the top, each "Its name: what it has", as they're read after the text.
    private fun rowsOf(
        state: EditTransactionViewState,
        screen: EditTransactionScreen = Saved.copy(type = state.transactionType),
    ): List<String> {
        open(state, screen = screen)
        val account = when (state.transactionType) {
            TransactionType.EXPENSE -> "Pay with"
            TransactionType.INCOME -> "Add money to"
            TransactionType.TRANSFER -> "From"
        }
        val rows = mutableListOf<MutableList<String>>()
        // The last word is the main action's, at the page's foot.
        words.dropWhile { it != account }.dropLast(1).forEach { word ->
            if (word == account || word in Names) rows += mutableListOf(word) else rows.last() += word
        }
        return rows.map { listOfNotNull(it.first(), it.drop(1).joinToString().ifEmpty { null }).joinToString(": ") }
    }

    private companion object {
        val Names = setOf(
            "To",
            "Rate",
            "Loan",
            "Category",
            "Planned for",
            "Date",
            "Tags",
            "Leave out of statistics",
        )
    }
}
