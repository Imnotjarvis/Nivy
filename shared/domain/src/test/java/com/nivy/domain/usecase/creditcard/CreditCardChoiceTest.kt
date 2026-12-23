package com.nivy.domain.usecase.creditcard

import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.util.UUID

class CreditCardChoiceTest {
    private val bank = account("Bank", AccountType.BANK)
    private val credit = account("Credit card", AccountType.CREDIT_CARD)
    private val visa = card("Visa", bank)
    private val gold = card("Gold", credit)
    private val second = card("Second", credit)
    private val cards = listOf(visa, gold, second)

    @Test
    fun `an account's row pays from the account, whichever of its cards was chosen`() {
        tap(bank, chosen = null) shouldBe null
        tap(bank, chosen = visa) shouldBe null
        tap(bank, chosen = gold) shouldBe null
    }

    @Test
    fun `a credit card account's row pays with its own card, as a new expense on it does`() {
        tap(credit, chosen = null) shouldBe gold
        tap(credit, chosen = visa) shouldBe gold
        tap(credit, chosen = second) shouldBe gold
    }

    @Test
    fun `tapped with its own card chosen, it pays from the account itself`() {
        tap(credit, chosen = gold) shouldBe null
    }

    @Test
    fun `a transfer from a credit card account is made from the account`() {
        tap(credit, chosen = null, type = TransactionType.TRANSFER) shouldBe null
        tap(credit, chosen = gold, type = TransactionType.TRANSFER) shouldBe null
    }

    private fun tap(
        account: Account,
        chosen: CreditCard?,
        type: TransactionType = TransactionType.EXPENSE,
    ): CreditCard? = cardOfTappedAccount(ownCard = defaultCreditCard(cards, account, type), chosen = chosen)

    private fun account(name: String, type: AccountType) = Account(
        id = AccountId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        asset = AssetCode.unsafe("EUR"),
        color = ColorInt(0),
        icon = null,
        includeInBalance = true,
        type = type,
        archived = false,
        orderNum = 0.0,
    )

    private fun card(name: String, account: Account) = CreditCard(
        id = CreditCardId(UUID.randomUUID()),
        account = account.id,
        name = NotBlankTrimmedString.unsafe(name),
        chargeDay = 5,
        statementClosingDay = null,
        creditLimit = null,
    )
}
