package com.nivy.domain.usecase.account

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.time.TimeProvider
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.AccountValue
import com.nivy.data.model.AccountValueId
import com.nivy.data.model.BalanceChange
import com.nivy.data.model.Expense
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.AccountValueRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.wallet.domain.pure.transaction.AccountValueFunctions
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

class AccountBalanceUseCaseTest {
    private val transactionRepository = mockk<TransactionRepository>()
    private val accountValueRepository = mockk<AccountValueRepository>()
    private val timeProvider = mockk<TimeProvider> { every { utcNow() } returns Now }

    private val useCase = AccountBalanceUseCase(
        transactionRepository,
        accountValueRepository,
        timeProvider,
        TestDispatchersProvider,
    )

    @Test
    fun `an investment account is worth its last value, with the money moved in since`() = runTest {
        // given: 1,000 in, valued at 1,300 on day 5, then 500 more in
        transactions(transferIn(1_000.0, day = 1), transferIn(500.0, day = 10))
        values(value(1_200.0, day = 3), value(1_300.0, day = 5))

        // when
        val output = balance(Investment)

        // then
        output.balance.toDouble() shouldBe 1_800.0
        output.gain?.toDouble() shouldBe 300.0
    }

    @Test
    fun `money taken out after the value comes off it`() = runTest {
        // given
        transactions(transferIn(1_000.0, day = 1), transferOut(200.0, day = 10))
        values(value(900.0, day = 5))

        // when
        val output = balance(Investment)

        // then: a loss of 100 on the 1,000 put in, and 200 taken out since
        output.balance.toDouble() shouldBe 700.0
        output.gain?.toDouble() shouldBe -100.0
    }

    @Test
    fun `the cash entered with a value counts at its amount, gaining nothing`() = runTest {
        // given: 1,000 in, of which 300 bought what's now worth 330, and 700 left as cash
        transactions(transferIn(1_000.0, day = 1))
        values(value(330.0, day = 5, cash = 700.0))

        // when
        val output = balance(Investment)

        // then
        output.balance.toDouble() shouldBe 1_030.0
        output.gain?.toDouble() shouldBe 30.0
        output.cash?.toDouble() shouldBe 700.0
    }

    @Test
    fun `money moved in after a value with cash waits as cash`() = runTest {
        // given
        transactions(transferIn(1_000.0, day = 1), transferIn(300.0, day = 10))
        values(value(330.0, day = 5, cash = 700.0))

        // when
        val output = balance(Investment)

        // then
        output.balance.toDouble() shouldBe 1_330.0
        output.gain?.toDouble() shouldBe 30.0
        output.cash?.toDouble() shouldBe 1_000.0
    }

    @Test
    fun `money moved in after a value with a cash of 0 is invested`() = runTest {
        // given
        transactions(transferIn(1_000.0, day = 1), transferIn(100.0, day = 10))
        values(value(1_050.0, day = 5, cash = 0.0))

        // when
        val output = balance(Investment)

        // then
        output.balance.toDouble() shouldBe 1_150.0
        output.gain?.toDouble() shouldBe 50.0
        output.cash shouldBe null
    }

    @Test
    fun `money taken out beyond the cash comes from the investments`() = runTest {
        // given
        transactions(transferIn(1_000.0, day = 1), transferOut(900.0, day = 10))
        values(value(330.0, day = 5, cash = 700.0))

        // when
        val output = balance(Investment)

        // then
        output.balance.toDouble() shouldBe 130.0
        output.cash?.toDouble() shouldBe 0.0
    }

    @Test
    fun `money moved in after more than the cash was taken out waits as cash`() = runTest {
        // given: 700 of the 900 taken out were all the cash, and the other 200 came from the investments
        transactions(transferIn(1_000.0, day = 1), transferOut(900.0, day = 10), transferIn(100.0, day = 12))
        values(value(330.0, day = 5, cash = 700.0))

        // when
        val output = balance(Investment)

        // then: what's invested is still worth 130
        output.balance.toDouble() shouldBe 230.0
        output.gain?.toDouble() shouldBe 30.0
        output.cash?.toDouble() shouldBe 100.0
    }

    @Test
    fun `money moved in while the balance is read is in it and in the cash, or in neither`() = runTest {
        // given: 500 more after the first read of any kind
        val before = transferIn(1_000.0, day = 1)
        values(value(330.0, day = 5, cash = 700.0))
        transactions(before, onRead = { transactions(before, transferIn(500.0, day = 10)) })

        // when
        val output = useCase.balance(Investment)

        // then: what's invested is what it was
        invested(output.balance.toDouble(), output.gain?.toDouble(), output.cash?.toDouble()) shouldBe 300.0
    }

    @Test
    fun `without cash in the last value all the money in is invested`() = runTest {
        // given
        transactions(transferIn(1_000.0, day = 1), transferIn(100.0, day = 10))
        values(value(1_050.0, day = 5))

        // when
        val output = balance(Investment)

        // then
        output.balance.toDouble() shouldBe 1_150.0
        output.cash shouldBe null
    }

    @Test
    fun `without a value the balance is what the transactions add up to`() = runTest {
        // given
        transactions(transferIn(1_000.0, day = 1))
        values()

        // when
        val output = balance(Investment)

        // then
        output.balance.toDouble() shouldBe 1_000.0
        output.gain shouldBe null
    }

    @Test
    fun `transactions dated after now don't count yet`() = runTest {
        // given: an expense charged later, after now (day 31)
        transactions(transferIn(1_000.0, day = 1), expense(40.0, day = 40))

        // when
        val output = balance(Investment.copy(type = AccountType.BANK))

        // then
        output.balance.toDouble() shouldBe 1_000.0
    }

    @Test
    fun `other accounts don't look for values`() = runTest {
        // given
        transactions(transferIn(1_000.0, day = 1), expense(40.0, day = 2))

        // when
        val output = balance(Investment.copy(type = AccountType.BANK))

        // then
        output.balance.toDouble() shouldBe 960.0
        output.gain shouldBe null
        coVerify(exactly = 0) { accountValueRepository.findByAccount(any()) }
    }

    // The balance now: the same asked for alone and with the balances at other times.
    private suspend fun balance(account: Account): AccountBalanceDetails {
        val now = useCase.balance(account)
        useCase.balances(listOf(account), listOf(day(4), Now, day(5))).single() shouldBe listOf(
            useCase.balance(account, day(4)),
            now,
            useCase.balance(account, day(5)),
        )
        return now
    }

    // The database counts the transactions dated in the range asked one by one, summed or not.
    private fun transactions(vararg transactions: Transaction, onRead: () -> Unit = {}) {
        fun changes(account: UUID, from: Instant, to: Instant) = transactions.filter { it.time in from..to }
            .map { BalanceChange(account, it.time, AccountValueFunctions.balance(it, account).toDouble()) }
            .also { onRead() }
        coEvery { transactionRepository.balance(any(), any(), any()) } answers {
            // AccountId, a value class, comes as the UUID it wraps.
            changes(firstArg(), secondArg(), thirdArg()).sumOf { it.amount }
        }
        coEvery { transactionRepository.balanceChanges(any(), any()) } answers {
            changes(Investment.id.value, firstArg(), secondArg()) + changes(Main.value, firstArg(), secondArg())
        }
    }

    private fun values(vararg values: AccountValue) {
        coEvery { accountValueRepository.findByAccount(Investment.id) } returns values.toList()
    }

    private fun value(amount: Double, day: Long, cash: Double? = null) = AccountValue(
        id = AccountValueId(UUID.randomUUID()),
        account = Investment.id,
        time = day(day),
        value = NonNegativeDouble.unsafe(amount),
        cash = cash?.let(NonNegativeDouble::unsafe),
    )

    private fun transferIn(amount: Double, day: Long) = transfer(amount, day, from = Main, to = Investment.id)

    private fun transferOut(amount: Double, day: Long) = transfer(amount, day, from = Investment.id, to = Main)

    private fun transfer(amount: Double, day: Long, from: AccountId, to: AccountId) = Transfer(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = day(day),
        settled = true,
        metadata = Metadata,
        fromAccount = from,
        fromValue = eur(amount),
        toAccount = to,
        toValue = eur(amount),
    )

    private fun expense(amount: Double, day: Long) = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = day(day),
        settled = true,
        metadata = Metadata,
        value = eur(amount),
        account = Investment.id,
    )

    private fun eur(amount: Double) = PositiveValue(PositiveDouble.unsafe(amount), Eur)

    private fun day(day: Long): Instant = Start.plusSeconds(day * SecondsInDay)

    private companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Start: Instant = Instant.parse("2026-10-01T10:00:00Z")
        val Now: Instant = Instant.parse("2026-11-01T10:00:00Z")
        const val SecondsInDay = 86_400L
        val Main = AccountId(UUID.randomUUID())
        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )
        val Investment = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Portfolio"),
            asset = Eur,
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.INVESTMENT,
            archived = false,
            orderNum = 0.0,
        )
    }
}
