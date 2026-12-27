package com.nivy.domain.usecase.planned

import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.model.AccountId
import com.nivy.data.model.Income
import com.nivy.data.model.PlannedPaymentInterval
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.PlannedPaymentRuleId
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.primitive.PositiveInt
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

class AutomaticPaymentsUseCaseTest {
    private val ruleRepository = mockk<PlannedPaymentRuleRepository>(relaxed = true)
    private val transactionRepository = mockk<TransactionRepository>(relaxed = true)
    private val dueTransactionsUseCase = mockk<DueTransactionsUseCase>(relaxUnitFun = true)
    private val appPreferences = mockk<AppPreferences>()
    private val dataObserver = mockk<DataObserver>(relaxed = true)
    private val undoOffers = UndoOffers(dataObserver)

    // What the preferences hold: the payments taken back.
    private var declined = emptySet<String>()

    private val useCase = AutomaticPaymentsUseCase(
        plannedPaymentRuleRepository = ruleRepository,
        transactionRepository = transactionRepository,
        dueTransactionsUseCase = dueTransactionsUseCase,
        appPreferences = appPreferences,
        dataObserver = dataObserver,
        // 2 October 2026, 10:00, in UTC.
        timeProvider = FixedTimeProvider(LocalDateTime.of(2026, 10, 2, 10, 0)),
        timeConverter = TestTimeConverter(),
        undoOffers = undoOffers,
    )

    init {
        coEvery { appPreferences.declinedAutomaticPayments() } answers { declined }
        coEvery { appPreferences.setDeclinedAutomaticPayments(any()) } answers { declined = firstArg() }
        coEvery { dueTransactionsUseCase.settle(any()) } answers { settled(firstArg()) }
        coEvery { ruleRepository.findAllAutomatic() } returns listOf(Salary)
    }

    @Test
    fun `adds an automatic plan's payments whose day has come, today's too, oldest first`() = runTest {
        // given: one paid, three due by today, the last at 18:00, one next month
        val paid = income(Salary, due = "2026-08-27T09:00:00Z", settled = true)
        val september = income(Salary, due = "2026-09-27T09:00:00Z")
        val yesterday = income(Salary, due = "2026-10-01T09:00:00Z")
        val tonight = income(Salary, due = "2026-10-02T18:00:00Z")
        val next = income(Salary, due = "2026-10-27T09:00:00Z")
        coEvery { transactionRepository.findAllByRecurringRuleId(Salary.id.value) } returns
            listOf(paid, next, tonight, yesterday, september)

        // when
        useCase.addDue()

        // then
        coVerifyOrder {
            dueTransactionsUseCase.settle(september)
            dueTransactionsUseCase.settle(yesterday)
            dueTransactionsUseCase.settle(tonight)
        }
        coVerify(exactly = 3) { dueTransactionsUseCase.settle(any()) }
        coVerify { dataObserver.post(DataWriteEvent.TransactionsChanged) }
        undoOffers.current.value?.done shouldBe
            Undoable.AddedAutomatically(listOf(september, yesterday, tonight).map { settled(it).paid })
    }

    @Test
    fun `a transfer without the rate it needs waits, and only what was added is told and taken back`() = runTest {
        // given
        val september = income(Salary, due = "2026-09-27T09:00:00Z")
        val yesterday = income(Salary, due = "2026-10-01T09:00:00Z")
        coEvery { transactionRepository.findAllByRecurringRuleId(Salary.id.value) } returns listOf(september, yesterday)
        coEvery { dueTransactionsUseCase.settle(september) } throws
            NoTransferExchangeRate(from = AssetCode.EUR, to = AssetCode.unsafe("USD"))

        // when
        useCase.addDue()

        // then
        undoOffers.current.value?.done shouldBe Undoable.AddedAutomatically(listOf(settled(yesterday).paid))
        declined shouldBe emptySet()

        // when
        undoOffers.accept(undoOffers.current.value!!)

        // then
        coVerify { dueTransactionsUseCase.takeBack(listOf(settled(yesterday).handled)) }
    }

    @Test
    fun `with nothing due, nothing is added or told`() = runTest {
        // given
        coEvery { transactionRepository.findAllByRecurringRuleId(Salary.id.value) } returns
            listOf(income(Salary, due = "2026-10-27T09:00:00Z"))

        // when
        useCase.addDue()

        // then
        coVerify(exactly = 0) { dueTransactionsUseCase.settle(any()) }
        coVerify(exactly = 0) { dataObserver.post(any()) }
        undoOffers.current.value shouldBe null
    }

    @Test
    fun `what was added can be taken back together`() = runTest {
        // given
        val september = income(Salary, due = "2026-09-27T09:00:00Z")
        val yesterday = income(Salary, due = "2026-10-01T09:00:00Z")
        coEvery { transactionRepository.findAllByRecurringRuleId(Salary.id.value) } returns listOf(september, yesterday)
        useCase.addDue()

        // when
        undoOffers.accept(undoOffers.current.value!!)

        // then
        coVerify {
            dueTransactionsUseCase.takeBack(listOf(settled(september).handled, settled(yesterday).handled))
        }
    }

    @Test
    fun `a payment taken back isn't added again`() = runTest {
        // given
        val yesterday = income(Salary, due = "2026-10-01T09:00:00Z")
        declined = setOf(yesterday.id.value.toString())
        coEvery { transactionRepository.findAllByRecurringRuleId(Salary.id.value) } returns listOf(yesterday)

        // when
        useCase.addDue()

        // then
        coVerify(exactly = 0) { dueTransactionsUseCase.settle(any()) }
        declined shouldBe setOf(yesterday.id.value.toString())
    }

    @Test
    fun `a payment taken back and then paid or skipped by hand is forgotten`() = runTest {
        // given: taken back once, no longer due
        declined = setOf(UUID.randomUUID().toString())
        coEvery { transactionRepository.findAllByRecurringRuleId(Salary.id.value) } returns emptyList()

        // when
        useCase.addDue()

        // then
        declined shouldBe emptySet()
    }

    // As the due transactions' use case settles it, whose own tests say when.
    private fun settled(due: Transaction) = DueTransactionsUseCase.Settled(
        paid = due.copy(settled = true),
        handled = DueTransactionsUseCase.Handled(due, rule = Salary),
    )

    private fun income(rule: PlannedPaymentRule, due: String, settled: Boolean = false) = Income(
        id = TransactionId(UUID.randomUUID()),
        title = rule.title,
        description = null,
        category = null,
        time = Instant.parse(due),
        settled = settled,
        metadata = TransactionMetadata(
            recurringRuleId = rule.id.value,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        ),
        value = PositiveValue(rule.amount, AssetCode.unsafe("EUR")),
        account = rule.account,
    )

    private companion object {
        val Salary = PlannedPaymentRule(
            id = PlannedPaymentRuleId(UUID.randomUUID()),
            type = TransactionType.INCOME,
            account = AccountId(UUID.randomUUID()),
            toAccount = null,
            amount = PositiveDouble.unsafe(2400.0),
            category = null,
            title = NotBlankTrimmedString.unsafe("Salary"),
            description = null,
            startDate = Instant.parse("2026-01-27T09:00:00Z"),
            interval = PlannedPaymentInterval(PositiveInt.unsafe(1), IntervalType.MONTH),
            endDate = null,
            creditCard = null,
            automatic = true,
        )
    }
}
