package com.nivy.wallet.ui.edit.core

import androidx.compose.ui.graphics.Color
import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.domain.usecase.account.ShownBalancesUseCase
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCreditCard
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * An editor's accounts: those a saved item and a new one show with, which there are to choose from, and
 * what each holds, read when it's asked for.
 */
class EditorAccountsTest {
    private val old = previewAccount("Old bank", Color.Gray).copy(archived = true)
    private val bank = previewAccount("Bank", Color.Blue)
    private val credit = previewAccount("Credit card", Color.Red).copy(type = AccountType.CREDIT_CARD)
    private val cash = previewAccount("Cash", Color.Green)
    private val all = listOf(old, bank, credit, cash)

    private val visa = previewCreditCard("Visa", bank)
    private val amex = previewCreditCard("Amex", credit)
    private val oldVisa = previewCreditCard("Old Visa", old)

    private val accountRepository = mockk<AccountRepository>()
    private val shownBalances = mockk<ShownBalancesUseCase> {
        coEvery { shownBalances(any()) } answers {
            firstArg<List<Account>>().associate { it.id to if (it == cash) 64.0 else 1_284.3 }
        }
    }
    private val accounts = EditorAccounts(
        accountRepository = accountRepository,
        creditCardRepository = mockk<CreditCardRepository> {
            coEvery { findAll() } returns listOf(visa, amex, oldVisa)
        },
        shownBalances = shownBalances,
        scope = CoroutineScope(Dispatchers.Unconfined),
    ).also { runBlocking { it.readCreditCards() } }

    @Test
    fun `a saved item shows on its accounts and with its card, archived or not`() {
        // when
        accounts.show(all, account = old.id, toAccount = cash.id, creditCard = oldVisa.id)

        // then
        accounts.account shouldBe old
        accounts.toAccount shouldBe cash
        accounts.creditCard shouldBe oldVisa
    }

    @Test
    fun `an archived account isn't there to choose, unless it's the item's own, on either side`() {
        // when
        accounts.show(all, account = bank.id, toAccount = null, creditCard = null)

        // then
        toChoose() shouldBe listOf(bank, credit, cash)

        // when
        accounts.show(all, account = old.id, toAccount = null, creditCard = null)

        // then
        toChoose() shouldBe all

        // when
        accounts.show(all, account = bank.id, toAccount = old.id, creditCard = null)

        // then
        toChoose() shouldBe all
    }

    @Test
    fun `with every account archived, all of them are there to choose`() {
        // given
        val archived = listOf(bank, cash).map { it.copy(archived = true) }

        // when
        accounts.showNew(archived, TransactionType.EXPENSE, account = null, toAccount = null, creditCard = null)

        // then
        accounts.account shouldBe archived.first()
        toChoose() shouldBe archived
    }

    @Test
    fun `a transfer is refused without an account to go to, or to its own, and nothing else is`() {
        // given
        accounts.show(all, account = bank.id, toAccount = null, creditCard = null)

        // then
        accounts.refusal(TransactionType.TRANSFER) shouldBe R.string.msg_select_account_to_transfer
        accounts.refusal(TransactionType.EXPENSE) shouldBe null

        // when: its own, archived since
        accounts.toAccount = bank.copy(archived = true)

        // then
        accounts.refusal(TransactionType.TRANSFER) shouldBe
            R.string.msg_source_account_destination_account_same_for_transfer

        // when
        accounts.toAccount = cash

        // then
        accounts.refusal(TransactionType.TRANSFER) shouldBe null
    }

    @Test
    fun `a new item shows on the accounts it's opened with, or on the first there is`() {
        // when
        accounts.showNew(all, TransactionType.TRANSFER, cash.id.value, toAccount = bank.id.value, creditCard = null)

        // then
        accounts.account shouldBe cash
        accounts.toAccount shouldBe bank

        // when: none is given
        accounts.showNew(all, TransactionType.EXPENSE, account = null, toAccount = null, creditCard = null)

        // then
        accounts.account shouldBe bank
        accounts.toAccount shouldBe null

        // when: they're archived since
        accounts.showNew(all, TransactionType.TRANSFER, old.id.value, toAccount = old.id.value, creditCard = null)

        // then
        accounts.account shouldBe bank
        accounts.toAccount shouldBe null
        toChoose() shouldBe listOf(bank, credit, cash)
    }

    @Test
    fun `a new item is paid with its account's card it's opened with, or as a new expense on it is`() {
        fun cardOf(type: TransactionType, account: Account, card: String?) = run {
            val given = listOf(visa, amex, oldVisa).find { it.name.value == card }
            accounts.showNew(all, type, account.id.value, toAccount = null, creditCard = given?.id?.value)
            accounts.creditCard
        }

        cardOf(TransactionType.EXPENSE, bank, "Visa") shouldBe visa
        cardOf(TransactionType.TRANSFER, bank, "Visa") shouldBe visa
        cardOf(TransactionType.EXPENSE, bank, card = null) shouldBe null
        // Another account's can't pay for it, as when its own is archived since.
        cardOf(TransactionType.EXPENSE, old, "Old Visa") shouldBe null
        cardOf(TransactionType.EXPENSE, credit, card = null) shouldBe amex
        cardOf(TransactionType.INCOME, credit, card = null) shouldBe null
    }

    @Test
    fun `another type starts with its own default card`() {
        // given
        accounts.show(all, account = credit.id, toAccount = null, creditCard = amex.id)

        // then
        listOf(
            TransactionType.INCOME to null,
            TransactionType.TRANSFER to null,
            TransactionType.EXPENSE to amex,
        ).forEach { (type, card) ->
            accounts.changeType(type)
            accounts.creditCard shouldBe card
        }
    }

    @Test
    fun `what the accounts hold is read when it's asked for, and not kept for the next item`() {
        // when
        accounts.show(all, account = bank.id, toAccount = null, creditCard = null)

        // then
        balances() shouldBe listOf(null, null, null)

        // when
        accounts.readBalances()

        // then
        balances() shouldBe listOf(1_284.3, 1_284.3, 64.0)
        coVerify(exactly = 1) { shownBalances.shownBalances(listOf(bank, credit, cash)) }

        // when
        accounts.show(all, account = cash.id, toAccount = null, creditCard = null)

        // then
        balances() shouldBe listOf(null, null, null)
    }

    @Test
    fun `a new account is there to choose, with what it holds, and the item's own stay as they are`() {
        // given: archived, both only there as they're its own
        val older = previewAccount("Older bank", Color.Gray).copy(archived = true)
        accounts.show(all + older, account = old.id, toAccount = older.id, creditCard = oldVisa.id)
        val savings = previewAccount("Savings", Color.Yellow)
        coEvery { accountRepository.findAll() } returns all + older + savings

        // when
        runBlocking { accounts.onAccountCreated() }

        // then
        toChoose() shouldBe all + older + savings
        balances().last() shouldBe 1_284.3
        accounts.account shouldBe old
        accounts.toAccount shouldBe older
        accounts.creditCard shouldBe oldVisa
    }

    private fun toChoose(): List<Account> = choices().map { it.account }

    private fun balances(): List<Double?> = choices().map { it.balance }

    private fun choices(): List<AccountChoice> {
        var choices = emptyList<AccountChoice>()
        runComposeTest(present = { accounts.choices(TransactionType.EXPENSE) }) { choices = this }
        return choices
    }
}
