package com.nivy.planned.edit

import androidx.compose.ui.semantics.Role
import com.nivy.base.model.TransactionType
import com.nivy.planned.edit.EditPlannedScreenEvent.OnAutomaticChanged
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnAmountChanged
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnPayWithChanged
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnToAccountChanged
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDateTime

/**
 * What the planned payment editor's rows read, each its name and what the plan has, in their order on the
 * panel, and what a tap on each of them does.
 */
class PlanRowsTest : PlanTapTest() {
    /** What the page read as the test took a [look]. */
    private var seen = emptyList<String>()
    private val look = { seen = words }

    @Test
    fun `a plan says what it's paid from, its category, how often from when, and whether it's added by itself`() {
        rowsOf(SampleRent) shouldBe listOf(
            "Pay with: Bank",
            "Category: Housing",
            "Repeats: Every month, From Dec\u00A01, no end",
            "Add automatically",
        )
    }

    @Test
    fun `a new plan offers what it doesn't have yet`() {
        rowsOf(NewPlan) shouldBe listOf(
            "Pay with: Bank",
            "Category: Add",
            "Planned for: Add",
            "Add automatically",
        )
    }

    @Test
    fun `paid with a card it names the card and the account, and one that ends says until when`() {
        rowsOf(PaidByCard) shouldBe listOf(
            "Pay with: Visa, Charged to Bank",
            "Category: Housing",
            "Repeats: Every month, From Dec\u00A01 to Nov\u00A030,\u00A02027",
            "Add automatically",
        )
    }

    @Test
    fun `an income says where the money is added, and a transfer where from and where to`() {
        rowsOf(SampleRent.withForm { copy(type = TransactionType.INCOME) }).first() shouldBe "Add money to: Bank"
        rowsOf(ToSavings).take(3) shouldBe listOf("From: Bank", "To: Savings", "Category: Add")
        rowsOf(ToSavings.withForm { copy(toAccount = null) })[1] shouldBe "To: Choose"
    }

    @Test
    fun `a one-time plan says its day, by its name while it's near`() {
        mapOf(16 to "Today", 17 to "Tomorrow", 20 to "Nov 20").forEach { (day, name) ->
            withClue(name) {
                val plan = Deposit.copy(startDate = LocalDateTime.of(2026, 11, day, 12, 0))
                rowsOf(plan)[2] shouldBe "Planned for: $name"
            }
        }
    }

    @Test
    fun `a tap on the schedule opens it as it is, whatever kind it is`() {
        mapOf(
            SampleRent to "Repeats",
            PaidByCard to "Repeats",
            Deposit to "Planned for",
            WithoutSchedule to "Planned for",
        ).forEach { (plan, row) ->
            withClue(rowsOf(plan)[2]) {
                // when
                open(plan, tap(row))

                // then
                words shouldContain "Schedule"
            }
        }
    }

    @Test
    fun `an account chosen on its sheet, or its card, pays from now on, and is sent once`() {
        // when
        open(SampleRent, tap("Pay with"), look, tap("Savings"))

        // then
        seen shouldContainAll listOf("Bank", "1,284.30 EUR", "Visa", "Savings", "5,400.00 EUR", "Add account")
        events shouldBe listOf(OnPayWithChanged(SampleSavings, creditCard = null))
        words shouldContain "Savings"
        words shouldNotContain "Add account"

        // when
        events.clear()
        open(SampleRent, tap("Pay with"), tap("Visa"))

        // then
        events shouldBe listOf(OnPayWithChanged(SampleBank, SampleVisa))
        words shouldContainAll listOf("Visa", "Charged to Bank")
    }

    @Test
    fun `the card chosen has no month to move its charge by, as each payment has its own`() {
        // when
        open(PaidByCard, tap("Pay with"), { seen = chosen() })

        // then
        seen shouldContain "Visa"
        words shouldNotContain "A month later"
    }

    @Test
    fun `where a transfer goes is chosen among the accounts, without their cards`() {
        // when
        open(ToSavings.withForm { copy(toAccount = null) }, tap("To"), look, tap("Savings"))

        // then
        seen shouldNotContain "Visa"
        events shouldBe listOf(OnToAccountChanged(SampleSavings))
        words shouldNotContain "Choose"
    }

    @Test
    fun `a new account is made over the sheet, which stays open`() {
        // when
        open(SampleRent, tap("Pay with"), tap("Add account"))

        // then
        words shouldContainAll listOf("New account", "5,400.00 EUR")
        events.shouldBeEmpty()
    }

    @Test
    fun `being added by itself is a switch, turned from anywhere on its row, once what's typed is taken`() {
        // when
        var role: Role? = null
        open(SampleRent, { role = roleOf("Add automatically") }, tap("950.00 EUR"), tap("9"), tap("Add automatically"))

        // then
        role shouldBe Role.Switch
        events shouldBe listOf(OnAmountChanged(9.0), OnAutomaticChanged(true))
        words shouldNotContain "Enter"

        // when
        events.clear()
        open(PaidByCard, tap("Add automatically"))

        // then
        events shouldBe listOf(OnAutomaticChanged(false))
    }

    // The panel's rows from the top, each "Its name: what it has", as they're read after the text.
    private fun rowsOf(state: EditPlannedScreenState): List<String> {
        open(state)
        val account = when (state.form.type) {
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
        val Names = setOf("To", "Category", "Repeats", "Planned for", "Add automatically")
    }
}
