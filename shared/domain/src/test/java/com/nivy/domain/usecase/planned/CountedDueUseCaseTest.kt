package com.nivy.domain.usecase.planned

import com.nivy.base.model.TransactionType.EXPENSE
import com.nivy.base.model.TransactionType.INCOME
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov1
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov30
import com.nivy.domain.usecase.HomeNumbers.Companion.Oct20
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant

/** The planned payments not paid yet that count in November, on a card that charges on the 5th or on none. */
class CountedDueUseCaseTest {
    private val home = HomeNumbers()
    private val useCase = home.countedDue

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

        // then
        useCase.dueBy(Nov30, monthStart = Nov1, startOfToday = startOfToday).size shouldBe 1
        useCase.dueBy(startOfToday.minusMillis(1), monthStart = Nov1, startOfToday = startOfToday).size shouldBe 0
    }

    private companion object {
        val Nov20: Instant = Instant.parse("2026-11-20T12:00:00Z")
    }
}
