package com.nivy.domain.usecase.planned

import com.nivy.base.model.TransactionType.EXPENSE
import com.nivy.base.model.TransactionType.INCOME
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.model.Account
import com.nivy.data.model.primitive.AssetCode
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov1
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov30
import com.nivy.domain.usecase.HomeNumbers.Companion.Oct20
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant

/**
 * The planned payments not paid yet that count in November, on a card that charges on the 5th or on none, and
 * what they move the balance by.
 */
class CountedDueUseCaseTest {
    private val home = HomeNumbers()
    private val useCase = home.countedDue
    private val rates = BaseCurrencyRates(home.exchange, AssetCode.EUR)

    @Test
    fun `one on a card counts on the day the card charges it, its due day kept as the purchase date`() = runTest {
        // given: due in October, charged on November 5th, and due in November, charged on December 5th
        val bank = home.account("Bank")
        val card = home.card(bank, chargeDay = 5)
        home.planned(bank, EXPENSE, 50.0, due = Oct20, card = card)
        home.planned(bank, EXPENSE, 60.0, due = Nov20, card = card)

        // when
        val november = useCase.due(Nov1, Nov30)

        // then
        november.map { it.time to it.metadata.purchaseDateTime } shouldBe
            listOf(Instant.parse("2026-11-05T12:00:00Z") to Oct20)
    }

    @Test
    fun `one whose charge was moved counts on the day it was moved to, months after its due day`() = runTest {
        // given: due in August, its charge moved from September to November
        val bank = home.account("Bank")
        home.transactionDao.save(
            TransactionEntity(
                accountId = bank.id.value,
                type = EXPENSE,
                amount = 50.0,
                dueDate = Instant.parse("2026-08-20T12:00:00Z"),
                creditCardId = home.card(bank, chargeDay = 5).id.value,
                chargeShift = 2,
            )
        )

        // then
        useCase.due(Nov1, Nov30).map { it.time } shouldBe listOf(Instant.parse("2026-11-05T12:00:00Z"))
    }

    @Test
    fun `income, and an expense on no card or on one that's gone, count on their due day`() = runTest {
        // given: the first card gone, a second in its place
        val bank = home.account("Bank")
        val gone = home.card(bank, chargeDay = 5)
        val card = home.card(bank, chargeDay = 5)
        home.planned(bank, INCOME, 10.0, due = Nov20, card = card)
        home.planned(bank, EXPENSE, 20.0, due = Nov20)
        home.planned(bank, EXPENSE, 30.0, due = Nov20, card = gone)
        home.planned(bank, EXPENSE, 40.0, due = Oct20)

        // when
        val november = useCase.due(Nov1, Nov30)

        // then
        november.map { it.time to it.metadata.purchaseDateTime } shouldBe List(3) { Nov20 to null }
    }

    @Test
    fun `by a day ahead count those from the month's start, overdue too, by one that's over none`() = runTest {
        // given: charged on November 5th and still unpaid today, the 15th
        val bank = home.account("Bank")
        home.planned(bank, EXPENSE, 50.0, due = Oct20, card = home.card(bank, chargeDay = 5))
        val startOfToday = Instant.parse("2026-11-15T00:00:00Z")
        val inBalance = setOf(bank.id)

        // then
        useCase.balanceMovesBy(Nov30, Nov1, startOfToday, inBalance, rates).map { it.amount } shouldBe listOf(-50.0)
        useCase.balanceMovesBy(startOfToday.minusMillis(1), Nov1, startOfToday, inBalance, rates) shouldBe emptyList()
    }

    @Test
    fun `the balance moves by what's planned in its accounts, a savings account's own plans by nothing`() = runTest {
        // given
        val bank = home.account("Bank")
        val savings = home.account("Savings", included = false)
        home.planned(bank, INCOME, 1_500.0, due = Nov20)
        home.planned(bank, EXPENSE, 60.0, due = Nov20)
        home.planned(savings, INCOME, 10.0, due = Nov20)
        home.planned(savings, EXPENSE, 200.0, due = Nov20)

        // then
        moves(bank) shouldBe listOf(Nov20 to 1_500.0, Nov20 to -60.0)
    }

    @Test
    fun `a transfer takes out of the balance what it sends, or brings it what arrives, between its own nothing`() =
        runTest {
            // given: 300 euros to dollars kept apart, 220 dollars back as 200 euros, and 50 to cash
            val bank = home.account("Bank")
            val cash = home.account("Cash")
            val savings = home.account("Savings", currency = "USD", included = false)
            home.plannedTransfer(bank, savings, 300.0, toAmount = 330.0, due = Nov20)
            home.plannedTransfer(savings, bank, 220.0, toAmount = 200.0, due = Nov20)
            home.plannedTransfer(bank, cash, 50.0, due = Nov20)

            // then
            moves(bank, cash) shouldBe listOf(Nov20 to -300.0, Nov20 to 200.0)
        }

    @Test
    fun `a transfer on a card leaves on the day the card charges it, and arrives on its due day`() = runTest {
        // given: due in October, charged on November 5th, and due in November, charged on December 5th
        val bank = home.account("Bank")
        val cash = home.account("Cash")
        val card = home.card(bank, chargeDay = 5)
        home.plannedTransfer(bank, cash, 80.0, due = Oct20, card = card)
        home.plannedTransfer(bank, cash, 30.0, due = Nov20, card = card)

        // then: what October's brings has arrived by November, as once it's paid
        val november5 = Instant.parse("2026-11-05T12:00:00Z")
        moves(bank) shouldBe listOf(november5 to -80.0)
        moves(cash) shouldBe listOf(Nov1 to 80.0, Nov20 to 30.0)
        moves(bank, cash) shouldBe listOf(Nov1 to 80.0, november5 to -80.0, Nov20 to 30.0)
    }

    @Test
    fun `an amount without a rate moves the balance by nothing`() = runTest {
        // given a dollar worth half a euro, and no rate for the pound
        home.rate("USD", perEuro = 2.0)
        val travel = home.account("Travel", currency = "USD")
        val london = home.account("London", currency = "GBP")
        home.planned(travel, EXPENSE, 50.0, due = Nov20)
        home.planned(london, EXPENSE, 70.0, due = Nov20)

        // then
        moves(travel, london).sumOf { it.second } shouldBe -25.0
    }

    // When what's planned moves the balance in November, and by how much, with only the [accounts] in it.
    private suspend fun moves(vararg accounts: Account): List<Pair<Instant, Double>> =
        useCase.balanceMoves(Nov1, Nov30, accounts.map { it.id }.toSet(), rates).map { it.time to it.amount }

    private companion object {
        val Nov20: Instant = Instant.parse("2026-11-20T12:00:00Z")
    }
}
