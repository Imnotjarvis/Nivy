package com.nivy.transaction

import com.nivy.base.model.AccountType
import com.nivy.data.model.Account
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.transaction.EditTransactionViewEvent.CreateAccount
import com.nivy.transaction.EditTransactionViewEvent.OnMoveCharge
import com.nivy.transaction.EditTransactionViewEvent.OnPayWithChanged
import com.nivy.transaction.EditTransactionViewEvent.OnToAccountChanged
import com.nivy.wallet.data.EditTransactionDisplayLoan
import com.nivy.wallet.ui.edit.core.AccountChoice
import com.nivy.wallet.ui.previewAccount
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test

/**
 * The sheet the editor's account is chosen on, opened from its row: what it lists, what's chosen on it,
 * and what a tap on each of its rows changes.
 */
class EditTransactionAccountSheetTest : EditorTapTest() {
    // What's chosen on the sheet as the test looks.
    private var selected = emptyList<String>()
    private val look = { selected = chosen() }

    @Test
    fun `it lists every account with what it holds, and under it its cards`() {
        // when
        open(SampleExpense, tap("Pay with"), look)

        // then
        sheet("Pay with") shouldBe listOf(
            "Bank",
            "1,284.30 EUR",
            "Visa",
            "Charged on day\u00A05",
            "Revolut",
            "312.08 EUR",
            "Cash",
            "64.00 EUR",
            "Savings",
            "5,400.00 EUR",
            "Travel card",
            "210.50 USD",
            "Add account",
        )
        selected shouldBe listOf("Bank", "1,284.30 EUR")
    }

    @Test
    fun `paid with a card, only the card is chosen, with the day it charges this`() {
        // when
        open(PaidByCard, tap("Pay with"), look)

        // then
        selected shouldBe listOf("Visa", "Charged Dec\u00A05")
        sheet("Pay with") shouldContainAll listOf("Bank", "1,284.30 EUR")

        // when: one to come has no day yet
        open(PlannedRent.copy(creditCard = SampleVisa), tap("Pay with"), look)

        // then
        selected shouldBe listOf("Visa", "Charged on day\u00A05")
    }

    @Test
    fun `a tap on another account, or on a card, picks it and closes`() {
        // when
        open(SampleExpense, tap("Pay with"), tap("Revolut"))

        // then
        events shouldBe listOf(OnPayWithChanged(SampleAccounts[1].account, creditCard = null))
        words shouldContain "Revolut"
        words shouldNotContain "Add account"

        // when
        events.clear()
        open(SampleExpense, tap("Pay with"), tap("Visa"))

        // then
        events shouldBe listOf(OnPayWithChanged(SampleBank, SampleVisa))
        words shouldContainAll listOf("Visa", "Charged to Bank on Dec\u00A05")
        words shouldNotContain "Add account"
    }

    @Test
    fun `a tap on what's chosen only closes, the card's charge staying as it's moved`() {
        listOf(SampleExpense to "Bank", PaidByCard to "Visa").forEach { (state, name) ->
            // when
            open(state, tap("Pay with"), tap(name))

            // then
            events.shouldBeEmpty()
            words shouldNotContain "Add account"
        }
    }

    @Test
    fun `the account of the card it's paid with pays from the account itself`() {
        // when
        open(PaidByCard, tap("Pay with"), tap("Bank"))

        // then
        events shouldBe listOf(OnPayWithChanged(SampleBank, creditCard = null))
    }

    @Test
    fun `a credit card account pays with its own card, and tapped again from the account itself`() {
        // when
        open(SampleExpense.withAmex(), tap("Pay with"), tap("Amex account"))

        // then
        events shouldBe listOf(OnPayWithChanged(AmexAccount, Amex))

        // when
        open(SampleExpense.withAmex(), tap("Pay with"), tap("Amex account"), tap("Pay with"), tap("Amex account"))

        // then
        events.takeLast(2) shouldBe
            listOf(OnPayWithChanged(AmexAccount, Amex), OnPayWithChanged(AmexAccount, creditCard = null))
    }

    @Test
    fun `under the card chosen, its charge moves by a month, and the sheet stays open`() {
        // when
        open(PaidByCard, tap("Pay with"), tap("A month earlier"), tap("A month later"))

        // then
        events shouldBe listOf(OnMoveCharge(-1), OnMoveCharge(1))
        words shouldContain "Add account"

        // when: it's charged as early as it can be
        open(PaidByCard.copy(charge = SampleCharge.copy(canMoveEarlier = false)), tap("Pay with"))

        // then
        words shouldContain "A month later"
        words shouldNotContain "A month earlier"
    }

    @Test
    fun `the charge moves only under a card that's chosen, and has a day it charges`() {
        listOf(SampleExpense, PlannedRent.copy(creditCard = SampleVisa)).forEach { state ->
            // when
            open(state, tap("Pay with"))

            // then
            words shouldContain "Visa"
            words shouldNotContain "A month later"
        }
    }

    @Test
    fun `a transfer goes to an account itself, not to a card, and is paid from either`() {
        // when
        open(HolidayMoney, tap("To"), look)

        // then
        sheet("To") shouldBe listOf(
            "Bank",
            "1,284.30 EUR",
            "Revolut",
            "312.08 EUR",
            "Cash",
            "64.00 EUR",
            "Savings",
            "5,400.00 EUR",
            "Travel card",
            "210.50 USD",
            "Add account",
        )
        selected shouldBe listOf("Travel card", "210.50 USD")

        // when
        open(HolidayMoney, tap("To"), tap("Savings"))

        // then
        events shouldBe listOf(OnToAccountChanged(SampleAccounts[3].account))
        words shouldNotContain "Add account"

        // when
        open(HolidayMoney, tap("From"))

        // then
        sheet("From").take(4) shouldBe listOf("Bank", "1,284.30 EUR", "Visa", "Charged on day\u00A05")
    }

    @Test
    fun `an income's sheet is titled as its row`() {
        // when
        open(Income, tap("Add money to"), look)

        // then
        sheet("Add money to").last() shouldBe "Add account"
        selected shouldBe listOf("Bank", "1,284.30 EUR")
    }

    @Test
    fun `while balances are hidden, or not read yet, the accounts have none`() {
        // when
        val hidden = SampleAccounts.map { it.copy(balance = null) }.toImmutableList()
        open(SampleExpense.copy(accountChoices = hidden), tap("Pay with"))

        // then
        sheet("Pay with") shouldBe listOf(
            "Bank",
            "Visa",
            "Charged on day\u00A05",
            "Revolut",
            "Cash",
            "Savings",
            "Travel card",
            "Add account",
        )
    }

    @Test
    fun `a new account is added in a dialog over the sheet, and is on it then to tap`() {
        // given
        val wallet = previewAccount("Wallet", Palette.Blue, currency = "EUR")

        // when
        open(
            SampleExpense,
            tap("Pay with"),
            tap("Add account"),
            type("Wallet", field = 1),
            tap("Add"),
            { state = state.copy(accountChoices = (SampleAccounts + AccountChoice(wallet)).toImmutableList()) },
            look,
            tap("Wallet"),
        )

        // then
        read.any { "New account" in it && "Add account" in it } shouldBe true
        val (created, picked) = events
        (created as CreateAccount).data.run { name to currency } shouldBe ("Wallet" to "EUR")
        // Until it's tapped, what it's paid with stays.
        selected shouldBe listOf("Bank", "1,284.30 EUR")
        picked shouldBe OnPayWithChanged(wallet, creditCard = null)
        words shouldNotContain "Add account"
    }

    @Test
    fun `a loan's own transaction asks before it moves to an account in another currency, and keeps the card`() {
        // given
        val card = card("Travel Visa", SampleTravelCard)
        val loan = SampleExpense.copy(
            displayLoanHelper = EditTransactionDisplayLoan(isLoan = true, loanName = "Anna", currency = "EUR"),
            accountChoices = SampleAccounts.map { choice ->
                if (choice.account == SampleTravelCard) choice.copy(cards = persistentListOf(card)) else choice
            }.toImmutableList(),
        )

        // when
        open(loan, tap("Pay with"), tap("Travel Visa"))

        // then
        question() shouldBe "Travel card is in USD, so 42.50\u00A0EUR becomes 42.50\u00A0USD."
        events.shouldBeEmpty()

        // when
        open(loan, tap("Pay with"), tap("Travel Visa"), tap("Change account"))

        // then
        events shouldBe listOf(OnPayWithChanged(SampleTravelCard, card))

        // when: another account in the same currency
        events.clear()
        open(loan, tap("Pay with"), tap("Cash"))

        // then
        words shouldNotContain "Change the account?"
        events shouldBe listOf(OnPayWithChanged(SampleAccounts[2].account, creditCard = null))
    }

    @Test
    fun `it says that a loan's payments in other currencies count at today's rate only with some in another`() {
        // given
        val anna = EditTransactionDisplayLoan(isLoan = true, loanName = "Anna", currency = "EUR")
        val becomes = "Travel card is in USD, so 42.50\u00A0EUR becomes 42.50\u00A0USD."

        // when
        val inBoth = anna.copy(paymentCurrencies = persistentSetOf("EUR", "USD"))
        open(SampleExpense.copy(displayLoanHelper = inBoth), tap("Pay with"), tap("Travel card"))

        // then
        question() shouldBe "$becomes Payments in other currencies count toward it at today's rate."

        // when
        val inDollars = anna.copy(paymentCurrencies = persistentSetOf("USD"))
        open(SampleExpense.copy(displayLoanHelper = inDollars), tap("Pay with"), tap("Travel card"))

        // then
        question() shouldBe becomes
    }

    @Test
    fun `a loan's payment asks what changes for it, by whether the account is in the loan's currency`() {
        // given: Anna's loan is in euros
        val payment = LoanRecord.copy(
            displayLoanHelper = LoanRecord.displayLoanHelper.copy(currency = "EUR"),
        )

        // when
        open(payment, tap("Pay with"), tap("Travel card"))

        // then
        question() shouldBe "Travel card is in USD, so 200.00\u00A0EUR becomes 200.00\u00A0USD. " +
            "It counts toward the loan at today's rate. The loan's other payments don't change."
        events.shouldBeEmpty()

        // when: it's in dollars, and goes back
        open(payment.copy(account = SampleTravelCard, currency = "USD"), tap("Pay with"), tap("Bank"))

        // then
        question() shouldBe "Bank is in EUR, so 200.00\u00A0USD becomes 200.00\u00A0EUR. " +
            "The loan's other payments don't change."

        // when
        open(payment, tap("Pay with"), tap("Travel card"), closeSheet())

        // then
        words shouldNotContain "Change the account?"
        words shouldContain "200.00 EUR"
        events.shouldBeEmpty()
    }

    @Test
    fun `while a loan is worked out again, the wait says so`() {
        // when
        open(LoanRecord.copy(backgroundProcessingStarted = true))

        // then
        words.takeLast(2) shouldBe listOf("Recalculating payments", "Converting each payment at today's rate")
    }

    // What the question about another currency says, under its title.
    private fun question(): String = words[words.lastIndexOf("Change the account?") + 1]

    // What the sheet reads under its title, which the row it's opened from has too.
    private fun sheet(title: String): List<String> = words.drop(words.lastIndexOf(title) + 1)

    private fun EditTransactionViewState.withAmex(): EditTransactionViewState {
        val amex = AccountChoice(AmexAccount, balance = -80.0, cards = persistentListOf(Amex), ownCard = Amex)
        return copy(accountChoices = (accountChoices + amex).toImmutableList())
    }

    private companion object {
        val AmexAccount = previewAccount("Amex account", Palette.Purple1).copy(type = AccountType.CREDIT_CARD)
        val Amex = card("Amex", AmexAccount)

        fun card(name: String, account: Account): CreditCard = SampleVisa.copy(
            id = CreditCardId(account.id.value),
            account = account.id,
            name = NotBlankTrimmedString.unsafe(name),
        )
    }
}
