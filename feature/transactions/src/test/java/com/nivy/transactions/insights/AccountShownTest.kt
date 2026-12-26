package com.nivy.transactions.insights

import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.domain.usecase.account.AccountBalanceDetails
import com.nivy.transactions.DaysAhead
import com.nivy.transactions.DueOut
import com.nivy.transactions.NamedPayment
import com.nivy.transactions.NextDayEntry
import com.nivy.transactions.NextDayKind
import com.nivy.transactions.NextDays
import com.nivy.transactions.OverdueIn
import com.nivy.transactions.daysAhead
import com.nivy.transactions.insights.LentSample.BelowToday
import com.nivy.transactions.insights.LentSample.BelowTomorrow
import com.nivy.transactions.insights.LentSample.BrokerMonths
import com.nivy.transactions.insights.LentSample.KeptAbove
import com.nivy.transactions.insights.LentSample.Refund
import com.nivy.transactions.insights.LentSample.account
import com.nivy.transactions.insights.LentSample.ahead
import com.nivy.transactions.insights.LentSample.dec
import com.nivy.transactions.insights.LentSample.planned
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.math.BigDecimal

/**
 * What an answer keeps of the account page's panels, worked out by hand from the sample of December 9,
 * 2026, and which of the accounts it's of.
 */
class AccountShownTest {
    private val mainBank = account("Main Bank")
    private val dollars = account("Dollars", currency = "USD")
    private val yen = account("Yen", currency = "JPY")
    private val broker = account("Broker", type = AccountType.INVESTMENT)

    @Test
    fun `an account's next days are what their strip and notes show, without what's scheduled`() {
        // then: Electricity on the 10th, the salary on the 12th, Visa on the 15th, the phone on the 20th, the
        // rent on January 1st and the gym on the 5th
        daysAhead(BelowTomorrow) shouldBe DaysAhead(
            currency = "EUR",
            today = dec(9),
            closes = listOf(50.0, -30.0, -30.0) + List(3) { 1_770.0 } + List(5) { 1_430.0 } +
                List(12) { 1_405.0 } + List(4) { 755.0 } + List(3) { 715.0 },
            marked = listOf(1, 3, 6, 11, 23, 27),
            noted = 1,
            lowest = 1,
            need = 30.0,
            due = DueOut(NamedPayment(TransactionType.EXPENSE, 80.0, "Electricity")),
        )
    }

    @Test
    fun `below zero today, they tell of today, with what the lowest day needs`() {
        // when
        val days = daysAhead(BelowToday)

        // then: -20 today, -100 once Electricity is paid
        days.closes.take(3) shouldBe listOf(-20.0, -100.0, -100.0)
        days.noted shouldBe 0
        days.lowest shouldBe 1
        days.need shouldBe 100.0
        days.due shouldBe DueOut(NamedPayment(TransactionType.EXPENSE, 50.0, "Insurance"))
        days.marked.take(2) shouldBe listOf(0, 1)
    }

    @Test
    fun `never below zero, they tell of the lowest day, and of the income that isn't counted`() {
        // when
        val days = daysAhead(KeptAbove)

        // then: 90 today with the transfer, 10 tomorrow
        days.closes.take(3) shouldBe listOf(90.0, 10.0, 10.0)
        days.noted shouldBe 1
        days.lowest shouldBe 1
        days.need.shouldBeNull()
        days.due shouldBe DueOut(NamedPayment(TransactionType.EXPENSE, 80.0, "Electricity"))
        days.overdueIn shouldBe OverdueIn(count = 1, only = NamedPayment(TransactionType.INCOME, 60.0, "Refund"))
    }

    @Test
    fun `what's due is the largest payment out that day, a card's charges or an overdue one, and how many more`() {
        // given
        val charged = NextDayEntry(dec(10), -340.0, "Visa", TransactionType.EXPENSE, NextDayKind.Card(4))
        val card = ahead(100.0, listOf(planned(dec(10), "Phone", -25.0), charged))
        val byCard = ahead(100.0, listOf(planned(dec(10), "Insurance", -150.0).copy(card = "Visa")))
        val late = ahead(20.0, scheduled = emptyList(), overdue = listOf(planned(dec(5), "Phone", -25.0)))
        val savings = NextDayKind.Transfer("Savings", out = true)
        val unnamed = ahead(100.0, listOf(NextDayEntry(dec(10), -200.0, null, TransactionType.TRANSFER, savings)))

        // then
        daysAhead(card).due shouldBe
            DueOut(NamedPayment(TransactionType.EXPENSE, 340.0, "Visa"), others = 1, card = true)
        daysAhead(byCard).due shouldBe DueOut(NamedPayment(TransactionType.EXPENSE, 150.0, "Visa"), card = true)
        daysAhead(late).due shouldBe DueOut(NamedPayment(TransactionType.EXPENSE, 25.0, "Phone"), overdue = true)
        daysAhead(unnamed).due shouldBe DueOut(NamedPayment(TransactionType.TRANSFER, 200.0))
    }

    @Test
    fun `nothing goes out on the lowest day, so nothing is due`() {
        // given: 50 today, and only money to come
        val days = daysAhead(ahead(50.0, listOf(planned(dec(12), "Salary", 1_800.0, TransactionType.INCOME))))

        // then
        days.noted shouldBe 0
        days.due.shouldBeNull()
        days.overdueIn.shouldBeNull()
    }

    @Test
    fun `several overdue payments in are only counted`() {
        // given
        val gift = planned(dec(4), "Gift", 20.0, TransactionType.INCOME)

        // then
        daysAhead(ahead(50.0, emptyList(), overdue = listOf(Refund, gift))).overdueIn shouldBe OverdueIn(count = 2)
    }

    @Test
    fun `the account shown is the one that closes below zero first, however low another goes later`() {
        // given: 900 below on December 12th, and 30 below on the 10th
        val later = ahead(100.0, listOf(planned(dec(12), "Car", -1_000.0)))

        // then
        shown(mainBank.with(later, -900.0), dollars.with(BelowTomorrow, -15.0)) shouldBe
            NextDaysShown("Dollars", daysAhead(BelowTomorrow))
    }

    @Test
    fun `of two below zero from the same day, it's the one that goes lowest in the base currency`() {
        // given: 30 EUR below, and 50 USD below, at a rate that makes them 25 EUR and at one that makes them 45
        val dollarsBelow = ahead(10.0, listOf(planned(dec(10), "Hosting", -60.0)), currency = "USD")

        // then
        shown(dollars.with(dollarsBelow, -25.0), mainBank.with(BelowTomorrow, -30.0))?.account shouldBe "Main Bank"
        shown(dollars.with(dollarsBelow, -45.0), mainBank.with(BelowTomorrow, -30.0))?.account shouldBe "Dollars"
    }

    @Test
    fun `one without a rate comes after those of its day, and before any that goes below later`() {
        // given
        val yenBelow = ahead(0.0, listOf(planned(dec(10), "Hotel", -20_000.0)), currency = "JPY")
        val later = ahead(100.0, listOf(planned(dec(12), "Car", -1_000.0)))

        // then
        shown(yen.with(yenBelow, null), mainBank.with(BelowTomorrow, -30.0))?.account shouldBe "Main Bank"
        shown(mainBank.with(later, -900.0), yen.with(yenBelow, null))?.account shouldBe "Yen"
        // Neither can be compared, so the first in the accounts' order.
        val won = account("Won", currency = "KRW")
        shown(yen.with(yenBelow, null), won.with(yenBelow, null))?.account shouldBe "Yen"
    }

    @Test
    fun `while none goes below zero, it's the one with the most scheduled, else the first in the accounts' order`() {
        // given: one payment, against seven
        val quiet = ahead(500.0, listOf(planned(dec(10), "Phone", -25.0)))

        // then
        shown(dollars.with(quiet, 237.5), mainBank.with(KeptAbove, 10.0))?.account shouldBe "Main Bank"
        shown(dollars.with(quiet, 237.5), mainBank.with(quiet, 475.0))?.account shouldBe "Dollars"
        shown().shouldBeNull()
    }

    @Test
    fun `an investment's value is kept month by month, with what it's worth now and what was put in`() {
        accountValueShown(balance(broker, "7820", gain = "820"), BrokerMonths) shouldBe AccountValueShown(
            account = "Broker",
            currency = "EUR",
            months = BrokerMonths,
            now = 7_820.0,
            putIn = 7_000.0,
        )
    }

    @Test
    fun `the money put in has the cash that isn't invested`() {
        // given: 1,000 put in, 300 of it invested, now worth 330
        val shown = accountValueShown(balance(broker, "1030", gain = "30", cash = "700"), BrokerMonths)

        // then
        shown.shouldNotBeNull().putIn shouldBe 1_000.0
    }

    @Test
    fun `what it's worth and what was put in are to the cent, or to a coin's own decimals`() {
        // given
        val coins = account("Wallet", currency = "BTC", type = AccountType.INVESTMENT)

        // then: 7,000.002 put in, and 0.123456785 BTC
        val euros = accountValueShown(balance(broker, "7820.006", gain = "820.004"), BrokerMonths).shouldNotBeNull()
        euros.now shouldBe 7_820.01
        euros.putIn shouldBe 7_000.0
        val inCoins = accountValueShown(balance(coins, "0.123456789", gain = "0.000000004"), BrokerMonths)
            .shouldNotBeNull()
        inCoins.now shouldBe 0.123456789
        inCoins.putIn shouldBe 0.123456785
    }

    @Test
    fun `with one month, or none, there's no line to draw, nor before a value is entered`() {
        // given
        val worth = balance(broker, "7820", gain = "820")

        // then
        accountValueShown(worth, BrokerMonths.take(1)).shouldBeNull()
        accountValueShown(worth, emptyList()).shouldBeNull()
        accountValueShown(balance(broker, "7820", gain = null), BrokerMonths).shouldBeNull()
        accountValueShown(worth, BrokerMonths.take(2)).shouldNotBeNull()
    }

    @Test
    fun `the largest investment comes first by its worth in the base currency, those without a rate last`() {
        // given: 8,000 USD are 7,200 EUR
        val fund = account("Fund", currency = "USD", type = AccountType.INVESTMENT)
        val investments = listOf(
            InvestmentWorth(balance(yen, "90000", gain = "0"), inBase = null),
            InvestmentWorth(balance(fund, "8000", gain = "0"), inBase = 7_200.0),
            InvestmentWorth(balance(account("Won", currency = "KRW"), "2000000", gain = "0"), inBase = null),
            InvestmentWorth(balance(broker, "7820", gain = "820"), inBase = 7_820.0),
        )

        // then
        largestFirst(investments).map { it.balance.account.name.value } shouldBe
            listOf("Broker", "Fund", "Won", "Yen")
        largestFirst(emptyList()) shouldBe emptyList()
    }

    @Test
    fun `two investments worth the same keep the accounts' order`() {
        // given
        val savings = account("Savings plan", type = AccountType.INVESTMENT)

        // then
        largestFirst(listOf(savings, broker).map { InvestmentWorth(balance(it, "500", gain = "0"), inBase = 500.0) })
            .map { it.balance.account.name.value } shouldBe listOf("Savings plan", "Broker")
    }

    private fun shown(vararg accounts: AccountDays): NextDaysShown? = nextDaysShown(accounts.toList())

    private fun Account.with(days: NextDays, lowestInBase: Double?) = AccountDays(this, days, lowestInBase)

    private fun balance(account: Account, amount: String, gain: String?, cash: String? = null) =
        AccountBalanceDetails(account, BigDecimal(amount), gain?.let(::BigDecimal), cash?.let(::BigDecimal))
}
