package com.nivy.domain.usecase.spending

import com.nivy.data.model.primitive.AssetCode
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov1
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov30
import com.nivy.domain.usecase.HomeNumbers.Companion.timeConverter
import com.nivy.domain.usecase.exchange.BaseCurrencyRates
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** The transactions the stats screens count, as flows: one left out of the statistics isn't one. */
class TransactionFlowTest {
    private val home = HomeNumbers()
    private val rates = BaseCurrencyRates(home.exchange, AssetCode.EUR)

    @Test
    fun `a transaction left out is no flow, and its left-out flow is what it would have been`() = runTest {
        // given
        val bank = home.account("Bank")
        home.expense(bank, 40.0)
        home.expense(bank, 10_000.0, leftOut = true)
        home.income(bank, 9_000.0, leftOut = true)
        val transactions = home.transactions.findAll()

        // when
        val flows = transactions.mapNotNull { it.toFlow(rates, timeConverter, categories = emptyMap()) }
        val leftOut = transactions.mapNotNull { it.leftOutFlow(rates, timeConverter, categories = emptyMap()) }

        // then
        flows.map { it.amount } shouldBe listOf(40.0)
        leftOut.map { it.amount to it.income }.toSet() shouldBe setOf(10_000.0 to false, 9_000.0 to true)
    }

    @Test
    fun `the paid transactions the stats count leave out those left out`() = runTest {
        // given
        val bank = home.account("Bank")
        val cash = home.account("Cash")
        home.expense(bank, 40.0)
        home.expense(bank, 10_000.0, leftOut = true)
        home.transfer(bank, cash, 500.0, leftOut = true)

        // when
        val paid = home.transactions.paidBetween(Nov1, Nov30, setOf(bank.id, cash.id))

        // then
        paid.size shouldBe 1
        paid.single().metadata.leftOut shouldBe false
    }
}
