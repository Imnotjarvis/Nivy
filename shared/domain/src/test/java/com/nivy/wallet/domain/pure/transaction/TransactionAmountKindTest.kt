package com.nivy.wallet.domain.pure.transaction

import com.nivy.base.model.TransactionType
import com.nivy.data.model.AccountId
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.domain.usecase.account.AdjustAccountBalanceUseCase.Companion.AdjustTitle
import com.nivy.domain.usecase.transaction.newTransaction
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** What a transaction's amount is hidden by: its type, unless it says a balance or a loan's size too. */
class TransactionAmountKindTest {
    @Test
    fun `an income is income, and an expense or a transfer spending`() {
        TransactionType.entries.associateWith { transaction(it).amountKind } shouldBe mapOf(
            TransactionType.INCOME to AmountKind.Income,
            TransactionType.EXPENSE to AmountKind.Spending,
            TransactionType.TRANSFER to AmountKind.Spending,
        )
    }

    @Test
    fun `one that adjusts a balance says it too, whichever way it went`() {
        transaction(TransactionType.INCOME, title = AdjustTitle).amountKind shouldBe AmountKind.Mixed
        transaction(TransactionType.EXPENSE, title = AdjustTitle).amountKind shouldBe AmountKind.Mixed
        transaction(TransactionType.INCOME, title = "Salary").amountKind shouldBe AmountKind.Income
    }

    @Test
    fun `a whole loan come to its account is as much as the loan, and its payments are by their type`() {
        // given
        val loan = UUID.randomUUID()
        val payment = UUID.randomUUID()

        // then
        transaction(TransactionType.INCOME, loan = loan).amountKind shouldBe AmountKind.Mixed
        transaction(TransactionType.EXPENSE, loan = loan).amountKind shouldBe AmountKind.Mixed
        transaction(TransactionType.EXPENSE, loan = loan, payment = payment).amountKind shouldBe AmountKind.Spending
        transaction(TransactionType.INCOME, loan = loan, payment = payment).amountKind shouldBe AmountKind.Income
    }

    @Test
    fun `a row's type, title and loan say its amount's kind, as the transaction's do`() {
        transactionAmountKind(TransactionType.INCOME, title = "Salary") shouldBe AmountKind.Income
        transactionAmountKind(TransactionType.EXPENSE, title = null) shouldBe AmountKind.Spending
        transactionAmountKind(TransactionType.EXPENSE, title = AdjustTitle) shouldBe AmountKind.Mixed
        transactionAmountKind(TransactionType.INCOME, title = "Car", isWholeLoan = true) shouldBe AmountKind.Mixed
    }

    @Test
    fun `a total tells a balance when every transaction in it does, and with one more it doesn't`() {
        // given
        val start = transaction(TransactionType.INCOME, title = AdjustTitle)
        val wholeLoan = transaction(TransactionType.INCOME, loan = UUID.randomUUID())
        val salary = transaction(TransactionType.INCOME, title = "Salary")

        // then
        listOf(start, wholeLoan).totalKind(AmountKind.Income) shouldBe AmountKind.Mixed
        listOf(start, wholeLoan, salary).totalKind(AmountKind.Income) shouldBe AmountKind.Income
        emptyList<Transaction>().totalKind(AmountKind.Income) shouldBe AmountKind.Income
    }

    @Test
    fun `what income less expenses comes to tells a balance when all of either does`() {
        // given
        val start = transaction(TransactionType.INCOME, title = AdjustTitle)
        val salary = transaction(TransactionType.INCOME, title = "Salary")
        val lunch = transaction(TransactionType.EXPENSE, title = "Lunch")
        val adjusted = transaction(TransactionType.EXPENSE, title = AdjustTitle)

        // then
        listOf(start, lunch).netKind(AmountKind.Flow) shouldBe AmountKind.Mixed
        listOf(salary, adjusted).netKind(AmountKind.Flow) shouldBe AmountKind.Mixed
        listOf(start, salary, lunch, adjusted).netKind(AmountKind.Flow) shouldBe AmountKind.Flow
        listOf(lunch).netKind(AmountKind.Spending) shouldBe AmountKind.Spending
    }

    private fun transaction(
        type: TransactionType,
        title: String? = null,
        loan: UUID? = null,
        payment: UUID? = null,
    ): Transaction {
        val value = PositiveValue(PositiveDouble.unsafe(500.0), AssetCode.EUR)
        return newTransaction(
            type = type,
            account = AccountId(UUID.randomUUID()),
            value = value,
            title = title?.let(NotBlankTrimmedString::unsafe),
            category = null,
            time = Instant.EPOCH,
            settled = true,
            metadata = TransactionMetadata(
                recurringRuleId = null,
                paidForDateTime = null,
                loanId = loan,
                loanRecordId = payment,
                purchaseDateTime = null,
            ),
            toAccount = AccountId(UUID.randomUUID()).takeIf { type == TransactionType.TRANSFER },
            toValue = value.takeIf { type == TransactionType.TRANSFER },
        )
    }
}
