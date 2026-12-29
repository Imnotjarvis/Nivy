package com.nivy.transactions.investment

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.AccountValue
import com.nivy.data.model.AccountValueId
import com.nivy.data.model.BalanceChange
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.repository.AccountValueRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.account.invested
import com.nivy.transactions.investment.HistorySample.Cent
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.transactions.investment.HistorySample.at
import com.nivy.transactions.investment.HistorySample.history
import com.nivy.transactions.investment.HistorySample.move
import com.nivy.transactions.investment.HistorySample.update
import io.kotest.assertions.withClue
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID
import kotlin.math.round
import kotlin.random.Random

/** An investment's history says what [AccountBalanceUseCase] does, at any time. */
class ValueHistoryTest {

    @Test
    fun `at any time, any history has the balance, the gain, the cash and the money invested its account has`() =
        runTest {
            val random = Random(24)
            repeat(Histories) { run ->
                // given
                val history = randomHistory(random)
                val times = List(Times) { randomTime(random) }.map { minOf(it, history.now) } +
                    history.updates.map { it.time } + history.now

                // when
                val balances = balancesOf(history, times)

                // then
                times.zip(balances).forEach { (time, balance) ->
                    withClue("$run at $time of $history") {
                        val worth = balance.balance.toDouble()
                        val cash = balance.cash?.toDouble()
                        history.worth(time).toDouble() shouldBe (worth plusOrMinus Cent)
                        history.cash(time) shouldBe ((cash ?: 0.0) plusOrMinus Cent)
                        history.invested(time) shouldBe
                            (invested(worth, balance.gain?.toDouble(), cash) plusOrMinus Cent)
                        history.putIn(time) shouldBe
                            (worth - (balance.gain?.toDouble() ?: 0.0) plusOrMinus Cent)
                    }
                }
                withClue("$run of $history") {
                    history.worthNow shouldBe (balances.last().balance.toDouble() plusOrMinus Cent)
                    history.updates.lastOrNull()?.let(history::gain) shouldBe
                        balances.last().gain?.toDouble()?.let { it plusOrMinus Cent }
                }
            }
        }

    @Test
    fun `what moves at the time of an update is in it, and what moves later the same day comes after it`() {
        // given: 1,000 in by the first update, 200 at its very time, 300 two hours later
        val history = history(
            moves = listOf(
                move("2026-03-02", 1_000.0),
                move("2026-03-10", 200.0),
                move("2026-03-10T12:00:00Z", 300.0),
            ),
            updates = listOf(update("2026-03-10", 1_250.0)),
        )

        // then
        history.putIn(at("2026-03-10")) shouldBe 1_200.0
        history.gain(history.updates.single()) shouldBe 50.0
        history.putIn(at("2026-03-10T12:00:00Z")) shouldBe 1_500.0
        history.worthNow shouldBe 1_550.0
    }

    @Test
    fun `cash is spent, topped up, and gone`() {
        // given: 1,000 in, of which 400 waits as cash
        val history = history(
            moves = listOf(
                move("2026-01-05", 1_000.0),
                move("2026-02-05", 200.0),
                move("2026-03-05", -500.0),
                move("2026-05-05", -300.0),
                move("2026-06-05", 100.0),
            ),
            updates = listOf(
                update("2026-01-10", 630.0, cash = 400.0),
                update("2026-04-05", 640.0, cash = 50.0),
                update("2026-07-05", 510.0),
            ),
        )

        // then: none was known of before the first update
        cashAndInvested(history, "2026-01-08") shouldBe (0.0 to 1_000.0)
        cashAndInvested(history, "2026-01-10") shouldBe (400.0 to 600.0)
        // topped up, then taken out of
        cashAndInvested(history, "2026-02-05") shouldBe (600.0 to 600.0)
        cashAndInvested(history, "2026-03-05") shouldBe (100.0 to 600.0)
        // half of what was left was invested
        cashAndInvested(history, "2026-04-05") shouldBe (50.0 to 650.0)
        // more taken out than there was: the rest comes from the investments, and it's put back as cash
        cashAndInvested(history, "2026-05-05") shouldBe (0.0 to 400.0)
        cashAndInvested(history, "2026-06-05") shouldBe (0.0 to 500.0)
        // without any, all of it is invested
        cashAndInvested(history, "2026-07-05") shouldBe (0.0 to 500.0)
        history.gain(history.updates.last()) shouldBe 10.0
    }

    @Test
    fun `of two updates at one time the last one holds`() {
        // given
        val history = history(
            moves = listOf(move("2026-01-05", 1_000.0)),
            updates = listOf(update("2026-02-05", 1_100.0), update("2026-02-05", 900.0, cash = 150.0)),
        )

        // then
        history.worthNow shouldBe 1_050.0
        history.cash(at("2026-02-05")) shouldBe 150.0
        // each on its own terms
        history.updates.map(history::gain) shouldBe listOf(100.0, 50.0)
        history.updates.map(history::invested) shouldBe listOf(1_000.0, 850.0)
    }

    @Test
    fun `what's dated after now isn't in it, nor what moved nothing, and the oldest comes first`() {
        // given
        val history = history(
            moves = listOf(move("2026-12-05", 500.0), move("2026-03-05", 0.0), move("2026-02-05", 100.0)),
            updates = listOf(update("2026-11-25", 900.0), update("2026-05-05", 130.0), update("2026-04-05", 120.0)),
        )

        // then
        history.moves shouldBe listOf(move("2026-02-05", 100.0))
        history.updates.map { it.value } shouldBe listOf(120.0, 130.0)
        history.worthNow shouldBe 130.0
    }

    @Test
    fun `amounts that doubles can't add up exactly still come to what they should`() {
        // given: 0.1 three times is a hair over 0.3
        val history = history(
            moves = listOf(move("2026-01-05", 0.1), move("2026-01-06", 0.1), move("2026-01-07", 0.1)),
            updates = listOf(update("2026-02-05", 0.1, cash = 0.2)),
        )

        // then
        history.putIn(history.now) shouldBe 0.3
        history.gain(history.updates.single()) shouldBe 0.0
        history.worthNow shouldBe 0.3
    }

    @Test
    fun `a value with no money ever moved is all gain, as the page's header has it`() {
        // given
        val history = history(moves = emptyList(), updates = listOf(update("2026-02-05", 700.0)))

        // then
        history.putIn(history.now) shouldBe 0.0
        history.gain(history.updates.single()) shouldBe 700.0
        history.worthNow shouldBe 700.0
    }

    private fun cashAndInvested(history: ValueHistory, day: String) =
        history.cash(at(day)) to history.invested(at(day))

    // What AccountBalanceUseCase says of an account with this history.
    private suspend fun balancesOf(history: ValueHistory, times: List<Instant>) = AccountBalanceUseCase(
        transactionRepository = mockk<TransactionRepository> {
            coEvery { balanceChanges(any(), any()) } returns
                history.moves.map { BalanceChange(Broker.id.value, it.time, it.amount) }
        },
        accountValueRepository = mockk<AccountValueRepository> {
            coEvery { findByAccount(Broker.id) } returns history.updates.map {
                AccountValue(
                    id = AccountValueId(UUID.randomUUID()),
                    account = Broker.id,
                    time = it.time,
                    value = NonNegativeDouble.unsafe(it.value),
                    cash = NonNegativeDouble.unsafe(it.cash),
                )
            }
        },
        timeProvider = Now,
        dispatchers = TestDispatchersProvider,
    ).balances(listOf(Broker), times).single()

    // Up to 12 moves and 5 updates, on few enough days for some to be at one time, or after now.
    private fun randomHistory(random: Random): ValueHistory = history(
        moves = List(random.nextInt(13)) { Move(randomTime(random), cents(random.nextDouble(-400.0, 900.0))) },
        updates = List(random.nextInt(6)) {
            val cash = if (random.nextBoolean()) cents(random.nextDouble(0.0, 600.0)) else 0.0
            ValueUpdate(randomTime(random), cents(random.nextDouble(0.0, 3_000.0)), cash)
        },
    )

    private fun randomTime(random: Random): Instant = at("2026-10-01").plusSeconds(random.nextLong(60) * HoursOf12)

    private fun cents(amount: Double): Double = round(amount * 100) / 100

    private companion object {
        const val Histories = 300
        const val Times = 10
        const val HoursOf12 = 43_200L

        val Broker = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Broker"),
            asset = AssetCode.unsafe("EUR"),
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.INVESTMENT,
            archived = false,
            orderNum = 0.0,
        )
    }
}
