package com.nivy.wallet.ui.edit.core

import androidx.compose.ui.graphics.Color
import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.wallet.ui.previewAccount
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import java.util.UUID

/** The accounts there are to choose from: what each holds, its cards and the one it's paid with. */
class AccountChoicesTest {
    private val bank = previewAccount("Bank", Color.Blue)
    private val credit = previewAccount("Credit card", Color.Red).copy(type = AccountType.CREDIT_CARD)
    private val cash = previewAccount("Cash", Color.Green)
    private val visa = card("Visa", bank)
    private val gold = card("Gold", bank)
    private val amex = card("Amex", credit)

    @Test
    fun `an expense is paid from an account or with one of its cards, a credit card account with its own`() {
        choices(TransactionType.EXPENSE) shouldBe listOf(
            AccountChoice(bank, cards = persistentListOf(visa, gold)),
            AccountChoice(credit, cards = persistentListOf(amex), ownCard = amex),
            AccountChoice(cash),
        )
    }

    @Test
    fun `a transfer can be paid with a card too, and none is a credit card account's own`() {
        choices(TransactionType.TRANSFER) shouldBe listOf(
            AccountChoice(bank, cards = persistentListOf(visa, gold)),
            AccountChoice(credit, cards = persistentListOf(amex)),
            AccountChoice(cash),
        )
    }

    @Test
    fun `an income has no cards, and neither has the account a transfer goes to`() {
        val withoutCards = listOf(AccountChoice(bank), AccountChoice(credit), AccountChoice(cash))

        choices(TransactionType.INCOME) shouldBe withoutCards
        choices(TransactionType.EXPENSE).withoutCards() shouldBe withoutCards
    }

    @Test
    fun `each account has its own balance, or none while it isn't known`() {
        // given
        val balances = mapOf(cash.id to 0.0, bank.id to -12.5)

        // when
        val choices = accountChoices(listOf(bank, credit, cash), balances, emptyList(), TransactionType.EXPENSE)

        // then
        choices.map { it.balance } shouldBe listOf(-12.5, null, 0.0)
        choices.withoutCards().map { it.balance } shouldBe listOf(-12.5, null, 0.0)
    }

    private fun choices(type: TransactionType) =
        accountChoices(listOf(bank, credit, cash), emptyMap(), listOf(visa, amex, gold), type)

    private fun card(name: String, account: Account) = CreditCard(
        id = CreditCardId(UUID.randomUUID()),
        account = account.id,
        name = NotBlankTrimmedString.unsafe(name),
        chargeDay = 5,
        statementClosingDay = null,
        creditLimit = null,
    )
}
